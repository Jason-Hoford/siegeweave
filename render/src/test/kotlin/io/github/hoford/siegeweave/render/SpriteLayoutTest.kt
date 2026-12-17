package io.github.hoford.siegeweave.render

import io.github.hoford.siegeweave.content.ContentLoader
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class SpriteLayoutTest {
    @Test
    fun `every sprite of the shipped catalog has a cell of its own`() {
        val catalog = ContentLoader.load().catalog
        val layout = SpriteLayout(catalog.structures.size, catalog.units.size)
        val cells = ArrayList<Int>()
        for (team in 0..1) {
            for (type in catalog.structures.indices) {
                cells += layout.turret(type, team)
                for (phase in 0 until SpriteLayout.PHASES) cells += layout.structure(type, team, phase)
            }
            for (type in catalog.units.indices) {
                for (phase in 0 until SpriteLayout.PHASES) cells += layout.unit(type, team, phase)
            }
        }
        for (phase in 0 until SpriteLayout.PHASES) cells += layout.relay(phase)
        cells += layout.bridge
        assertEquals((0 until layout.cells).toList(), cells.sorted())
    }
}
