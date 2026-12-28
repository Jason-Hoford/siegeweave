package io.github.hoford.siegeweave.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.utils.Disposable
import io.github.hoford.siegeweave.sim.ArmyLaunched
import io.github.hoford.siegeweave.sim.CoreHit
import io.github.hoford.siegeweave.sim.FluxPaid
import io.github.hoford.siegeweave.sim.MatchEnded
import io.github.hoford.siegeweave.sim.OreTethered
import io.github.hoford.siegeweave.sim.Outcome
import io.github.hoford.siegeweave.sim.ShipLost
import io.github.hoford.siegeweave.sim.ShotFired
import io.github.hoford.siegeweave.sim.SimConfig
import io.github.hoford.siegeweave.sim.Simulation
import io.github.hoford.siegeweave.sim.StructureBuilt
import io.github.hoford.siegeweave.sim.StructureGone

/**
 * Plays the sound effects for what happened in a tick. Hundreds of shots can land in a second, so each sound
 * waits a little before it may play again.
 */
class SoundBoard : Disposable {
    var on: Boolean = true

    private class Clip(
        val sound: Sound,
        val volume: Float,
        val everyMillis: Long,
    ) {
        var last = 0L
    }

    private val clips = HashMap<String, Clip>()

    private fun play(
        name: String,
        volume: Float,
        everyMillis: Long,
    ) {
        val clip =
            clips.getOrPut(name) { Clip(Gdx.audio.newSound(Gdx.files.internal("sfx/$name.wav")), volume, everyMillis) }
        val now = System.currentTimeMillis()
        if (now - clip.last < clip.everyMillis) return
        clip.last = now
        val _ = clip.sound.play(clip.volume)
    }

    fun tick(
        sim: Simulation,
        seat: Int,
    ) {
        if (!on) return
        val team = SimConfig.teamOf(seat)
        for (e in sim.events) {
            when (e) {
                is ShotFired -> {
                    if (e.splash > 0) play("heavy", 0.25f, 160) else play("shot", 0.1f, 90)
                }

                is StructureBuilt -> {
                    if (e.team == team) play("build", 0.5f, 60)
                }

                is StructureGone -> {
                    play("boom", 0.6f, 120)
                }

                is ShipLost -> {
                    play("boom", 0.8f, 120)
                }

                is OreTethered -> {
                    if (e.seat == seat) play("grab", 0.5f, 60)
                }

                is FluxPaid -> {
                    if (e.team == team) play("paid", 0.45f, 60)
                }

                is ArmyLaunched -> {
                    if (e.team == team) play("launch", 0.6f, 200) else play("alarm", 0.45f, 2000)
                }

                is CoreHit -> {
                    play("core", 0.35f, 130)
                }

                is MatchEnded -> {
                    // Victory audio follows the skippable score timeline.
                    if ((e.outcome == Outcome.ALLIES_WON) != (team == 0)) play("lost", 0.8f, 0)
                }

                else -> {}
            }
        }
    }

    override fun dispose() {
        clips.values.forEach { it.sound.dispose() }
        clips.clear()
    }
}
