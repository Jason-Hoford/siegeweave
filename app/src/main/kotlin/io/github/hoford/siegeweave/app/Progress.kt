package io.github.hoford.siegeweave.app

/**
 * Campaign progress: the hardest difficulty each mission has been won on, as 1 to 3, or 0. A mission opens once
 * the one before it has been won, alone or together. Kept as one line of text ([encode]) in the app's preferences.
 */
class Progress(
    private val missions: Int,
    saved: String?,
    /** Debug switch: every mission counts as open. */
    private val unlockAll: Boolean = false,
) {
    private val best = IntArray(missions + 1)

    init {
        val scores = saved?.split(',').orEmpty()
        val legacy = missions == 21 && scores.size == 7
        scores.forEachIndexed { i, text ->
            val slot =
                if (legacy && i == 5) {
                    9
                } else if (legacy && i == 6) {
                    16
                } else {
                    i + 1
                }
            if (slot <= missions) best[slot] = (text.trim().toIntOrNull() ?: 0).coerceIn(0, HARDEST)
        }
    }

    fun won(mission: Int): Int = best.getOrElse(mission) { 0 }

    fun unlocked(mission: Int): Boolean =
        mission in 1..missions && (unlockAll || mission == 1 || best[mission] > 0 || best[mission - 1] > 0)

    /** The last mission that can be played. */
    val highestUnlocked: Int get() = (missions downTo 1).first { unlocked(it) }

    /** Notes a win on [difficulty], counted from 1. Returns true if it improved on what was saved. */
    fun record(
        mission: Int,
        difficulty: Int,
    ): Boolean {
        if (mission !in 1..missions || difficulty <= best[mission]) return false
        best[mission] = difficulty.coerceAtMost(HARDEST)
        return true
    }

    fun encode(): String = (1..missions).joinToString(",") { best[it].toString() }

    companion object {
        const val HARDEST = 3

        /** Preferences key the progress is saved under. */
        const val KEY = "campaign"
    }
}
