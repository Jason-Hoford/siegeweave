package io.github.hoford.siegeweave.ai

import io.github.hoford.siegeweave.sim.SimConfig
import io.github.hoford.siegeweave.sim.Simulation
import io.github.hoford.siegeweave.sim.StructureKind

/** Percentages of the mission's usual targets. No changes to income or unit stats. */
data class Tactics(
    val guns: Int = 100,
    val factories: Int = 100,
    val wave: Int = 100,
    val walls: Int = 100,
    val air: Int = 100,
) {
    init {
        require(listOf(guns, factories, wave, walls, air).all { it in 30..200 })
    }
}

fun interface Strategy {
    fun choose(
        sim: Simulation,
        team: Int,
    ): Tactics
}

data class Playbook(
    val opening: Tactics,
    val pressure: Tactics,
    val fortified: Tactics,
)

/** One instance per pilot per match. Hold a defensive response briefly between waves. */
class AdaptiveStrategy(
    private val book: Playbook,
) : Strategy {
    private var defendUntil = 0
    private var lastHealth = Int.MAX_VALUE

    override fun choose(
        sim: Simulation,
        team: Int,
    ): Tactics {
        var guns = 0
        var factories = 0
        for (s in sim.structures) {
            if (s.team == team) continue
            when (s.def.kind) {
                StructureKind.TURRET, StructureKind.SLOW -> guns += s.tier + 1
                StructureKind.FABRICATOR -> factories += s.tier + 1
                else -> Unit
            }
        }
        val health = sim.coreHp(team)
        if (sim.active(1 - team) >= 4 || (lastHealth != Int.MAX_VALUE && health < lastHealth)) {
            defendUntil = sim.tick + 12 * SimConfig.TICK_HZ
        }
        lastHealth = health
        return when {
            sim.tick < defendUntil || factories >= guns + 2 -> book.pressure
            guns >= 3 && guns >= factories * 2 -> book.fortified
            else -> book.opening
        }
    }
}
