package io.github.hoford.siegeweave.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Handler
import android.os.Looper
import io.github.hoford.siegeweave.net.LocalNetwork
import java.net.Inet4Address
import java.net.InetSocketAddress

/** One discovery or advertisement per screen. A typed address works even without multicast. */
@Suppress("DEPRECATION")
class NearbyRooms(
    context: Context,
    private val network: LocalNetwork,
    private val watching: Boolean = false,
    private val unavailable: () -> Unit,
) {
    private val type = if (watching) "_sw-watch._tcp." else TYPE
    private val manager = context.getSystemService(NsdManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var active = true
    private var cleanup: (() -> Unit)? = null

    private fun post(action: () -> Unit) {
        main.post { if (active) action() }
    }

    fun close() {
        active = false
        try {
            cleanup?.invoke()
        } catch (_: IllegalArgumentException) {
            // The platform already removed a failed registration.
        } catch (_: SecurityException) {
            // Network access has been revoked.
        }
        cleanup = null
    }

    fun advertise(
        portNumber: Int,
        players: Int,
        named: (String) -> Unit,
    ) {
        val service =
            NsdServiceInfo().apply {
                serviceName = if (watching) "Watch Siegeweave $portNumber" else "Siegeweave $portNumber - $players players"
                serviceType = type
                port = portNumber
            }
        val listener =
            object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(info: NsdServiceInfo) {
                    post { named(info.serviceName) }
                }

                override fun onRegistrationFailed(
                    info: NsdServiceInfo,
                    error: Int,
                ) = post(unavailable)

                override fun onServiceUnregistered(info: NsdServiceInfo) = Unit

                override fun onUnregistrationFailed(
                    info: NsdServiceInfo,
                    error: Int,
                ) = Unit
            }
        cleanup = { manager.unregisterService(listener) }
        runCatching {
            manager.registerService(
                service,
                NsdManager.PROTOCOL_DNS_SD,
                listener,
            )
        }.onFailure { unavailable() }
    }

    fun search(update: (Map<String, InetSocketAddress>) -> Unit) {
        val rooms = linkedMapOf<String, InetSocketAddress>()
        val pending = linkedMapOf<String, NsdServiceInfo>()
        var busy = false

        fun next() {
            if (busy || !active) return
            val info = pending.values.firstOrNull() ?: return
            busy = true

            fun done(result: NsdServiceInfo?) =
                post {
                    busy = false
                    if (pending[info.serviceName] === info) {
                        pending.remove(info.serviceName)
                        if (result != null) {
                            val endpoint = network.parse("${result.host?.hostAddress}:${result.port}")
                            if (endpoint != null) {
                                rooms[info.serviceName] = endpoint
                                update(rooms)
                            }
                        }
                    }
                    next()
                }
            val resolution =
                object : NsdManager.ResolveListener {
                    override fun onResolveFailed(
                        service: NsdServiceInfo,
                        error: Int,
                    ) = done(null)

                    override fun onServiceResolved(service: NsdServiceInfo) = done(service)
                }
            runCatching { manager.resolveService(info, resolution) }.onFailure { done(null) }
        }
        val listener =
            object : NsdManager.DiscoveryListener {
                override fun onServiceFound(service: NsdServiceInfo) =
                    post {
                        if (pending.size + rooms.size < 24) {
                            pending[service.serviceName] = service
                            next()
                        }
                    }

                override fun onServiceLost(service: NsdServiceInfo) =
                    post {
                        pending.remove(service.serviceName)
                        rooms.remove(service.serviceName)
                        update(rooms)
                    }

                override fun onStartDiscoveryFailed(
                    type: String,
                    error: Int,
                ) = post(unavailable)

                override fun onStopDiscoveryFailed(
                    type: String,
                    error: Int,
                ) = Unit

                override fun onDiscoveryStarted(type: String) = Unit

                override fun onDiscoveryStopped(type: String) = Unit
            }
        cleanup = { manager.stopServiceDiscovery(listener) }
        runCatching { manager.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener) }.onFailure { unavailable() }
    }

    companion object {
        private const val TYPE = "_siegeweave._tcp."

        fun current(context: Context): LocalNetwork? {
            val cm = context.getSystemService(ConnectivityManager::class.java)
            return cm.allNetworks.firstNotNullOfOrNull { net ->
                if (cm.getNetworkCapabilities(net)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) !=
                    true
                ) {
                    return@firstNotNullOfOrNull null
                }
                cm.getLinkProperties(net)?.linkAddresses?.firstNotNullOfOrNull { link ->
                    val address = link.address
                    if (address is Inet4Address && address.isSiteLocalAddress &&
                        link.prefixLength in 1..30
                    ) {
                        LocalNetwork(address, link.prefixLength)
                    } else {
                        null
                    }
                }
            }
        }
    }
}
