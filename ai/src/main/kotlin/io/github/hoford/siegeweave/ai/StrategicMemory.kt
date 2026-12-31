package io.github.hoford.siegeweave.ai

import io.github.hoford.siegeweave.sim.SimConfig
import io.github.hoford.siegeweave.sim.Simulation
import io.github.hoford.siegeweave.sim.StructureKind

// Frozen winner from the 50,000-game experiment. Only the immutable weights are shared.
private val campaignBook =
    MemoryBook(
        opening = Tactics(163, 200, 124, 98, 104),
        pressure = Tactics(59, 122, 200, 150, 186),
        fortified = Tactics(63, 172, 98, 108, 159),
        stalled = Tactics(34, 200, 172, 200, 70),
        breakthrough = Tactics(31, 200, 70, 73, 110),
        recallSeconds = 40,
        threat = 2,
    )

/** A pilot owns its memory. Never share it between simulations or read an opponent's orders. */
class StrategicMemory(
    private val book: MemoryBook = campaignBook,
    private val remember: Boolean = true,
) : Strategy {
    private val recent = ArrayDeque<Observation>()
    private var previous: Tactics? = null
    var changes = 0
        private set

    override fun choose(
        sim: Simulation,
        team: Int,
    ): Tactics {
        var factories = 0
        var guns = 0
        for (s in sim.structures) {
            if (s.team == team) continue
            when (s.def.kind) {
                StructureKind.FABRICATOR -> factories += s.tier + 1
                StructureKind.TURRET, StructureKind.SLOW -> guns += s.tier + 1
                else -> Unit
            }
        }
        val enemy = 1 - team
        val now =
            Observation(
                sim.tick,
                sim.coreHp(team),
                sim.coreHp(enemy),
                sim.stats[team].launched,
                sim.active(enemy),
                factories,
                guns,
            )
        return respond(now)
    }

    internal fun respond(now: Observation): Tactics {
        val hz = SimConfig.TICK_HZ
        while (recent.isNotEmpty() && now.tick - recent.first().tick > 90 * hz) recent.removeFirst()
        if (!remember) recent.clear()
        recent.addLast(now)
        val long = recent.first()
        var short = now
        var peak = 0
        for (past in recent) {
            if (now.tick - past.tick <= book.recallSeconds * hz) {
                if (past.tick < short.tick) short = past
                peak = maxOf(peak, past.incoming)
            }
        }
        val surge = now.factories - short.factories >= 2
        val pressure = peak >= book.threat || now.home < short.home || now.factories >= now.guns + 2
        // Compare older launches with subsequent core damage. Exclude waves still in transit.
        val stalled = short.launched - long.launched >= 5 && now.away >= long.away
        val exposed = now.away < short.away && now.home >= short.home
        val choice =
            when {
                pressure || surge -> book.pressure
                stalled -> book.stalled
                exposed -> book.breakthrough
                now.guns >= 3 && now.guns >= now.factories * 2 -> book.fortified
                else -> book.opening
            }
        if (previous != null && previous != choice) changes++
        previous = choice
        return choice
    }
}

internal data class Observation(
    val tick: Int,
    val home: Int,
    val away: Int,
    val launched: Int,
    val incoming: Int,
    val factories: Int,
    val guns: Int,
)

data class MemoryBook(
    val opening: Tactics,
    val pressure: Tactics,
    val fortified: Tactics,
    val stalled: Tactics,
    val breakthrough: Tactics,
    val recallSeconds: Int,
    val threat: Int,
) {
    init {
        require(recallSeconds in 8..60 && threat in 2..12)
    }
}
