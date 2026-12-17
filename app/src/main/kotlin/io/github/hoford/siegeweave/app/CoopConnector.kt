package io.github.hoford.siegeweave.app

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import io.github.hoford.siegeweave.net.StreamTransport
import io.github.hoford.siegeweave.net.Tcp
import io.github.hoford.siegeweave.net.Transport
import java.io.Closeable
import java.io.IOException
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Finds the other phone and keeps a link to it: over Bluetooth Classic RFCOMM, or over TCP for emulators and
 * tests. The host listens for as long as co-op lasts, so a joiner that lost the link can come back; the
 * joiner looks for a host, and reconnects to the same one whenever its link is down.
 *
 * The blocking work runs on one background thread per [host] or [join]. Callbacks come on that thread.
 * Callers must hold the Bluetooth permissions first (see `MainActivity.withBluetooth`).
 */
class CoopConnector(
    private val context: Context,
    private val onTransport: (Transport) -> Unit,
    /** Joiner: how many phones have been tried without finding a host. */
    private val onTried: (Int) -> Unit,
    /** The connector cannot work at all (no Bluetooth, port in use). It has stopped. */
    private val onFailed: () -> Unit,
) {
    /** One [host] or [join] call's worth of work, so a late thread cannot disturb the next one. */
    private class Run {
        @Volatile
        var active = true

        @Volatile
        var transport: Transport? = null

        @Volatile
        var closer: Closeable? = null
    }

    private var run: Run? = null

    /** Listens for a joiner: on TCP [tcpPort] if it is positive, else on Bluetooth. */
    fun host(tcpPort: Int) = begin { r -> if (tcpPort > 0) hostTcp(r, tcpPort) else hostBluetooth(r) }

    /** Looks for a host: at [tcpHost]:[tcpPort] if the port is positive, else over Bluetooth. */
    fun join(
        tcpPort: Int,
        tcpHost: String,
    ) = begin { r -> if (tcpPort > 0) joinTcp(r, tcpHost, tcpPort) else joinBluetooth(r) }

    fun stop() {
        val r = run ?: return
        run = null
        r.active = false
        // Closing from another thread is what unblocks accept(); do it off the UI thread all the same.
        Thread {
            try {
                r.closer?.close()
            } catch (_: IOException) {
                // Already closed.
            }
            // Give the game a moment to say goodbye over the link before it goes.
            Thread.sleep(LINGER_MILLIS)
            r.transport?.close()
        }.start()
    }

    private fun begin(work: (Run) -> Unit) {
        stop()
        val r = Run()
        run = r
        val thread =
            Thread({
                try {
                    work(r)
                } catch (e: IOException) {
                    if (r.active) fail(r, e)
                } catch (e: SecurityException) {
                    if (r.active) fail(r, e)
                }
            }, "coop-connector")
        thread.isDaemon = true
        thread.start()
    }

    private fun fail(
        r: Run,
        e: Exception,
    ) {
        Log.w(TAG, "co-op connector stopped: $e")
        r.active = false
        onFailed()
    }

    private fun deliver(
        r: Run,
        transport: Transport,
    ) {
        if (!r.active) {
            transport.close()
            return
        }
        r.transport = transport
        onTransport(transport)
    }

    // ---- TCP ----------------------------------------------------------------------------------------------

    private fun hostTcp(
        r: Run,
        port: Int,
    ) {
        val server = Tcp.listen(port)
        r.closer = server
        Log.i(TAG, "co-op host listening on TCP port $port")
        while (r.active) deliver(r, Tcp.accept(server))
    }

    private fun joinTcp(
        r: Run,
        host: String,
        port: Int,
    ) {
        var tried = 0
        while (r.active) {
            if (r.transport?.open != true) {
                try {
                    deliver(r, Tcp.connect(host, port, CONNECT_TIMEOUT_MILLIS))
                } catch (_: IOException) {
                    onTried(++tried)
                }
            }
            Thread.sleep(RETRY_MILLIS)
        }
    }

    // ---- Bluetooth ----------------------------------------------------------------------------------------

    private fun adapter(): BluetoothAdapter =
        context.getSystemService(BluetoothManager::class.java)?.adapter?.takeIf { it.isEnabled }
            ?: throw IOException("Bluetooth is off or missing")

    @SuppressLint("MissingPermission")
    private fun hostBluetooth(r: Run) {
        // Insecure RFCOMM: no pairing dialog. The link carries only game commands, and the handshake checks the build.
        val server = adapter().listenUsingInsecureRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
        r.closer = server
        Log.i(TAG, "co-op host listening on Bluetooth")
        while (r.active) {
            val socket = server.accept()
            deliver(r, StreamTransport(socket.inputStream, socket.outputStream, "bt-host") { socket.close() })
        }
    }

    @SuppressLint("MissingPermission")
    private fun joinBluetooth(r: Run) {
        val adapter = adapter()
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var known: BluetoothDevice? = null
        var tried = 0

        fun connect(devices: List<BluetoothDevice>): Boolean {
            for (device in devices.distinctBy { it.address }) {
                if (!r.active) return true
                adapter.cancelDiscovery()
                val socket = device.createInsecureRfcommSocketToServiceRecord(SERVICE_UUID)
                try {
                    // Fails unless that phone is listening with the game's service id.
                    socket.connect()
                } catch (_: IOException) {
                    socket.close()
                    onTried(++tried)
                    continue
                }
                known = device
                prefs.edit().putString(LAST_HOST, device.address).apply()
                Log.i(TAG, "co-op joined a host over Bluetooth")
                deliver(r, StreamTransport(socket.inputStream, socket.outputStream, "bt-join") { socket.close() })
                return true
            }
            return false
        }

        while (r.active) {
            if (r.transport?.open == true) {
                Thread.sleep(RETRY_MILLIS)
                continue
            }
            val current = known
            if (current != null) {
                // Mid-session: only the phone this one was playing with.
                connect(listOf(current))
            } else {
                // The last host and phones paired with this one need no scan, so the host need not be discoverable.
                val last =
                    prefs
                        .getString(
                            LAST_HOST,
                            null,
                        )?.takeIf(BluetoothAdapter::checkBluetoothAddress)
                        ?.let(adapter::getRemoteDevice)
                if (!connect(
                        listOfNotNull(last) + adapter.bondedDevices.filter(::mayHost),
                    )
                ) {
                    connect(discover(adapter, r))
                }
            }
            Thread.sleep(RETRY_MILLIS)
        }
    }

    private fun mayHost(device: BluetoothDevice): Boolean {
        @SuppressLint("MissingPermission")
        val major = device.bluetoothClass?.majorDeviceClass ?: return true
        return major == BluetoothClass.Device.Major.PHONE || major == BluetoothClass.Device.Major.COMPUTER ||
            major == BluetoothClass.Device.Major.UNCATEGORIZED
    }

    /** Scans for nearby discoverable devices for a few seconds. */
    @SuppressLint("MissingPermission")
    private fun discover(
        adapter: BluetoothAdapter,
        r: Run,
    ): List<BluetoothDevice> {
        val found = ArrayList<BluetoothDevice>()
        val done = CountDownLatch(1)
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(
                    context: Context,
                    intent: Intent,
                ) {
                    if (intent.action == BluetoothAdapter.ACTION_DISCOVERY_FINISHED) {
                        done.countDown()
                        return
                    }
                    val device =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        }
                    if (device != null && mayHost(device)) synchronized(found) { found += device }
                }
            }
        val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
        filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            context.registerReceiver(receiver, filter)
        }
        try {
            if (adapter.startDiscovery()) {
                val deadline = System.nanoTime() + SCAN_MILLIS * 1_000_000
                while (r.active && System.nanoTime() < deadline) {
                    if (done.await(200, TimeUnit.MILLISECONDS)) break
                }
            }
        } finally {
            adapter.cancelDiscovery()
            context.unregisterReceiver(receiver)
        }
        return synchronized(found) { ArrayList(found) }
    }

    companion object {
        /** The game's RFCOMM service id. Both phones must use the same one. */
        val SERVICE_UUID: UUID = UUID.fromString("82c86aff-e997-4a89-89b9-01114442b682")
        private const val SERVICE_NAME = "Siegeweave"
        private const val PREFS = "coop"
        private const val LAST_HOST = "lastHost"
        private const val TAG = "Siegeweave"
        private const val RETRY_MILLIS = 1000L
        private const val LINGER_MILLIS = 500L
        private const val CONNECT_TIMEOUT_MILLIS = 2000
        private const val SCAN_MILLIS = 8000L
    }
}
