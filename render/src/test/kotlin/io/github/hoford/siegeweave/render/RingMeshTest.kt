package io.github.hoford.siegeweave.render

import org.junit.jupiter.api.Test
import kotlin.math.hypot
import kotlin.test.assertEquals
import kotlin.test.assertSame

class RingMeshTest {
    @Test
    fun `every segment joins its neighbour at the specified inner and outer radii`() {
        val mesh = RingMesh(0.25f, 0.5f)
        val data = mesh.vertices(12f, -15f, 25f, 2f, 0.7f)
        assertEquals(48 * 20, data.size)
        for (quad in data.indices step 20) {
            val next = (quad + 20) % data.size
            for (offset in 0..4) {
                assertEquals(data[quad + 15 + offset], data[next + offset])
                assertEquals(data[quad + 10 + offset], data[next + 5 + offset])
            }
            assertEquals(24f, hypot(data[quad] - 12f, data[quad + 1] + 15f), 0.00001f)
            assertEquals(26f, hypot(data[quad + 5] - 12f, data[quad + 6] + 15f), 0.00001f)
            assertEquals(0.7f, data[quad + 2])
            assertEquals(0.25f, data[quad + 3])
            assertEquals(0.5f, data[quad + 4])
        }
        assertSame(data, mesh.vertices(1f, 2f, 0.1f, 3f, 0.9f))
        assertEquals(1f, data[0])
        assertEquals(2f, data[1])
        assertEquals(0.9f, data[2])
    }
}
