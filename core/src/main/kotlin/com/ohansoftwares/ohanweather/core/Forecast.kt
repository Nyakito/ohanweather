package com.ohansoftwares.ohanweather.core

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.roundToInt

/** What the sky is doing, grouped from the WMO weather codes Open-Meteo uses. */
enum class Sky { CLEAR, PARTLY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, STORM }

data class Condition(val sky: Sky, val words: String)

object Wmo {
    fun of(code: Int): Condition = when (code) {
        0 -> Condition(Sky.CLEAR, "Clear")
        1 -> Condition(Sky.PARTLY, "Mostly clear")
        2 -> Condition(Sky.PARTLY, "Partly cloudy")
        3 -> Condition(Sky.CLOUDY, "Cloudy")
        45, 48 -> Condition(Sky.FOG, "Fog")
        51, 53, 55 -> Condition(Sky.DRIZZLE, "Drizzle")
        56, 57 -> Condition(Sky.DRIZZLE, "Freezing drizzle")
        61 -> Condition(Sky.RAIN, "Light rain")
        63 -> Condition(Sky.RAIN, "Rain")
        65 -> Condition(Sky.RAIN, "Heavy rain")
        66, 67 -> Condition(Sky.RAIN, "Freezing rain")
        71 -> Condition(Sky.SNOW, "Light snow")
        73 -> Condition(Sky.SNOW, "Snow")
        75 -> Condition(Sky.SNOW, "Heavy snow")
        77 -> Condition(Sky.SNOW, "Snow grains")
        80 -> Condition(Sky.RAIN, "Light showers")
        81 -> Condition(Sky.RAIN, "Showers")
        82 -> Condition(Sky.RAIN, "Heavy showers")
        85, 86 -> Condition(Sky.SNOW, "Snow showers")
        95 -> Condition(Sky.STORM, "Thunderstorm")
        96, 99 -> Condition(Sky.STORM, "Thunderstorm, hail")
        else -> Condition(Sky.CLOUDY, "Cloudy")
    }
}

data class Now(
    val time: LocalDateTime, val temp: Double, val feels: Double, val code: Int, val day: Boolean,
    val humidity: Int, val wind: Double, val windFrom: Int, val pressure: Double, val uv: Double,
)

data class Hour(val time: LocalDateTime, val temp: Double, val code: Int, val rain: Int, val day: Boolean)

data class Day(
    val date: LocalDate, val code: Int, val high: Double, val low: Double, val rain: Int,
    val sunrise: LocalTime?, val sunset: LocalTime?, val uv: Double,
)

data class Forecast(val now: Now, val hours: List<Hour>, val days: List<Day>, val timezone: String) {
    /** The next [n] hours from the current one. */
    fun next(n: Int = 24): List<Hour> {
        val from = now.time.withMinute(0)
        return hours.filter { !it.time.isBefore(from) }.take(n)
    }

    val today: Day? get() = days.firstOrNull { it.date == now.time.toLocalDate() } ?: days.firstOrNull()
}

/** A place to show weather for. */
data class Place(val name: String, val detail: String, val lat: Double, val lon: Double, val mine: Boolean = false) {
    fun encode() = "${Json.quote(name)}\t${Json.quote(detail)}\t$lat\t$lon\t$mine"

    companion object {
        fun decode(s: String): Place? {
            val p = s.split('\t')
            if (p.size != 5) return null
            return Place(Json.parse(p[0]) as String, Json.parse(p[1]) as String, p[2].toDoubleOrNull() ?: return null, p[3].toDoubleOrNull() ?: return null, p[4] == "true")
        }
    }
}

object OpenMeteo {
    private const val NOW = "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m,wind_direction_10m,pressure_msl,uv_index"
    private const val HOURLY = "temperature_2m,weather_code,precipitation_probability,is_day"
    private const val DAILY = "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset,uv_index_max"

    /** Always metric: the app converts, so changing units needs no new download. */
    fun forecastUrl(lat: Double, lon: Double) =
        "https://api.open-meteo.com/v1/forecast?latitude=${"%.4f".format(java.util.Locale.ROOT, lat)}&longitude=${"%.4f".format(java.util.Locale.ROOT, lon)}" +
            "&current=$NOW&hourly=$HOURLY&daily=$DAILY&timezone=auto&forecast_days=8"

    fun searchUrl(name: String, language: String = "en") =
        "https://geocoding-api.open-meteo.com/v1/search?name=${java.net.URLEncoder.encode(name.trim(), "UTF-8")}&count=10&language=$language&format=json"

