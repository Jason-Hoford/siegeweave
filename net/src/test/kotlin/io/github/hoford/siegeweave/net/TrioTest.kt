package io.github.hoford.siegeweave.net

import io.github.hoford.siegeweave.ai.Commander
import io.github.hoford.siegeweave.content.ContentLoader
import io.github.hoford.siegeweave.sim.MatchSetup
import io.github.hoford.siegeweave.sim.Move
import io.github.hoford.siegeweave.sim.RivalProfile
import io.github.hoford.siegeweave.sim.Simulation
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
import kotlin.test.assertTrue

class TrioTest {
    private val content = ContentLoader.load()
    private val links = List(3) { CoopLink(it == 0, LocalIdentity("5.2", content.hash, "pilot$it")) }
    private val host = links[0]

    private fun connect(tcp: Boolean = false) {
        fun pair(): Pair<Transport, Transport> {
            if (!tcp) return PipeTransport.pair()
            ServerSocket(0, 2, InetAddress.getLoopbackAddress()).use { server ->
                val guest = Tcp.connect(server.inetAddress.hostAddress, server.localPort)
                return Tcp.accept(server) to guest
            }
        }
        val a = pair()
        val b = pair()
        links[1].attach(TrioGuest(1, a.second))
        links[2].attach(TrioGuest(3, b.second))
        host.attach(TrioHost(a.first, b.first))
        pump(tcp) { links.all { it.linked } }
    }

    private fun pump(
        tcp: Boolean = false,
        done: () -> Boolean,
    ) {
        repeat(if (tcp) 4000 else 30) {
            links.forEach { it.service() }
            if (done()) return
            if (tcp) Thread.sleep(1)
        }
        error("No progress: " + links.map { it.stage to it.readyCount })
    }

    private fun start(
        mission: Int = 1,
        tcp: Boolean = false,
    ): List<Simulation> {
        host.setLobby(Message.Lobby(mission, "normal", true))
        links[1].setLobby(Message.Lobby(mission, "normal", true))
        pump(tcp) { host.readyCount == 2 }
        assertFalse(host.bothReady)
        links[2].setLobby(Message.Lobby(mission, "normal", true))
        pump(tcp) { links.all { it.readyCount == 3 } }
        host.start(490L)
        pump(tcp) { links.all { it.stage == CoopLink.Stage.MATCH } }
        val setup = MatchSetup(content.catalog, content.mission(mission), content.difficulty("normal"), 490L, 3)
        return links.map {
            assertEquals(mission, it.match!!.mission)
            Simulation(setup)
        }
    }

