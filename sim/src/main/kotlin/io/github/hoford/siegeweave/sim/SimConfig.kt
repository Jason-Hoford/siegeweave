package io.github.hoford.siegeweave.sim

/**
 * Fixed constants of the deterministic simulation.
 *
 * Both phones and the headless runner must agree on these, so they are constants and not settings.
 */
object SimConfig {
    /** Simulation ticks per second. Fixed; rendering interpolates between ticks. */
    const val TICK_HZ: Int = 30

    /** Lockstep delay: a command made on tick T applies on tick T + this (100 ms). */
    const val COMMAND_DELAY_TICKS: Int = 3

    /** Seats: the host (or solo) player, first guest, AI rival, and optional second guest. */
    const val HOST_SEAT: Int = 0
    const val JOINER_SEAT: Int = 1
    const val RIVAL_SEAT: Int = 2
    const val THIRD_SEAT: Int = 3
    const val SEATS: Int = 4

    /** Teams: the players and their rival. */
    const val ALLIES: Int = 0
    const val RIVALS: Int = 1
    const val TEAMS: Int = 2

    fun teamOf(seat: Int): Int = if (seat == RIVAL_SEAT) RIVALS else ALLIES
}