    fun parseForecast(text: String): Forecast {
        val j = Json.parse(text)
        val c = j.obj("current") ?: error("No current weather")
        val now = Now(
            LocalDateTime.parse(c.str("time")), c.num("temperature_2m") ?: 0.0, c.num("apparent_temperature") ?: 0.0,
            (c.num("weather_code") ?: 3.0).toInt(), (c.num("is_day") ?: 1.0) == 1.0, (c.num("relative_humidity_2m") ?: 0.0).roundToInt(),
            c.num("wind_speed_10m") ?: 0.0, (c.num("wind_direction_10m") ?: 0.0).roundToInt(), c.num("pressure_msl") ?: 0.0, c.num("uv_index") ?: 0.0,
        )
        val h = j.obj("hourly")
        val ht = h.list("time")
        val hours = ht.indices.mapNotNull { i ->
            val t = ht[i] as? String ?: return@mapNotNull null
            Hour(
                LocalDateTime.parse(t), h.list("temperature_2m").getOrNull(i) as? Double ?: return@mapNotNull null,
                ((h.list("weather_code").getOrNull(i) as? Double) ?: 3.0).toInt(),
                ((h.list("precipitation_probability").getOrNull(i) as? Double) ?: 0.0).roundToInt(),
                (h.list("is_day").getOrNull(i) as? Double ?: 1.0) == 1.0,
            )
        }
        val d = j.obj("daily")
        val dt = d.list("time")
        val days = dt.indices.mapNotNull { i ->
            val t = dt[i] as? String ?: return@mapNotNull null
            fun clock(key: String) = (d.list(key).getOrNull(i) as? String)?.let { runCatching { LocalDateTime.parse(it).toLocalTime() }.getOrNull() }
            Day(
                LocalDate.parse(t), ((d.list("weather_code").getOrNull(i) as? Double) ?: 3.0).toInt(),
                d.list("temperature_2m_max").getOrNull(i) as? Double ?: return@mapNotNull null,
                d.list("temperature_2m_min").getOrNull(i) as? Double ?: return@mapNotNull null,
                ((d.list("precipitation_probability_max").getOrNull(i) as? Double) ?: 0.0).roundToInt(),
                clock("sunrise"), clock("sunset"), (d.list("uv_index_max").getOrNull(i) as? Double) ?: 0.0,
            )
        }
        return Forecast(now, hours, days, j.str("timezone") ?: "")
    }

    fun parseSearch(text: String): List<Place> = Json.parse(text).list("results").mapNotNull { r ->
        val name = r.str("name") ?: return@mapNotNull null
        val detail = listOfNotNull(r.str("admin1")?.takeIf { it != name }, r.str("country")).joinToString(", ")
        Place(name, detail, r.num("latitude") ?: return@mapNotNull null, r.num("longitude") ?: return@mapNotNull null)
    }
}

enum class TempUnit { C, F }
enum class SpeedUnit { KMH, MPH }

object Units {
    fun temp(c: Double, u: TempUnit): Int = (if (u == TempUnit.C) c else c * 9 / 5 + 32).roundToInt()
    fun tempText(c: Double, u: TempUnit) = "${temp(c, u)}°"
    fun speed(kmh: Double, u: SpeedUnit): Int = (if (u == SpeedUnit.KMH) kmh else kmh / 1.609344).roundToInt()
    fun speedName(u: SpeedUnit) = if (u == SpeedUnit.KMH) "km/h" else "mph"

    /** Where the wind blows from, as a compass point. */
    fun windPoint(deg: Int): String = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[(((deg % 360) + 382) % 360) / 45]

    fun uvWords(uv: Double) = when {
        uv < 3 -> "Low"; uv < 6 -> "Moderate"; uv < 8 -> "High"; uv < 11 -> "Very high"; else -> "Extreme"
    }

    fun humidityWords(h: Int) = when { h < 30 -> "Dry"; h < 60 -> "Comfortable"; h < 80 -> "Humid"; else -> "Very humid" }
}

object Age {
    /** "just now", "12 min ago", "3 h ago", "2 days ago". */
    fun words(fetchedAt: Long, now: Long): String {
        val m = Duration.ofMillis((now - fetchedAt).coerceAtLeast(0)).toMinutes()
        return when {
            m < 1 -> "just now"
            m < 60 -> "$m min ago"
            m < 60 * 24 -> "${m / 60} h ago"
            else -> "${m / 1440} day${if (m / 1440 == 1L) "" else "s"} ago"
        }
    }

    /** A forecast older than this is fetched again on opening. */
    const val STALE_MS = 20 * 60 * 1000L
}
