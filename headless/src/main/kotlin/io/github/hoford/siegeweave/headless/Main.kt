package io.github.hoford.siegeweave.headless

import io.github.hoford.siegeweave.ai.AdaptiveStrategy
import io.github.hoford.siegeweave.ai.Commander
import io.github.hoford.siegeweave.ai.StrategicMemory
import io.github.hoford.siegeweave.ai.Strategy
import io.github.hoford.siegeweave.content.ContentLoader
import io.github.hoford.siegeweave.content.GameContent
import io.github.hoford.siegeweave.sim.Activate
import io.github.hoford.siegeweave.sim.CommandRejected
import io.github.hoford.siegeweave.sim.CommandSchedule
import io.github.hoford.siegeweave.sim.DifficultyDef
import io.github.hoford.siegeweave.sim.MatchSetup
import io.github.hoford.siegeweave.sim.MatchTrace
import io.github.hoford.siegeweave.sim.Outcome
import io.github.hoford.siegeweave.sim.Power
import io.github.hoford.siegeweave.sim.PowerUsed
import io.github.hoford.siegeweave.sim.RivalProfile
import io.github.hoford.siegeweave.sim.SimConfig
import io.github.hoford.siegeweave.sim.Simulation
import java.io.File
import java.util.stream.IntStream
import java.util.zip.GZIPOutputStream
import kotlin.random.Random

/** The stand-in player: a steady all-rounder at the Normal difficulty's pace. */
val STAND_IN: RivalProfile = RivalProfile("Stand-in", 1000, 1000, 1000)

/** Keep tactical skill, but allow time to read the map, steer and use the build and army menus. */
private fun pacedPlayer(
    seat: Int,
    seed: Long,
    strategy: Strategy?,
): Commander {
    val variation = Random(seed * 31 + seat)
    // Keep this benchmark independent of the difficulty being tuned.
    val skill =
        DifficultyDef(
            id = "paced",
            name = "Paced",
            decisionTicks = variation.nextInt(75, 121),
            incomeMilli = 1000,
            coopIncomeMilli = 1000,
            attackStrength = 40,
            maxStructures = 45,
            plansMazes = true,
        )
    return Commander(
        seat,
        skill,
        STAND_IN,
        steerTicks = variation.nextInt(7, 10),
        startTick = variation.nextInt(60, 151),
        strategy = strategy,
    )
}

/** One finished (or timed out) match. */
class Result(
    val sim: Simulation,
    val hash: Long,
    val peakUnits: Int,
    val rejected: Map<String, Int>,
    val casts: Array<IntArray>,
)

/** Plays a match with bots in every seat. */
fun play(
    content: GameContent,
    mission: Int,
    difficulty: String,
    players: Int,
    seed: Long,
    maxTicks: Int = 30 * 60 * SimConfig.TICK_HZ,
    paced: Boolean = false,
    powers: Boolean = true,
    rival: Strategy? = StrategicMemory(),
    opponent: ((Int) -> Strategy)? = null,
    recording: File? = null,
): Result {
    val def = content.mission(mission)
    val sim = Simulation(MatchSetup(content.catalog, def, content.difficulty(difficulty), seed, players))
    val trace = recording?.let { MatchTrace(sim, "headless", content.hash, true) }
    val bots =
        List(players) { index ->
            val seat = if (index == 2) SimConfig.THIRD_SEAT else index
            if (paced) {
                pacedPlayer(
                    seat,
                    seed,
                    opponent?.invoke(seat),
                )
            } else {
                Commander(seat, content.difficulty("normal"), STAND_IN)
            }
        } +
            Commander(SimConfig.RIVAL_SEAT, content.difficulty(difficulty), def.rival, strategy = rival)
    // Lockstep queues all pilots' orders, including the host-controlled rival.
    val delay = if (paced && players > 1) SimConfig.COMMAND_DELAY_TICKS else 0
    val schedule = CommandSchedule()
    var peak = 0
    val casts = Array(SimConfig.TEAMS) { IntArray(Power.entries.size) }
    val rejected = sortedMapOf<String, Int>()
    while (!sim.finished && sim.tick < maxTicks) {
        for (bot in bots) {
            for (command in bot.decide(sim)) {
                if (powers || command !is Activate) schedule.add(sim.tick + delay, command)
            }
        }
        val commands = schedule.take(sim.tick)
        sim.step(commands)
        trace?.record(commands)
        peak = maxOf(peak, sim.units.count)
        for (e in sim.events) {
            if (e is PowerUsed) casts[SimConfig.teamOf(e.seat)][e.power.ordinal]++
            if (e is CommandRejected) rejected.merge("${e.command::class.simpleName}:${e.reason}", 1, Int::plus)
        }
    }
    if (recording != null && trace != null) {
        GZIPOutputStream(recording.outputStream()).bufferedWriter().use { it.write(trace.snapshot()) }
    }
    return Result(sim, sim.stateHash(), peak, rejected, casts)
}

