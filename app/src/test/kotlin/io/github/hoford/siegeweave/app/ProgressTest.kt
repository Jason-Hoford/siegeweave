package io.github.hoford.siegeweave.app

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProgressTest {
    @Test
    fun playtestOpensEveryMissionWithoutGrantingWins() {
        val progress = Progress(21, "2,1", unlockAll = true)
        assertTrue((1..21).all(progress::unlocked))
        assertFalse(progress.unlocked(22))
        assertEquals(0, progress.won(21))
        assertTrue(progress.record(17, 3))
        val normal = Progress(21, progress.encode())
        assertEquals(2, normal.won(1))
        assertEquals(3, normal.won(17))
        assertFalse(normal.unlocked(21))
    }

    @Test
    fun legacyStarsFollowTheMovedMaps() {
        val old = Progress(21, "1,1,2,2,1,3,2")
        val migrated = Progress(21, old.encode())
        assertEquals(3, migrated.won(9))
        assertEquals(2, migrated.won(16))
        assertTrue(migrated.unlocked(9))
        assertTrue(migrated.unlocked(16))
        assertEquals(0, migrated.won(6))
        assertTrue(migrated.unlocked(6))
        assertFalse(migrated.unlocked(7))
    }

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
