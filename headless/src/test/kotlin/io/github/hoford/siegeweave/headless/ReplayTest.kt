package io.github.hoford.siegeweave.headless

import io.github.hoford.siegeweave.content.ContentLoader
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

class ReplayTest {
    @Test
    fun realCommandStreamsReproduceEveryTeamSizeAndPartialMatches() {
        val content = ContentLoader.load()
        val path = Files.createTempFile("campaign", ".sw.gz")
        try {
            val file = path.toFile()
            for (players in 1..3) {
                val result = play(content, 21, "normal", players, 42L, paced = true, recording = file)
                assertTrue(result.sim.finished)
                assertEquals(result.hash, replay(content, file).stateHash())
                val partial = play(content, 13, "easy", players, 43L, maxTicks = 350, paced = true, recording = file)
                assertEquals(partial.hash, replay(content, file).stateHash())
            }
            file.writeBytes(file.readBytes().copyOf(25))
            assertFails { replay(content, file) }
        } finally {
            Files.deleteIfExists(path)
        }
    }
}
