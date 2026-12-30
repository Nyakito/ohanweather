package com.ohansoftwares.ohanweather

import android.content.Context
import android.content.SharedPreferences
import com.ohansoftwares.ohanweather.core.Forecast
import com.ohansoftwares.ohanweather.core.OpenMeteo
import com.ohansoftwares.ohanweather.core.Place
import com.ohansoftwares.ohanweather.core.Places
import com.ohansoftwares.ohanweather.core.TempUnit
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** What the app, the widget and the alerts share: saved places, saved forecasts and the alert settings. */
object Store {
    fun prefs(c: Context): SharedPreferences = c.getSharedPreferences("weather", Context.MODE_PRIVATE)
    fun dir(c: Context) = File(c.filesDir, "cities").apply { mkdirs() }

    fun places(c: Context): List<Place> = Places.decode(prefs(c).getString("places", null))
    fun temp(c: Context) = if (prefs(c).getString("temp", null) == "F") TempUnit.F else TempUnit.C

    /** The widget shows your first place. */
    fun widgetPlace(c: Context) = places(c).firstOrNull()?.takeIf { usable(it) }

    /** Alerts are for where you are: your location as last found by the app, or else your first place. */
    fun alertPlace(c: Context) = places(c).let { list -> list.firstOrNull { it.mine && usable(it) } ?: list.firstOrNull { usable(it) } }

    /** "Your location" before it was ever found has no coordinates yet. */
    private fun usable(p: Place) = !(p.lat == 0.0 && p.lon == 0.0)

    fun cached(c: Context, p: Place): Forecast? = runCatching {
        File(dir(c), "${Places.key(p)}.json").takeIf { it.exists() }?.let { OpenMeteo.parseForecast(it.readText()) }
    }.getOrNull()

    fun fetchedAt(c: Context, p: Place) = prefs(c).getLong("at:${Places.key(p)}", 0)

    /** Downloads and keeps a fresh forecast for [p], or returns null when offline. */
    fun fetch(c: Context, p: Place): Forecast? {
        val text = runCatching { get(OpenMeteo.forecastUrl(p.lat, p.lon)) }.getOrNull() ?: return null
        val f = runCatching { OpenMeteo.parseForecast(text) }.getOrNull() ?: return null
        keep(c, p, text)
        return f
    }

    fun keep(c: Context, p: Place, text: String) {
        val key = Places.key(p)
        runCatching { File(dir(c), "$key.json").writeText(text) }
        prefs(c).edit().putLong("at:$key", System.currentTimeMillis()).apply()
    }

    /** A cached forecast younger than [maxAgeMs], or a fresh one. */
    fun recent(c: Context, p: Place, maxAgeMs: Long): Forecast? {
        if (System.currentTimeMillis() - fetchedAt(c, p) < maxAgeMs) cached(c, p)?.let { return it }
        return fetch(c, p) ?: cached(c, p)
    }

    fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "OhanWeather")
        try {
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }

    // Alert settings.
    fun morningOn(c: Context) = prefs(c).getBoolean("morning", false)
    /** Minutes after midnight; 07:00 unless changed. */
    fun morningAt(c: Context) = prefs(c).getInt("morningAt", 7 * 60)
    fun rainOn(c: Context) = prefs(c).getBoolean("rain", false)
}
