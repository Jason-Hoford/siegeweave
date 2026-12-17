package io.github.hoford.siegeweave.render

import io.github.hoford.siegeweave.sim.BattleMap
import io.github.hoford.siegeweave.sim.Tile
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * The ground of a map, generated instead of drawn: frosted basalt with a faint building grid, slate cliffs,
 * worn roadway round the cores and chasms that drop away into the dark.
 *
 * The picture is made by a fragment shader ([FRAGMENT]), which the graphics chip runs once per match into a
 * texture (see [WorldRenderer]). All the shader needs to know about the map is how far each point is from rock,
 * road and chasm, which [distances] works out here on a coarse grid.
 */
object Terrain {
    /** Pixels per tile of the generated picture. */
    const val PIXELS_PER_TILE: Int = 64

    /** Samples per tile, each way, of [distances]. */
    const val SAMPLES_PER_TILE: Int = 8

    /** Distances run from minus this (inside) to this (outside), in tiles, stored as 0 to 255. */
    const val REACH: Float = 1.5f

    /**
     * For each sample, row by row from the top, the signed distances to rock, road and chasm, packed as
     * 0xRRGGBBFF. Off the map counts as rock.
     */
    fun distances(map: BattleMap): IntArray {
        val columns = map.width * SAMPLES_PER_TILE
        val rows = map.height * SAMPLES_PER_TILE
        val rock = { x: Int, y: Int -> !map.inside(x, y) || map.tile(x, y) == Tile.ROCK }
        val road = { x: Int, y: Int -> map.inside(x, y) && isRoad(map.tile(x, y)) }
        val chasm = { x: Int, y: Int -> map.inside(x, y) && isChasm(map.tile(x, y)) }
        return IntArray(columns * rows) { i ->
            val x = (i % columns + 0.5f) / SAMPLES_PER_TILE
            val y = (i / columns + 0.5f) / SAMPLES_PER_TILE
            (pack(signed(x, y, rock)) shl 24) or (pack(signed(x, y, road)) shl 16) or
                (pack(signed(x, y, chasm)) shl 8) or 0xFF
        }
    }

    private fun isRoad(t: Tile): Boolean = t == Tile.ROAD || t == Tile.CORE_A || t == Tile.CORE_B

    private fun isChasm(t: Tile): Boolean = t == Tile.CHASM || t == Tile.BRIDGE_1 || t == Tile.BRIDGE_2

    private fun pack(d: Float): Int = ((d / REACH * 0.5f + 0.5f) * 255f).toInt().coerceIn(0, 255)

    /** Distance from a point to the nearest tile [has] holds for, or minus that to the nearest it does not. */
    private inline fun signed(
        x: Float,
        y: Float,
        has: (Int, Int) -> Boolean,
    ): Float {
        val tx = floor(x).toInt()
        val ty = floor(y).toInt()
        val inside = has(tx, ty)
        var best = REACH * REACH
        for (cy in ty - 2..ty + 2) {
            for (cx in tx - 2..tx + 2) {
                if (has(cx, cy) == inside) continue
                val dx = maxOf(cx - x, 0f, x - cx - 1f)
                val dy = maxOf(cy - y, 0f, y - cy - 1f)
                best = minOf(best, dx * dx + dy * dy)
            }
        }
        val d = sqrt(best)
        return if (inside) -d else d
    }

    /** The sprite batch's usual vertex shader. */
    const val VERTEX: String = """
attribute vec4 a_position;
attribute vec4 a_color;
attribute vec2 a_texCoord0;
uniform mat4 u_projTrans;
varying vec2 v_texCoords;
void main() {
    v_texCoords = a_texCoord0;
    gl_Position = u_projTrans * a_position;
}
"""

