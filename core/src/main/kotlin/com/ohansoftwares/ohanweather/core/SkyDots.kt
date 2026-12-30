package com.ohansoftwares.ohanweather.core

import kotlin.math.atan2
import kotlin.math.hypot

/** The family's dot-matrix weather pictures: a 13 by 13 grid, with frames for the moving sky. */
object SkyDots {
    const val N = 13

    /** Frames in one loop of the moving sky; every pattern below repeats within it. */
    const val FRAMES = 24

    /** 0 off, 1 bright, 2 grey: what each dot of the grid shows at frame [tick]. */
    fun frame(sky: Sky, day: Boolean, tick: Int = 0): Array<IntArray> {
        val g = Array(N) { IntArray(N) }
        fun each(f: (x: Float, y: Float) -> Int) {
            for (j in 0 until N) for (i in 0 until N) { val v = f((i + 0.5f) / N, (j + 0.5f) / N); if (v != 0) g[j][i] = v }
        }
        fun circle(x: Float, y: Float, cx: Float, cy: Float, r: Float) = hypot(x - cx, y - cy) <= r
        fun cloud(x: Float, y: Float, dy: Float) =
            circle(x, y, 0.36f, 0.6f + dy, 0.16f) || circle(x, y, 0.56f, 0.5f + dy, 0.21f) || circle(x, y, 0.75f, 0.62f + dy, 0.13f) ||
                (y in (0.6f + dy)..(0.76f + dy) && x in 0.24f..0.86f)
        // Clouds drift a dot to the right and back.
        val drift = if ((tick / 6) % 2 == 1) 1f / N else 0f
        fun cloud(x: Float, y: Float, dy: Float, moving: Boolean) = cloud(x - if (moving) drift else 0f, y, dy)
        // The sun's rays breathe: straight and diagonal ones take turns to glow.
        fun sun(x: Float, y: Float, cx: Float, cy: Float, r: Float): Int {
            if (circle(x, y, cx, cy, r)) return 1
            val d = hypot(x - cx, y - cy)
            val a = Math.toDegrees(atan2((y - cy).toDouble(), (x - cx).toDouble())).toFloat()
            val near45 = ((a % 45f) + 45f) % 45f
            if (d !in (r + 0.09f)..(r + 0.17f) || !(near45 < 9f || near45 > 36f)) return 0
            val straight = ((((a + 360f) % 360f) + 22.5f) / 45f).toInt() % 2 == 0
            return if (straight == ((tick / 6) % 2 == 0)) 1 else 2
        }
        val stars = listOf(1 to 2, 11 to 1, 10 to 10, 2 to 11, 7 to 0)
        fun moon(x: Float, y: Float, cx: Float, cy: Float, r: Float) = circle(x, y, cx, cy, r) && !circle(x, y, cx + r * 0.45f, cy - r * 0.35f, r * 0.85f)

        when (sky) {
            Sky.CLEAR -> if (day) each { x, y -> sun(x, y, 0.5f, 0.5f, 0.2f) } else {
                each { x, y -> if (moon(x, y, 0.5f, 0.5f, 0.34f)) 1 else 0 }
                // A few stars twinkle, each on its own beat.
                stars.forEachIndexed { k, (i, j) -> if (g[j][i] == 0) g[j][i] = if ((tick / 4 + k) % 3 == 0) 1 else 2 }
            }
            Sky.PARTLY -> each { x, y ->
                when {
                    cloud(x, y, 0.06f, moving = true) -> 1
                    if (day) sun(x, y, 0.36f, 0.36f, 0.14f) != 0 else moon(x, y, 0.36f, 0.34f, 0.22f) -> 2
                    else -> 0
                }
            }
            Sky.CLOUDY -> each { x, y -> if (cloud(x, y, -0.02f, moving = true)) 1 else 0 }
            Sky.FOG -> each { x, y ->
                // Banks of fog slide sideways, the middle one the other way.
                val row = (y * N).toInt(); val col = (x * N).toInt()
                val shift = if (row == 6) -tick / 3 else tick / 3
                if ((row == 3 || row == 6 || row == 9) && col in 1..11 && Math.floorMod(col + row + shift, 4) != 0) (if (row == 6) 1 else 2) else 0
            }
            Sky.DRIZZLE, Sky.RAIN, Sky.SNOW, Sky.STORM -> each { x, y ->
                val col = (x * N).toInt(); val row = (y * N).toInt()
                when {
                    cloud(x, y, -0.16f) -> 1
                    // Drops and flakes fall: each frame moves the pattern down a row.
                    row >= 9 && when (sky) {
                        Sky.DRIZZLE -> col % 3 == 1 && Math.floorMod(row - col / 3 - tick / 2, 2) == 0
                        Sky.RAIN -> col in 3..10 && Math.floorMod(col + row - tick, 3) == 0
                        Sky.SNOW -> col in 2..10 && Math.floorMod(row - tick / 3, 2) == 1 && Math.floorMod(col + Math.floorDiv(row - tick / 3, 2), 2) == 1
                        else -> false
                    } -> 2
                    // The bolt flashes twice, then rests.
                    sky == Sky.STORM && row >= 8 && (col == 7 - (row - 8) || (row == 10 && col in 5..7) || col == 6 - (row - 10) && row >= 10) ->
                        if (tick % 12 == 0 || tick % 12 == 2) 1 else 2
                    else -> 0
                }
            }
        }
        return g
    }
}
