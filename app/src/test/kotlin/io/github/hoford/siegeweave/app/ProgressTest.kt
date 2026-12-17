package io.github.hoford.siegeweave.app

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProgressTest {
    @Test
    fun `a win opens the next mission and survives saving`() {
        val progress = Progress(7, null)
        assertTrue(progress.unlocked(1))
        assertFalse(progress.unlocked(2))
        assertTrue(progress.record(1, 2))
        assertFalse(progress.record(1, 1))
        val again = Progress(7, progress.encode())
        assertEquals(2, again.won(1))
        assertTrue(again.unlocked(2))
        assertEquals(2, again.highestUnlocked)
    }

    @Test
    fun `broken saves count as nothing won`() {
        val progress = Progress(7, "x,9,,")
        assertEquals(0, progress.won(1))
        assertEquals(Progress.HARDEST, progress.won(2))
    }
}
