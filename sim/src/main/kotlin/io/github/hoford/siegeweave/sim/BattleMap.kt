package io.github.hoford.siegeweave.sim

enum class Tile {
    /** Open ground: walk and build. */
    OPEN,

    /** Roadway: walk, but no building. */
    ROAD,

    /** Cliffs. Ground units and structures keep off; ships fly over. */
    ROCK,

    /** Minerals land here. Walk, but no building. */
    ORE,
    RICH_ORE,
    CORE_A,
    CORE_B,

    /** Part of a bridge over a chasm: ground while its group is up, a gap while it is down. */
    BRIDGE_1,
    BRIDGE_2,

    /** Impassable gap that is never bridged. */
    CHASM,

    /** A console that swaps which bridge group is up. A ship works it from above. */
    RELAY,
    PORTAL_P,
    PORTAL_Q,
    LAVA,
    ;

    val bridge: Boolean get() = this == BRIDGE_1 || this == BRIDGE_2
    val ore: Boolean get() = this == ORE || this == RICH_ORE
}

/**
 * The fixed part of a battlefield, read from a text grid:
 *
 * ```
 * .  open ground        #  rock            -  roadway (no building)
 * *  mineral site       +  rich site       A  allied core    B  rival core
 * P and Q  matched warp gates     ~  periodic lava crossing
 * 1  bridge, up first   2  bridge, down first   =  chasm     R  bridge relay
 * ```
 */
class BattleMap(
    val width: Int,
    val height: Int,
    private val tiles: Array<Tile>,
) {
    val cells: Int = width * height

    /** Top-left tile of each team's 2 x 2 core. */
    val coreX = IntArray(SimConfig.TEAMS)
    val coreY = IntArray(SimConfig.TEAMS)

    /** Cells beside each core that units leave from and attack: the "ingress". */
    val ingress: Array<IntArray>

    /** Mineral sites as cells, and the third of the map each is in: allied, rival, middle. */
    val oreSites: IntArray = cellsWhere { it.ore }
    val oreZone: IntArray
    val relays: IntArray = cellsWhere { it == Tile.RELAY }
    val lava = cellsWhere { it == Tile.LAVA }
    val portals = cellsWhere { it == Tile.PORTAL_P || it == Tile.PORTAL_Q }
    val exit = IntArray(cells) { -1 }
    val hasBridges: Boolean = tiles.any { it.bridge }

    init {
        for (kind in listOf(Tile.PORTAL_P, Tile.PORTAL_Q)) {
            val ends = portals.filter { tile(it) == kind }
            require(ends.isEmpty() || ends.size == 2) { "$kind must have two endpoints" }
            for (cell in ends) exit[cell] = ends.first { it != cell }
        }
        for (team in 0 until SimConfig.TEAMS) {
            val core = cellsWhere { it == coreTile(team) }
            require(core.size == CORE_TILES * CORE_TILES) { "core ${"AB"[team]} must be 4 tiles, not ${core.size}" }
            coreX[team] = core[0] % width
            coreY[team] = core[0] / width
            require(core.all { it % width - coreX[team] in 0..1 && it / width - coreY[team] in 0..1 }) {
                "core ${"AB"[team]} must be a 2 by 2 square"
            }
        }
        ingress =
            Array(SimConfig.TEAMS) { team ->
                (0 until cells)
                    .filter { cell ->
                        walkableTile(tile(cell)) &&
                            DX.indices.any { d ->
                                val x = cell % width + DX[d]
                                val y = cell / width + DY[d]
                                inside(x, y) && tile(x, y) == coreTile(team)
                            }
                    }.toIntArray()
            }
        oreZone =
            IntArray(oreSites.size) {
                val x = oreSites[it] % width
                when {
                    x * 3 < width -> SimConfig.ALLIES
                    x * 3 >= width * 2 -> SimConfig.RIVALS
                    else -> MIDDLE
                }
            }
    }

    private fun cellsWhere(test: (Tile) -> Boolean): IntArray = tiles.indices.filter { test(tiles[it]) }.toIntArray()

    private fun coreTile(team: Int): Tile = if (team == SimConfig.ALLIES) Tile.CORE_A else Tile.CORE_B

    /** Ground that can be walked on whatever the bridges are doing. */
    private fun walkableTile(t: Tile): Boolean = t == Tile.OPEN || t == Tile.ROAD || t == Tile.ORE || t == Tile.RICH_ORE

    fun inside(
        x: Int,
        y: Int,
    ): Boolean = x in 0 until width && y in 0 until height

    fun cell(
        x: Int,
        y: Int,
    ): Int = y * width + x

    fun tile(cell: Int): Tile = tiles[cell]

    fun tile(
        x: Int,
        y: Int,
    ): Tile = tiles[y * width + x]

    /** Whether ground units can stand on [cell] with bridge group [bridgeUp] (0 or 1) up and no structure there. */
    fun walkable(
        cell: Int,
        bridgeUp: Int,
        lavaOpen: Boolean = false,
    ): Boolean =
        when (val t = tiles[cell]) {
            Tile.LAVA -> lavaOpen
            Tile.PORTAL_P, Tile.PORTAL_Q -> true
            Tile.BRIDGE_1 -> bridgeUp == 0
            Tile.BRIDGE_2 -> bridgeUp == 1
            else -> walkableTile(t)
        }

    /** Centre of [team]'s core, in fixed point. */
    fun coreCenterX(team: Int): Int = (coreX[team] + 1) shl Fx.SHIFT

    fun coreCenterY(team: Int): Int = (coreY[team] + 1) shl Fx.SHIFT

    companion object {
        const val CORE_TILES: Int = 2

        /** [oreZone] of a site in the contested middle. */
        const val MIDDLE: Int = 2

        /** The four ways a ground unit can step. */
        val DX: IntArray = intArrayOf(1, 0, -1, 0)
        val DY: IntArray = intArrayOf(0, 1, 0, -1)

        private const val LEGEND = ".-#*+AB12=RPQ~"
        private val TILES =
            arrayOf(
                Tile.OPEN,
                Tile.ROAD,
                Tile.ROCK,
                Tile.ORE,
                Tile.RICH_ORE,
                Tile.CORE_A,
                Tile.CORE_B,
                Tile.BRIDGE_1,
                Tile.BRIDGE_2,
                Tile.CHASM,
                Tile.RELAY,
                Tile.PORTAL_P,
                Tile.PORTAL_Q,
                Tile.LAVA,
            )

        /** Reads a map. Throws [IllegalArgumentException] naming what is wrong. */
        fun parse(rows: List<String>): BattleMap {
            require(rows.isNotEmpty() && rows[0].isNotEmpty()) { "the grid is empty" }
            val width = rows[0].length
            rows.forEachIndexed { y, row ->
                require(row.length == width) { "row $y is ${row.length} wide, not $width" }
                row.forEachIndexed { x, c -> require(c in LEGEND) { "unknown tile '$c' at $x,$y" } }
            }
            return BattleMap(
                width,
                rows.size,
                Array(width * rows.size) { TILES[LEGEND.indexOf(rows[it / width][it % width])] },
            )
        }
    }
}
