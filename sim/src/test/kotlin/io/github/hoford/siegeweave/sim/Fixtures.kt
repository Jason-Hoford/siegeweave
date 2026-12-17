package io.github.hoford.siegeweave.sim

import io.github.hoford.siegeweave.content.ContentLoader
import kotlin.test.assertTrue

internal val CONTENT = ContentLoader.load()
internal val CATALOG = CONTENT.catalog
internal val REFINERY = CATALOG.structure("refinery")
internal val FABRICATOR = CATALOG.structure("fabricator")
internal val SENTINEL = CATALOG.structure("sentinel")
internal val BARRIER = CATALOG.structure("barrier")
internal val INTERCEPTOR = CATALOG.structure("interceptor")
internal val SKIMMER = CATALOG.unit("skimmer")
internal val WISP = CATALOG.unit("wisp")
internal val BREAKER = CATALOG.unit("breaker")

/** A corridor five tiles wide, so walls are easy to reason about. Allied core on the left. */
internal val CORRIDOR =
    listOf(
        "########################",
        "#......................#",
        "#...........*..........#",
        "#.AA................BB.#",
        "#.AA....*......*....BB.#",
        "#......................#",
        "########################",
    )

internal val BRIDGES =
    listOf(
        "########################",
        "#..........11..........#",
        "#.......*..==...*......#",
        "#.AA......R==R......BB.#",
        "#.AA.......==.......BB.#",
        "#..........22..........#",
        "########################",
    )

internal fun match(
    rows: List<String> = CORRIDOR,
    flux: Int = 5000,
    players: Int = 1,
    seed: Long = 1,
    start: List<StartStructure> = emptyList(),
    oreEvery: Int = 100_000,
): Simulation {
    val mission =
        MissionDef(
            1,
            "Test",
            emptyList(),
            BattleMap.parse(rows),
            BooleanArray(CATALOG.structures.size) { true },
            BooleanArray(CATALOG.units.size) { true },
            flux,
            oreEvery,
            6,
            start,
            RivalProfile("Test", 1000, 1000, 1000),
        )
    return Simulation(MatchSetup(CATALOG, mission, CONTENT.difficulty("normal"), seed, players))
}

internal fun start(
    type: Int,
    team: Int,
    x: Int,
    y: Int,
    product: Int = -1,
    tier: Int = 0,
) = StartStructure(type, team, x, y, tier, product)

internal fun Simulation.run(ticks: Int) = repeat(ticks) { step() }

/** Gives one command and returns why it was turned down, or null. */
internal fun Simulation.order(c: Command): Reject? {
    step(listOf(c))
    return events.filterIsInstance<CommandRejected>().firstOrNull { it.command == c }?.reason
}

/** Flies [seat] to within [near] of tile ([x], [y]). */
internal fun Simulation.flyTo(
    seat: Int,
    x: Int,
    y: Int,
    near: Int = Fx.HALF,
) {
    val ship = ships[seat]
    var ticks = 0
    while (Fx.dist(Fx.center(x) - ship.x, Fx.center(y) - ship.y) > near) {
        val dx = Fx.center(x) - ship.x
        val dy = Fx.center(y) - ship.y
        val d = Fx.dist(dx, dy)
        step(
            listOf(
                Move(seat, (dx.toLong() * Move.MAX / d).toInt(), (dy.toLong() * Move.MAX / d).toInt()),
            ),
        )
        assertTrue(++ticks < 2000, "never got to $x,$y")
    }
    step(listOf(Move(seat, 0, 0)))
}
