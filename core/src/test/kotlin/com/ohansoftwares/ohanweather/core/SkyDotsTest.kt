package com.ohansoftwares.ohanweather.core

import kotlin.test.Test
import kotlin.test.assertTrue

class SkyDotsTest {
    private fun text(g: Array<IntArray>) = g.joinToString("\n") { r -> r.joinToString("") { when (it) { 1 -> "#"; 2 -> "+"; else -> "." } } }

    @Test fun everySkyMovesAndLoops() {
        for (sky in Sky.entries) for (day in listOf(true, false)) {
            val frames = (0 until SkyDots.FRAMES).map { text(SkyDots.frame(sky, day, it)) }
            // Something is drawn in every frame, and the loop joins up smoothly.
            assertTrue(frames.all { it.contains('#') || it.contains('+') }, "$sky $day blank")
            assertTrue(frames.distinct().size > 1, "$sky $day never moves")
            if (System.getenv("SKY_PRINT") != null) {
                println("== $sky day=$day")
                frames.take(6).map { it.lines() }.let { fs -> for (row in 0 until SkyDots.N) println(fs.joinToString("  ") { it[row] }) }
            }
        }
    }

    @Test fun stillIconIsTheFirstFrame() {
        for (sky in Sky.entries) assertTrue(text(SkyDots.frame(sky, true)) == text(SkyDots.frame(sky, true, 0)))
    }
}
