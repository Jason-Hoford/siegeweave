package io.github.hoford.siegeweave.app

import io.github.hoford.siegeweave.sim.Command
import io.github.hoford.siegeweave.sim.MatchTrace
import io.github.hoford.siegeweave.sim.SimConfig
import io.github.hoford.siegeweave.sim.Simulation
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.Executors
import java.util.zip.GZIPOutputStream

/** One file per match. A single worker keeps checkpoints in order and off the render thread. */
internal class MatchRecorder(
    private val sim: Simulation,
    private val trace: MatchTrace,
    private val file: File,
    private val failed: (Exception) -> Unit,
) {
    private var savedTick = -1

    fun record(commands: List<Command>) {
        trace.record(commands)
        if (sim.finished || sim.tick == 1 || sim.tick % (30 * SimConfig.TICK_HZ) == 0) checkpoint()
    }

    fun checkpoint() {
        if (savedTick == sim.tick || sim.tick == 0) return
        savedTick = sim.tick
        val text = trace.snapshot()
        writer.execute {
            try {
                write(file, text)
            } catch (e: IOException) {
                failed(e)
            } catch (e: SecurityException) {
                failed(e)
            }
        }
    }

    companion object {
        private val writer = Executors.newSingleThreadExecutor { Thread(it, "match-writer").apply { isDaemon = true } }

        internal fun write(
            file: File,
            text: String,
        ) {
            file.parentFile?.mkdirs()
            val pending = File(file.path + ".part")
            pending.outputStream().buffered().use { stream ->
                GZIPOutputStream(stream).bufferedWriter().use { it.write(text) }
            }
            Files.move(
                pending.toPath(),
                file.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
    }
}
