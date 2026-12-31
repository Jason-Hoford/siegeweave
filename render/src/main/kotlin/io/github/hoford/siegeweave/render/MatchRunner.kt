package io.github.hoford.siegeweave.render

import com.badlogic.gdx.utils.IntMap
import io.github.hoford.siegeweave.sim.Command
import io.github.hoford.siegeweave.sim.CommandFeed
import io.github.hoford.siegeweave.sim.Fx
import io.github.hoford.siegeweave.sim.Ore
import io.github.hoford.siegeweave.sim.SimConfig
import io.github.hoford.siegeweave.sim.Simulation

/** Something that plays a seat by itself: the rival, or a stand-in for a player. Asked once a tick. */
fun interface SeatBot {
    fun decide(sim: Simulation): List<Command>
}

/**
 * Drives a [Simulation] from the render loop: turns frame time into fixed 30 Hz ticks, runs any bots, and
 * remembers where things were one tick ago so drawing can interpolate.
 *
 * This is the only place rendering code hands anything to the simulation, and it does so only as commands.
 */
class MatchRunner(
    val sim: Simulation,
    private val bots: List<SeatBot>,
    /** Where commands come from: this phone alone, or the lockstep session in co-op. */
    private val feed: CommandFeed,
) {
    private class Pos {
        var x = 0
        var y = 0
        var stamp = 0
    }

    private val oreBefore = IntMap<Pos>()
    private val shipX = IntArray(SimConfig.SEATS)
    private val shipY = IntArray(SimConfig.SEATS)
    private var stamp = 0
    private var accumulator = 0f

    /** How far the current frame is between the last tick (0) and the next (1). */
    var alpha: Float = 0f
        private set

    /** Game speed multiplier: 1 is real time. */
    var speed: Int = 1

    /** Called before every tick, for commands that follow the state closely. */
    var beforeTick: ((Simulation) -> Unit)? = null

    /** Called after every tick, while [Simulation.events] still holds that tick's events. */
    var recordTick: ((List<Command>) -> Unit)? = null

    var onTick: ((Simulation) -> Unit)? = null

    /** Seconds the simulation has been waiting for the other phone's input; 0 while it runs. */
    var stalledSeconds: Float = 0f
        private set

    init {
        remember()
    }

    /** Sends a player's command to the simulation. Returns the tick it will apply on. */
    fun submit(command: Command): Int = feed.submit(sim.tick, command)

    /** Advances by [deltaSeconds] of real time and returns the number of ticks run. */
    fun update(deltaSeconds: Float): Int {
        if (sim.finished) {
            alpha = 1f
            return 0
        }
        accumulator += minOf(deltaSeconds, MAX_FRAME_SECONDS) * speed
        var ticks = 0
        var waiting = false
        while (accumulator >= TICK_SECONDS && !sim.finished) {
            if (!feed.ready(sim.tick)) {
                // Hold on the last tick until the other phone catches up, without saving up time to race through.
                waiting = true
                accumulator = TICK_SECONDS
                break
            }
            tick()
            accumulator -= TICK_SECONDS
            ticks++
        }
        stalledSeconds = if (waiting && ticks == 0) stalledSeconds + deltaSeconds else 0f
        alpha = if (sim.finished) 1f else minOf(accumulator / TICK_SECONDS, 1f)
        return ticks
    }

    private fun tick() {
        remember()
        beforeTick?.invoke(sim)
        for (bot in bots) for (c in bot.decide(sim)) submit(c)
        val commands = feed.take(sim.tick)
        sim.step(commands)
        recordTick?.invoke(commands)
        feed.stepped(sim)
        onTick?.invoke(sim)
    }

    /** Forgets last-tick positions, after the simulation was replaced by a snapshot. */
    fun stateReplaced() {
        oreBefore.clear()
        remember()
    }

    private fun remember() {
        stamp++
        for (s in sim.ships) {
            shipX[s.seat] = s.x
            shipY[s.seat] = s.y
        }
        for (o in sim.ores) {
            val p = oreBefore.get(o.id) ?: Pos().also { oreBefore.put(o.id, it) }
            p.x = o.x
            p.y = o.y
            p.stamp = stamp
        }
        if (stamp % PRUNE_EVERY == 0) {
            val entries = oreBefore.values()
            while (entries.hasNext()) if (entries.next().stamp != stamp) entries.remove()
        }
    }

    /** Interpolated positions in tiles (x right, y down). */
    fun unitX(i: Int): Float = lerp(sim.units.lastX[i], sim.units.x[i])

    fun unitY(i: Int): Float = lerp(sim.units.lastY[i], sim.units.y[i])

    fun shipX(seat: Int): Float = jump(shipX[seat], sim.ships[seat].x)

    fun shipY(seat: Int): Float = jump(shipY[seat], sim.ships[seat].y)

    fun oreX(o: Ore): Float = oreBefore.get(o.id)?.let { lerp(it.x, o.x) } ?: (o.x * TILE)

    fun oreY(o: Ore): Float = oreBefore.get(o.id)?.let { lerp(it.y, o.y) } ?: (o.y * TILE)

    private fun lerp(
        from: Int,
        to: Int,
    ): Float = (from + (to - from) * alpha) * TILE

    /** Like [lerp], but a ship that has just come back at its core does not slide there. */
    private fun jump(
        from: Int,
        to: Int,
    ): Float = if (to - from > 2 * Fx.ONE || from - to > 2 * Fx.ONE) to * TILE else lerp(from, to)

    companion object {
        const val TICK_SECONDS: Float = 1f / SimConfig.TICK_HZ

        /** Longer frames (a pause, a hitch) are cut to this, so the game slows down instead of leaping. */
        const val MAX_FRAME_SECONDS: Float = 0.1f
        private const val PRUNE_EVERY = 30

        /** Fixed-point units to tiles. */
        const val TILE: Float = 1f / Fx.ONE
    }
}
