package io.github.hoford.siegeweave.net

import io.github.hoford.siegeweave.sim.Command
import io.github.hoford.siegeweave.sim.CommandFeed
import io.github.hoford.siegeweave.sim.SimConfig
import io.github.hoford.siegeweave.sim.Simulation

/**
 * One phone's side of deterministic lockstep. Both phones run the same simulation and exchange only commands.
 *
 * - Both phones apply a command on its announced tick. Slow links can reserve up to three extra ticks.
 * - After every step a phone tells the other what it has for the next apply tick: its commands ([Message.Cmd])
 *   or nothing ([Message.TickDone]). A phone steps tick X only once the other's word on X has arrived, so
 *   it can run at most the delay ahead and waits ("stalls") beyond that.
 * - Every [HASH_EVERY] ticks both send a state hash. On a mismatch the host sends a [Message.Snapshot] and the
 *   joiner loads it; the same snapshot brings a reconnecting joiner back in.
 *
 * Seat 0 is the host. Not thread safe: use from the thread that steps the simulation.
 */
class LockstepSession(
    val seat: Int,
    private val send: (Message) -> Unit,
    private val log: (String) -> Unit = {},
    private val trio: Boolean = false,
) : CommandFeed {
    val isHost: Boolean get() = seat == HOST_SEAT

    // In a trio the host orders all commands. Guests only apply the confirmed stream.
    // A slow guest can trail briefly but never accumulate an unbounded catch-up queue.
    private val acknowledged = IntArray(4)
    private val pending = arrayOf(ArrayList<TimedCommand>(), ArrayList<TimedCommand>())

    /** Local commands not yet announced. */
    private val queued = ArrayList<Command>()

    /** The joiner's own recent announcements, to put back after a resync on a live link. */
    private val ownLog = ArrayList<TimedCommand>()

    /** Last apply tick this phone has announced, and the last one heard from the other phone. */
    private val timing = InputWindow()
    val delayTicks: Int get() = timing.ticks

    internal fun observeRoundTrip(millis: Int) = timing.sample(millis)

    private var sentThrough = SimConfig.COMMAND_DELAY_TICKS - 1
    private var remoteThrough = SimConfig.COMMAND_DELAY_TICKS - 1

    private var epoch = 0
    private val ownHashes = HashLog()
    private val remoteHashes = HashLog()
    private val thirdHashes = HashLog()
    private var snapshotWanted = false
    private var arrived: Message.Snapshot? = null
    private var awaitingSnapshot = false

    /** Messages that came in behind a snapshot; they only make sense once it is loaded. */
    private val behindSnapshot = ArrayList<Message>()

    /** Set by the link on a rejoin: the next snapshot starts this side's bookkeeping afresh. */
    var freshSnapshot: Boolean = false

    /** False while the link is down; every tick waits. */
    var linkUp: Boolean = true

    /** How many state-hash mismatches this match has seen. */
    var desyncs: Int = 0
        private set

    /** How many snapshots were applied (joiner) or sent (host). */
    var resyncs: Int = 0
        private set

    /** True when the other phone's messages broke the protocol; the link should be dropped. */
    var broken: Boolean = false
        private set

    /** How many ticks of the other phone's input are in hand beyond [tick]. Negative while waiting. */
    fun lead(tick: Int): Int =
        if (trio &&
            isHost
        ) {
            minOf(acknowledged[1], acknowledged[3]) + MAX_LEAD - tick
        } else {
            remoteThrough - tick
        }

    // ---- CommandFeed --------------------------------------------------------------------------------------

    override fun submit(
        tick: Int,
        command: Command,
    ): Int {
        if (trio && !isHost) {
            send(Message.Cmd(tick, listOf(command)))
            return tick + delayTicks
        }
        queued += command
        return maxOf(tick + delayTicks, sentThrough + 1)
    }

    override fun ready(tick: Int): Boolean =
        linkUp && !freshSnapshot && !awaitingSnapshot && arrived == null && lead(tick) >= 0

    override fun take(tick: Int): List<Command> {
        if (pending[0].isEmpty() && pending[1].isEmpty()) return emptyList()
        val due = ArrayList<Command>()
        // Host's commands first, then the joiner's: the same order on both phones.
        for (list in pending) {
            val each = list.iterator()
            while (each.hasNext()) {
                val entry = each.next()
                if (entry.applyTick <= tick) {
                    due += entry.command
                    each.remove()
                }
            }
        }
        return due
    }

    override fun stepped(sim: Simulation) {
        val tick = sim.tick
        // Never retract a promised tick. Shrink on an empty input frame only.
        if (trio && !isHost) {
            if (tick % 3 == 0) send(Message.TickDone(tick))
        } else {
            val target = tick - 1 + delayTicks
            announce(if (queued.isEmpty()) target else maxOf(target, sentThrough + 1))
        }
        if (tick % HASH_EVERY == 0) {
            val hash = sim.stateHash()
            ownHashes.put(tick, hash)
            send(Message.Hash(epoch, tick, hash))
            compare(tick, sim)
        }
        if (ownLog.isNotEmpty() && tick % HASH_EVERY == 0) ownLog.removeAll { it.applyTick < tick - LOG_TICKS }
    }

    /** Tells the other phone this side's input for every apply tick up to [through]. */
    private fun announce(through: Int) {
        while (sentThrough < through) {
            val applyTick = ++sentThrough
            if (applyTick == through && queued.isNotEmpty()) {
                val commands = ArrayList(queued)
                queued.clear()
                for (c in commands) {
                    val entry = TimedCommand(applyTick, c)
                    pending[seat] += entry
                    if (!isHost) ownLog += entry
                }
                send(Message.Cmd(applyTick, commands))
            } else {
                send(Message.TickDone(applyTick))
            }
        }
    }

    // ---- Incoming -----------------------------------------------------------------------------------------

    /** Handles a lockstep message from the other phone. Returns false if [message] is not one. */
    fun receive(
        message: Message,
        source: Int = 1,
    ): Boolean {
        if (trio && isHost) {
            when (message) {
                is Message.Cmd -> {
                    if (message.commands.any { it.player != source } || queued.size + message.commands.size > 512) {
                        fail("Invalid guest input")
                    } else {
                        queued.addAll(message.commands)
                    }
                    return true
                }

                is Message.TickDone -> {
                    // Guests report the next tick after applying the last confirmed command.
                    if (message.applyTick in acknowledged[source]..(sentThrough + 1)) {
                        acknowledged[source] = message.applyTick
                    }
                    return true
                }

                else -> {}
            }
        }
        if (arrived != null && (message is Message.Cmd || message is Message.TickDone || message is Message.Hash)) {
            behindSnapshot += message
            return true
        }
        when (message) {
            is Message.Cmd -> {
                if (advanceRemote(message.applyTick)) {
                    for (c in message.commands) {
                        if (!trio && sideOf(c) != 1 - seat) {
                            fail("command for the wrong seat")
                            return true
                        }
                        pending[if (trio) 0 else 1 - seat] += TimedCommand(message.applyTick, c)
                    }
                }
            }

            is Message.TickDone -> {
                advanceRemote(message.applyTick)
            }

            is Message.Hash -> {
                if (message.epoch == epoch) {
                    (if (trio && isHost && source == 3) thirdHashes else remoteHashes).put(message.tick, message.hash)
                    compare(message.tick, null)
                }
            }

            is Message.Snapshot -> {
                if (isHost) fail("snapshot sent to the host") else arrived = message
            }

            else -> {
                return false
            }
        }
        return true
    }

    /** Which phone speaks for a command's seat: the AI rival runs on the host and its orders travel with the host's. */
    private fun sideOf(c: Command): Int = if (!trio && c.player == JOINER_SEAT) JOINER_SEAT else HOST_SEAT

    /** True if [applyTick] is the next one expected. Repeats are ignored; a gap breaks the session. */
    private fun advanceRemote(applyTick: Int): Boolean {
        if (applyTick <= remoteThrough) return false
        if (applyTick != remoteThrough + 1) {
            fail("input for tick $applyTick arrived after ${remoteThrough + 1} was skipped")
            return false
        }
        remoteThrough = applyTick
        return true
    }

    private fun fail(why: String) {
        log("lockstep broken: $why")
        broken = true
    }

    private fun compare(
        tick: Int,
        sim: Simulation?,
    ) {
        val mine = ownHashes.get(tick) ?: return
        val theirs =
            remoteHashes.get(tick)?.takeIf { it != mine }
                ?: thirdHashes.get(tick)?.takeIf { it != mine } ?: return
        desyncs++
        val detail =
            sim?.let { " (now tick ${it.tick}, ${it.units.count} units, ${it.structures.size} structures)" } ?: ""
        log("DESYNC at tick $tick: local %016x, remote %016x$detail".format(mine, theirs))
        ownHashes.clear()
        remoteHashes.clear()
        thirdHashes.clear()
        if (isHost) snapshotWanted = true else awaitingSnapshot = true
    }

    // ---- Snapshots ----------------------------------------------------------------------------------------

    /**
     * Call once a frame. The host sends the snapshot a desync asked for; the joiner loads one that has
     * arrived. Returns true if [sim] was replaced by a snapshot, so the caller can drop anything it remembers
     * about the old state.
     */
    fun service(sim: Simulation): Boolean {
        if (isHost) {
            if (snapshotWanted) {
                snapshotWanted = false
                send(snapshot(sim))
            }
            return false
        }
        val snapshot = arrived ?: return false
        arrived = null
        apply(sim, snapshot)
        return true
    }

    /** Host: the current state, for a joiner that has drifted or is coming back. */
    fun snapshot(sim: Simulation): Message.Snapshot {
        check(isHost) { "only the host makes snapshots" }
        if (trio) acknowledged.fill(sim.tick)
        epoch++
        resyncs++
        ownHashes.clear()
        remoteHashes.clear()
        thirdHashes.clear()
        return Message.Snapshot(epoch, sim.tick, remoteThrough, sentThrough, sim.save(), pending[0] + pending[1])
    }

    private fun apply(
        sim: Simulation,
        snapshot: Message.Snapshot,
    ) {
        log(
            "loading snapshot of tick ${snapshot.tick} over local tick ${sim.tick}, hash %016x".format(sim.stateHash()),
        )
        sim.load(snapshot.state)
        epoch = snapshot.epoch
        resyncs++
        awaitingSnapshot = false
        pending[0].clear()
        pending[1].clear()
        for (entry in snapshot.schedule) pending[sideOf(entry.command)] += entry
        remoteThrough = snapshot.hostThrough
        if (freshSnapshot) {
            // During the handshake wait for the host’s receipt point. Restore each unacknowledged
            // announcement exactly once, including empty ticks, before accepting new input.
            val previous = sentThrough
            freshSnapshot = false
            sentThrough = snapshot.joinerThrough
            ownLog.removeAll { it.applyTick <= sentThrough }
            while (sentThrough < previous) {
                val tick = ++sentThrough
                val entries = ownLog.filter { it.applyTick == tick }
                pending[seat].addAll(entries)
                if (entries.isEmpty()) {
                    send(Message.TickDone(tick))
                } else {
                    send(Message.Cmd(tick, entries.map { it.command }))
                }
            }
        } else {
            // Same link: announcements still in flight will reach the host, so keep them here too.
            for (entry in ownLog) if (entry.applyTick > snapshot.joinerThrough) pending[seat] += entry
        }
        ownHashes.clear()
        remoteHashes.clear()
        thirdHashes.clear()
        val waiting = ArrayList(behindSnapshot)
        behindSnapshot.clear()
        waiting.forEach { receive(it) }
    }

    /** The last few (tick, hash) pairs. */
    private class HashLog {
        private val ticks = IntArray(SIZE) { -1 }
        private val hashes = LongArray(SIZE)
        private var next = 0

        fun put(
            tick: Int,
            hash: Long,
        ) {
            ticks[next] = tick
            hashes[next] = hash
            next = (next + 1) % SIZE
        }

        fun get(tick: Int): Long? {
            for (i in ticks.indices) if (ticks[i] == tick) return hashes[i]
            return null
        }

        fun clear() = ticks.fill(-1)

        private companion object {
            const val SIZE = 8
        }
    }

    companion object {
        private const val MAX_LEAD = 10
        const val HOST_SEAT: Int = 0
        const val JOINER_SEAT: Int = 1

        /** Ticks between state hashes: one second. */
        const val HASH_EVERY: Int = 30
        private const val LOG_TICKS = 4 * HASH_EVERY
    }
}
