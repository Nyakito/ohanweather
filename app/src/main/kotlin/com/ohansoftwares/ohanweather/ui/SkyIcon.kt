package com.ohansoftwares.ohanweather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.size
import com.ohansoftwares.ohanweather.core.Sky
import kotlin.math.atan2
import kotlin.math.hypot

private const val N = 13

/** 0 off, 1 bright, 2 grey: what each dot of the grid shows. */
private fun grid(sky: Sky, day: Boolean): Array<IntArray> {
    val g = Array(N) { IntArray(N) }
    fun each(f: (x: Float, y: Float) -> Int) {
        for (j in 0 until N) for (i in 0 until N) { val v = f((i + 0.5f) / N, (j + 0.5f) / N); if (v != 0) g[j][i] = v }
    }
    fun circle(x: Float, y: Float, cx: Float, cy: Float, r: Float) = hypot(x - cx, y - cy) <= r
    fun cloud(x: Float, y: Float, dy: Float) =
        circle(x, y, 0.36f, 0.6f + dy, 0.16f) || circle(x, y, 0.56f, 0.5f + dy, 0.21f) || circle(x, y, 0.75f, 0.62f + dy, 0.13f) ||
            (y in (0.6f + dy)..(0.76f + dy) && x in 0.24f..0.86f)
    fun sun(x: Float, y: Float, cx: Float, cy: Float, r: Float): Boolean {
        if (circle(x, y, cx, cy, r)) return true
        val d = hypot(x - cx, y - cy)
        val a = Math.toDegrees(atan2((y - cy).toDouble(), (x - cx).toDouble())).toFloat()
        val near45 = ((a % 45f) + 45f) % 45f
        return d in (r + 0.09f)..(r + 0.17f) && (near45 < 9f || near45 > 36f)
    }
    fun moon(x: Float, y: Float, cx: Float, cy: Float, r: Float) = circle(x, y, cx, cy, r) && !circle(x, y, cx + r * 0.45f, cy - r * 0.35f, r * 0.85f)

    when (sky) {
        Sky.CLEAR -> each { x, y -> if (if (day) sun(x, y, 0.5f, 0.5f, 0.2f) else moon(x, y, 0.5f, 0.5f, 0.34f)) 1 else 0 }
        Sky.PARTLY -> each { x, y ->
            when {
                cloud(x, y, 0.06f) -> 1
                if (day) sun(x, y, 0.36f, 0.36f, 0.14f) else moon(x, y, 0.36f, 0.34f, 0.22f) -> 2
                else -> 0
            }
        }
        Sky.CLOUDY -> each { x, y -> if (cloud(x, y, -0.02f)) 1 else 0 }
        Sky.FOG -> each { x, y ->
            val row = (y * N).toInt(); val col = (x * N).toInt()
            if ((row == 3 || row == 6 || row == 9) && col in 1..11 && (col + row) % 4 != 0) (if (row == 6) 1 else 2) else 0
        }
        Sky.DRIZZLE, Sky.RAIN, Sky.SNOW, Sky.STORM -> each { x, y ->
            val col = (x * N).toInt(); val row = (y * N).toInt()
            when {
                cloud(x, y, -0.16f) -> 1
                row >= 9 && when (sky) {
                    Sky.DRIZZLE -> col % 3 == 1 && (row - col / 3) % 2 == 0
                    Sky.RAIN -> col in 3..10 && (col + row) % 3 == 0
                    Sky.SNOW -> col % 2 == 1 && row % 2 == 1 && col in 2..10
                    else -> false
                } -> 2
                sky == Sky.STORM && row >= 8 && (col == 7 - (row - 8) || (row == 10 && col in 5..7) || col == 6 - (row - 10) && row >= 10) -> 1
                else -> 0
            }
        }
    }
    return g
}

/** A weather icon drawn as a dot matrix, like the rest of the family. */
@Composable
fun SkyIcon(sky: Sky, day: Boolean, size: Dp, modifier: Modifier = Modifier, bright: Color = White, faintDots: Boolean = true) {
    val g = remember(sky, day) { grid(sky, day) }
    Canvas(modifier.size(size)) {
        val pitch = this.size.width / N
        for (j in 0 until N) for (i in 0 until N) {
            val v = g[j][i]
            if (v == 0 && !faintDots) continue
            val c = when (v) { 1 -> bright; 2 -> Grey; else -> Color(0x14FFFFFF) }
            drawCircle(c, pitch * if (v == 0) 0.22f else 0.38f, Offset((i + 0.5f) * pitch, (j + 0.5f) * pitch))
        }
    }
}

