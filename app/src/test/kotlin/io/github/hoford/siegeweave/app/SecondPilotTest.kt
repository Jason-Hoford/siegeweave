package io.github.hoford.siegeweave.app

import io.github.hoford.siegeweave.content.ContentLoader
import io.github.hoford.siegeweave.net.LocalSession
import io.github.hoford.siegeweave.render.MatchRunner
import io.github.hoford.siegeweave.sim.MatchSetup
import io.github.hoford.siegeweave.sim.Simulation
import io.github.hoford.siegeweave.sim.Deploy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SecondPilotTest {
    @Test
    fun partnerHasIndependentMenusAndSeat() {
        val data = ContentLoader.load()
        val sim = Simulation(MatchSetup(data.catalog, data.mission(16), data.difficulty("normal"), 42L, 2))
        val feed = LocalSession()
        val partner = SecondPilot(MatchRunner(sim, emptyList(), feed))
        partner.action("army")
        partner.action("next")
        assertTrue("100%" in partner.status())
        partner.action("cancel")
        partner.action("power")
        partner.action("previous")
        assertTrue("EMP" in partner.status())
        partner.action("flickRight")
        assertTrue("OVERDRIVE" in partner.status())
        partner.action("cancel")
        val original = partner.status()
        partner.action("next")
        assertTrue(partner.status() != original)
        partner.action("previous")
        assertEquals(original, partner.status())
        assertTrue(feed.take(0).isEmpty())
        repeat(900) { sim.step() }
        partner.action("army")
        partner.action("army")
        val order = feed.take(sim.tick).single()
        assertTrue(order is Deploy)
        assertEquals(1, order.player)
    }
}
