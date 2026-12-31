package io.github.hoford.siegeweave.sim

/** Everything a pilot (or bot) can do. Commands are the only way to change a running simulation. */
sealed interface Command {
    /** Seat of the pilot giving the command; see [SimConfig]. */
    val player: Int
}

/** Fly in direction ([dx], [dy]) until told otherwise. [MAX] is full throttle; 0, 0 is a stop. */
data class Move(
    override val player: Int,
    val dx: Int,
    val dy: Int,
) : Command {
    companion object {
        const val MAX: Int = 100
    }
}

/** Build structure type [type] on tile ([x], [y]), which must be within reach of the ship. */
data class Build(
    override val player: Int,
    val type: Int,
    val x: Int,
    val y: Int,
) : Command

/** Raise structure [id] to its next level. */
data class Upgrade(
    override val player: Int,
    val id: Int,
) : Command

/** Take structure [id] down for part of what it cost. */
data class Recycle(
    override val player: Int,
    val id: Int,
) : Command

/** Pick up the nearest mineral, or drop the one in tow. */
data class Tether(
    override val player: Int,
) : Command

/** Set fabricator [id] to make unit type [unit]. Work in progress is lost. */
data class SetProduction(
    override val player: Int,
    val id: Int,
    val unit: Int,
) : Command

/** Launch [counts] units of each type from the team's reserve. All or nothing. */
data class Deploy(
    override val player: Int,
    val counts: List<Int>,
) : Command

/** Work the bridge relay under the ship. */
data class SwitchBridges(
    override val player: Int,
) : Command

/** A pilot can spend one charge on any power. Durations use simulation time. */
enum class Power(
    val seconds: Int,
) {
    OVERDRIVE(8),
    SHIELD(7),
    GRAVITY(6),
    EMP(3),
    ;

    companion object {
        const val RECHARGE = 90 * SimConfig.TICK_HZ
        const val EMP_RADIUS = 3 * Fx.ONE
    }
}

data class Activate(
    override val player: Int,
    val power: Power,
) : Command

enum class Reject {
    BAD_PLAYER,
    MATCH_OVER,
    SHIP_DOWN,
    NOT_AVAILABLE,
    BAD_TILE,
    OCCUPIED,
    UNITS_IN_WAY,
    TOO_FAR,
    KEEP_OUT,
    NOT_ENOUGH_FLUX,
    WOULD_BLOCK_ROUTE,
    NO_STRUCTURE,
    NOT_YOURS,
    MAX_TIER,
    NOTHING_NEAR,
    BAD_AMOUNT,
    NOT_IN_RESERVE,
    FIELD_FULL,
}

/** Things that happened during the last tick, for drawing, sound and the UI. Not part of the state. */
sealed interface SimEvent

data class StructureBuilt(
    val id: Int,
    val x: Int,
    val y: Int,
    val team: Int,
) : SimEvent

data class StructureUpgraded(
    val id: Int,
    val x: Int,
    val y: Int,
) : SimEvent

/** Gone: destroyed, or recycled by its owner. */
data class StructureGone(
    val id: Int,
    val x: Int,
    val y: Int,
    val type: Int,
    val team: Int,
    val destroyed: Boolean,
) : SimEvent

/** Structure [id] of type [type] fired from tile ([fromX], [fromY]) at fixed-point ([x], [y]). */
data class ShotFired(
    val id: Int,
    val type: Int,
    val team: Int,
    val fromX: Int,
    val fromY: Int,
    val x: Int,
    val y: Int,
    val splash: Int,
) : SimEvent

data class UnitKilled(
    val unit: Int,
    val team: Int,
    val x: Int,
    val y: Int,
) : SimEvent

/** A unit reached [core]'s core and spent itself on it. */
data class CoreHit(
    val core: Int,
    val unit: Int,
    val x: Int,
    val y: Int,
) : SimEvent

/** A breaker struck the structure on tile ([x], [y]). */
data class BreachBlow(
    val x: Int,
    val y: Int,
) : SimEvent

data class PowerUsed(
    val seat: Int,
    val power: Power,
) : SimEvent

data class JamPulse(
    val x: Int,
    val y: Int,
    val radius: Int,
) : SimEvent

/** A mineral is on its way down to tile ([x], [y]). */
data class OreFalling(
    val x: Int,
    val y: Int,
) : SimEvent

data class OreLanded(
    val x: Int,
    val y: Int,
) : SimEvent

data class OreTethered(
    val seat: Int,
) : SimEvent

/** A refinery took in a mineral. */
data class OreDelivered(
    val seat: Int,
    val x: Int,
    val y: Int,
) : SimEvent

/** A refinery on tile ([x], [y]) paid out [amount] Flux. */
data class FluxPaid(
    val team: Int,
    val amount: Int,
    val x: Int,
    val y: Int,
) : SimEvent

data class ShipLost(
    val seat: Int,
    val x: Int,
    val y: Int,
) : SimEvent

data class ShipReturned(
    val seat: Int,
) : SimEvent

data class ArmyLaunched(
    val seat: Int,
    val team: Int,
    val units: Int,
) : SimEvent

data class BridgesSwitched(
    val up: Int,
) : SimEvent

/** Minerals are now worth more. */
data class OreSurge(
    val milli: Int,
) : SimEvent

/** The match has run so long that both cores have started to fail. */
data object CoresOverloaded : SimEvent

data class CommandRejected(
    val command: Command,
    val reason: Reject,
) : SimEvent

data class MatchEnded(
    val outcome: Outcome,
) : SimEvent

enum class Outcome { RUNNING, ALLIES_WON, RIVALS_WON, DRAW }

/** Holds commands until the tick they apply on. */
class CommandSchedule {
    private val ticks = ArrayList<Int>()
    private val commands = ArrayList<Command>()

    fun add(
        applyTick: Int,
        command: Command,
    ) {
        ticks += applyTick
        commands += command
    }

    /** Removes and returns the commands due on [tick], in the order they were added. */
    fun take(tick: Int): List<Command> {
        if (ticks.isEmpty()) return emptyList()
        val due = ArrayList<Command>()
        var i = 0
        while (i < ticks.size) {
            if (ticks[i] <= tick) {
                due += commands[i]
                ticks.removeAt(i)
                commands.removeAt(i)
            } else {
                i++
            }
        }
        return due
    }
}

/**
 * Where a running match gets its commands, tick by tick. Solo play queues them on this phone; co-op uses the
 * lockstep session, which also holds a tick back until the other phone's input for it has arrived.
 */
interface CommandFeed {
    /** Takes a command made here while the simulation is on [tick]. Returns the tick it will apply on. */
    fun submit(
        tick: Int,
        command: Command,
    ): Int

    /** False while [tick] must wait, for example for the other phone's input. */
    fun ready(tick: Int): Boolean

    /** Removes and returns the commands to apply on [tick], in an order both phones agree on. */
    fun take(tick: Int): List<Command>

    /** Called after each step, with the simulation now on the next tick. */
    fun stepped(sim: Simulation)
}
