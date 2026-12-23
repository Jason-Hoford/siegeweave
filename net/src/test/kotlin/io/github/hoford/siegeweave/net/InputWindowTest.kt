package io.github.hoford.siegeweave.net

import io.github.hoford.siegeweave.sim.SimConfig
import kotlin.test.Test
import kotlin.test.assertEquals

class InputWindowTest {
    @Test
    fun isolatedHitchesDoNotChangeTheWindowAndRecoveryIsGradual() {
        val timings = InputWindow()
        val base = SimConfig.COMMAND_DELAY_TICKS
        repeat(10) {
            timings.sample(800)
            timings.sample(60)
        }
        assertEquals(base, timings.ticks)
        repeat(12) { timings.sample(450) }
        assertEquals(base + 3, timings.ticks)
        repeat(7) { timings.sample(70) }
        assertEquals(base + 3, timings.ticks)
        timings.sample(70)
        assertEquals(base + 2, timings.ticks)
        repeat(30) { timings.sample(65) }
        assertEquals(base, timings.ticks)
    }
}
