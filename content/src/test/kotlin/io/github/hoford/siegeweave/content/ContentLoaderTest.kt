package io.github.hoford.siegeweave.content

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class ContentLoaderTest {
    private fun edited(
        path: String,
        from: String,
        to: String,
    ) = ContentSource { p ->
        PackagedContent.read(p)?.let {
            if (p == path) {
                check(from in it) { "\"$from\" is not in $path" }
                it.replaceFirst(from, to)
            } else {
                it
            }
        }
    }

    @Test
    fun shippedContentLoads() {
        val content = ContentLoader.load()
        assertEquals(7, content.missions.size)
        assertEquals(listOf("easy", "normal", "hard"), content.difficulties.map { it.id })
        assertEquals(8, content.catalog.structures.size)
        assertEquals(6, content.catalog.units.size)
    }

    @Test
    fun theHashFollowsTheNumbersButNotTheLayout() {
        val hash = ContentLoader.load().hash
        assertNotEquals(hash, ContentLoader.load(edited("rules.json", "1500", "1501")).hash)
        assertEquals(hash, ContentLoader.load(edited("rules.json", "\n", "\n\n   ")).hash)
    }

    @Test
    fun mistakesAreNamed() {
        fun problem(source: ContentSource) =
            assertFailsWith<ContentException> { ContentLoader.load(source) }.message.orEmpty()
        assertTrue("sky" in problem(edited("structures.json", "\"ground\"", "\"sky\"")))
        assertTrue("wisq" in problem(edited("missions/mission_04.json", "\"wisp\"", "\"wisq\"")))
        assertTrue("B" in problem(edited("missions/mission_01.json", "-BB-", "----")))
    }
}
