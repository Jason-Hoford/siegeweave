package io.github.hoford.siegeweave.headless

import io.github.hoford.siegeweave.ai.AdaptiveStrategy
import io.github.hoford.siegeweave.ai.MemoryBook
import io.github.hoford.siegeweave.ai.StrategicMemory
import io.github.hoford.siegeweave.ai.Strategy
import io.github.hoford.siegeweave.ai.Tactics
import io.github.hoford.siegeweave.content.GameContent
import io.github.hoford.siegeweave.sim.Outcome
import io.github.hoford.siegeweave.sim.SimConfig
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.stream.IntStream
import kotlin.random.Random

private val styles =
    listOf(
        Tactics(65, 165, 55, 40, 80),
        Tactics(155, 75, 140, 160, 100),
        Tactics(95, 140, 85, 70, 195),
        Tactics(105, 150, 175, 85, 60),
        Tactics(180, 110, 65, 45, 50),
        Tactics(60, 190, 155, 45, 170),
    )

private fun MemoryBook.rows() = listOf(opening, pressure, fortified, stalled, breakthrough)

internal fun MemoryBook.encodeWeights() =
    (
        rows().flatMap {
            listOf(it.guns, it.factories, it.wave, it.walls, it.air)
        } + listOf(recallSeconds, threat)
    ).joinToString(",")

internal fun decodeWeights(line: String): MemoryBook {
    val v = line.split(",").map { it.toInt() }
    require(v.size == 27)

    fun row(i: Int) = Tactics(v[i], v[i + 1], v[i + 2], v[i + 3], v[i + 4])
    return MemoryBook(row(0), row(5), row(10), row(15), row(20), v[25], v[26])
}

private fun mutate(
    parent: MemoryBook,
    rng: Random,
    spread: Int,
): MemoryBook {
    fun adjust(n: Int) = (n + rng.nextInt(-spread, spread + 1)).coerceIn(30, 200)
    val focus = rng.nextInt(5)
    val rows =
        parent.rows().mapIndexed { i, t ->
            if (focus != i && rng.nextBoolean()) {
                t
            } else {
                Tactics(adjust(t.guns), adjust(t.factories), adjust(t.wave), adjust(t.walls), adjust(t.air))
            }
        }
    return MemoryBook(
        rows[0],
        rows[1],
        rows[2],
        rows[3],
        rows[4],
        (parent.recallSeconds + rng.nextInt(-10, 11)).coerceIn(8, 60),
        (parent.threat + rng.nextInt(-2, 3)).coerceIn(2, 12),
    )
}

private data class Scenario(
    val mission: Int,
    val difficulty: String,
    val pilots: Int,
    val seed: Long,
    val novel: Boolean,
) {
    fun run(
        content: GameContent,
        policy: Strategy?,
    ): String {
        val changes = IntArray(SimConfig.SEATS)
        val result =
            play(content, mission, difficulty, pilots, seed, paced = true, rival = policy, opponent = { seat ->
                val rng = Random(seed * 37 + seat)
                // Independent phase lengths and tactics per seat. Held-out opponents use new weights and rhythms.
                val options =
                    if (!novel) {
                        styles
                    } else {
                        listOf(
                            Tactics(110, 185, 37, 130, 125),
                            Tactics(175, 90, 190, 60, 165),
                            Tactics(52, 132, 107, 150, 55),
                            Tactics(140, 165, 105, 175, 190),
                        )
                    }
                var current = rng.nextInt(options.size)
                var next = rng.nextInt(20, 36) * SimConfig.TICK_HZ
                Strategy { sim, _ ->
                    if (sim.tick >= next) {
                        current = (current + rng.nextInt(1, options.size)) % options.size
                        changes[seat]++
                        val seconds =
                            if (novel) {
                                if (changes[seat] % 2 == 1) 16 else 65
                            } else {
                                rng.nextInt(25, 51)
                            }
                        next += seconds * SimConfig.TICK_HZ
                    }
                    options[current]
                }
            })
        val sim = result.sim
        val score =
            when (sim.outcome) {
                Outcome.RIVALS_WON -> 1
                Outcome.ALLIES_WON -> -1
                else -> 0
            }
        val switches = changes.indices.filter { it != SimConfig.RIVAL_SEAT && sim.seated(it) }.minOf { changes[it] }
        return "$score,${sim.tick},$switches,${(policy as? StrategicMemory)?.changes ?: 0}"
    }
}