/**
 * Plays matches without graphics.
 *
 * `--mission N` `--difficulty easy|normal|hard` `--players 1|2|3` `--seeds N` `--detail` `--bench` `--paced`
 *
 * `--balance --seeds N --first-seed S` runs the entire campaign with paced allies in all three modes.
 */
fun main(args: Array<String>) {
    fun option(name: String): String? = args.indexOf("--$name").takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }
    val content = ContentLoader.load()
    println("content ${content.hash.take(12)}, ${content.missions.size} missions")
    option("replay")?.let {
        val sim = replay(content, File(it))
        println("Verified mission ${sim.mission.number}, ${sim.setup.players} pilots, tick ${sim.tick}, ${sim.outcome}")
        return
    }
    option("memory-train")?.let { return memoryExperiment(content, File(it)) }
    if ("--train" in args) return train(content, option("save"))
    val book = option("playbook")?.let { loadBook(it) }
    val memory = option("memory")?.let { decodeWeights(File(it).readText().trim()) }
    require(memory == null || book == null) { "Choose --memory or --playbook" }
    val rivalFactory: () -> Strategy? = {
        when {
            memory != null -> StrategicMemory(memory)
            book != null -> AdaptiveStrategy(book)
            "--baseline" in args -> null
            else -> StrategicMemory()
        }
    }
    if ("--challenge" in args) return challenge(content, requireNotNull(book) { "Supply --playbook FILE" })
    val seeds = option("seeds")?.toInt() ?: 4
    require(seeds > 0)
    val first = option("first-seed")?.toLong() ?: 1L
    val difficulties = option("difficulty")?.let { listOf(content.difficulty(it)) } ?: content.difficulties
    val teamSize = option("players")?.toInt()
    require(teamSize == null || teamSize in 1..3) { "Choose 1, 2 or 3 players" }
    if ("--balance" in args) {
        balance(content, difficulties, first, seeds, teamSize, "--no-powers" !in args, rivalFactory)
        return
    }
    val missions = option("mission")?.let { listOf(it.toInt()) } ?: content.missions.map { it.number }
    val players = teamSize ?: 1
    val recording = option("record")?.let(::File)
    require(recording == null || (missions.size == 1 && difficulties.size == 1 && seeds == 1 && !recording.exists())) {
        "Choose one mission, one difficulty, --seeds 1 and a new --record path"
    }
    val started = System.nanoTime()
    var ticks = 0L
    for (m in missions) {
        for (difficulty in difficulties) {
            val d = difficulty.id
            val results =
                List(seeds) {
                    play(
                        content,
                        m,
                        d,
                        players,
                        first + it,
                        recording = recording,
                        paced = "--paced" in args,
                        rival = rivalFactory(),
                        powers =
                            "--no-powers" !in args,
                    )
                }
            ticks += results.sumOf { it.sim.tick.toLong() }
            val wins = results.count { it.sim.outcome == Outcome.ALLIES_WON }
            val open = results.count { !it.sim.finished }
            val minutes = results.map { it.sim.tick / 60.0 / SimConfig.TICK_HZ }
            println(
                "mission %d %-6s won %d of %d%s  minutes %s  peak units %d".format(
                    m,
                    d,
                    wins,
                    seeds,
                    if (open > 0) " ($open unfinished)" else "",
                    minutes.joinToString(" ") { "%.1f".format(it) },
                    results.maxOf { it.peakUnits },
                ),
            )
            if ("--detail" in args) results.forEach(::detail)
        }
    }
    val seconds = (System.nanoTime() - started) / 1e9
    if ("--bench" in args) println("%,d ticks in %.2f s: %,.0f a second".format(ticks, seconds, ticks / seconds))
}

