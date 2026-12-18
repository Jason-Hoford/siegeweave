package io.github.hoford.siegeweave.render

import io.github.hoford.siegeweave.sim.BattleMap
import io.github.hoford.siegeweave.sim.Tile
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * The ground of a map, generated instead of drawn: mission-specific decks and stone, a construction grid,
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
    for (int i = 0; i < 3; i++) {
        sum += noise(p) * weight;
        weight *= 0.5;
        p = p * 2.03 + 17.0;
    }
    return sum / 0.875 - 0.5;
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

// A palette for each pair of outposts. Values are in display space.
void palette(out vec3 floorTint, out vec3 high, out vec3 basalt, out vec3 trim) {
    if (u_seed < 1.5) {
        floorTint = vec3(0.19, 0.215, 0.255);
        high = vec3(0.45, 0.32, 0.235);
        basalt = vec3(0.52, 0.31, 0.22);
        trim = vec3(1.0, 0.69, 0.23);
    } else if (u_seed == 2.0 || u_seed == 4.0) {
        floorTint = u_seed == 2.0 ? vec3(0.11, 0.25, 0.22) : vec3(0.22, 0.29, 0.18);
        high = vec3(0.43, 0.52, 0.23);
        basalt = vec3(0.58, 0.54, 0.40);
        trim = vec3(0.91, 0.86, 0.5);
    } else if (u_seed == 3.0 || u_seed == 5.0) {
        floorTint = u_seed == 3.0 ? vec3(0.19, 0.28, 0.39) : vec3(0.14, 0.33, 0.37);
        high = vec3(0.42, 0.63, 0.68);
        basalt = vec3(0.55, 0.72, 0.78);
        trim = vec3(0.52, 0.96, 1.0);
    } else {
        floorTint = u_seed == 6.0 ? vec3(0.11, 0.15, 0.265) : vec3(0.13, 0.11, 0.235);
        high = vec3(0.34, 0.22, 0.54);
        basalt = vec3(0.34, 0.27, 0.49);
        trim = vec3(0.87, 0.42, 1.0);
    }
}

float band(float value, float center, float width) {
    return 1.0 - smoothstep(width, width + 0.022, abs(value - center));
}

void main() {
    vec2 p = v_texCoords * u_tiles;
    vec3 base, high, stone, trim;
    palette(base, high, stone, trim);
    float broad = noise(p * 0.23) - 0.5;
    float mottle = fbm(p * 1.3 + 50.0);
    float fine = noise(p * 11.0 + 120.0) - 0.5;
    float grain = hash(gl_FragCoord.xy) - 0.5;
    vec3 d = (texture2D(u_texture, v_texCoords).rgb * 2.0 - 1.0) * 1.5;
    float wobble = mottle * 0.22 + fine * 0.06;
    float rock = d.r + wobble;
    float road = d.g + mottle * 0.04;
    float chasm = d.b + wobble * 0.6;
    float patina = smoothstep(0.02, 0.48, broad * 0.7 + mottle + fine * 0.2);
    vec3 color = mix(base, high, patina * 0.53);
    color *= 1.0 + broad * 0.24 + mottle * 0.2 + fine * 0.11 + grain * 0.075;

    // Recessed seams. Studs are in the corners so that the middle of a tile stays quiet.
    vec2 cell = fract(p);
    vec2 c = abs(cell - 0.5);
    float edge = max(c.x, c.y);
    float wear = hash(floor(p));
    float diagonal = step(0.5, fract((p.x + p.y) * 3.0));
    if (u_seed < 1.5) {
        color *= 0.89 + 0.18 * wear;
        color *= 1.0 - 0.45 * smoothstep(0.46, 0.5, edge);
        color += 0.062 * band(min(cell.x, cell.y), 0.049, 0.004);
        color -= 0.11 * (1.0 - smoothstep(0.018, 0.048, length(c - 0.395)));
        if (wear > 0.90 && c.x < 0.24 && c.y < 0.14) {
            color *= 0.64 + 0.34 * step(0.5, fract(cell.x * 13.0));
        }
        float lip = band(d.r, 0.087, 0.079);
        color = mix(color, mix(vec3(0.08, 0.07, 0.06), trim, diagonal), lip * (0.73 + grain * 0.27));
    } else {
        color += vec3(0.055, 0.079, 0.094) * smoothstep(0.465, 0.495, edge);
        color += 0.09 * smoothstep(0.423, 0.47, min(c.x, c.y));
        if (u_seed == 2.0 || u_seed == 4.0) {
            float moss = smoothstep(0.24, 0.33, mottle + fine * 0.36 + grain * 0.19);
            color += moss * vec3(0.125, 0.105, 0.025);
        }
    }

    // Landing pads: raised rim, small inset lights and four armoured panels.
    vec3 pad = mix(vec3(0.35, 0.425, 0.50), base, 0.16);
    pad *= 0.96 + 0.1 * wear + fine * 0.10 + grain * 0.075;
    pad *= 1.0 - 0.42 * smoothstep(0.455, 0.49, edge);
    pad *= 1.0 - 0.58 * band(road, -0.10, 0.067);
    pad += trim * band(road, -0.10, 0.014) * step(0.34, min(c.x, c.y));
    color = mix(color, pad, 1.0 - smoothstep(-0.035, 0.01, road));
    color *= 1.0 - 0.48 * band(road, 0.005, 0.021);

    // Sample towards the key light for a short cast shadow. All relief is baked once.
    float occluder = texture2D(u_texture, v_texCoords - vec2(0.18, 0.29) / u_tiles).r;
    color *= 0.67 + 0.33 * smoothstep(0.45, 0.57, occluder);
    color *= 0.65 + 0.35 * smoothstep(0.0, 0.35, rock);
    if (rock < 0.035) {
        vec2 q = (p + vec2(mottle * 0.11, fine * 0.038)) * vec2(1.17, 1.54) + 5.0;
        vec2 slab = slabs(q);
        vec2 bevel = slabs(q - vec2(0.045, 0.070));
        float sun = clamp((slab.y - bevel.y) * 7.5, -1.0, 1.0);
        float face = smoothstep(0.01, 0.115, slab.y);
        float side = smoothstep(0.51, 0.64, occluder);
        vec3 cliff = stone * (0.74 + slab.x * 0.43 + fine * 0.22 + grain * 0.12);
        cliff *= 0.44 + 0.56 * face;
        cliff += stone * sun * (0.12 + 0.27 * (1.0 - face));
        cliff *= 0.63 + 0.37 * side;
        cliff += trim * band(rock, -0.047, 0.015) * (0.10 + 0.26 * side);
        if (u_seed >= 6.0) {
            float vein = (1.0 - smoothstep(0.0, 0.085, slab.y)) * smoothstep(-0.08, 0.23, mottle + broad);
            cliff += trim * (vein * 0.66 + band(rock, -0.075, 0.044) * 0.22);
        }
        color = mix(color, cliff, 1.0 - smoothstep(-0.018, 0.025, rock));
    }

    if (chasm < 0.3) {
        vec3 deep = vec3(0.018, 0.025, 0.065) + trim * (0.065 + mottle * 0.10);
        deep += trim * (0.15 + 0.14 * fine) * smoothstep(-0.62, 0.0, chasm);
        color = mix(color, deep, 1.0 - smoothstep(-0.04, 0.02, chasm));
        color += trim * (0.5 * band(chasm, 0.013, 0.023) + 0.12 * band(chasm, 0.0, 0.12));
    }
    gl_FragColor = vec4(color, 1.0);
}
"""
}
