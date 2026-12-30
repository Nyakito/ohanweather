package com.ohansoftwares.ohanweather.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import java.time.LocalDateTime
import java.time.LocalTime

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

    @Test fun oldSavedForecastsStillParse() {
        // forecast.json was saved by 0.1.0: no visibility, dew point, cloud or rain amounts.
        val f = OpenMeteo.parseForecast(res("forecast.json"))
        assertNull(f.now.visibility); assertNull(f.now.dew); assertNull(f.now.cloud)
        assertTrue(f.hours.all { it.mm == 0.0 })
    }

    @Test fun parsesPhase2Fields() {
        val f = OpenMeteo.parseForecast(res("forecast2.json"))
        assertNotNull(f.now.visibility); assertNotNull(f.now.dew); assertNotNull(f.now.cloud)
        assertEquals("Europe/Lisbon", f.zone.id)
        val a = OpenMeteo.parseAir(res("air.json"))!!
        assertTrue(a.aqi in 0..500)
        assertNull(OpenMeteo.parseAir("""{"error":true}"""))
        assertTrue(OpenMeteo.airUrl(38.72, -9.14).startsWith("https://air-quality-api.open-meteo.com/"))
    }

    @Test fun nextFollowsTheClockNotTheSavedNow() {
        val f = OpenMeteo.parseForecast(res("forecast.json"))
        val later = f.now.time.plusHours(5)
        assertEquals(later.hour, f.next(3, later).first().time.hour)
    }

    @Test fun airWords() {
        assertEquals("Good", Air(42, null, null, null, null).words)
        assertEquals("Unhealthy for some", Air(120, null, null, null, null).words)
        assertTrue(!Air(180, null, null, null, null).danger)
        assertTrue(Air(240, null, null, null, null).danger)
    }

    @Test fun sunArc() {
        val rise = LocalTime.of(7, 0); val set = LocalTime.of(17, 0)
        assertEquals(0.5, SunArc.fraction(rise, set, LocalTime.NOON)!!, 1e-9)
        assertTrue(SunArc.fraction(rise, set, LocalTime.of(5, 0))!! < 0)
        assertTrue(SunArc.fraction(rise, set, LocalTime.of(20, 0))!! > 1)
        assertNull(SunArc.fraction(null, set, LocalTime.NOON)) // polar day or night
        assertEquals("10 h 0 min", SunArc.words(SunArc.daylight(rise, set)!!))
    }

    @Test fun rainSummary() {
        val t0 = LocalDateTime.of(2026, 12, 30, 9, 0)
        fun hours(vararg wet: Boolean) = wet.mapIndexed { i, w -> Hour(t0.plusHours(i.toLong()), 10.0, 3, if (w) 80 else 5, true, if (w) 1.2 else 0.0) }
        assertEquals("No rain expected", Rain.summary(hours(false, false, false)))
        assertEquals("Rain likely from 11:00", Rain.summary(hours(false, false, true)))
        assertEquals("Light rain now, little more to come", Rain.summary(hours(false, false), wetNow = true))
        assertEquals("A small chance of rain", Rain.summary(listOf(Hour(t0, 10.0, 51, 20, true, 0.1))))
        assertEquals("Rain until 10:00", Rain.summary(hours(true, false, true)))
        assertEquals("Rain for the next 2 hours", Rain.summary(hours(true, true)))
        // A high chance of a trace isn't rain worth mentioning.
        assertTrue(!Rain.wet(Hour(t0, 10.0, 3, 90, true, 0.0)))
    }

    @Test fun visibilityAndPlaces() {
        assertEquals("Damp, mist likely", Units.dewWords(7.7, 8.3))
        assertEquals("Comfortable", Units.dewWords(8.0, 18.0))
        assertEquals("Muggy", Units.dewWords(22.0, 30.0))
        assertEquals("180 m", Units.distanceText(180.0, SpeedUnit.KMH))
        assertEquals("4.2 km", Units.distanceText(4200.0, SpeedUnit.KMH))
        assertEquals("24 km", Units.distanceText(24_140.0, SpeedUnit.KMH))
        assertEquals("0.1 mi", Units.distanceText(180.0, SpeedUnit.MPH))
        assertEquals("15 mi", Units.distanceText(24_140.0, SpeedUnit.MPH))

        val here = Place("Nairobi", "", -1.29, 36.82, mine = true)
        val lisbon = Place("Lisbon", "Portugal", 38.7223, -9.1393)
        val tokyo = Place("Tokyo", "Japan", 35.6895, 139.6917)
        var list = Places.add(Places.add(listOf(lisbon), tokyo), here)
        assertEquals(listOf("mine", "38.72,-9.14", "35.69,139.69"), list.map(Places::key))
        list = Places.add(list, lisbon.copy(name = "Lisboa")) // the same city again moves to the end, once
        assertEquals(listOf("Nairobi", "Tokyo", "Lisboa"), list.map { it.name })
        assertEquals(list, Places.decode(Places.encode(list)))
        assertEquals(emptyList(), Places.decode(null))
    }
}
