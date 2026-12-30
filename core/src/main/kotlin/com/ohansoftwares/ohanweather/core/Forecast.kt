package com.ohansoftwares.ohanweather.core

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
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
    /** Metres. Null in forecasts saved by older versions. */
    val visibility: Double? = null,
    val dew: Double? = null,
    /** Percent of the sky covered. */
    val cloud: Int? = null,
)

/** [rain] is the chance in percent, [mm] how much is expected in the hour. */
data class Hour(val time: LocalDateTime, val temp: Double, val code: Int, val rain: Int, val day: Boolean, val mm: Double = 0.0)

data class Day(
    val date: LocalDate, val code: Int, val high: Double, val low: Double, val rain: Int,
    val sunrise: LocalTime?, val sunset: LocalTime?, val uv: Double,
)

/** Rain in one 15-minute step, for the rain alert. */
data class Quarter(val time: LocalDateTime, val mm: Double)

data class Forecast(val now: Now, val hours: List<Hour>, val days: List<Day>, val timezone: String, val quarters: List<Quarter> = emptyList()) {
    /** The place's own time zone, falling back to UTC for odd answers. */
    val zone: ZoneId get() = runCatching { ZoneId.of(timezone) }.getOrDefault(ZoneOffset.UTC)

    /** The next [n] hours from [at] (the place's clock now; a saved forecast's own "now" goes stale). */
    fun next(n: Int = 24, at: LocalDateTime = now.time): List<Hour> {
        val from = at.withMinute(0).withSecond(0).withNano(0)
        return hours.filter { !it.time.isBefore(from) }.take(n)
    }

    fun today(at: LocalDateTime = now.time): Day? = days.firstOrNull { it.date == at.toLocalDate() } ?: days.firstOrNull()
    val today: Day? get() = today()
}

/** Air quality on the US AQI scale, the one most people have seen. */
data class Air(val aqi: Int, val pm25: Double?, val pm10: Double?, val ozone: Double?, val no2: Double?) {
    val words: String get() = when {
        aqi <= 50 -> "Good"; aqi <= 100 -> "Moderate"; aqi <= 150 -> "Unhealthy for some"
        aqi <= 200 -> "Unhealthy"; aqi <= 300 -> "Very unhealthy"; else -> "Hazardous"
    }
    /** Worth a red mark: very unhealthy or worse. */
    val danger: Boolean get() = aqi > 200
    val advice: String get() = when {
        aqi <= 50 -> "Fine for everyone"
        aqi <= 100 -> "Fine for most people"
        aqi <= 150 -> "Sensitive people should take it easy outside"
        aqi <= 200 -> "Cut down on long efforts outdoors"
        else -> "Stay inside if you can"
    }
}

/** Where the sun is between sunrise and sunset. */
object SunArc {
    /** 0 at sunrise, 1 at sunset; below 0 before dawn and above 1 after dusk. Null without both times. */
    fun fraction(rise: LocalTime?, set: LocalTime?, at: LocalTime): Double? {
        if (rise == null || set == null || !set.isAfter(rise)) return null
        val span = Duration.between(rise, set).seconds.toDouble()
        return Duration.between(rise, at).seconds / span
    }

    fun daylight(rise: LocalTime?, set: LocalTime?): Duration? =
        if (rise == null || set == null || !set.isAfter(rise)) null else Duration.between(rise, set)

    /** "10 h 42 min". */
    fun words(d: Duration) = "${d.toHours()} h ${d.toMinutesPart()} min"
}

/** A sentence about rain in the hours ahead. */
object Rain {
    /** Rain counts when it's likely (half or more) and actually measurable. */
    fun wet(h: Hour) = h.rain >= 50 && h.mm >= 0.1

    /** [wetNow]: it's raining or drizzling at the moment, whatever the hours say. */
    fun summary(hours: List<Hour>, wetNow: Boolean = false): String {
        if (hours.isEmpty()) return "No rain data"
        val first = hours.indexOfFirst(::wet)
        if (first < 0) return when {
            wetNow -> "Light rain now, little more to come"
            hours.any { it.rain >= 30 || it.mm >= 0.1 } -> "A small chance of rain"
            else -> "No rain expected"
        }
        if (first == 0) {
            val stop = hours.indexOfFirst { !wet(it) }
            return if (stop < 0) "Rain for the next ${hours.size} hours" else "Rain until ${clock(hours[stop].time)}"
        }
        return "Rain likely from ${clock(hours[first].time)}"
    }

    private fun clock(t: LocalDateTime) = "%02d:00".format(t.hour)

