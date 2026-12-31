package io.github.hoford.siegeweave.headless

import io.github.hoford.siegeweave.ai.AdaptiveStrategy
import io.github.hoford.siegeweave.ai.Playbook
import io.github.hoford.siegeweave.ai.Strategy
import io.github.hoford.siegeweave.ai.Tactics
import io.github.hoford.siegeweave.content.ContentLoader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StrategyTest {
    private val content = ContentLoader.load()

    @Test
    fun neutralWeightsPreserveBaseline() {
        val neutral = Tactics()
        val book = Playbook(neutral, neutral, neutral)
        for (players in 1..3) {
            fun run(policy: Strategy?) =
                play(content, 7, "hard", players, 83, maxTicks = 3600, paced = true, rival = policy)
            assertEquals(run(null).hash, run(AdaptiveStrategy(book)).hash)
        }
    }

    @Test
    fun commanderChangesTacticsAndReplays() {
        val book = Playbook(Tactics(), Tactics(guns = 180), Tactics(factories = 170))

        fun run(): Pair<Long, Set<Tactics>> {
            val seen = mutableSetOf<Tactics>()
            val strategy = AdaptiveStrategy(book)
            val tracker = Strategy { sim, team -> strategy.choose(sim, team).also { seen.add(it) } }
            val result = play(content, 1, "normal", 1, 71, paced = true, rival = tracker)
            return result.hash to seen
        }
        val first = run()
        assertTrue(first.second.size > 1)
        assertEquals(first, run())
    }
}
