package io.github.hoford.siegeweave.app

import io.github.hoford.siegeweave.render.MatchRunner
import io.github.hoford.siegeweave.sim.Build
import io.github.hoford.siegeweave.sim.Fx
import io.github.hoford.siegeweave.sim.Power
import io.github.hoford.siegeweave.sim.SetProduction
import io.github.hoford.siegeweave.sim.SimConfig
import io.github.hoford.siegeweave.sim.SwitchBridges
import io.github.hoford.siegeweave.sim.Upgrade
import io.github.hoford.siegeweave.sim.StructureKind
import io.github.hoford.siegeweave.uirc.MatchAction
import io.github.hoford.siegeweave.uirc.MatchActions
import io.github.hoford.siegeweave.uirc.MatchUiInput

/** Independent selections for the second controller. Only commands and the team economy are shared. */
internal class SecondPilot(private val runner: MatchRunner) {
    private val sim = runner.sim
    private val seat = SimConfig.JOINER_SEAT
    private val ship = sim.ships[seat]
    private val input = MatchUiInput(sim.catalog.units.size)
    private val options = sim.catalog.structures.indices.filter { sim.mission.structures[it] }
    private var slot = 0
    private var power = -1
    private var note = ""
    private var until = 0

    private fun explain(message: String) {
        note = message.replace('_', ' ')
        until = sim.tick + 45
    }

    private fun resolve(name: String, value: String) {
        when (val result = MatchActions.resolve(name, value, sim, seat, input)) {
            is MatchAction.Submit -> runner.submit(result.command)
            is MatchAction.Hint -> explain(result.id)
            else -> Unit
        }
    }

    fun status(): String {
        val text = when {
            !ship.alive -> "Respawning"
            sim.tick < until -> note
            power >= 0 -> "${Power.entries[power]}   •   R3 activate"
            input.armyOpen -> "Army ${input.share}%   •   confirm deploy"
            input.factory != 0 -> "Produce ${sim.catalog.units[input.draft].name}"
            options.isEmpty() -> "Fly"
            else -> "LB / RB   ${sim.catalog.structures[options[slot]].name}   •   RT build"
        }
        val cooldown = (sim.recharge(seat) + SimConfig.TICK_HZ - 1) / SimConfig.TICK_HZ
        return "P2    $text    |    " + if (cooldown == 0) "L3 powers" else "${cooldown}s"
    }

    fun action(action: String) {
        if (sim.finished) return
        if (power < 0 && action.startsWith("flick")) return
        until = 0
        val here = input.underShip(sim, seat)
        val step = if (action == "previous" || action == "flickLeft") -1 else 1
        when {
            action == "cancel" -> {
                power = -1
                input.armyOpen = false
                input.factory = 0
            }
            action == "power" || (power < 0 && action == "activate") -> power = (power + 1) % Power.entries.size
            power >= 0 -> when (action) {
                "previous", "next", "flickLeft", "flickRight" -> power = (power + step).mod(Power.entries.size)
                "activate", "select" -> {
                    resolve("power", Power.entries[power].name)
                    power = -1
                }
            }
            action == "previous" || action == "next" -> {
                if (input.armyOpen || input.factory != 0) input.cycle(step, sim)
                else if (options.isNotEmpty()) slot = (slot + step).mod(options.size)
            }
            action == "army" || (input.armyOpen && action == "select") -> {
                input.factory = 0
                if (input.armyOpen) resolve("deploy", input.share.toString())
                input.armyOpen = !input.armyOpen
            }
            action == "interact" || (input.factory != 0 && action == "select") -> {
                input.armyOpen = false
                when {
                    input.factory != 0 -> {
                        runner.submit(SetProduction(seat, input.factory, input.draft))
                        input.factory = 0
                    }
                    here?.def?.kind == StructureKind.FABRICATOR && here.product >= 0 -> {
                        input.factory = here.id
                        input.draft = here.product
                    }
                    sim.relayInReach(ship) -> runner.submit(SwitchBridges(seat))
                    else -> explain("Fly over a factory or relay")
                }
            }
            action == "upgrade" && here != null -> runner.submit(Upgrade(seat, here.id))
            (action == "build" || action == "select") && options.isNotEmpty() -> {
                val x = Fx.tile(ship.x)
                val y = Fx.tile(ship.y)
                val type = options[slot]
                val problem = sim.buildProblem(seat, type, x, y)
                if (problem == null) runner.submit(Build(seat, type, x, y)) else explain(problem.name)
            }
        }
    }
}