    /** Enough rain in 15 minutes to need a coat. */
    const val QUARTER_MM = 0.1

    /**
     * Minutes until rain starts, when it's dry now and rain comes within [within] minutes; otherwise null.
     * Used for the rain alert, so it stays quiet while it's already raining.
     */
    fun soon(quarters: List<Quarter>, at: LocalDateTime, within: Int = 60): Int? {
        val now = quarters.lastOrNull { !it.time.isAfter(at) } ?: return null
        if (now.mm >= QUARTER_MM) return null
        val first = quarters.firstOrNull { it.time.isAfter(at) && it.mm >= QUARTER_MM } ?: return null
        val minutes = java.time.Duration.between(at, first.time).toMinutes().toInt()
        return if (minutes in 0..within) minutes else null
    }

    /** "Rain in about 30 minutes", rounded to five. */
    fun soonWords(minutes: Int) = when {
        minutes < 8 -> "Rain is about to start"
        else -> "Rain in about ${(minutes + 2) / 5 * 5} minutes"
    }
}

/** The words of the morning notification. */
object Brief {
    fun morning(place: String, f: Forecast, u: TempUnit, at: LocalDateTime): Pair<String, String> {
        val day = f.today(at)
        val title = if (day == null) "$place: ${Units.tempText(f.now.temp, u)}"
        else "$place: ${Wmo.of(day.code).words}, ${Units.tempText(day.high, u)} / ${Units.tempText(day.low, u)}"
        val left = f.next(24, at).takeWhile { it.time.toLocalDate() == at.toLocalDate() }
        val rain = Rain.summary(left.ifEmpty { f.next(6, at) }, Wmo.of(f.now.code).sky.let { it == Sky.RAIN || it == Sky.DRIZZLE || it == Sky.STORM })
        val uv = day?.uv?.takeIf { it >= 6 }?.let { " UV ${it.roundToInt()}, ${Units.uvWords(it).lowercase()}." } ?: ""
        val body = "Now ${Units.tempText(f.now.temp, u)}, feels like ${Units.tempText(f.now.feels, u)}. $rain.$uv"
        return title to body
    }
}

/** A place shared as a geo: link, as maps and OhanCompass send them. */
object Geo {
    /** "geo:38.7,-9.1", "geo:38.7,-9.1?z=12", "geo:0,0?q=38.7,-9.1(Home)"; null without usable numbers. */
    fun parse(uri: String): Place? {
        if (!uri.startsWith("geo:", ignoreCase = true)) return null
        val rest = java.net.URLDecoder.decode(uri.substring(4).replace("+", "%2B"), "UTF-8")
        val path = rest.substringBefore('?').substringBefore(';')
        val q = rest.substringAfter('?', "").split('&').firstOrNull { it.startsWith("q=") }?.removePrefix("q=")
        val label = q?.substringAfter('(', "")?.substringBefore(')')?.trim()?.ifEmpty { null }
        fun pair(s: String): Pair<Double, Double>? {
            val parts = s.substringBefore('(').split(',').map { it.trim() }
            if (parts.size < 2) return null
            val lat = parts[0].toDoubleOrNull() ?: return null
            val lon = parts[1].toDoubleOrNull() ?: return null
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
            return lat to lon
        }
        val fromQ = q?.let(::pair)
        val fromPath = pair(path)?.takeIf { it.first != 0.0 || it.second != 0.0 }
        val (lat, lon) = fromQ ?: fromPath ?: return null
        return Place(label ?: "Shared place", "%.4f, %.4f".format(java.util.Locale.ROOT, lat, lon), lat, lon)
    }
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

/** Saved places, in the order they're swiped through; the phone's own location is always first. */
object Places {
    fun encode(list: List<Place>) = list.joinToString("\n") { it.encode() }
    fun decode(s: String?): List<Place> = s.orEmpty().split('\n').filter { it.isNotBlank() }.mapNotNull(Place::decode)

    /** Two searches for the same city give the same key; the phone's location has one key wherever it is. */
    fun key(p: Place) = if (p.mine) "mine" else "%.2f,%.2f".format(java.util.Locale.ROOT, p.lat, p.lon)

