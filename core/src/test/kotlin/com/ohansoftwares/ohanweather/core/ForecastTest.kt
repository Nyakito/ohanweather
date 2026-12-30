package com.ohansoftwares.ohanweather.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ForecastTest {
    private fun res(name: String) = javaClass.getResource("/$name")!!.readText()

    @Test fun json() {
        val j = Json.parse("""{"a":[1,2.5,-3e2],"b":"x\"yé","c":true,"d":null,"e":{}}""") as Map<*, *>
        assertEquals(listOf(1.0, 2.5, -300.0), j["a"])
        assertEquals("x\"yé", j["b"])
        assertEquals(true, j["c"])
        assertEquals(null, j["d"])
        assertEquals("tab\there", Json.parse(Json.quote("tab\there")))
    }

    @Test fun parsesARealForecast() {
        val f = OpenMeteo.parseForecast(res("forecast.json"))
        assertTrue(f.hours.size >= 24 * 7, "hourly for the week: ${f.hours.size}")
        assertEquals(8, f.days.size)
        assertEquals(24, f.next(24).size)
        assertTrue(f.next(1).first().time <= f.now.time.plusHours(1))
        assertTrue(f.days.all { it.high >= it.low })
        assertTrue(f.today?.sunrise != null && f.today!!.sunset != null)
        assertEquals("Europe/Lisbon", f.timezone)
    }

    @Test fun parsesSearch() {
        val r = OpenMeteo.parseSearch(res("search.json"))
        assertEquals("Lisbon", r.first().name)
        assertEquals("Lisbon District, Portugal", r.first().detail)
        assertEquals(emptyList(), OpenMeteo.parseSearch("""{"generationtime_ms":0.1}"""))
    }

    @Test fun codesUnitsAndWords() {
        assertEquals(Sky.CLEAR, Wmo.of(0).sky)
        assertEquals("Thunderstorm", Wmo.of(95).words)
        assertEquals(Sky.RAIN, Wmo.of(81).sky)
        assertEquals(68, Units.temp(20.0, TempUnit.F))
        assertEquals(-18, Units.temp(-0.4 - 17.4, TempUnit.C))
        assertEquals(62, Units.speed(100.0, SpeedUnit.MPH))
        assertEquals("N", Units.windPoint(350))
        assertEquals("SW", Units.windPoint(225))
        assertEquals("Moderate", Units.uvWords(4.0))
        assertEquals("12 min ago", Age.words(0, 12 * 60_000))
        assertEquals("1 day ago", Age.words(0, 25 * 3_600_000L))
    }

    @Test fun placesRoundTrip() {
        val p = Place("São Paulo", "State of São Paulo, Brazil", -23.5, -46.6)
        assertEquals(p, Place.decode(p.encode()))
        assertTrue(OpenMeteo.forecastUrl(-1.2864, 36.8172).contains("latitude=-1.2864&longitude=36.8172"))
    }
}
