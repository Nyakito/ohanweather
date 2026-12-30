package com.ohansoftwares.ohanweather.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.size
import com.ohansoftwares.ohanweather.core.Sky
import com.ohansoftwares.ohanweather.core.SkyDots
import com.ohansoftwares.ohanweather.core.SkyDots.FRAMES
import com.ohansoftwares.ohanweather.core.SkyDots.N

/** A weather icon drawn as a dot matrix, like the rest of the family. With [moving], the sky plays. */
@Composable
fun SkyIcon(sky: Sky, day: Boolean, size: Dp, modifier: Modifier = Modifier, bright: Color = White, faintDots: Boolean = true, moving: Boolean = false) {
    val frames = remember(sky, day, moving) { if (moving) Array(FRAMES) { SkyDots.frame(sky, day, it) } else arrayOf(SkyDots.frame(sky, day)) }
    val tick = if (moving) {
        val t = rememberInfiniteTransition(label = "sky").animateFloat(0f, FRAMES.toFloat(), infiniteRepeatable(tween(FRAMES * 220, easing = LinearEasing)), label = "tick")
        // Redraw only when the frame changes, not every display refresh.
        val frame by remember { derivedStateOf { t.value.toInt().coerceIn(0, FRAMES - 1) } }
        frame
    } else 0
    val g = frames[tick]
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

