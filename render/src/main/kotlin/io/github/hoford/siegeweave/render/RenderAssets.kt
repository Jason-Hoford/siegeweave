package io.github.hoford.siegeweave.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.utils.Disposable

/** Everything on the GPU that screens share. Create once the GL context exists; dispose with the game. */
class RenderAssets(
    private val sheet: SpriteSheet,
) : Disposable {
    val batch = SpriteBatch(2000)

    /** A white pixel, tinted and stretched for every flat shape (tiles, bars, particles, lines, buttons). */
    val white: TextureRegion

    private val spriteTexture: Texture
    private val sprites: Array<TextureRegion>
    val layout: SpriteLayout = sheet.layout

    /** A filled disc and a soft blob, for particles, the stick and shadows. */
    private val discTexture: Texture
    val disc: TextureRegion
    private val glow: TextureRegion
    private val ring: RingMesh

    /** Screen pixels per density-independent pixel. */
    val dp: Float = Gdx.graphics.density.coerceAtLeast(1f)

    init {
        // Lines, particles and light pools share one atlas so a shot can be drawn in a single batch.
        val round = Pixmap(DISC * 2, DISC, Pixmap.Format.RGBA8888)
        round.blending = Pixmap.Blending.None
        for (py in 0 until DISC) {
            for (px in 0 until DISC) {
                val dx = px + 0.5f - DISC / 2f
                val dy = py + 0.5f - DISC / 2f
                val edge = (DISC / 2f - 1f - kotlin.math.sqrt(dx * dx + dy * dy)).coerceIn(0f, 1f)
                round.setColor(1f, 1f, 1f, edge)
                round.drawPixel(px, py)
                val light = (1f - (dx * dx + dy * dy) * 4f / (DISC * DISC)).coerceAtLeast(0f)
                round.setColor(1f, 1f, 1f, light * light * light)
                round.drawPixel(px + DISC, py)
            }
        }
        discTexture = Texture(round, true)
        discTexture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear)
        round.dispose()
        disc = TextureRegion(discTexture, 0, 0, DISC, DISC)
        white = TextureRegion(discTexture, DISC / 2 - 1, DISC / 2 - 1, 2, 2)
        ring = RingMesh((white.u + white.u2) / 2f, (white.v + white.v2) / 2f)
        glow = TextureRegion(discTexture, DISC, 0, DISC, DISC)

        val side = SpriteLayout.SIDE
        val picture = Pixmap(side, side, Pixmap.Format.RGBA8888)
        val source = sheet.pixels.duplicate()
        source.rewind()
        picture.pixels.put(source)
        picture.pixels.rewind()
        spriteTexture = Texture(picture, true)
        spriteTexture.setFilter(Texture.TextureFilter.MipMapLinearLinear, Texture.TextureFilter.Linear)
        picture.dispose()
        sprites =
            Array(layout.cells) { cell ->
                // The bridge runs to the edges of its tile, so its region leaves out the margin.
                val inset = if (cell == layout.bridge) SpriteLayout.MARGIN + 1 else 0
                val size = SpriteLayout.CELL - 2 * inset
                TextureRegion(
                    spriteTexture,
                    SpriteLayout.x(cell) + inset,
                    SpriteLayout.y(cell) + inset,
                    size,
                    size,
                )
            }
    }

    /** Draws sprite [cell] centred on ([cx], [cy]), turned [degrees] anticlockwise, with its art [size] pixels wide. */
    fun sprite(
        cell: Int,
        cx: Float,
        cy: Float,
        size: Float,
        degrees: Float = 0f,
    ) {
        val s =
            if (cell ==
                layout.bridge
            ) {
                size
            } else {
                size * SpriteLayout.CELL / (SpriteLayout.CELL - 2 * SpriteLayout.MARGIN)
            }
        batch.draw(sprites[cell], cx - s / 2f, cy - s / 2f, s / 2f, s / 2f, s, s, 1f, 1f, degrees)
    }

    fun disc(
        cx: Float,
        cy: Float,
        radius: Float,
    ) = batch.draw(disc, cx - radius, cy - radius, radius * 2f, radius * 2f)

    /** Tints the batch with 0xRRGGBB [rgb] at [alpha]. */
    fun tint(
        rgb: Int,
        alpha: Float = 1f,
    ) {
        batch.setColor(((rgb shr 16) and 0xFF) / 255f, ((rgb shr 8) and 0xFF) / 255f, (rgb and 0xFF) / 255f, alpha)
    }

    fun glow(
        x: Float,
        y: Float,
        radius: Float,
    ) {
        batch.draw(glow, x - radius, y - radius, radius * 2f, radius * 2f)
    }

    fun rect(
        x: Float,
        y: Float,
        width: Float,
        height: Float,
    ) {
        batch.draw(white, x, y, width, height)
    }

    /** A straight line as a thin rotated rectangle. */
    fun line(
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        thickness: Float,
    ) {
        val dx = x2 - x1
        val dy = y2 - y1
        val length = kotlin.math.sqrt(dx * dx + dy * dy)
        val angle = kotlin.math.atan2(dy, dx) * DEGREES
        batch.draw(white, x1, y1 - thickness / 2f, 0f, thickness / 2f, length, thickness, 1f, 1f, angle)
    }

    fun circle(
        cx: Float,
        cy: Float,
        radius: Float,
        thickness: Float,
    ) {
        if (radius <= 0f || thickness <= 0f) return
        val vertices = ring.vertices(cx, cy, radius, thickness, batch.packedColor)
        batch.draw(discTexture, vertices, 0, vertices.size)
    }

    override fun dispose() {
        batch.dispose()
        spriteTexture.dispose()
        discTexture.dispose()
    }

    private companion object {
        const val DISC = 64
        const val DEGREES = 57.29578f
    }
}
