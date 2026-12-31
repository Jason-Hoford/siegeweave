package io.github.hoford.siegeweave.content

import io.github.hoford.siegeweave.sim.Navigation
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
        assertEquals(21, content.missions.size)
        assertEquals(listOf("easy", "normal", "hard"), content.difficulties.map { it.id })
        assertEquals(8, content.catalog.structures.size)
        assertEquals(9, content.catalog.units.size)
    }

    @Test
    fun campaignsWithoutTrioOverridesUseTwoPlayerBudgets() {
        val legacy =
            ContentSource { path ->
                PackagedContent.read(path)?.replace(Regex(""",\s*"trioIncome":\s*[0-9.]+"""), "")
            }
        val content = ContentLoader.load(legacy)
        for (skill in content.difficulties) assertEquals(skill.coopIncomeMilli, skill.trioIncomeMilli)
        for (mission in content.missions) assertEquals(mission.rival.coopIncome, mission.rival.trioIncome)
        assertNotEquals(ContentLoader.load().hash, content.hash)
    }

    @Test
    fun lavaShortensTheOpeningRouteForBothTeams() {
        val content = ContentLoader.load()
        val crossings = content.missions.filter { it.map.lava.isNotEmpty() }
        assertEquals(listOf(10, 14, 18, 20, 21), crossings.map { it.number })
        for (mission in crossings) {
            val nav = Navigation(mission.map, content.catalog.rules.breachCost)
            for (s in mission.start) nav.occupied[mission.map.cell(s.x, s.y)] = s.team + 1
            for (team in 0..1) {
                nav.lavaOpen = false
                val detour = nav.routeLength(team)
                nav.lavaOpen = true
                assertTrue(nav.routeLength(team) < detour && detour < Navigation.UNREACHABLE, mission.name)
            }
        }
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
