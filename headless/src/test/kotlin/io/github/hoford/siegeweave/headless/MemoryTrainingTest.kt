package io.github.hoford.siegeweave.headless

import io.github.hoford.siegeweave.ai.MemoryBook
import io.github.hoford.siegeweave.ai.StrategicMemory
import io.github.hoford.siegeweave.ai.Tactics
import io.github.hoford.siegeweave.content.ContentLoader
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class MemoryTrainingTest {
    @Test
    fun campaignRivalReplaysTheTrainedCheckpoint() {
        val weights = decodeWeights(File("../docs/ai/memory/winner.csv").readText().trim())
        val content = ContentLoader.load()
        for (players in 1..3) {
            val campaign = play(content, 9, "normal", players, 42, paced = true)
            val reference = play(content, 9, "normal", players, 42, paced = true, rival = StrategicMemory(weights))
            assertEquals(reference.hash, campaign.hash)
        }
    }

    @Test
    fun checkpointRoundTripAndReplay() {
        val rows = List(5) { Tactics(40 + it, 80 + it, 120 + it, 90 + it, 150 + it) }
        val book = MemoryBook(rows[0], rows[1], rows[2], rows[3], rows[4], 21, 5)
        val loaded = decodeWeights(book.encodeWeights())
        assertEquals(book, loaded)
        assertFailsWith<IllegalArgumentException> { decodeWeights("1,2,3") }
        val content = ContentLoader.load()
        fun replay(weights: MemoryBook) =
            play(content, 8, "normal", 3, 777, paced = true, rival = StrategicMemory(weights)).hash
        assertEquals(replay(book), replay(loaded))
    }
}
