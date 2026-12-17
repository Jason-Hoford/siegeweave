package io.github.hoford.siegeweave.render

import java.nio.ByteBuffer

/**
 * Where each baked sprite sits in the sheet. Units and structures are RemoteCompose documents like everything
 * else, but there can be a thousand of them, far too many for live documents. So the app draws each document
 * once at start-up, in both team colours and at a few points of its animation loop, into one picture that the
 * graphics chip can stamp out freely.
 */
class SpriteLayout(
    val structures: Int,
    val units: Int,
) {
    val cells: Int = structures * 2 * PHASES + structures * 2 + units * 2 * PHASES + PHASES + 1

    init {
        require(cells <= COLUMNS * COLUMNS) { "$cells sprites do not fit the sheet" }
    }

    /** A structure without its turret. */
    fun structure(
        type: Int,
        team: Int,
        phase: Int,
    ): Int = (type * 2 + team) * PHASES + phase

    /** Only a gun's turret, pointing up. Blank for structures that have none. */
    fun turret(
        type: Int,
        team: Int,
    ): Int = structures * 2 * PHASES + type * 2 + team

    fun unit(
        type: Int,
        team: Int,
        phase: Int,
    ): Int = structures * 2 * (PHASES + 1) + (type * 2 + team) * PHASES + phase

    fun relay(phase: Int): Int = structures * 2 * (PHASES + 1) + units * 2 * PHASES + phase

    val bridge: Int get() = cells - 1

    companion object {
        const val PHASES: Int = 4
        const val CELL: Int = 128
        const val COLUMNS: Int = 16
        const val SIDE: Int = CELL * COLUMNS

        /** Clear pixels round each sprite, so neighbours do not bleed in when it is drawn small. */
        const val MARGIN: Int = 4

        fun x(cell: Int): Int = cell % COLUMNS * CELL

        fun y(cell: Int): Int = cell / COLUMNS * CELL
    }
}

/** The baked picture: [SpriteLayout.SIDE] pixels square, RGBA, top row first, colours not premultiplied. */
class SpriteSheet(
    val layout: SpriteLayout,
    val pixels: ByteBuffer,
)
