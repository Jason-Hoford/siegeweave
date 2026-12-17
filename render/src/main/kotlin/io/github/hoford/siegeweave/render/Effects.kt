package io.github.hoford.siegeweave.render

import java.util.Random

/**
 * Short-lived particles and beams. Purely visual: it has its own random numbers and never touches the
 * simulation. Positions are in tiles (x right, y down). Storage is preallocated; when full, new effects are dropped.
 */
class Effects(
    capacity: Int = 512,
) {
    private val random = Random(1)

    val x = FloatArray(capacity)
    val y = FloatArray(capacity)
    private val vx = FloatArray(capacity)
    private val vy = FloatArray(capacity)
    val life = FloatArray(capacity)
    val span = FloatArray(capacity)
    val size = FloatArray(capacity)
    val color = IntArray(capacity)
    var count: Int = 0
        private set

    val beamX1 = FloatArray(MAX_BEAMS)
    val beamY1 = FloatArray(MAX_BEAMS)
    val beamX2 = FloatArray(MAX_BEAMS)
    val beamY2 = FloatArray(MAX_BEAMS)
    val beamLife = FloatArray(MAX_BEAMS)
    val beamColor = IntArray(MAX_BEAMS)
    var beamCount: Int = 0
        private set

    // Rings that grow to their radius and fade: blasts, jam pulses, landings.
    val ringX = FloatArray(MAX_RINGS)
    val ringY = FloatArray(MAX_RINGS)
    val ringRadius = FloatArray(MAX_RINGS)
    val ringLife = FloatArray(MAX_RINGS)
    val ringColor = IntArray(MAX_RINGS)
    var ringCount: Int = 0
        private set

    fun ring(
        px: Float,
        py: Float,
        radius: Float,
        rgb: Int,
    ) {
        if (ringCount == MAX_RINGS) return
        ringX[ringCount] = px
        ringY[ringCount] = py
        ringRadius[ringCount] = radius
        ringLife[ringCount] = RING_SECONDS
        ringColor[ringCount] = rgb
        ringCount++
    }

    /** [n] particles flying out from ([px], [py]) at up to [speed] tiles per second. [rgb] is 0xRRGGBB. */
    fun burst(
        px: Float,
        py: Float,
        rgb: Int,
        n: Int,
        speed: Float,
        seconds: Float,
        particleSize: Float,
    ) {
        repeat(n) {
            if (count == x.size) return
            val angle = random.nextFloat() * TWO_PI
            val v = speed * (0.3f + 0.7f * random.nextFloat())
            x[count] = px
            y[count] = py
            vx[count] = kotlin.math.cos(angle) * v
            vy[count] = kotlin.math.sin(angle) * v
            span[count] = seconds * (0.6f + 0.4f * random.nextFloat())
            life[count] = span[count]
            size[count] = particleSize
            color[count] = rgb
            count++
        }
    }

    fun beam(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        rgb: Int,
    ) {
        if (beamCount == MAX_BEAMS) return
        beamX1[beamCount] = x1
        beamY1[beamCount] = y1
        beamX2[beamCount] = x2
        beamY2[beamCount] = y2
        beamLife[beamCount] = BEAM_SECONDS
        beamColor[beamCount] = rgb
        beamCount++
    }

    fun update(delta: Float) {
        var i = 0
        while (i < count) {
            life[i] -= delta
            if (life[i] <= 0f) {
                count--
                x[i] = x[count]
                y[i] = y[count]
                vx[i] = vx[count]
                vy[i] = vy[count]
                life[i] = life[count]
                span[i] = span[count]
                size[i] = size[count]
                color[i] = color[count]
            } else {
                x[i] += vx[i] * delta
                y[i] += vy[i] * delta
                i++
            }
        }
        i = 0
        while (i < beamCount) {
            beamLife[i] -= delta
            if (beamLife[i] <= 0f) {
                beamCount--
                beamX1[i] = beamX1[beamCount]
                beamY1[i] = beamY1[beamCount]
                beamX2[i] = beamX2[beamCount]
                beamY2[i] = beamY2[beamCount]
                beamLife[i] = beamLife[beamCount]
                beamColor[i] = beamColor[beamCount]
            } else {
                i++
            }
        }
        i = 0
        while (i < ringCount) {
            ringLife[i] -= delta
            if (ringLife[i] <= 0f) {
                ringCount--
                ringX[i] = ringX[ringCount]
                ringY[i] = ringY[ringCount]
                ringRadius[i] = ringRadius[ringCount]
                ringLife[i] = ringLife[ringCount]
                ringColor[i] = ringColor[ringCount]
            } else {
                i++
            }
        }
    }

    companion object {
        const val MAX_BEAMS: Int = 96
        const val MAX_RINGS: Int = 32
        const val RING_SECONDS: Float = 0.4f
        const val BEAM_SECONDS: Float = 0.12f
        private const val TWO_PI = 6.2831855f
    }
}
