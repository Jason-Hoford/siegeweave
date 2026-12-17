package io.github.hoford.siegeweave.uirc

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.remote.player.view.RemoteComposePlayer
import io.github.hoford.siegeweave.render.SpriteLayout
import io.github.hoford.siegeweave.render.SpriteSheet
import java.nio.ByteBuffer

/**
 * Draws the structure and unit documents into one [SpriteSheet], so hundreds can be on the map at once. Run once
 * at start-up, on the UI thread (the player is a View).
 */
@SuppressLint("RestrictedApi")
class SpriteBaker(
    private val context: Context,
    private val load: (name: String) -> ByteArray,
) {
    private class Still(
        val player: RemoteComposePlayer,
    )

    fun bake(
        structures: List<String>,
        /** The ones with a turret of their own. */
        guns: Set<String>,
        units: List<String>,
    ): SpriteSheet {
        val layout = SpriteLayout(structures.size, units.size)
        val bitmap = Bitmap.createBitmap(SpriteLayout.SIDE, SpriteLayout.SIDE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        structures.forEachIndexed { type, name ->
            val still = open(name)
            for (team in 0..1) {
                still.set("team", team.toFloat())
                still.set("showBase", 1f)
                still.set("showTurret", 0f)
                for (phase in 0 until SpriteLayout.PHASES) {
                    still.set("phase", phase.toFloat() / SpriteLayout.PHASES)
                    still.draw(canvas, layout.structure(type, team, phase))
                }
                if (name !in guns) continue
                still.set("showBase", 0f)
                still.set("showTurret", 1f)
                still.draw(canvas, layout.turret(type, team))
            }
        }
        units.forEachIndexed { type, name ->
            val still = open(name)
            for (team in 0..1) {
                still.set("team", team.toFloat())
                for (phase in 0 until SpriteLayout.PHASES) {
                    still.set("phase", phase.toFloat() / SpriteLayout.PHASES)
                    still.draw(canvas, layout.unit(type, team, phase))
                }
            }
        }
        val relay = open("relay")
        for (phase in 0 until SpriteLayout.PHASES) {
            relay.set("phase", phase.toFloat() / SpriteLayout.PHASES)
            relay.draw(canvas, layout.relay(phase))
        }
        open("bridge").draw(canvas, layout.bridge)

        val pixels = ByteBuffer.allocateDirect(bitmap.byteCount)
        bitmap.copyPixelsToBuffer(pixels)
        bitmap.recycle()
        unpremultiply(pixels)
        pixels.rewind()
        return SpriteSheet(layout, pixels)
    }

    private fun open(name: String): Still {
        val player = RemoteComposePlayer(context)
        player.setDocument(load(name))
        val size = View.MeasureSpec.makeMeasureSpec(ART, View.MeasureSpec.EXACTLY)
        player.measure(size, size)
        player.layout(0, 0, ART, ART)
        return Still(player)
    }

    private fun Still.set(
        name: String,
        value: Float,
    ) = player.setLocalFloat(name, value)

    private fun Still.draw(
        canvas: Canvas,
        cell: Int,
    ) {
        canvas.save()
        canvas.translate(
            (SpriteLayout.x(cell) + SpriteLayout.MARGIN).toFloat(),
            (SpriteLayout.y(cell) + SpriteLayout.MARGIN).toFloat(),
        )
        canvas.clipRect(0, 0, ART, ART)
        player.draw(canvas)
        canvas.restore()
    }

    /** Android keeps colours multiplied by alpha; the sprite batch blends plain ones. */
    private fun unpremultiply(pixels: ByteBuffer) {
        val row = ByteArray(SpriteLayout.SIDE * 4)
        for (y in 0 until SpriteLayout.SIDE) {
            pixels.position(y * row.size)
            pixels.get(row)
            var i = 0
            while (i < row.size) {
                val a = row[i + 3].toInt() and 0xFF
                if (a in 1..254) {
                    for (k in 0..2) row[i + k] = minOf(255, (row[i + k].toInt() and 0xFF) * 255 / a).toByte()
                }
                i += 4
            }
            pixels.position(y * row.size)
            pixels.put(row)
        }
    }

    private companion object {
        const val ART = SpriteLayout.CELL - 2 * SpriteLayout.MARGIN
    }
}
