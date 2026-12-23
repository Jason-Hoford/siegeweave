package io.github.hoford.siegeweave.render

import kotlin.math.cos
import kotlin.math.sin

/**
 * A single strip of quads in SpriteBatch's x, y, packed colour, u, v format. Reuse the scratch space
 * after each draw. The line widths and radii remain in screen pixels at any camera zoom.
 */
internal class RingMesh(
    u: Float,
    v: Float,
) {
    private val data = FloatArray(SEGMENTS * 4 * STRIDE)
    private val dx = FloatArray(SEGMENTS) { cos(it * STEP) }
    private val dy = FloatArray(SEGMENTS) { sin(it * STEP) }

    init {
        for (i in data.indices step STRIDE) {
            data[i + 3] = u
            data[i + 4] = v
        }
    }

    fun vertices(
        cx: Float,
        cy: Float,
        radius: Float,
        thickness: Float,
        color: Float,
    ): FloatArray {
        val inner = maxOf(0f, radius - thickness / 2f)
        val outer = radius + thickness / 2f
        var pos = 0
        for (i in 0 until SEGMENTS) {
            val next = (i + 1) % SEGMENTS
            point(pos, cx, cy, i, inner, color)
            point(pos + STRIDE, cx, cy, i, outer, color)
            point(pos + STRIDE * 2, cx, cy, next, outer, color)
            point(pos + STRIDE * 3, cx, cy, next, inner, color)
            pos += STRIDE * 4
        }
        return data
    }

    private fun point(
        pos: Int,
        x: Float,
        y: Float,
        index: Int,
        radius: Float,
        color: Float,
    ) {
        data[pos] = x + radius * dx[index]
        data[pos + 1] = y + radius * dy[index]
        data[pos + 2] = color
    }

    private companion object {
        const val SEGMENTS = 48
        const val STEP = 6.2831855f / SEGMENTS
        const val STRIDE = 5
    }
}
