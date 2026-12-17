package io.github.hoford.siegeweave.net

import io.github.hoford.siegeweave.sim.Command
import io.github.hoford.siegeweave.sim.CommandFeed
import io.github.hoford.siegeweave.sim.CommandSchedule
import io.github.hoford.siegeweave.sim.Simulation

/**
 * The session of a single-player match: this phone is its own host, so there is no transport and no command
 * delay. A command goes into the same queue a co-op match uses and applies on the very next step.
 */
class LocalSession : CommandFeed {
    private val schedule = CommandSchedule()

    override fun submit(
        tick: Int,
        command: Command,
    ): Int {
        schedule.add(tick, command)
        return tick
    }

    override fun ready(tick: Int): Boolean = true

    override fun take(tick: Int): List<Command> = schedule.take(tick)

    override fun stepped(sim: Simulation) {}
}
