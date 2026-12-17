package io.github.hoford.siegeweave.uirc

import io.github.hoford.siegeweave.sim.Outcome
import io.github.hoford.siegeweave.sim.SimConfig
import io.github.hoford.siegeweave.sim.Simulation
import io.github.hoford.siegeweave.sim.StructureKind

/** The thumb button that makes sense where the ship is now. */
enum class ContextAction(
    /** Name of its document and of the host action it sends. */
    val id: String,
) {
    NONE(""),
    GRAB("grab"),
    DROP("drop"),
    SWITCH("switch"),
    BUILD("build"),
}

/** What the documents show that the simulation does not know: this phone's selections and settings. */
class MatchUiInput(
    units: Int,
) {
    /** Structure type being placed, or -1. */
    var buildType: Int = -1

    /** Id of the selected structure, or 0. */
    var selected: Int = 0
    var armyOpen: Boolean = false

    /** Unit types the next launch takes. */
    val takes: BooleanArray = BooleanArray(units) { true }
    var speed: Int = 1
    var fps: Int = 0
    var showFps: Boolean = false
    var solo: Boolean = true

    /** Whether this player decides what comes after the match. */
    var leader: Boolean = true
    var hasNext: Boolean = false
}

/**
 * The value half of the bridge between the simulation and the in-match documents: reads the state into the named
 * floats the documents declare. It only reads. Every panel gets every value; a document ignores what it does not
 * declare.
 */
class MatchVariables(
    private val sim: Simulation,
    private val seat: Int,
) {
    private val team = SimConfig.teamOf(seat)
    private val rival = 1 - team
    private val structures = sim.catalog.structures
    private val units = sim.catalog.units

    val names: List<String> =
        FIXED + structures.map { "dim_${it.id}" } + structures.map { "build_${it.id}" } +
            units.map { "has_${it.id}" } + units.map { "takes_${it.id}" } + units.map { "can_${it.id}" } +
            units.map { "makes_${it.id}" }
    val values = FloatArray(names.size)
    private val index = names.withIndex().associate { (i, n) -> n to i }

    var bottomDocument: String = ""
        private set
    var bottomKind: StructureKind? = null
        private set
    var context: ContextAction = ContextAction.NONE
        private set
    val resultDocument: String?
        get() =
            when (sim.outcome) {
                Outcome.RUNNING -> null
                Outcome.DRAW -> "results_draw"
                else -> if (won) "results_won" else "results_lost"
            }
    val won: Boolean
        get() = sim.outcome == if (team == SimConfig.ALLIES) Outcome.ALLIES_WON else Outcome.RIVALS_WON

    fun value(name: String): Float = values[index.getValue(name)]

    private fun set(
        name: String,
        value: Int,
    ) {
        values[index.getValue(name)] = value.toFloat()
    }

    private fun set(
        name: String,
        on: Boolean,
    ) = set(name, if (on) 1 else 0)

    fun read(input: MatchUiInput) {
        val flux = sim.flux(team)
        val seconds = sim.tick / SimConfig.TICK_HZ
        set("flux", flux)
        values[index.getValue("coreA")] = sim.coreHp(team).toFloat() / sim.rules.coreHp
        values[index.getValue("coreB")] = sim.coreHp(rival).toFloat() / sim.rules.coreHp
        set("coreAHp", (sim.coreHp(team) + 999) / 1000)
        set("coreBHp", (sim.coreHp(rival) + 999) / 1000)
        set("minutes", seconds / 60)
        set("tens", seconds % 60 / 10)
        set("ones", seconds % 10)
        set("surge", (sim.surgeMilli - 1000) / 10)
        set("surging", sim.surgeMilli > 1000 && !sim.overloaded)
        set("overload", sim.overloaded)
        set("reserve", sim.reserveTotal(team))
        set("speed", input.speed)
        set("fps", if (input.showFps) input.fps else 0)
        set("showFps", input.showFps)
        set("solo", input.solo)
        set("leader", input.leader)
        set("hasNext", input.hasNext)
        for (i in structures.indices) {
            set("dim_${structures[i].id}", structures[i].tiers[0].cost > flux)
            set("build_${structures[i].id}", input.buildType == i)
        }
        for (i in units.indices) {
            set("has_${units[i].id}", sim.reserve(team, i))
            set("takes_${units[i].id}", input.takes[i])
            set("can_${units[i].id}", sim.mission.units[i])
        }
        card(input, flux)
        for ((k, t) in listOf("A" to team, "B" to rival)) {
            val s = sim.stats[t]
            set("mined$k", s.fluxMined)
            set("launched$k", s.launched)
            set("kills$k", s.kills)
            set("built$k", s.built)
            set("ships$k", s.shipsLost)
        }
        context = contextAction(input)
    }

    private fun card(
        input: MatchUiInput,
        flux: Int,
    ) {
        val s = if (input.selected != 0) sim.structure(input.selected) else null
        bottomKind = s?.def?.kind
        bottomDocument =
            when {
                s != null -> "card_${s.def.id}"
                input.armyOpen -> RcDocuments.missionDocument("army", sim.mission.number)
                else -> RcDocuments.missionDocument("palette", sim.mission.number)
            }
        if (s == null) return
        val mine = s.team == team
        val next = s.def.tiers.getOrNull(s.tier + 1)
        set("mine", mine)
        set("level", s.tier + 1)
        set("hp", (s.hp + 999) / 1000)
        set("next1", s.tier == 0)
        set("next2", s.tier == 1)
        set("upgradeCost", next?.cost ?: 0)
        set("dimUpgrade", next == null || next.cost > flux)
        set("refund", sim.refund(s))
        for (i in units.indices) set("makes_${units[i].id}", s.product == i)
    }

    private fun contextAction(input: MatchUiInput): ContextAction {
        val ship = sim.ships[seat]
        return when {
            !ship.alive || sim.finished -> ContextAction.NONE
            ship.cargo != 0 -> ContextAction.DROP
            input.buildType >= 0 -> ContextAction.BUILD
            sim.oreInReach(ship) != null -> ContextAction.GRAB
            sim.relayInReach(ship) -> ContextAction.SWITCH
            else -> ContextAction.NONE
        }
    }

    companion object {
        private val FIXED =
            listOf(
                "flux",
                "coreA",
                "coreB",
                "coreAHp",
                "coreBHp",
                "minutes",
                "tens",
                "ones",
                "surge",
                "surging",
                "overload",
                "reserve",
                "speed",
                "fps",
                "showFps",
                "solo",
                "leader",
                "hasNext",
                "mine",
                "level",
                "hp",
                "next1",
                "next2",
                "upgradeCost",
                "dimUpgrade",
                "refund",
                "minedA",
                "minedB",
                "launchedA",
                "launchedB",
                "killsA",
                "killsB",
                "builtA",
                "builtB",
                "shipsA",
                "shipsB",
            )
    }
}
