package com.ohansoftwares.ohanweather.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import java.time.LocalDateTime

class AlertsTest {
    private val t0 = LocalDateTime.of(2026, 12, 30, 10, 30)
    private fun quarters(vararg mm: Double) = mm.mapIndexed { i, v -> Quarter(t0.plusMinutes(15L * i), v) }

    @Test
    fun rainSoonOnlyWhenDryNowAndWetWithinTheHour() {
        val q = quarters(0.0, 0.0, 0.3, 0.5)
        assertEquals(22, Rain.soon(q, t0.plusMinutes(8)))
        assertEquals("Rain in about 20 minutes", Rain.soonWords(22))
        assertEquals("Rain is about to start", Rain.soonWords(4))
        // Already raining: stay quiet.
        assertNull(Rain.soon(quarters(0.4, 0.4, 0.0), t0.plusMinutes(5)))
        // Dry for the next hour.
        assertNull(Rain.soon(quarters(0.0, 0.0, 0.0, 0.0, 0.0, 0.2), t0))
        // Too little to matter.
        assertNull(Rain.soon(quarters(0.0, 0.05, 0.05), t0))
        assertNull(Rain.soon(emptyList(), t0))
    }

    @Test
    fun forecastReadsQuartersWhenPresent() {
        val json = javaClass.getResource("/forecast2.json")!!.readText()
        assertTrue(OpenMeteo.parseForecast(json).quarters.isEmpty())
        val withQ = json.trimEnd().removeSuffix("}") + ""","minutely_15":{"time":["2026-12-30T10:30","2026-12-30T10:45"],"precipitation":[0.0,0.4]}}"""
        val f = OpenMeteo.parseForecast(withQ)
        assertEquals(2, f.quarters.size)
        assertEquals(0.4, f.quarters[1].mm)
        assertTrue(OpenMeteo.forecastUrl(1.0, 2.0).contains("minutely_15=precipitation"))
    }

    @Test
    fun morningBriefSaysTheDay() {
        val f = OpenMeteo.parseForecast(javaClass.getResource("/forecast2.json")!!.readText())
        val (title, body) = Brief.morning("Lisbon", f, TempUnit.C, f.now.time)
        assertTrue(title.startsWith("Lisbon: "), title)
        assertTrue(title.contains("/"), title)
        assertTrue(body.startsWith("Now "), body)
        assertTrue(body.contains("feels like"), body)
    }

    @Test
    fun geoLinks() {
        val a = assertNotNull(Geo.parse("geo:38.7223,-9.1393"))
        assertEquals(38.7223, a.lat); assertEquals(-9.1393, a.lon); assertEquals("Shared place", a.name)
        val b = assertNotNull(Geo.parse("geo:0,0?q=64.1355,-21.8954(Reykjav%C3%ADk%20harbour)"))
        assertEquals(64.1355, b.lat); assertEquals("Reykjavík harbour", b.name)
        assertEquals(35.6895, Geo.parse("geo:35.6895,139.6917;u=20?z=12")?.lat)
        assertEquals(1.5, Geo.parse("geo:+1.5,+2.5")?.lat)
        assertNull(Geo.parse("geo:0,0?q=Lisbon"))
        assertNull(Geo.parse("geo:91,10"))
        assertNull(Geo.parse("https://example.com"))
    }
}