    /**
     * Paints the ground. `u_texture` is [distances] as a texture, `u_tiles` the map's size in tiles and
     * `u_seed` a number that differs from mission to mission.
     */
    const val FRAGMENT: String = """
#ifdef GL_ES
precision highp float;
#endif
varying vec2 v_texCoords;
uniform sampler2D u_texture;
uniform vec2 u_tiles;
uniform float u_seed;

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031 + u_seed * 0.0713);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), u.x),
               mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x), u.y);
}

// Smooth noise over a few scales, centred on 0 (about -0.5 to 0.5).
float fbm(vec2 p) {
    float sum = 0.0;
    float weight = 0.5;
    for (int i = 0; i < 4; i++) {
        sum += noise(p) * weight;
        weight *= 0.5;
        p = p * 2.03 + 17.0;
    }
    return sum / 0.9375 - 0.5;
}

// Slabs of slate: x is a shade for the slab this point is on, y how close the nearest crack is.
vec2 slabs(vec2 p) {
    vec2 cell = floor(p);
    float near = 9.0;
    float second = 9.0;
    float shade = 0.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 c = cell + vec2(float(i), float(j));
            vec2 at = c + 0.15 + 0.7 * vec2(hash(c + 3.0), hash(c + 7.0));
            float d = length(p - at);
            if (d < near) {
                second = near;
                near = d;
                shade = hash(c + 19.0);
            } else if (d < second) {
                second = d;
            }
        }
    }
    return vec2(shade, second - near);
}

void main() {
    vec2 p = v_texCoords * u_tiles;
    float broad = fbm(p * 0.16);
    float mottle = fbm(p * 1.3 + 50.0);
    float fine = fbm(p * 6.0 + 120.0);
    float grain = hash(gl_FragCoord.xy) - 0.5;
    vec3 d = (texture2D(u_texture, v_texCoords).rgb * 2.0 - 1.0) * 1.5;
    float wobble = mottle * 0.22 + fine * 0.06;
    float rock = d.r + wobble;
    float road = d.g + mottle * 0.12;
    float chasm = d.b + wobble * 0.6;

    // Frozen basalt, with frost gathered in broad drifts.
    vec3 color = vec3(0.098, 0.15, 0.185) * (1.0 + broad * 0.5 + mottle * 0.25 + fine * 0.2 + grain * 0.07);
    float frost = smoothstep(0.06, 0.34, broad + mottle * 0.5 + fine * 0.3);
    color = mix(color, vec3(0.2, 0.285, 0.33), frost * 0.45);

    // The building grid: a thin line round every tile.
    vec2 cell = abs(fract(p) - 0.5);
    float line = smoothstep(0.475, 0.495, max(cell.x, cell.y));
    color += vec3(0.05, 0.075, 0.09) * line;

    // Worn roadway.
    float onRoad = 1.0 - smoothstep(-0.02, 0.05, road);
    vec3 paved = vec3(0.4, 0.48, 0.5) * (0.8 + broad * 0.15 + mottle * 0.15 + fine * 0.16 + grain * 0.05);
    color = mix(color, paved, onRoad);
    color *= 1.0 - 0.45 * (1.0 - smoothstep(0.0, 0.09, abs(road)));

    // A shadow at the foot of the cliffs, then the slate itself with a lit rim.
    color *= 1.0 - 0.5 * (1.0 - smoothstep(0.0, 0.4, rock));
    float onRock = 1.0 - smoothstep(-0.03, 0.03, rock);
    vec2 slab = slabs(p * 1.35 + 5.0);
    float rim = (1.0 - smoothstep(0.03, 0.22, -rock)) * onRock;
    vec3 slate = vec3(0.17, 0.245, 0.285) * (0.75 + slab.x * 0.5 + fine * 0.25 + grain * 0.05);
    slate *= 0.62 + 0.38 * smoothstep(0.02, 0.12, slab.y);
    slate += vec3(0.16, 0.21, 0.235) * rim * 0.75;
    color = mix(color, slate, onRock);

    // A chasm: a bright broken lip, then nothing.
    float lip = 1.0 - smoothstep(0.0, 0.12, abs(chasm));
    float depth = 1.0 - smoothstep(-0.04, 0.02, chasm);
    vec3 deep = vec3(0.02, 0.035, 0.055) + vec3(0.02, 0.08, 0.085) * smoothstep(-0.2, 0.4, fbm(p * 0.7 + 9.0));
    color = mix(color, deep, depth);
    color += vec3(0.13, 0.18, 0.2) * lip;
    gl_FragColor = vec4(color, 1.0);
}
"""
}
