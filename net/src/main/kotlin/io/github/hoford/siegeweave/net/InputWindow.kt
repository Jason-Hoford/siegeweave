package io.github.hoford.siegeweave.net

import io.github.hoford.siegeweave.sim.SimConfig

/**
 * The normal three-tick lead covers fast radios. Estimate one-way time from RTT, with a half-tick
 * margin for rendering. Require two high samples to grow and eight low ones to shrink. One long
 * frame at startup must never add input delay. Only the sender schedules ticks, so no negotiation
 * or wire change is needed. The simulation still runs every tick in order.
 */
internal class InputWindow {
    var ticks = SimConfig.COMMAND_DELAY_TICKS
        private set
    private var high = 0
    private var low = 0

    fun sample(millis: Int) {
        val target =
            ((millis.coerceIn(0, 1000) * SimConfig.TICK_HZ + 2999) / 2000)
                .coerceIn(SimConfig.COMMAND_DELAY_TICKS, SimConfig.COMMAND_DELAY_TICKS + 3)
        high = if (target > ticks) high + 1 else 0
        low = if (target < ticks) low + 1 else 0
        if (high >= 2) {
            ticks++
            high = 0
        }
        if (low >= 8) {
            ticks--
            low = 0
        }
    }
}
