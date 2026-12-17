package io.github.hoford.siegeweave.sim

/**
 * The simulation's one random number generator (SplitMix64). Its [state] is part of the state hash.
 *
 * Nothing outside the simulation may draw from it, or the two phones drift apart.
 */
class SimRng(
    seed: Long,
) {
    var state: Long = seed
        internal set

    fun nextLong(): Long {
        state += GAMMA
        var z = state
        z = (z xor (z ushr 30)) * MIX1
        z = (z xor (z ushr 27)) * MIX2
        return z xor (z ushr 31)
    }

    /** Uniform-enough integer in 0 until [bound]. */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        return ((nextLong() ushr 33) % bound).toInt()
    }

    private companion object {
        val GAMMA: Long = 0x9E3779B97F4A7C15uL.toLong()
        val MIX1: Long = 0xBF58476D1CE4E5B9uL.toLong()
        val MIX2: Long = 0x94D049BB133111EBuL.toLong()
    }
}
