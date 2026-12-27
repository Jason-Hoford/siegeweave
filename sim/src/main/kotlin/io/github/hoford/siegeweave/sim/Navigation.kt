package io.github.hoford.siegeweave.sim

/**
 * Where ground units can go. For each team a reverse breadth-first field gives every cell's distance in steps to
 * the rival core's ingress; all of a team's units share it. A second field per team, for breakers, also goes
 * through enemy structures at [RulesDef.breachCost] a piece.
 *
 * The fields are worked out from the map and the structures, so they are never saved.
 */
class Navigation(
    private val map: BattleMap,
    private val breachCost: Int,
) {
    /** For each cell, the team whose structure stands there plus one, or 0. */
    val occupied = IntArray(map.cells)

    /** Bridge group that is up: 0 or 1. */
    var bridgeUp: Int = 0
    var lavaOpen = false

    /** `distance[team][cell]`: steps to that team's goal, or [UNREACHABLE]. */
    val distance = Array(SimConfig.TEAMS) { IntArray(map.cells) }
    val breach = Array(SimConfig.TEAMS) { IntArray(map.cells) }

    private val trial = IntArray(map.cells)
    private val queue = IntArray(map.cells)
    private val buckets = Array(breachCost + 2) { IntArray(map.cells * 4) }
    private val bucketSize = IntArray(breachCost + 2)

    fun open(cell: Int): Boolean = occupied[cell] == 0 && map.walkable(cell, bridgeUp, lavaOpen)

    /** Works every field out again. */
    fun rebuild() {
        for (team in 0 until SimConfig.TEAMS) {
            flood(distance[team], map.ingress[1 - team], NONE, bridgeUp)
            floodBreach(team)
        }
    }

    /** Steps from each cell to the nearest of [goals], with [extra] counted as blocked. */
    private fun flood(
        out: IntArray,
        goals: IntArray,
        extra: Int,
        up: Int,
        cool: Boolean = lavaOpen,
    ) {
        out.fill(UNREACHABLE)
        var head = 0
        var tail = 0
        for (g in goals) {
            if (g == extra || occupied[g] != 0) continue
            out[g] = 0
            queue[tail++] = g
        }
        while (head < tail) {
            val cell = queue[head++]
            val exit = map.exit[cell]
            if (exit >= 0 && exit != extra && out[exit] == UNREACHABLE) {
                out[exit] = out[cell] + 1
                queue[tail++] = exit
            }
            val x = cell % map.width
            val y = cell / map.width
            for (d in 0 until 4) {
                val nx = x + BattleMap.DX[d]
                val ny = y + BattleMap.DY[d]
                if (!map.inside(nx, ny)) continue
                val next = map.cell(nx, ny)
                if (out[next] != UNREACHABLE || next == extra || occupied[next] != 0) continue
                if (!map.walkable(next, up, cool)) continue
                out[next] = out[cell] + 1
                queue[tail++] = next
            }
        }
    }

    /** Dijkstra with a ring of buckets: the two step costs are small whole numbers. */
    private fun floodBreach(team: Int) {
        val out = breach[team]
        out.fill(UNREACHABLE)
        bucketSize.fill(0)
        var waiting = 0
        for (g in map.ingress[1 - team]) {
            if (occupied[g] != 0) continue
            out[g] = 0
            buckets[0][bucketSize[0]++] = g
            waiting++
        }
        var cost = 0
        while (waiting > 0) {
            val ring = cost % buckets.size
            while (bucketSize[ring] > 0) {
                val cell = buckets[ring][--bucketSize[ring]]
                waiting--
                if (out[cell] != cost) continue
                // Leaving this cell towards the goal costs more if a structure has to be smashed to stand in it.
                val step = if (occupied[cell] == 0) 1 else breachCost + 1
                val exit = map.exit[cell]
                if (exit >= 0 && out[exit] > cost + 1) {
                    out[exit] = cost + 1
                    val to = (cost + 1) % buckets.size
                    buckets[to][bucketSize[to]++] = exit
                    waiting++
                }
                for (d in 0 until 4) {
                    val nx = cell % map.width + BattleMap.DX[d]
                    val ny = cell / map.width + BattleMap.DY[d]
                    if (!map.inside(nx, ny)) continue
                    val next = map.cell(nx, ny)
                    if (occupied[next] == team + 1 || !map.walkable(next, bridgeUp, lavaOpen)) continue
                    if (out[next] <= cost + step) continue
                    out[next] = cost + step
                    val to = (cost + step) % buckets.size
                    buckets[to][bucketSize[to]++] = next
                    waiting++
                }
            }
            cost++
        }
    }

    /**
     * Whether both cores would still be joined by a ground route, and every cell for which [mustReach] is set
     * still on it, with cell [extra] blocked and bridge group [up] raised.
     */
    fun stillConnected(
        extra: Int,
        up: Int,
        mustReach: BooleanArray,
    ): Boolean {
        // Never allow a build that would cut the permanent route when the shortcut melts.
        flood(trial, map.ingress[SimConfig.RIVALS], extra, up, cool = false)
        if (map.ingress[SimConfig.ALLIES].none { trial[it] != UNREACHABLE }) return false
        // Both fields cover the same connected piece of ground, so one flood answers for both teams.
        for (cell in 0 until map.cells) {
            if (mustReach[cell] && trial[cell] == UNREACHABLE &&
                map.tile(cell) != Tile.LAVA
            ) {
                return false
            }
        }
        return true
    }

    /** Steps from [team]'s core to its goal now, or with [extra] blocked; [UNREACHABLE] if there is no way. */
    fun routeLength(
        team: Int,
        extra: Int = NONE,
    ): Int {
        flood(trial, map.ingress[1 - team], extra, bridgeUp)
        return map.ingress[team].minOf { trial[it] }
    }

    /**
     * Writes the way a [team] unit would take from its core, with [extra] blocked, into [out] as cells. Returns
     * how many, 0 if there is no way.
     */
    fun route(
        team: Int,
        extra: Int,
        out: IntArray,
    ): Int {
        if (routeLength(team, extra) == UNREACHABLE) return 0
        var cell = map.ingress[team].minBy { trial[it] }
        var count = 0
        while (count < out.size) {
            out[count++] = cell
            if (trial[cell] == 0) break
            cell = descend(trial, cell, 0)
        }
        return count
    }

    /** The neighbour of [cell] nearest the goal in [field]; [lean] varies which of several equal ones. */
    fun descend(
        field: IntArray,
        cell: Int,
        lean: Int,
    ): Int {
        val x = cell % map.width
        val y = cell / map.width
        var best = cell
        var bestDistance = field[cell]
        for (k in 0 until 4) {
            val d = (k + lean) and 3
            val nx = x + BattleMap.DX[d]
            val ny = y + BattleMap.DY[d]
            if (!map.inside(nx, ny)) continue
            val next = map.cell(nx, ny)
            if (field[next] < bestDistance) {
                best = next
                bestDistance = field[next]
            }
        }
        val exit = map.exit[cell]
        return if (exit >= 0 && field[exit] < bestDistance) exit else best
    }

    companion object {
        const val UNREACHABLE: Int = 1 shl 28

        /** "No cell", for the `extra` parameters. */
        const val NONE: Int = -1
    }
}
