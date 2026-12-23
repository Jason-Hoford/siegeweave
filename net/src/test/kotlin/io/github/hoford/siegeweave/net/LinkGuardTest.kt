package io.github.hoford.siegeweave.net

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LinkGuardTest {
    private val identity = LocalIdentity("1", "map", "player")

    @Test
    fun trafficIsNormalisedOverTheElapsedWindow() {
        var clock = 0L
        val host = CoopLink(true, identity, { clock })
        val guest = CoopLink(false, identity, { clock })
        clock += 18_000_000_000 // Both players spend 18 seconds choosing their room.
        val (a, b) = PipeTransport.pair()
        host.attach(a)
        guest.attach(b)
        host.service()
        guest.service()
        host.service()
        clock += 1_000_000_000
        host.service()
        assertEquals(3, host.txRate)
        assertEquals(2, host.rxRate)
        assertTrue(host.txBytesPerSecond > host.rxBytesPerSecond)
        clock += 1_500_000_000
        host.service()
        assertEquals(0, host.txRate)
        assertEquals(0, host.rxRate)
    }

    @Test
    fun silentSocketExpiresEvenBeforeHello() {
        var now = 0L
        val host = CoopLink(true, identity, { now })
        val (a, b) = PipeTransport.pair()
        host.attach(a)
        assertFalse(host.linked)
        now = 5_999_000_000
        host.service()
        assertTrue(b.open)
        now += 1_000_000
        host.service()
        assertFalse(b.open)
        assertEquals(CoopLink.Stage.CLOSED, host.stage)
    }

    @Test
    fun extraSocketCannotReplaceALivePartner() {
        val host = CoopLink(true, identity)
        val guest = CoopLink(false, identity)
        val (a, b) = PipeTransport.pair()
        host.attach(a)
        guest.attach(b)
        host.service()
        guest.service()
        val (duplicate, other) = PipeTransport.pair()
        host.attach(duplicate)
        assertFalse(other.open)
        assertTrue(host.linked)
        guest.setLobby(guest.localLobby.copy(ready = true))
        host.service()
        assertTrue(host.remoteLobby?.ready == true)
    }
}
