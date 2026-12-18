package io.github.hoford.siegeweave.uirc

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.compose.remote.player.view.RemoteComposePlayer
import io.github.hoford.siegeweave.render.CharacterStage

/**
 * The cores, ships and minerals as live RemoteCompose documents: one View player each, laid over the libGDX map
 * and under the panels. This layer moves each to where the [stage] says it is and feeds the host variables the
 * art defines (`phase`, `team`, `pilot`, `thrust`, `hit`).
 *
 * Players are pooled per document, because loading a document costs far more than moving a view. Touches pass
 * straight through to the battlefield.
 */
@SuppressLint("RestrictedApi", "ViewConstructor")
class CharacterLayer(
    context: Context,
    private val stage: CharacterStage,
    /** The compiled documents in the order of [CharacterStage.DOCUMENTS]. */
    private val documents: List<ByteArray>,
) : FrameLayout(context),
    Choreographer.FrameCallback {
    private class Actor(
        val doc: Int,
        val player: RemoteComposePlayer,
        val light: EngineLight?,
    ) {
        var id = 0
        var seen = 0
        var health = 1f
        var hit = 0f
        var thrust = 0f
        val sent = FloatArray(VARIABLES.size) { Float.NaN }
    }

    private val active = ArrayList<Actor>()
    private val byId = HashMap<Int, Actor>()
    private val pools = List(documents.size) { ArrayList<Actor>() }
    private var frameNo = 0
    private var clock = 0f
    private var lastNanos = 0L
    private var running = false

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        running = true
        Choreographer.getInstance().postFrameCallback(this)
    }

    override fun onDetachedFromWindow() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
        super.onDetachedFromWindow()
    }

    // The battlefield underneath owns every touch.
    override fun dispatchTouchEvent(event: MotionEvent): Boolean = false

    override fun doFrame(nanos: Long) {
        if (!running) return
        val dt = if (lastNanos == 0L) 0f else ((nanos - lastNanos) / 1e9f).coerceAtMost(0.1f)
        lastNanos = nanos
        clock += dt
        frameNo++
        stage.read { f ->
            for (i in 0 until f.count) {
                var actor = byId[f.id[i]]
                if (actor != null && actor.doc != f.doc[i]) {
                    leave(actor)
                    active.remove(actor)
                    actor = null
                }
                if (actor == null) actor = enter(f.id[i], f.doc[i], f.health[i])
                actor.seen = frameNo
                show(actor, f, i, dt)
            }
        }
        var i = 0
        while (i < active.size) {
            val actor = active[i]
            if (actor.seen == frameNo) {
                i++
                continue
            }
            leave(actor)
            active[i] = active[active.size - 1]
            active.removeAt(active.size - 1)
        }
        Choreographer.getInstance().postFrameCallback(this)
    }

    private fun enter(
        id: Int,
        doc: Int,
        health: Float,
    ): Actor {
        val pool = pools[doc]
        val actor =
            if (pool.isNotEmpty()) {
                pool.removeAt(pool.size - 1)
            } else {
                val player = RemoteComposePlayer(context)
                player.setDocument(documents[doc])
                addView(player, LayoutParams(BASE_PIXELS, BASE_PIXELS))
                val light =
                    if (doc == CharacterStage.SHIP) {
                        EngineLight(context).also { addView(it, LayoutParams(BASE_PIXELS * 2, BASE_PIXELS * 2)) }
                    } else {
                        null
                    }
                Actor(doc, player, light)
            }
        actor.id = id
        actor.health = health
        actor.hit = 0f
        actor.player.visibility = VISIBLE
        actor.light?.visibility = VISIBLE
        active += actor
        byId[id] = actor
        return actor
    }

    private fun leave(actor: Actor) {
        byId.remove(actor.id)
        actor.player.visibility = INVISIBLE
        actor.light?.visibility = INVISIBLE
        pools[actor.doc] += actor
    }

    private fun show(
        actor: Actor,
        f: CharacterStage.Frame,
        i: Int,
        dt: Float,
    ) {
        val player = actor.player
        val scale = f.size[i] / BASE_PIXELS
        player.translationX = f.x[i] - BASE_PIXELS / 2f
        player.translationY = f.y[i] - BASE_PIXELS / 2f
        player.scaleX = scale
        player.scaleY = scale
        player.rotation = f.heading[i]
        // Cores and minerals change less often than the screen refreshes, so the phone keeps a picture of them.
        // Past its own size that picture would blur, and a ship changes on nearly every frame it flies.
        val layer = if (actor.doc != CharacterStage.SHIP && scale <= 1f) LAYER_TYPE_HARDWARE else LAYER_TYPE_NONE
        if (player.layerType != layer) player.setLayerType(layer, null)
        player.alpha = f.alpha[i]
        player.translationZ =
            if (actor.doc == CharacterStage.SHIP) {
                2f
            } else if (actor.doc == CharacterStage.CORE) {
                0f
            } else {
                1f
            }

        // A swarm hits a core many times a second: a full white flash each time would be a strobe.
        if (f.health[i] < actor.health - 0.0005f) actor.hit = if (actor.doc == CharacterStage.CORE) CORE_FLASH else 1f
        actor.health = f.health[i]
        actor.hit = (actor.hit - dt / HIT_SECONDS).coerceAtLeast(0f)
        actor.thrust += (f.thrust[i] - actor.thrust) * minOf(1f, dt * 8f)
        actor.light?.apply {
            translationX = f.x[i] - BASE_PIXELS
            translationY = f.y[i] - BASE_PIXELS
            scaleX = scale
            scaleY = scale
            update(f.heading[i], actor.thrust, f.team[i])
        }
        // A mineral only glimmers, so it can tick over a few times a second and spare the phone the redraws.
        val ship = actor.doc == CharacterStage.SHIP
        val core = actor.doc == CharacterStage.CORE
        val steps =
            if (ship) {
                60f
            } else if (core) {
                180f
            } else {
                12f
            }
        val phase = kotlin.math.floor((clock / if (core) 6f else 1.2f) % 1f * steps) / steps
        var changed = send(actor, PHASE, phase)
        changed = send(actor, TEAM, f.team[i].toFloat()) or changed
        if (ship) {
            changed = send(actor, PILOT, if (f.secondPilot[i]) 1f else 0f) or changed
            changed = send(actor, THRUST, actor.thrust) or changed
        }
        if (ship || core) changed = send(actor, HIT, actor.hit) or changed
        // The player does not redraw by itself when a host value changes.
        if (changed) player.invalidate()
    }

    private fun send(
        actor: Actor,
        variable: Int,
        value: Float,
    ): Boolean {
        if (actor.sent[variable] == value) return false
        actor.sent[variable] = value
        actor.player.setLocalFloat(VARIABLES[variable], value)
        return true
    }

    /** Share the ship's UI frame. A separate GL light would lag the ship when the surfaces present out of sync. */
    private class EngineLight(
        context: Context,
    ) : View(context) {
        private val shadow = pool(0x000718)
        private val lights = arrayOf(pool(0x4DFFEA), pool(0xFF9E43))
        private var heading = 0f
        private var team = 0
        private var power = 0

        init {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            shadow.alpha = 190
        }

        private fun pool(rgb: Int) =
            Paint().apply {
                shader = RadialGradient(0f, 0f, 1f, rgb or -0x1000000, rgb, Shader.TileMode.CLAMP)
            }

        fun update(
            direction: Float,
            thrust: Float,
            side: Int,
        ) {
            val intensity = (thrust * 165).toInt().coerceIn(0, 165)
            if (heading == direction && team == side && power == intensity) return
            heading = direction
            team = side
            power = intensity
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            val size = BASE_PIXELS.toFloat()
            canvas.translate(size, size)
            canvas.scale(size, size)
            canvas.save()
            canvas.translate(0.1f, 0.2f)
            canvas.scale(0.61f, 0.56f)
            canvas.drawCircle(0f, 0f, 1f, shadow)
            canvas.restore()
            if (power == 0) return
            canvas.rotate(heading)
            canvas.translate(0f, 0.43f)
            canvas.scale(0.39f, 0.46f)
            lights[team].alpha = power
            canvas.drawCircle(0f, 0f, 1f, lights[team])
        }
    }

    private companion object {
        /** A player's laid-out side; the view is scaled from this to its size on screen. */
        const val BASE_PIXELS = 192
        const val HIT_SECONDS = 0.25f
        const val CORE_FLASH = 0.3f
        val VARIABLES = arrayOf("phase", "team", "pilot", "thrust", "hit")
        const val PHASE = 0
        const val TEAM = 1
        const val PILOT = 2
        const val THRUST = 3
        const val HIT = 4
    }
}