private fun File.atomicWrite(body: String) {
    val pending = File(parentFile, "$name.tmp")
    pending.writeText(body)
    Files.move(pending.toPath(), toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
}

internal fun memoryExperiment(
    content: GameContent,
    dir: File,
) {
    dir.mkdirs()
    val original = File("docs/ai/playbook.csv")
    val old = loadBook(original.path)
    val signature = "v1\n${content.hash}\n${original.readText()}"
    val manifest = File(dir, "manifest.txt")
    if (!manifest.exists()) manifest.atomicWrite(signature)
    require(manifest.readText() == signature)
    val initial = MemoryBook(old.opening, old.pressure, old.fortified, styles[3], styles[0], 24, 4)
    var best = initial
    val grid =
        content.missions.flatMap { m ->
            content.difficulties.flatMap { d -> (1..3).map { Triple(m.number, d.id, it) } }
        }

    fun batch(
        round: Int,
        n: Int,
        novel: Boolean,
    ): List<Scenario> {
        val order = grid.shuffled(Random(7391 + round))
        return List(n) { i ->
            val (m, d, p) = order[i % order.size]
            Scenario(m, d, p, 700000L + round * 1000 + i, novel)
        }
    }

    fun evaluate(
        name: String,
        cases: List<Scenario>,
        policies: List<() -> Strategy?>,
    ): List<Int> {
        val file = File(dir, "$name.csv")
        if (!file.exists()) {
            val rows = arrayOfNulls<String>(cases.size * policies.size)
            IntStream.range(0, rows.size).parallel().forEach { i ->
                val c = cases[i / policies.size]
                val j = i % policies.size
                rows[i] = "${c.seed},${c.mission},${c.difficulty},${c.pilots},$j,${c.run(content,policies[j]())}"
            }
            file.atomicWrite(
                "seed,mission,difficulty,pilots,policy,score,ticks,minSwitches,responses\n" +
                    rows.joinToString("\n", postfix = "\n"),
            )
        }
        val totals = IntArray(policies.size)
        val data = file.readLines().drop(1)
        check(data.size == cases.size * policies.size)
        for (row in data) {
            val fields = row.split(',')
            totals[fields[4].toInt()] += fields[5].toInt()
        }
        return totals.toList()
    }
    repeat(50) { round ->
        val rng = Random(22500 + round)
        val candidates =
            listOf(
                best,
                mutate(best, rng, 12),
                mutate(best, rng, 25),
                mutate(best, rng, 48),
                mutate(if (round % 2 == 0) initial else best, rng, 68),
            )
        val name = "generation-${round.toString().padStart(2,'0')}"
        val weights = File(dir, "$name.weights")
        val rows = candidates.joinToString("\n") { it.encodeWeights() }
        if (!weights.exists()) weights.atomicWrite(rows)
        check(weights.readText() == rows)
        val scores = evaluate(name, batch(round, 200, false), candidates.map { b -> { StrategicMemory(b) } })
        best = candidates[scores.indices.maxBy { scores[it] }]
        File(dir, "winner.csv").atomicWrite(best.encodeWeights() + "\n")
        println("games=${(round + 1) * 1000} scores=$scores winner=${best.encodeWeights()}")
    }
    val policies =
        listOf<() -> Strategy?>({
            null
        }, { AdaptiveStrategy(old) }, { StrategicMemory(best, false) }, { StrategicMemory(best) })
    for (novel in listOf(false, true)) {
        val name = if (novel) "novel" else "fresh"
        val cases = (0..2).flatMap { batch((if (novel) 200 else 100) + it, grid.size, novel) }
        println("$name netWins=" + evaluate(name, cases, policies))
    }
}
