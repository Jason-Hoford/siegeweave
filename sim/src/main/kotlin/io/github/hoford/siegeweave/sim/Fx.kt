package io.github.hoford.siegeweave.sim

/**
 * 16.16 fixed-point helpers.
 *
 * The simulation uses integers only, so two phones (and the headless trainer) always compute the same state.
 * Distances are in tiles times [ONE]; hit points and damage are in thousandths ("milli"); time is in ticks.
 */
object Fx {
    const val SHIFT: Int = 16

    /** One tile. */
    const val ONE: Int = 1 shl SHIFT
    const val HALF: Int = ONE / 2

    /** Converts thousandths of a tile to fixed point, rounding toward zero. */
    fun ofMilli(milli: Int): Int = ((milli.toLong() shl SHIFT) / 1000).toInt()

    /** Converts thousandths of a tile per second to fixed-point distance per tick. */
    fun perTick(milliPerSecond: Int): Int = ((milliPerSecond.toLong() shl SHIFT) / (1000L * SimConfig.TICK_HZ)).toInt()

    /** Converts thousandths of a second to ticks, rounding to nearest. */
    fun ticksOfMilli(milliSeconds: Int): Int = ((milliSeconds.toLong() * SimConfig.TICK_HZ + 500) / 1000).toInt()

    /** Fixed-point coordinate of the centre of tile [tile]. */
    fun center(tile: Int): Int = (tile shl SHIFT) + HALF

    /** Tile index that fixed-point coordinate [fx] lies in. */
    fun tile(fx: Int): Int = fx shr SHIFT

    /** Floor of the square root of [v]; 0 for negative input. Integer Newton iteration, exact for all inputs here. */
    fun isqrt(v: Long): Long {
        if (v <= 0) return 0
        var x = (v ushr 1) + 1
        var y = (x + v / x) / 2
        while (y < x) {
            x = y
            y = (x + v / x) / 2
        }
        return x
    }

    /** Squared length of ([dx], [dy]). */
    fun dist2(
        dx: Int,
        dy: Int,
    ): Long = dx.toLong() * dx + dy.toLong() * dy

    /** Length of ([dx], [dy]), rounded down. */
    fun dist(
        dx: Int,
        dy: Int,
    ): Int = isqrt(dist2(dx, dy)).toInt()
}
