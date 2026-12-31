package io.github.hoford.siegeweave.ai

import io.github.hoford.siegeweave.sim.SimConfig
import kotlin.test.Test
import kotlin.test.assertEquals

class StrategicMemoryTest {
    private val book =
        MemoryBook(
            Tactics(),
            Tactics(guns = 160),
            Tactics(wave = 140),
            Tactics(air = 150),
            Tactics(wave = 40),
            24,
            4,
        )
    private val start = Observation(0, 1500, 1500, 0, 0, 0, 0)
    private val hz = SimConfig.TICK_HZ

    @Test
    fun pressurePersistsThenExpires() {
        val memory = StrategicMemory(book)
        assertEquals(book.pressure, memory.respond(start.copy(incoming = 4)))
        assertEquals(book.pressure, memory.respond(start.copy(tick = 20 * hz)))
        assertEquals(book.fortified, memory.respond(start.copy(tick = 25 * hz, guns = 4)))
        assertEquals(book.pressure, memory.respond(start.copy(tick = 30 * hz, guns = 4, factories = 2)))
        assertEquals(book.opening, StrategicMemory(book).respond(start))
    }

    @Test
    fun aFailedWaveAndABreakthroughPromptDifferentResponses() {
        val memory = StrategicMemory(book)
        memory.respond(start)
        val attack = start.copy(tick = 10 * hz, launched = 6)
        assertEquals(book.opening, memory.respond(attack))
        assertEquals(book.stalled, memory.respond(attack.copy(tick = 34 * hz)))
        assertEquals(book.breakthrough, memory.respond(attack.copy(tick = 35 * hz, away = 1300)))
        assertEquals(book.opening, memory.respond(attack.copy(tick = 130 * hz, away = 1300)))
    }

    @Test
    fun noHistoryControlOnlyRespondsToCurrentState() {
        val memory = StrategicMemory(book, false)
        assertEquals(book.pressure, memory.respond(start.copy(incoming = 5)))
        assertEquals(book.opening, memory.respond(start.copy(tick = hz, home = 1200)))
    }
}
