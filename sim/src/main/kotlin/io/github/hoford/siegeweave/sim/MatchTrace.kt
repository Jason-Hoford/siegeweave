package io.github.hoford.siegeweave.sim

/**
 * Versioned, tab-separated command tape. Only the simulation owner records, after applying each
 * frame. Keep events readable even when a later ruleset can no longer replay the commands.
 */
class MatchTrace(
    private val sim: Simulation,
    version: String,
    contentHash: String,
    autoplay: Boolean,
) {
    private val rows = StringBuilder()

    init {
        val setup = sim.setup
        require(sim.tick == 0)
        line(
            "SW1",
            version,
            contentHash,
            setup.seed,
            sim.mission.number,
            setup.difficulty.id,
            setup.players,
            if (autoplay) "demo" else "play",
            SimConfig.TICK_HZ,
            sim.mission.rival.name,
        )
        line(
            "units",
            *sim.catalog.units
                .map { it.id }
                .toTypedArray(),
        )
        line(
            "structures",
            *sim.catalog.structures
                .map { it.id }
                .toTypedArray(),
        )
        for (s in sim.structures) line("base", s.team, s.id, s.type, s.x, s.y, s.tier)
        sample()
    }

    private fun line(vararg fields: Any) {
        fields.joinTo(rows, separator = "\t", postfix = "\n")
    }

    private fun sample() {
        for (team in 0 until SimConfig.TEAMS) {
            val stats = sim.stats[team]
            line(
                "state",
                sim.tick,
                team,
                sim.coreHp(team),
                sim.flux(team),
                sim.active(team),
                sim.reserveTotal(team),
                stats.built,
                stats.structuresLost,
                stats.launched,
                stats.kills,
                stats.oreDelivered,
                stats.fluxMined,
                stats.shipsLost,
            )
        }
    }

    /** [sim] has just completed the tick, so its current tick is one past these inputs. */
    fun record(commands: List<Command>) {
        val tick = sim.tick - 1
        for (c in commands) {
            val failure = sim.events.firstOrNull { it is CommandRejected && it.command === c } as? CommandRejected
            val status = failure?.reason?.name ?: "ok"
            val args =
                when (c) {
                    is Move -> "move\t${c.dx}\t${c.dy}"
                    is Build -> "build\t${c.type}\t${c.x}\t${c.y}"
                    is Upgrade -> "upgrade\t${c.id}"
                    is Recycle -> "recycle\t${c.id}"
                    is Tether -> "tether"
                    is SetProduction -> "make\t${c.id}\t${c.unit}"
                    is Deploy -> "wave\t" + c.counts.joinToString(",")
                    is SwitchBridges -> "bridge"
                    is Activate -> "power\t${c.power.name}"
                }
            line("cmd", tick, c.player, status, args)
        }
        for (e in sim.events) {
            when (e) {
                is StructureBuilt -> line("built", tick, e.team, e.id, e.x, e.y)
                is StructureGone -> line("gone", tick, e.team, e.id, e.type, e.x, e.y, e.destroyed)
                is CoreHit -> line("hit", tick, 1 - e.core, e.unit, sim.catalog.units[e.unit].impact)
                is OreDelivered -> line("ore", tick, e.seat, e.x, e.y)
                is ShipLost -> line("down", tick, e.seat, e.x, e.y)
                is BridgesSwitched -> line("bridge", tick, e.up)
                else -> Unit
            }
        }
        if (sim.tick % (15 * SimConfig.TICK_HZ) == 0 || sim.finished) sample()
    }

    fun snapshot(): String = rows.toString() + "end\t${sim.tick}\t${sim.outcome}\t${sim.stateHash()}\n"

    companion object {
        fun command(row: List<String>): Command {
            val seat = row[2].toInt()
            return when (row[4]) {
                "move" -> Move(seat, row[5].toInt(), row[6].toInt())
                "build" -> Build(seat, row[5].toInt(), row[6].toInt(), row[7].toInt())
                "upgrade" -> Upgrade(seat, row[5].toInt())
                "recycle" -> Recycle(seat, row[5].toInt())
                "tether" -> Tether(seat)
                "make" -> SetProduction(seat, row[5].toInt(), row[6].toInt())
                "wave" -> Deploy(seat, row[5].split(',').map { it.toInt() })
                "bridge" -> SwitchBridges(seat)
                "power" -> Activate(seat, Power.valueOf(row[5]))
                else -> error("Unknown recorded command")
            }
        }
    }
}
