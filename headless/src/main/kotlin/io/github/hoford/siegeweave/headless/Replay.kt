package io.github.hoford.siegeweave.headless

import io.github.hoford.siegeweave.content.GameContent
import io.github.hoford.siegeweave.sim.Command
import io.github.hoford.siegeweave.sim.MatchSetup
import io.github.hoford.siegeweave.sim.MatchTrace
import io.github.hoford.siegeweave.sim.Simulation
import java.io.File
import java.util.zip.GZIPInputStream

/** Re-simulate recorded decisions, including rejected commands. No commander or live inputs. */
internal fun replay(
    content: GameContent,
    file: File,
): Simulation =
    GZIPInputStream(file.inputStream().buffered()).bufferedReader().use { reader ->
        val header = reader.readLine().split('\t')
        require(header[0] == "SW1" && header[2] == content.hash) { "Recording requires its original campaign content" }
        val setup =
            MatchSetup(
                content.catalog,
                content.mission(header[4].toInt()),
                content.difficulty(header[5]),
                header[3].toLong(),
                header[6].toInt(),
            )
        require(setup.players in 1..3)
        val sim = Simulation(setup)
        val pending = mutableListOf<Command>()

        fun advance(target: Int) {
            require(target in sim.tick..108000)
            while (sim.tick < target) {
                require(!sim.finished) { "Game ended before the recorded tick" }
                sim.step(pending)
                pending.clear()
            }
        }

        var ended = false
        reader.forEachLine { line ->
            require(!ended)
            val row = line.split('\t')
            when (row[0]) {
                "cmd" -> {
                    advance(row[1].toInt())
                    pending += MatchTrace.command(row)
                }

                "end" -> {
                    advance(row[1].toInt())
                    require(pending.isEmpty() && sim.outcome.name == row[2] && sim.stateHash() == row[3].toLong()) {
                        "Replay mismatch at tick ${sim.tick}"
                    }
                    ended = true
                }
            }
        }
        require(ended) { "Incomplete recording" }
        sim
    }
