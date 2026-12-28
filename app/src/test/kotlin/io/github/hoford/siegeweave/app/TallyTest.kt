package io.github.hoford.siegeweave.app

import kotlin.test.Test
import kotlin.test.assertEquals

class TallyTest {
    private val names =
        listOf("minedA", "minedB", "launchedA", "launchedB", "killsA", "killsB", "builtA", "builtB", "shipsA", "shipsB")
    private val totals = floatArrayOf(2010f, 2120f, 429f, 792f, 792f, 118f, 34f, 17f, 0f, 7f)

    @Test
    fun rowsStartInOrderAndSkipRestoresAllTotals() {
        val tally = Tally(names.reversed(), totals.reversedArray())
        assertEquals(0f, tally.count(0, 4f))
        assertEquals(2010f, tally.count(0, 5f))
        assertEquals(0f, tally.count(2, 5f))
        assertEquals(totals.toList(), names.indices.map { tally.count(it, 14f) })
    }

    @Test
    fun scoreOnlyRewardsAlliedMiningKillsAndConstruction() {
        val tally = Tally(names, totals)
        assertEquals(0f, tally.points(9f))
        assertEquals(10780f, tally.points(11f))
        assertEquals(tally.points(11f), tally.points(14f))
    }
}
