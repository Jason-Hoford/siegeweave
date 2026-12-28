package io.github.hoford.siegeweave.app

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.github.hoford.siegeweave.net.LocalNetwork
import io.github.hoford.siegeweave.net.RoomGate
import io.github.hoford.siegeweave.net.StreamTransport
import io.github.hoford.siegeweave.net.Tcp
import io.github.hoford.siegeweave.net.Transport
import io.github.hoford.siegeweave.net.TrioGuest
import io.github.hoford.siegeweave.net.TrioHost
import java.io.Closeable
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import kotlin.concurrent.thread

/** Only the active attempt may deliver a socket. All callbacks run on the main thread. */
class CoopConnector(
    private val context: Context,
    private val onTransport: (Transport) -> Unit,
    private val onTried: (Int) -> Unit,
    private val onFailed: () -> Unit,
    private val onDeclined: () -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())

    private class Run {
        @Volatile var active = true

        @Volatile var transport: Transport? = null

        @Volatile var listener: Closeable? = null

        @Volatile var pending: Closeable? = null

        fun checkActive() {
            if (!active) throw IOException("cancelled")
        }
    }

    private var run: Run? = null

    private fun closeQuietly(resource: Closeable?) {
        try {
            resource?.close()
        } catch (_: IOException) {
            // Already disconnected.
        }
    }

    fun stop() {
        val r = run ?: return
        run = null
        r.active = false
        thread(isDaemon = true) {
            closeQuietly(r.listener)
            closeQuietly(r.pending)
            Thread.sleep(500)
            r.transport?.close()
        }
    }

    private fun begin(work: (Run) -> Unit) {
        stop()
        val r = Run()
        run = r
        thread(name = "coop-connector", isDaemon = true) {
            try {
                work(r)
            } catch (e: Exception) {
                if (r.active) {
                    Log.w(TAG, "Connection ended: ${e.javaClass.simpleName}")
                    post(r) { onFailed() }
                }
            } finally {
                closeQuietly(r.listener)
                closeQuietly(r.pending)
            }
        }
    }

    private fun post(
        r: Run,
        action: () -> Unit,
    ) {
        main.post { if (r.active) action() }
    }

    private fun deliver(
        r: Run,
        transport: Transport,
    ) {
        r.pending = null
        if (!r.active || r.transport?.open == true) {
            transport.close()
            return
        }
        r.transport = transport
        main.post {
            if (r.active) onTransport(transport) else transport.close()
        }
    }

    /** The debug harness is the only caller allowed to specify a TCP port. */
    @SuppressLint("MissingPermission")
    fun host(
        tcpPort: Int,
        listening: () -> Unit = {},
    ) = begin { r ->
        if (tcpPort > 0) {
            val server = Tcp.listen(tcpPort)
            r.listener = server
            Log.i(TAG, "co-op host listening on TCP port $tcpPort")
            while (r.active) deliver(r, Tcp.accept(server))
        } else {
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: throw IOException()
            val server = adapter.listenUsingInsecureRfcommWithServiceRecord(SERVICE_NAME, SERVICE_UUID)
            r.listener = server
            post(r, listening)
            var partner: BluetoothDevice? = null
            while (r.active) {
                val socket = server.accept()
                r.pending = socket
                if (r.transport?.open == true || (partner != null && partner != socket.remoteDevice)) {
                    socket.close()
                    continue
                }
                partner = socket.remoteDevice
                deliver(r, StreamTransport(socket.inputStream, socket.outputStream, "bt-host") { socket.close() })
            }
        }
    }

    fun join(
        port: Int,
        host: String,
    ) = begin { r ->
        retry(r) { dial(r, InetSocketAddress(host, port), null) }
    }

    private fun retry(
        r: Run,
        attempt: () -> Transport,
    ) {
        var tries = 0
        while (r.active) {
            if (r.transport?.open != true) {
                try {
                    deliver(r, attempt())
                } catch (_: RoomGate.Declined) {
                    post(r, onDeclined)
                    return
                } catch (_: IOException) {
                    closeQuietly(r.pending)
                    r.pending = null
                    tries++
                    val count = tries
                    post(r) { onTried(count) }
                }
            }
            Thread.sleep(750)
        }
    }

    @SuppressLint("MissingPermission")
    fun connectDevice(device: BluetoothDevice) =
        begin { r ->
            val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: throw IOException()
            retry(r) {
                if (!adapter.isEnabled) throw SecurityException()
                adapter.cancelDiscovery()
                val socket = device.createInsecureRfcommSocketToServiceRecord(SERVICE_UUID)
                r.pending = socket
                r.checkActive()
                val expiry =
                    Runnable {
                        if (r.pending === socket) thread(isDaemon = true) { closeQuietly(socket) }
                    }
                main.postDelayed(expiry, 12000)
                try {
                    socket.connect()
                } finally {
                    main.removeCallbacks(expiry)
                }
                StreamTransport(socket.inputStream, socket.outputStream, "bt-join") { socket.close() }
            }
        }

    private fun dial(
        r: Run,
        address: InetSocketAddress,
        ticket: UUID?,
    ): Transport {
        val socket = Socket()
        r.pending = socket
        r.checkActive()
        socket.connect(address, 3500)
        val seat = if (ticket != null) RoomGate.request(socket, SERVICE_UUID, ticket) else 0
        val wire = Tcp.wrap(socket, "tcp-join")
        return if (seat == 0) wire else TrioGuest(seat, wire)
    }

    fun joinRoom(
        address: InetSocketAddress,
        ticket: UUID,
    ) = begin { r ->
        retry(r) { dial(r, address, ticket) }
    }

    fun openRoom(
        network: LocalNetwork,
        trio: Boolean,
        waiting: (Int) -> Unit,
        listening: (Int) -> Unit,
        approve: (String, (Boolean) -> Unit) -> Unit,
    ) = begin { r ->
        val server = ServerSocket(0, 2, network.address)
        r.listener = server
        post(r) { listening(server.localPort) }
        val gate = RoomGate(SERVICE_UUID, trio)
        val guests = arrayOfNulls<Transport>(4)
        var assembled = false
        try {
            while (r.active) {
                if (!assembled && trio) {
                    for (seat in guests.indices) {
                        if (guests[seat]?.open == false) {
                            guests[seat] = null
                            gate.releaseWaitingSeat(seat)
                            post(r) { waiting(1) }
                        }
                    }
                    server.soTimeout = if (guests.any { it != null }) 800 else 0
                }
                val socket =
                    try {
                        server.accept()
                    } catch (_: java.net.SocketTimeoutException) {
                        continue
                    }
                r.pending = socket
                try {
                    if (r.transport?.open == true || !network.contains(socket.inetAddress)) continue
                    if (gate.accept(socket, { r.active }) { code, answer -> post(r) { approve(code, answer) } }) {
                        val wire = Tcp.wrap(socket, "room-host")
                        r.pending = null
                        if (!trio) {
                            deliver(r, wire)
                        } else {
                            val seat = gate.assignedSeat
                            if (guests[seat]?.open == true) {
                                wire.close()
                                continue
                            }
                            guests[seat] = wire
                            val first = guests[1]
                            val second = guests[3]
                            if (first != null && second != null && first.open && second.open) {
                                assembled = true
                                server.soTimeout = 0
                                guests.fill(null)
                                deliver(r, TrioHost(first, second))
                            } else if (!assembled) {
                                post(r) { waiting(2) }
                            }
                        }
                    }
                } catch (_: IOException) {
                    // An incomplete request must never take the host down.
                } finally {
                    if (r.pending === socket) {
                        closeQuietly(socket)
                        r.pending = null
                    }
                }
            }
        } finally {
            guests.forEach { it?.close() }
        }
    }

    companion object {
        val SERVICE_UUID: UUID = UUID.fromString("82c86aff-e997-4a89-89b9-01114442b682")
        private const val SERVICE_NAME = "Siegeweave"
        private const val TAG = "Siegeweave"
    }
}
