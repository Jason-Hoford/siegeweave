package io.github.hoford.siegeweave.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaPlayer
import android.os.SystemClock
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import io.github.hoford.siegeweave.uirc.RcPanel
import kotlin.math.cos
import kotlin.math.sin

/** The diagram and artwork share the same coordinates, even on ultrawide phones. */
internal class FlightBackdrop(
    context: Context,
) : ImageView(context) {
    private val pen =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 27f
        }
    private var pauseFrame: Bitmap? = null

    // Downsample the GL surface once. A missing or closing surface leaves the dim live board visible.
    fun pauseBoard(
        root: View,
        enabled: Boolean,
    ) {
        if (!enabled) {
            if (pauseFrame != null) setImageDrawable(null)
            pauseFrame = null
            return
        }
        if (pauseFrame != null) return
        val surface = findSurface(root) ?: return
        if (!surface.holder.surface.isValid || surface.width < 10 || surface.height < 10) return
        val frame = Bitmap.createBitmap(surface.width / 10, surface.height / 10, Bitmap.Config.ARGB_8888)
        pauseFrame = frame
        try {
            PixelCopy.request(surface, frame, { status ->
                if (status == PixelCopy.SUCCESS && pauseFrame === frame) setImageBitmap(frame)
            }, root.handler)
        } catch (_: IllegalArgumentException) {
            pauseFrame = null
        }
    }

    private fun findSurface(view: View): SurfaceView? {
        if (view is SurfaceView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) findSurface(view.getChildAt(i))?.let { return it }
        }
        return null
    }

    private var checking = false
    private var last = -1
    private val xs = intArrayOf(630, 691, 413, 570, 630)
    private val ys = intArrayOf(404, 344, 330, 344, 284)

    fun diagnose(
        enabled: Boolean,
        index: Int,
    ) {
        if (checking == enabled && last == index) return
        checking = enabled
        last = index
        scaleType = if (enabled) ScaleType.FIT_XY else ScaleType.CENTER_CROP
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        canvas.save()
        if (checking) {
            canvas.drawColor(0xff081a2c.toInt())
            canvas.translate(-width * 0.035f, 0f)
        }
        super.onDraw(canvas)
        if (!checking) {
            canvas.restore()
            return
        }
        canvas.scale(width / 1440f, height / 720f)
        for (i in xs.indices) {
            val x = xs[i].toFloat()
            val y = ys[i].toFloat()
            pen.color = if (last == i) Color.CYAN else 0xff091828.toInt()
            canvas.drawCircle(x, y, 28f, pen)
            pen.color = if (last == i) Color.BLACK else Color.WHITE
            canvas.drawText("AB≡XY", i, i + 1, x, y + 9f, pen)
        }
        canvas.restore()
    }
}

internal class Tally(
    names: List<String>,
    values: FloatArray,
) {
    val keys = listOf("mined", "launched", "kills", "built", "ships").flatMap { listOf(it + "A", it + "B") }
    val totals = keys.map { values[names.indexOf(it)] }
    val score = totals[0] + 10 * totals[4] + 25 * totals[6]

    fun count(
        index: Int,
        time: Float,
    ) = (totals[index] * ((time - 4.05f - index / 2 * 1.04f) / .82f).coerceIn(0f, 1f)).toInt().toFloat()

    fun points(time: Float) = (score * ((time - 9.35f) / 1.55f).coerceIn(0f, 1f)).toInt().toFloat()
}

