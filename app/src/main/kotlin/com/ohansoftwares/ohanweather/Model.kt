package com.ohansoftwares.ohanweather

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ohansoftwares.ohanweather.core.Age
import com.ohansoftwares.ohanweather.core.Forecast
import com.ohansoftwares.ohanweather.core.OpenMeteo
import com.ohansoftwares.ohanweather.core.Place
import com.ohansoftwares.ohanweather.core.SpeedUnit
import com.ohansoftwares.ohanweather.core.TempUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.coroutines.resume

/** The forecast on screen, where it is for, and how fresh it is. */
class Model(private val context: Context, private val scope: CoroutineScope) {
    private val prefs = context.getSharedPreferences("weather", Context.MODE_PRIVATE)
    private val cache = File(context.filesDir, "forecast.json")

    var place by mutableStateOf(prefs.getString("place", null)?.let(Place::decode))
        private set
    var forecast by mutableStateOf<Forecast?>(null)
        private set
    var fetchedAt by mutableStateOf(prefs.getLong("fetchedAt", 0))
        private set
    var loading by mutableStateOf(false)
        private set
    /** Why the last refresh failed, in words, or null. */
    var problem by mutableStateOf<String?>(null)
    var temp by mutableStateOf(if (prefs.getString("temp", null) == "F") TempUnit.F else TempUnit.C)
        private set
    var speed by mutableStateOf(if (prefs.getString("speed", null) == "MPH") SpeedUnit.MPH else SpeedUnit.KMH)
        private set

    var results by mutableStateOf<List<Place>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    private var search: Job? = null

    init {
        // Show the last forecast straight away, then refresh if it is old.
        runCatching { if (cache.exists()) forecast = OpenMeteo.parseForecast(cache.readText()) }
    }

    val stale get() = System.currentTimeMillis() - fetchedAt > Age.STALE_MS

    fun chooseTemp(u: TempUnit) { temp = u; prefs.edit().putString("temp", u.name).apply() }
    fun chooseSpeed(u: SpeedUnit) { speed = u; prefs.edit().putString("speed", u.name).apply() }

    fun choose(p: Place) {
        place = p
        prefs.edit().putString("place", p.encode()).apply()
        forecast = null
        refresh()
    }

    fun refresh() {
        val p = place ?: return
        if (loading) return
        loading = true
        problem = null
        scope.launch {
            val target = if (p.mine) locate() ?: p else p
            if (p.mine && target !== p) { place = target; prefs.edit().putString("place", target.encode()).apply() }
            val text = withContext(Dispatchers.IO) { runCatching { get(OpenMeteo.forecastUrl(target.lat, target.lon)) } }
            text.onSuccess { t ->
                val f = runCatching { OpenMeteo.parseForecast(t) }.getOrNull()
                if (f == null) problem = "The forecast came back garbled. Pull to try again."
                else {
                    forecast = f
                    fetchedAt = System.currentTimeMillis()
                    prefs.edit().putLong("fetchedAt", fetchedAt).apply()
                    withContext(Dispatchers.IO) { runCatching { cache.writeText(t) } }
                }
            }.onFailure { problem = if (forecast != null) "Offline. Showing the last forecast." else "No connection. Connect to the internet and pull to refresh." }
            loading = false
        }
    }

    fun search(q: String) {
        search?.cancel()
        if (q.isBlank()) { results = emptyList(); searching = false; return }
        search = scope.launch {
            delay(350)
            searching = true
            val lang = Locale.getDefault().language.ifEmpty { "en" }
            results = withContext(Dispatchers.IO) { runCatching { OpenMeteo.parseSearch(get(OpenMeteo.searchUrl(q, lang))) }.getOrDefault(emptyList()) }
            searching = false
        }
    }

    /** Use the phone's approximate location from now on. */
    fun useMyLocation() = choose(Place("Your location", "", 0.0, 0.0, mine = true))

    @SuppressLint("MissingPermission")
    private suspend fun locate(): Place? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val provider = when {
            Build.VERSION.SDK_INT >= 31 && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> null
        }
        val loc: Location? = runCatching {
            if (provider == null) null
            else withTimeoutOrNull(8000) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val cancel = CancellationSignal()
                    cont.invokeOnCancellation { cancel.cancel() }
                    lm.getCurrentLocation(provider, cancel, context.mainExecutor) { cont.resume(it) }
                }
            } ?: lm.getLastKnownLocation(provider)
        }.getOrNull()
        if (loc == null) { problem = "Couldn't find your location. Turn on Location, or search for a city."; return null }
        val name = withContext(Dispatchers.IO) { placeName(loc.latitude, loc.longitude) }
        return Place(name ?: "Your location", "", loc.latitude, loc.longitude, mine = true)
    }

    @Suppress("DEPRECATION")
    private fun placeName(lat: Double, lon: Double): String? = runCatching {
        if (!Geocoder.isPresent()) return null
        Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
    }.getOrNull()

    private fun get(url: String): String {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        c.setRequestProperty("User-Agent", "OhanWeather")
        try {
            if (c.responseCode != 200) error("HTTP ${c.responseCode}")
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally { c.disconnect() }
    }
}
