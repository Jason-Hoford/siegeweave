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
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper

/** Paired phones are usable immediately, even if Android blocks nearby discovery. */
@SuppressLint("MissingPermission", "UnspecifiedRegisterReceiverFlag")
class PhoneScan(
    private val context: Context,
    private val status: (String) -> Unit,
    private val found: (BluetoothDevice, String) -> Unit,
) {
    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
    private val main = Handler(Looper.getMainLooper())
    private val seen = hashSetOf<String>()
    private var registered = false
    private var running = false
    private val timeout = Runnable { finish() }
    private val receiver =
        object : BroadcastReceiver() {
            @Suppress("DEPRECATION")
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                if (!running) return
                when (intent.action) {
                    BluetoothDevice.ACTION_FOUND -> {
                        val device =
                            if (Build.VERSION.SDK_INT >=
                                33
                            ) {
                                intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                            } else {
                                intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                            }
                        if (device != null) {
                            try {
                                add(device, "Nearby")
                            } catch (_: SecurityException) {
                                close()
                                status("Nearby permission was removed. Scan again.")
                            }
                        }
                    }

                    BluetoothAdapter.ACTION_DISCOVERY_FINISHED -> {
                        if (runCatching { adapter?.isDiscovering != true }.getOrDefault(true)) finish()
                    }

                    BluetoothAdapter.ACTION_STATE_CHANGED -> {
                        if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) ==
                            BluetoothAdapter.STATE_OFF
                        ) {
                            close()
                            status("Bluetooth is off. Tap Scan again to turn it on.")
                        }
                    }
                }
            }
        }

    private fun add(
        device: BluetoothDevice,
        source: String,
    ) {
        val type = device.bluetoothClass?.majorDeviceClass
        if (source != "Last game" && type != null && type != BluetoothClass.Device.Major.PHONE &&
            type != BluetoothClass.Device.Major.COMPUTER &&
            type != BluetoothClass.Device.Major.UNCATEGORIZED
        ) {
            return
        }
        if (seen.add(device.address)) found(device, source)
    }

    fun start(last: String?) {
        try {
            val radio = adapter ?: return status("This device has no Bluetooth adapter.")
            if (last != null &&
                BluetoothAdapter.checkBluetoothAddress(last)
            ) {
                add(radio.getRemoteDevice(last), "Last game")
            }
            for (device in radio.bondedDevices) add(device, "Paired")
            if (Build.VERSION.SDK_INT in 28..30 &&
                !context.getSystemService(LocationManager::class.java).isLocationEnabled
            ) {
                status("Turn on Location to scan, or choose a paired phone.")
                return
            }
            val filter = IntentFilter(BluetoothDevice.ACTION_FOUND)
            filter.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED)
            filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            if (Build.VERSION.SDK_INT >=
                33
            ) {
                context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                context.registerReceiver(receiver, filter)
            }
            registered = true
            running = radio.isDiscovering || radio.startDiscovery()
            if (running) {
                status("Searching nearby… Choose the host’s phone below.")
                main.postDelayed(timeout, 16000)
            } else {
                close()
                status("Scan unavailable. Try again or choose a paired phone.")
            }
        } catch (_: SecurityException) {
            close()
            status("Bluetooth permission needed. Tap Scan again.")
        }
    }

    private fun finish() {
        close()
        val result = if (seen.isEmpty()) "No phones found." else "Scan complete."
        status("$result If the host is missing, ask them to renew visibility.")
    }

    fun close() {
        main.removeCallbacks(timeout)
        if (registered) {
            registered = false
            context.unregisterReceiver(receiver)
        }
        if (running) {
            running = false
            try {
                adapter?.cancelDiscovery()
            } catch (_: SecurityException) {
                // Permission revoked while discovery was active.
            }
        }
    }
}
