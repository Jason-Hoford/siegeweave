package io.github.hoford.siegeweave.render

import io.github.hoford.siegeweave.content.ContentLoader
import io.github.hoford.siegeweave.sim.Tile
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

class TerrainTest {
    @Test
    fun `the shader masks identify every tile centre on every shipped battlefield`() {
        val scale = Terrain.SAMPLES_PER_TILE
        for (mission in ContentLoader.load().missions) {
            val map = mission.map
            val pixels = Terrain.distances(map)
            assertEquals(map.cells * scale * scale, pixels.size)
            for (y in 0 until map.height) {
                for (x in 0 until map.width) {
                    val sample = (y * scale + scale / 2) * map.width * scale + x * scale + scale / 2
                    val pixel = pixels[sample]
                    val tile = map.tile(x, y)
                    val where = "Mission ${mission.number}, tile $x, $y ($tile)"
                    assertEquals(tile == Tile.ROCK, (pixel ushr 24) < 128, where)
                    val road = tile == Tile.ROAD || tile == Tile.CORE_A || tile == Tile.CORE_B
                    assertEquals(road, (pixel ushr 16 and 255) < 128, where)
                    assertEquals(tile.bridge || tile == Tile.CHASM, (pixel ushr 8 and 255) < 128, where)
                    assertEquals(255, pixel and 255, where)
                }
            }
        }
    }
}