    /** Adds [p] (or swaps in the new copy of the same place), keeping "mine" at the front. */
    fun add(list: List<Place>, p: Place): List<Place> {
        val rest = list.filter { key(it) != key(p) }
        return if (p.mine) listOf(p) + rest else rest.filter { it.mine } + (rest.filterNot { it.mine } + p)
    }
}

object OpenMeteo {
    private const val NOW = "temperature_2m,relative_humidity_2m,apparent_temperature,is_day,weather_code,wind_speed_10m,wind_direction_10m,pressure_msl,uv_index,visibility,dew_point_2m,cloud_cover"
    private const val HOURLY = "temperature_2m,weather_code,precipitation_probability,is_day,precipitation"
    private const val DAILY = "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,sunrise,sunset,uv_index_max"

    /** Always metric: the app converts, so changing units needs no new download. */
    fun forecastUrl(lat: Double, lon: Double) =
        "https://api.open-meteo.com/v1/forecast?latitude=${"%.4f".format(java.util.Locale.ROOT, lat)}&longitude=${"%.4f".format(java.util.Locale.ROOT, lon)}" +
            "&current=$NOW&hourly=$HOURLY&daily=$DAILY&minutely_15=precipitation&forecast_minutely_15=16&timezone=auto&forecast_days=8"

    fun airUrl(lat: Double, lon: Double) =
        "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=${"%.4f".format(java.util.Locale.ROOT, lat)}&longitude=${"%.4f".format(java.util.Locale.ROOT, lon)}" +
            "&current=us_aqi,pm2_5,pm10,ozone,nitrogen_dioxide&timezone=auto"

    fun parseAir(text: String): Air? {
        val c = Json.parse(text).obj("current") ?: return null
        val aqi = c.num("us_aqi") ?: return null
        return Air(aqi.roundToInt(), c.num("pm2_5"), c.num("pm10"), c.num("ozone"), c.num("nitrogen_dioxide"))
    }

    fun searchUrl(name: String, language: String = "en") =
        "https://geocoding-api.open-meteo.com/v1/search?name=${java.net.URLEncoder.encode(name.trim(), "UTF-8")}&count=10&language=$language&format=json"

    fun parseForecast(text: String): Forecast {
        val j = Json.parse(text)
        val c = j.obj("current") ?: error("No current weather")
        val now = Now(
            LocalDateTime.parse(c.str("time")), c.num("temperature_2m") ?: 0.0, c.num("apparent_temperature") ?: 0.0,
            (c.num("weather_code") ?: 3.0).toInt(), (c.num("is_day") ?: 1.0) == 1.0, (c.num("relative_humidity_2m") ?: 0.0).roundToInt(),
            c.num("wind_speed_10m") ?: 0.0, (c.num("wind_direction_10m") ?: 0.0).roundToInt(), c.num("pressure_msl") ?: 0.0, c.num("uv_index") ?: 0.0,
            c.num("visibility"), c.num("dew_point_2m"), c.num("cloud_cover")?.roundToInt(),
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
                (h.list("precipitation").getOrNull(i) as? Double) ?: 0.0,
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
        val m = j.obj("minutely_15")
        val quarters = m.list("time").indices.mapNotNull { i ->
            val t = m.list("time")[i] as? String ?: return@mapNotNull null
            Quarter(LocalDateTime.parse(t), (m.list("precipitation").getOrNull(i) as? Double) ?: return@mapNotNull null)
        }
        return Forecast(now, hours, days, j.str("timezone") ?: "", quarters)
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

    /** Visibility in the speed choice's distance: metres under 1 km, then km or miles. */
    fun distanceText(m: Double, u: SpeedUnit): String = when {
        u == SpeedUnit.KMH && m < 1000 -> "${(m / 10).roundToInt() * 10} m"
        u == SpeedUnit.KMH -> if (m < 10_000) "%.1f km".format(java.util.Locale.ROOT, m / 1000) else "${(m / 1000).roundToInt()} km"
        m < 16_093 -> "%.1f mi".format(java.util.Locale.ROOT, m / 1609.344)
        else -> "${(m / 1609.344).roundToInt()} mi"
    }

    fun visibilityWords(m: Double) = when { m < 1000 -> "Fog"; m < 4000 -> "Hazy"; m < 10_000 -> "Fair"; else -> "Clear" }
    fun cloudWords(c: Int) = when { c < 10 -> "Clear sky"; c < 40 -> "A few clouds"; c < 75 -> "Partly cloudy"; c < 95 -> "Mostly cloudy"; else -> "Overcast" }

    /** How the air feels from its dew point; when the air is nearly at its dew point, mist is near. */
    fun dewWords(dewC: Double, airC: Double) = when {
        airC - dewC < 2 -> "Damp, mist likely"
        dewC < 16 -> "Comfortable"
        dewC < 20 -> "Sticky"
        else -> "Muggy"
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
