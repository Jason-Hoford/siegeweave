package io.github.hoford.siegeweave.headless

import io.github.hoford.siegeweave.ai.Commander
import io.github.hoford.siegeweave.content.ContentLoader
import io.github.hoford.siegeweave.content.GameContent
import io.github.hoford.siegeweave.sim.CommandRejected
import io.github.hoford.siegeweave.sim.MatchSetup
import io.github.hoford.siegeweave.sim.Outcome
import io.github.hoford.siegeweave.sim.RivalProfile
import io.github.hoford.siegeweave.sim.SimConfig
import io.github.hoford.siegeweave.sim.Simulation

/** The stand-in player: a steady all-rounder at the Normal difficulty's pace. */
val STAND_IN: RivalProfile = RivalProfile("Stand-in", 1000, 1000, 1000)

/** One finished (or timed out) match. */
class Result(
    val sim: Simulation,
    val hash: Long,
    val peakUnits: Int,
    val rejected: Map<String, Int>,
)

/** Plays a match with bots in every seat. */
fun play(
    content: GameContent,
    mission: Int,
    difficulty: String,
    players: Int,
    seed: Long,
    maxTicks: Int = 30 * 60 * SimConfig.TICK_HZ,
): Result {
    val def = content.mission(mission)
    val sim = Simulation(MatchSetup(content.catalog, def, content.difficulty(difficulty), seed, players))
    val bots =
        List(players) { Commander(it, content.difficulty("normal"), STAND_IN) } +
            Commander(SimConfig.RIVAL_SEAT, content.difficulty(difficulty), def.rival)
    var peak = 0
    val rejected = sortedMapOf<String, Int>()
    while (!sim.finished && sim.tick < maxTicks) {
        sim.step(bots.flatMap { it.decide(sim).toList() })
        peak = maxOf(peak, sim.units.count)
        for (e in sim.events) {
            if (e is CommandRejected) rejected.merge("${e.command::class.simpleName}:${e.reason}", 1, Int::plus)
        }
    }
    return Result(sim, sim.stateHash(), peak, rejected)
}

/**
 * Plays matches without graphics.
 *
 * `--mission N` `--difficulty easy|normal|hard` `--players 1|2` `--seeds N` `--detail` `--bench`
 */
fun main(args: Array<String>) {
    fun option(name: String): String? = args.indexOf("--$name").takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }
    val content = ContentLoader.load()
    println("content ${content.hash.take(12)}, ${content.missions.size} missions")
    val missions = option("mission")?.let { listOf(it.toInt()) } ?: content.missions.map { it.number }
    val difficulties = option("difficulty")?.let { listOf(it) } ?: content.difficulties.map { it.id }
    val players = option("players")?.toInt() ?: 1
    val seeds = option("seeds")?.toInt() ?: 4
    val started = System.nanoTime()
    var ticks = 0L
    for (m in missions) {
        for (d in difficulties) {
            val results = (1..seeds).map { play(content, m, d, players, it.toLong()) }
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
