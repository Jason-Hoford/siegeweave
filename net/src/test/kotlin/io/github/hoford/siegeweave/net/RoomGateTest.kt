package io.github.hoford.siegeweave.net

import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.UUID
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RoomGateTest {
    @Test
    fun onlyOtherLocalPeersWithValidPortsAreAllowed() {
        val network = LocalNetwork(InetAddress.getByName("192.168.1.1") as Inet4Address, 23)
        assertEquals(65000, network.parse("192.168.0.9:65000")?.port)
        for (input in listOf(
            "192.168.1.1:9999",
            "192.168.2.2:2345",
            "192.168.0.9:65536",
            "example.org:4433",
            "192.168.1.2:80",
            "127.0.0.1:32000",
            "192.168.1.005:2345",
        )) {
            assertNull(network.parse(input), input)
        }
    }

    @Test
    fun onlyTheApprovedGuestCanReconnectAndGameDataWaitsForApproval() {
        val game = UUID.randomUUID()
        val ticket = UUID.randomUUID()
        val gate = RoomGate(game)
        var prompts = 0

        fun attempt(
            approve: Boolean,
            id: UUID = game,
            guest: UUID = ticket,
        ): Boolean {
            ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
                server.soTimeout = 4000
                val result =
                    FutureTask {
                        server.accept().use { socket ->
                            gate.accept(socket, { true }) { number, reply ->
                                assertEquals(RoomGate.code(guest), number)
                                prompts++
                                reply(approve)
                            }
                        }
                    }
                thread(isDaemon = true) { result.run() }
                val joined =
                    Socket(server.inetAddress, server.localPort).use { socket ->
                        try {
                            RoomGate.request(socket, id, guest)
                            true
                        } catch (_: IOException) {
                            false
                        }
                    }
                assertEquals(joined, result.get(5, TimeUnit.SECONDS))
                return joined
            }
        }
        assertFalse(attempt(true, id = UUID.randomUUID()))
        assertEquals(0, prompts)
        val declined = UUID.randomUUID()
        assertFalse(attempt(false, guest = declined))
        assertFalse(attempt(true, guest = declined))
        assertEquals(1, prompts)
        assertTrue(attempt(true))
        assertTrue(attempt(false))
        assertFalse(attempt(true, guest = UUID.randomUUID()))
        assertEquals(2, prompts)
    }
}
