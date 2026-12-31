package io.github.hoford.siegeweave.headless

import io.github.hoford.siegeweave.ai.AdaptiveStrategy
import io.github.hoford.siegeweave.ai.Playbook
import io.github.hoford.siegeweave.ai.Strategy
import io.github.hoford.siegeweave.ai.Tactics
import io.github.hoford.siegeweave.content.GameContent
import io.github.hoford.siegeweave.sim.Outcome
import io.github.hoford.siegeweave.sim.SimConfig
import java.util.stream.IntStream
import kotlin.random.Random

private val rush = Tactics(65, 165, 55, 40, 80)
private val bunker = Tactics(155, 75, 140, 160, 100)
private val air = Tactics(95, 140, 85, 70, 195)
private val siege = Tactics(105, 150, 175, 85, 60)

private data class Opponent(
    val name: String,
    val initial: Tactics,
    val later: Tactics = initial,
)

private val opponents =
    listOf(
        Opponent("standard", Tactics()),
        Opponent("rush", rush),
        Opponent("bunker", bunker),
        Opponent("air", air),
        Opponent("siege", siege),
        Opponent("rush-bunker", rush, bunker),
        Opponent("bunker-rush", bunker, rush),
        Opponent("air-siege", air, siege),
        Opponent("siege-air", siege, air),
    )

private data class Trial(
    val mission: Int,
    val difficulty: String,
    val pilots: Int,
    val seed: Long,
    val style: Opponent,
) {
    fun run(
        content: GameContent,
        book: Playbook?,
        fixed: Boolean,
    ): Int {
        val policy =
            when {
                book == null -> null
                fixed -> Strategy { _, _ -> book.opening }
                else -> AdaptiveStrategy(book)
            }
        val result =
            play(content, mission, difficulty, pilots, seed, paced = true, rival = policy, opponent = {
                Strategy { sim, _ ->
                    val switched = sim.tick >= (60 + seed % 61) * SimConfig.TICK_HZ
                    if (switched) style.later else style.initial
                }
            })
        return when (result.sim.outcome) {
            Outcome.RIVALS_WON -> 1
            Outcome.ALLIES_WON -> -1
            else -> 0
        }
    }
}

private fun mutate(
    base: Playbook,
    rng: Random,
): Playbook {
    fun shift(v: Int) = (v + rng.nextInt(-45, 46)).coerceIn(35, 190)

    fun change(t: Tactics) = Tactics(shift(t.guns), shift(t.factories), shift(t.wave), shift(t.walls), shift(t.air))
    return Playbook(change(base.opening), change(base.pressure), change(base.fortified))
}

internal fun train(
    content: GameContent,
    output: String?,
) {
    val rng = Random(52173)
    val neutral = Playbook(Tactics(), Tactics(), Tactics())
    var best = neutral

    fun trials(round: Int): List<Trial> {
        val count = content.missions.size * 3
        val lineup = List(count) { opponents[it % opponents.size] }.shuffled(Random(9000 + round))
        return List(count) { i ->
            val mission = i / 3
            val pilots = 1 + (mission + i % 3 + round) % 3
            Trial(mission + 1, content.difficulties[i % 3].id, pilots, 100000L + round * count + i, lineup[i])
        }
    }
    repeat(6) { round ->
        val cases = trials(round)
        val population =
            listOf(best, Playbook(rush, bunker, siege).let { if (round == 0) it else mutate(it, rng) }) +
                List(4) { mutate(best, rng) }
        val scores = IntArray(population.size * cases.size)
        IntStream.range(0, scores.size).parallel().forEach { i ->
            scores[i] = cases[i % cases.size].run(content, population[i / cases.size], false)
        }
        val totals = scores.toList().chunked(cases.size).map { it.sum() }
        best = population[totals.indices.maxBy { totals[it] }]
        println("round=${round + 1} games=${scores.size} netWins=$totals best=$best")
    }
    if (output != null) saveBook(best, output)
    // Fresh seeds, same seats, maps and opponents for each policy.
    val test = (100..105).flatMap { trials(it) }
    val rows = Array(test.size) { IntArray(3) }
    IntStream.range(0, test.size).parallel().forEach { i ->
        rows[i][0] = test[i].run(content, null, false)
        rows[i][1] = test[i].run(content, best, true)
        rows[i][2] = test[i].run(content, best, false)
    }
    println("mission,difficulty,pilots,seed,opponent,baseline,openingOnly,adaptive")
    test.forEachIndexed { i, t ->
        println("${t.mission},${t.difficulty},${t.pilots},${t.seed},${t.style.name},${rows[i].joinToString(",")}")
    }
}

internal fun saveBook(
    book: Playbook,
    path: String,
) {
    java.io.File(path).writeText(
        listOf(book.opening, book.pressure, book.fortified).joinToString("\n", postfix = "\n") {
            listOf(it.guns, it.factories, it.wave, it.walls, it.air).joinToString(",")
        },
    )
}

internal fun loadBook(path: String): Playbook {
    val rows =
        java.io
            .File(path)
            .readLines()
            .filter { it.isNotBlank() && !it.startsWith("#") }
    require(rows.size == 3) { "Expected opening, pressure and fortified rows" }
    val tactics =
        rows.map { row ->
            val values = row.split(',').map { it.trim().toInt() }
            require(values.size == 5)
            Tactics(values[0], values[1], values[2], values[3], values[4])
        }
    return Playbook(tactics[0], tactics[1], tactics[2])
}

/** New sequences with two changes of plan. Co-op pilots start in different roles. */
internal fun challenge(
    content: GameContent,
    book: Playbook,
) {
    val scripts = listOf(listOf(rush, air, bunker), listOf(bunker, siege, rush), listOf(siege, rush, air))
    val count = content.missions.size * 3 * 3
    val rows = arrayOfNulls<String>(count)
    IntStream.range(0, count).parallel().forEach { i ->
        val mission = 1 + i / 9
        val pilots = 1 + i % 3
        val difficulty = content.difficulties[i / 3 % 3].id
        val script = scripts[(mission + pilots + i / 3) % scripts.size]
        val seed = 300000L + i
        val results =
            listOf(null, Strategy { _, _ -> book.opening }, AdaptiveStrategy(book)).map { policy ->
                val sim =
                    play(content, mission, difficulty, pilots, seed, paced = true, rival = policy, opponent = { seat ->
                        val role = if (seat == SimConfig.THIRD_SEAT) 2 else seat
                        Strategy { state, _ ->
                            val phase = minOf(2, state.tick / (45 * SimConfig.TICK_HZ))
                            script[(phase + role) % script.size]
                        }
                    }).sim
                "${sim.outcome},${sim.tick}"
            }
        rows[i] = "$mission,$difficulty,$pilots,$seed,${results.joinToString(",")}"
    }
    println("mission,difficulty,pilots,seed,baseline,ticks0,openingOnly,ticks1,adaptive,ticks2")
    rows.forEach(::println)
}