private fun detail(r: Result) {
    val sim = r.sim
    for (team in r.casts.indices) {
        println("  team $team powers " + Power.entries.joinToString { "${it.name}=${r.casts[team][it.ordinal]}" })
    }
    println("  seed ${sim.setup.seed}: ${sim.outcome}, hash %016x, rejected ${r.rejected}".format(r.hash))
    for (team in 0 until SimConfig.TEAMS) {
        val s = sim.stats[team]
        val standing =
            sim.structures
                .filter { it.team == team }
                .groupingBy { it.def.id }
                .eachCount()
        println(
            "    ${"AB"[team]} core ${sim.coreHp(
                team,
            ) / 1000} flux ${sim.flux(team)} mined ${s.fluxMined} built ${s.built} " +
                "lost ${s.structuresLost} launched ${s.launched} kills ${s.kills} ships ${s.shipsLost} $standing",
        )
    }
}

/** Independent matches run in parallel. Retain only the outcomes so large samples fit in memory. */
private fun balance(
    content: GameContent,
    difficulties: List<DifficultyDef>,
    first: Long,
    seeds: Int,
    teamSize: Int?,
    powers: Boolean,
    rivalFactory: () -> Strategy?,
) {
    println("Paced allies, seeds $first through ${first + seeds - 1}, powers=$powers")
    for (players in 1..3) {
        if (teamSize != null && teamSize != players) continue
        for (difficulty in difficulties) {
            val uses =
                Array(SimConfig.TEAMS) {
                    java.util.concurrent.atomic
                        .AtomicIntegerArray(Power.entries.size)
                }
            val outcomes =
                IntStream
                    .range(0, content.missions.size * seeds)
                    .parallel()
                    .map { index ->
                        val mission = content.missions[index % content.missions.size]
                        val seed = first + index / content.missions.size
                        val result =
                            play(
                                content,
                                mission.number,
                                difficulty.id,
                                players,
                                seed,
                                paced = true,
                                powers = powers,
                                rival = rivalFactory(),
                            )
                        for (team in uses.indices) {
                            for (power in Power.entries) {
                                uses[team].addAndGet(power.ordinal, result.casts[team][power.ordinal])
                            }
                        }
                        val sim = result.sim
                        when {
                            sim.outcome == Outcome.ALLIES_WON -> 1
                            sim.finished -> 0
                            else -> -1
                        }
                    }.toArray()
            if (powers) {
                println(
                    "  casts (allies/rival) " +
                        Power.entries.joinToString { "${it.name}=${uses[0][it.ordinal]}/${uses[1][it.ordinal]}" },
                )
            }
            val wins = IntArray(content.missions.size)
            for (i in outcomes.indices) if (outcomes[i] == 1) wins[i % wins.size]++
            println(
                "%dp %-6s wins by mission [%s] total %d/%d (%.1f%%), unfinished %d".format(
                    players,
                    difficulty.id,
                    wins.joinToString(),
                    wins.sum(),
                    outcomes.size,
                    100.0 * wins.sum() / outcomes.size,
                    outcomes.count { it < 0 },
                ),
            )
        }
    }
}