    private fun advance(
        sims: List<Simulation>,
        limit: Int,
        tcp: Boolean = false,
        bots: Boolean = false,
    ) {
        val ai =
            List(4) {
                Commander(
                    it,
                    content.difficulty("normal"),
                    if (it ==
                        2
                    ) {
                        sims[0].mission.rival
                    } else {
                        RivalProfile("Pilot", 1000, 1000, 1000)
                    },
                )
            }
        var frames = 0
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45)
        while (sims.any { !it.finished && it.tick < limit }) {
            check(System.nanoTime() < deadline && frames++ < limit * 10 + 5000) { "Stalled " + sims.map { it.tick } }
            var moved = false
            for ((i, link) in links.withIndex()) {
                val sim = sims[i]
                if (i == 2 && frames % 7 == 0) continue
                link.service()
                val session = checkNotNull(link.session)
                if (link.resumeWanted) link.resumeJoiner(sim)
                session.service(sim)
                if (sim.finished || sim.tick >= limit || link.paused || !session.ready(sim.tick)) continue
                if (bots) {
                    if (i == 0) ai[2].decide(sim).forEach { session.submit(sim.tick, it) }
                    ai[link.seat].decide(sim).forEach { session.submit(sim.tick, it) }
                } else if (sim.tick % 11 == 0) {
                    session.submit(sim.tick, Move(link.seat, if (i == 1) -Move.MAX else Move.MAX, 0))
                }
                sim.step(session.take(sim.tick))
                session.stepped(sim)
                moved = true
            }
            if (tcp && !moved) Thread.sleep(1)
        }
        assertEquals(1, sims.map { it.stateHash() }.distinct().size)
        assertTrue(links.all { it.session!!.desyncs == 0 })
    }

    @Test
    fun independentPlansPauseRejoinAndNextMission() {
        connect()
        assertEquals(listOf(0, 1, 3), links.map { it.seat })
        links[2].sketch(Message.Sketch(1, 20, 50, true))
        repeat(4) { links.forEach { it.service() } }
        assertEquals(3, host.takeSketch()?.author)
        assertEquals(3, links[1].takeSketch()?.author)
        assertEquals(null, links[2].takeSketch())
        val sims = start()
        advance(sims, 180)
        links[2].setPaused(true)
        pump { links.all { it.paused } }
        links[1].setPaused(false)
        pump { links.none { it.paused } }
        links[1].dropTransport()
        repeat(3) { links.forEach { it.service() } }
        assertTrue(links.none { it.linked })
        connect()
        advance(sims, 420)
        assertTrue(links.all { it.session!!.resyncs == 1 })
        host.leaveMatch()
        pump { links.all { it.stage == CoopLink.Stage.LOBBY && it.readyCount == 0 } }
        advance(start(3), 300)
    }

    @Test
    fun everyCampaignMapRunsToCompletionWithThreePilots() {
        connect()
        for (m in 1..21) {
            val sims = start(m)
            assertTrue(sims[0].seated(3))
            // Core overload begins after 15 minutes and takes up to five more minutes.
            advance(sims, 40000, bots = true)
            assertTrue(sims.all { it.finished }, "Mission $m did not finish")
            host.leaveMatch()
            pump { links.all { it.stage == CoopLink.Stage.LOBBY && it.readyCount == 0 } }
        }
    }

    @Test
    fun completeBattleWithTwoRealTcpGuests() {
        connect(true)
        try {
            val sims = start(3, true)
            advance(sims, 40000, true, true)
            assertTrue(sims.all { it.finished })
        } finally {
            links.forEach { it.dropTransport() }
        }
    }

    @Test
    fun bothGuestHashesAreCheckedBeforeTheHostSteps() {
        connect()
        val sims = start()
        val session = host.session!!
        // Two guests can reach a checksum boundary before the host. A matching second
        // report must not hide the first guest's mismatch.
        repeat(30) { sims[0].step(emptyList()) }
        val hash = sims[0].stateHash()
        session.receive(Message.Hash(0, 30, hash xor 1L), 1)
        session.receive(Message.Hash(0, 30, hash), 3)
        session.stepped(sims[0])
        assertEquals(1, session.desyncs)
        session.service(sims[0])
        assertEquals(1, session.resyncs)
    }

    @Test
    fun slowGuestBoundsLeadThenCatchesUp() {
        connect()
        val sims = start()
        repeat(40) {
            for (i in 0..1) {
                links[i].service()
                val feed = links[i].session!!
                val sim = sims[i]
                if (feed.ready(sim.tick)) {
                    sim.step(feed.take(sim.tick))
                    feed.stepped(sim)
                }
            }
        }
        assertTrue(sims[0].tick in 1..11)
        advance(sims, 300)
    }

    @Test
    fun guestCannotCommandADifferentPilot() {
        connect()
        start()
        links[2].session!!.submit(0, Move(1, Move.MAX, 0))
        host.service()
        assertEquals(CoopLink.Stage.CLOSED, host.stage)
    }

    @Test
    fun approvalsReserveBothSeatsEvenWhenReconnectOrderReverses() {
        val game = UUID.randomUUID()
        val gate = RoomGate(game, true)
        var prompts = 0

        fun enter(ticket: UUID): Int {
            ServerSocket(0, 2, InetAddress.getLoopbackAddress()).use { server ->
                val result =
                    FutureTask {
                        server.accept().use { socket ->
                            gate.accept(socket, { true }) { code, accept ->
                                assertEquals(RoomGate.code(ticket), code)
                                prompts++
                                accept(true)
                            }
                        }
                    }
                thread(isDaemon = true) { result.run() }
                val seat =
                    Socket(server.inetAddress, server.localPort).use {
                        try {
                            RoomGate.request(it, game, ticket)
                        } catch (_: RoomGate.Declined) {
                            -1
                        }
                    }
                assertEquals(seat > 0, result.get(5, TimeUnit.SECONDS))
                if (seat > 0) assertEquals(seat, gate.assignedSeat)
                return seat
            }
        }
        val a = UUID.randomUUID()
        val b = UUID.randomUUID()
        assertEquals(1, enter(a))
        assertEquals(3, enter(b))
        assertEquals(-1, enter(UUID.randomUUID()))
        assertEquals(3, enter(b))
        assertEquals(1, enter(a))
        assertEquals(2, prompts)
    }
}