/** Presentation only. The result has already been saved when this starts. */
internal class FlightSequence(
    context: Context,
) : View(context) {
    private val pen = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val area = RectF()
    private var landscape: Bitmap? = null
    private val ship by lazy { BitmapFactory.decodeResource(resources, R.drawable.flight_ship) }
    private val core by lazy { BitmapFactory.decodeResource(resources, R.drawable.flight_core) }
    private var sound: MediaPlayer? = null
    private var started = 0L
    private var won = false
    private var draw = false
    private var time = 0f
    private var running = false
    private lateinit var panel: RcPanel
    private lateinit var skip: View
    private lateinit var tally: Tally

    init {
        visibility = GONE
    }

    fun start(
        frame: MatchFrame,
        results: RcPanel,
        shield: View,
        audible: Boolean,
        instant: Boolean,
    ) {
        panel = results
        skip = shield
        tally = Tally(frame.names, frame.values)
        won = frame.won
        draw = frame.resultDocument == "results_draw"
        landscape =
            BitmapFactory.decodeResource(
                resources,
                when {
                    won -> R.drawable.flight_victory
                    draw -> R.drawable.forge_valley
                    else -> R.drawable.flight_defeat
                },
            )
        visibility = VISIBLE
        running = true
        skip.visibility = VISIBLE
        if (instant) {
            finish()
            return
        }
        if (won && audible) {
            sound = runCatching { MediaPlayer.create(context, R.raw.flight_won) }.getOrNull()
            runCatching { sound?.start() }.onFailure { releaseAudio() }
        }
        started = SystemClock.uptimeMillis()
        update(0f)
    }

    private fun releaseAudio() {
        sound?.release()
        sound = null
    }

    fun finish(): Boolean {
        if (!running) return false
        running = false
        releaseAudio()
        update(14f)
        return true
    }

    fun clear() {
        finish()
        visibility = GONE
        landscape = null
    }

    private fun update(seconds: Float) {
        time = seconds
        panel.alpha = ((time - 2.45f) / .55f).coerceIn(0f, 1f)
        for (i in tally.keys.indices) panel.set(tally.keys[i], tally.count(i, time))
        panel.set("totalScore", tally.points(time))
        panel.set("finished", time >= 11.32f)
        skip.visibility = if (time >= 11.32f) GONE else VISIBLE
        invalidate()
    }

    private fun craft(
        c: Canvas,
        x: Float,
        y: Float,
        size: Float,
        angle: Float,
    ) {
        c.save()
        c.translate(x, y)
        c.rotate(angle)
        c.scale(size, size)
        pen.color = 0x994af5ff.toInt()
        pen.strokeWidth = 7f
        c.drawLine(-30f, 40f, -30f, 140f, pen)
        c.drawLine(30f, 40f, 30f, 140f, pen)
        area.set(-64f, -64f, 64f, 64f)
        pen.color = Color.WHITE
        c.drawBitmap(ship, null, area, pen)
        c.restore()
    }

    // A powerless ship rolls out of formation. Smoke stays at its emission point and rises.
    private fun retreat(c: Canvas) {
        val t = time.coerceAtMost(3f)
        val label = if (draw) "STALEMATE" else "SIGNAL LOST"
        if (!draw) {
            for (i in 0..88) {
                val birth = i * .025f
                val age = t - birth
                if (age !in 0f..1.2f) continue
                val x = 150 + birth * 475 - age * 95
                val y = 110 + birth * birth * 131 - age * (55 + i * 17 % 81)
                pen.color = if (age < .16f) 0xffff803c.toInt() else 0xff343746.toInt()
                pen.alpha = (170 * (1 - age / 1.2f)).toInt()
                c.drawCircle(x, y, 12 + age * 49, pen)
                pen.color = 0xffffac58.toInt()
                pen.alpha = (235 * (1 - age / 1.2f)).toInt()
                c.drawLine(x, y + age * 195, x - 12, y + age * 195 + 6, pen)
            }
            c.save()
            c.translate(190 + t * 475, 110 + t * t * 131)
            c.rotate(92 + t * 23 + t * t * 32)
            area.set(-85f, -85f, 85f, 85f)
            pen.color = Color.WHITE
            c.drawBitmap(ship, null, area, pen)
            c.restore()
        }
        pen.textAlign = Paint.Align.CENTER
        pen.textSize = 58f
        pen.letterSpacing = .12f
        pen.color = if (draw) Color.WHITE else 0xffff9276.toInt()
        pen.alpha = (255 * ((t - .85f) / .55f).coerceIn(0f, 1f)).toInt()
        val center = if (draw) 720f else 385f
        c.drawText(label, center, 385f, pen)
        val span = 210 * ((t - .85f) / .75f).coerceIn(0f, 1f)
        c.drawRect(center - span, 417f, center + span, 421f, pen)
    }

    override fun onDraw(canvas: Canvas) {
        val art = landscape ?: return
        if (running) {
            val elapsed = (SystemClock.uptimeMillis() - started) / 1000f
            val seconds = if (won || elapsed <= 3f) elapsed else 3f + (elapsed - 3f) * 2
            if (seconds >= 14f) finish() else update(seconds)
        }
        canvas.save()
        canvas.scale(width / 1440f, height / 720f)
        if (!won) {
            area.set(0f, 0f, 1440f, 720f)
            pen.color = Color.WHITE
            canvas.drawBitmap(art, null, area, pen)
            val shade = (190 - 115 * ((time - 2.45f) / .55f).coerceIn(0f, 1f)).toInt()
            canvas.drawARGB(shade, 13, 9, 23)
            if (time < 2.45f) retreat(canvas)
            canvas.restore()
            return
        }
        if (time < 2.45f) {
            canvas.drawColor(0x99041424.toInt())
            pen.color = Color.WHITE
            area.set(619f, 249f, 821f, 451f)
            canvas.drawBitmap(core, null, area, pen)
            for (i in 0..2) {
                val y = 150f + i * 195
                craft(canvas, 114 + time * 55, y, .69f, 90f)
                val u = ((time - i * .08f) * 2.7f).coerceIn(0f, 1f)
                pen.color = Color.CYAN
                canvas.drawCircle(170 + 550 * u, y + (350 - y) * u, 12f, pen)
            }
            val q = time - .55f
            if (q > 0) {
                pen.color = 0xffffa143.toInt()
                pen.style = Paint.Style.STROKE
                pen.strokeWidth = 6f
                canvas.drawCircle(720f, 350f, q * 450, pen)
                pen.style = Paint.Style.FILL
                for (i in 1..145) {
                    val d = (110 + i * 71 % 530) * q
                    val a = i * 13.7f
                    val x = 720 + d * cos(a)
                    val y = 350 + d * sin(a) + q * q * 68
                    pen.color = if (i % 2 == 0) Color.WHITE else 0xffffa143.toInt()
                    canvas.drawLine(x, y, x - 28 * cos(a), y - 28 * sin(a), pen)
                }
                canvas.drawARGB((190 * (1 - q * 2)).toInt().coerceAtLeast(0), 255, 231, 190)
            }
        }
        area.set(0f, 0f, 1440f, 720f)
        pen.color = Color.WHITE
        pen.alpha = (255 * (time - 1.83f) / .62f).toInt().coerceIn(0, 255)
        canvas.drawBitmap(art, null, area, pen)
        if (time > 2.4f) {
            for (i in 0..2) {
                val u = ((time - 1.85f - i * .18f) / 3.25f).coerceIn(0f, 1f)
                val drift = (time - 5).coerceAtLeast(0f)
                craft(
                    canvas,
                    485 + u * (655 - i * 124) + drift * 14,
                    416 - u * (298 - i * 55) - drift * 4,
                    1.11f - i * .2f,
                    68f,
                )
            }
        }
        canvas.restore()
    }
}
