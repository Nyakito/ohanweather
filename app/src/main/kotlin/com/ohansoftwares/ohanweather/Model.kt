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
import com.ohansoftwares.ohanweather.core.Air
import com.ohansoftwares.ohanweather.core.Forecast
import com.ohansoftwares.ohanweather.core.OpenMeteo
import com.ohansoftwares.ohanweather.core.Place
import com.ohansoftwares.ohanweather.core.Places
import com.ohansoftwares.ohanweather.core.SpeedUnit
import com.ohansoftwares.ohanweather.core.TempUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume

/** One saved place and what we know about its weather. */
class City(place: Place) {
    var place by mutableStateOf(place)
    var forecast by mutableStateOf<Forecast?>(null)
    var air by mutableStateOf<Air?>(null)
    var fetchedAt by mutableStateOf(0L)
    var loading by mutableStateOf(false)
    /** Why the last refresh failed, in words, or null. */
    var problem by mutableStateOf<String?>(null)

    val key get() = Places.key(place)
    val stale get() = System.currentTimeMillis() - fetchedAt > Age.STALE_MS
}

/**
 * The saved places, the one on screen, and their forecasts.
 * With [demo] (debug builds only) it shows a fixed set of cities and saves nothing, for screenshots.
 */
class Model(private val context: Context, private val scope: CoroutineScope, private val demo: Boolean = false) {
    private val prefs = context.getSharedPreferences("weather", Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "cities").apply { mkdirs() }
    private val cities = HashMap<String, City>()

    var places by mutableStateOf<List<Place>>(emptyList())
        private set
    /** The page on screen. */
    var page by mutableStateOf(0)
        private set
    var temp by mutableStateOf(if (prefs.getString("temp", null) == "F") TempUnit.F else TempUnit.C)
        private set
    var speed by mutableStateOf(if (prefs.getString("speed", null) == "MPH") SpeedUnit.MPH else SpeedUnit.KMH)
        private set

    var morning by mutableStateOf(Store.morningOn(context))
        private set
    /** Minutes after midnight. */
    var morningAt by mutableStateOf(Store.morningAt(context))
        private set
    var rainAlert by mutableStateOf(Store.rainOn(context))
        private set

    /** A place opened from a link (OhanCompass, a maps app), shown before you choose to save it. */
    var visiting by mutableStateOf<City?>(null)
        private set

    var results by mutableStateOf<List<Place>>(emptyList())
        private set
    var searching by mutableStateOf(false)
        private set
    private var search: Job? = null

    init {
        if (demo) {
            places = listOf(
                Place("Lisbon", "Lisbon District, Portugal", 38.7223, -9.1393),
                Place("Reykjavík", "Capital Region, Iceland", 64.1355, -21.8954),
                Place("Tokyo", "Japan", 35.6895, 139.6917),
            )
        } else {
            migrate()
            places = Places.decode(prefs.getString("places", null))
            page = prefs.getInt("page", 0).coerceIn(0, (places.size - 1).coerceAtLeast(0))
        }
    }

    /** 0.1.0 kept one place and one forecast.json; they become the first saved city. */
    private fun migrate() {
        if (prefs.contains("places")) return
        val old = prefs.getString("place", null)?.let(Place::decode)
        val e = prefs.edit()
        if (old != null) {
            e.putString("places", Places.encode(listOf(old)))
            val key = Places.key(old)
            File(context.filesDir, "forecast.json").takeIf { it.exists() }?.renameTo(File(dir, "$key.json"))
            e.putLong("at:$key", prefs.getLong("fetchedAt", 0))
        } else e.putString("places", "")
        e.remove("place").remove("fetchedAt").apply()
    }

    private fun save() {
        if (demo) return
        prefs.edit().putString("places", Places.encode(places)).putInt("page", page).apply()
        Widgets.update(context)
    }

    /** The city for a place, with its saved forecast loaded the first time it's asked for. */
    fun city(p: Place): City = cities.getOrPut(Places.key(p)) {
        City(p).also { c ->
            if (!demo) {
                runCatching { File(dir, "${c.key}.json").takeIf { it.exists() }?.let { c.forecast = OpenMeteo.parseForecast(it.readText()) } }
                runCatching { File(dir, "${c.key}.air.json").takeIf { it.exists() }?.let { c.air = OpenMeteo.parseAir(it.readText()) } }
                c.fetchedAt = prefs.getLong("at:${c.key}", 0)
            }
        }
    }

    val current: City? get() = places.getOrNull(page)?.let(::city)

    /** Puts page [i] on screen, fetching its forecast if it's missing or old. */
    fun show(i: Int) {
        if (i !in places.indices) return
        if (page != i) { page = i; save() }
        val c = city(places[i])
        if (c.forecast == null || c.stale) refresh(c)
    }

    fun chooseTemp(u: TempUnit) { temp = u; prefs.edit().putString("temp", u.name).apply(); Widgets.update(context) }

    fun turnMorning(on: Boolean) { morning = on; prefs.edit().putBoolean("morning", on).apply(); Alerts.sync(context) }
    fun moveMorning(by: Int) {
        morningAt = ((morningAt + by) % 1440 + 1440) % 1440
        prefs.edit().putInt("morningAt", morningAt).apply()
        Alerts.sync(context)
    }
    /** HyperOS's Autostart switch for this app: false means alarms and refreshes are held back. */
    var autostart by mutableStateOf(Hyper.autostart(context))
        private set
    fun recheck() { autostart = Hyper.autostart(context) }
    fun openAutostart() = Hyper.openAutostart(context)

    fun turnRainAlert(on: Boolean) { rainAlert = on; prefs.edit().putBoolean("rain", on).apply(); Alerts.sync(context) }

    /** Who the alerts are for, in words. */
    val alertsFor: String? get() = if (demo) places.firstOrNull()?.name else Store.alertPlace(context)?.name

    /** Opens a shared place; if it's already saved, just goes to it. */
    fun visit(p: Place) {
        // The same place, or one within a few kilometres of it, is already saved: go there instead.
        val at = places.indexOfFirst { Places.key(it) == Places.key(p) || (!(it.lat == 0.0 && it.lon == 0.0) && near(it, p)) }
        if (at >= 0) { visiting = null; show(at); return }
        val c = City(p)
        visiting = c
        refresh(c)
        // A link with no name: ask the phone what the place is called.
        if (p.name == "Shared place" && !demo) scope.launch {
            withContext(Dispatchers.IO) { placeName(p.lat, p.lon) }?.let { n -> if (visiting === c) c.place = c.place.copy(name = n) }
        }
    }

    private fun near(a: Place, b: Place): Boolean {
        val r = FloatArray(1)
        Location.distanceBetween(a.lat, a.lon, b.lat, b.lon, r)
        return r[0] < 5_000
    }

    fun saveVisit() {
        val c = visiting ?: return
        visiting = null
        add(c.place)
    }

    fun closeVisit() {
        val c = visiting ?: return
        visiting = null
        // Not saved: forget its forecast too.
        if (!demo && places.none { Places.key(it) == c.key }) {
            File(dir, "${c.key}.json").delete(); File(dir, "${c.key}.air.json").delete()
            prefs.edit().remove("at:${c.key}").apply()
        }
    }
    fun chooseSpeed(u: SpeedUnit) { speed = u; prefs.edit().putString("speed", u.name).apply() }

    /** Saves a place (or finds it if it's already saved) and shows it. */
    fun add(p: Place) {
        places = Places.add(places, p)
        val i = places.indexOfFirst { Places.key(it) == Places.key(p) }
        city(places[i]).place = places[i]
        page = i
        save()
        show(i)
    }

    fun remove(p: Place) {
        val key = Places.key(p)
        val on = places.getOrNull(page)?.let(Places::key)
        places = places.filter { Places.key(it) != key }
        cities.remove(key)
        if (!demo) {
            File(dir, "$key.json").delete(); File(dir, "$key.air.json").delete()
            prefs.edit().remove("at:$key").apply()
        }
        page = places.indexOfFirst { Places.key(it) == on }.takeIf { it >= 0 } ?: page.coerceAtMost((places.size - 1).coerceAtLeast(0))
        save()
    }

    fun refresh(c: City? = current) {
        c ?: return
        if (c.loading) return
        c.loading = true
        c.problem = null
        scope.launch {
            var target = c.place
            if (target.mine) {
                val found = locate()
                if (found == null) {
                    // Keep the last place we knew, if there is one.
                    if (target.lat == 0.0 && target.lon == 0.0) { c.problem = "Couldn't find your location. Turn on Location, or search for a city."; c.loading = false; return@launch }
                } else {
                    target = found
                    c.place = found
                    places = places.map { if (it.mine) found else it }
                    save()
                }
            }
            // Air quality comes from its own server; if it fails, the forecast still shows.
            val air = async(Dispatchers.IO) { runCatching { get(OpenMeteo.airUrl(target.lat, target.lon)) }.getOrNull() }
            val text = withContext(Dispatchers.IO) { runCatching { get(OpenMeteo.forecastUrl(target.lat, target.lon)) } }
            text.onSuccess { t ->
                val f = runCatching { OpenMeteo.parseForecast(t) }.getOrNull()
                if (f == null) c.problem = "The forecast came back garbled. Pull to try again."
                else {
                    c.forecast = f
                    c.fetchedAt = System.currentTimeMillis()
                    if (!demo) {
                        prefs.edit().putLong("at:${c.key}", c.fetchedAt).apply()
                        withContext(Dispatchers.IO) { runCatching { File(dir, "${c.key}.json").writeText(t) } }
                        Widgets.update(context)
                    }
                }
            }.onFailure { c.problem = if (c.forecast != null) "Offline. Showing the last forecast." else "No connection. Connect to the internet and pull to refresh." }
            air.await()?.let { a ->
                OpenMeteo.parseAir(a)?.let { parsed ->
                    c.air = parsed
                    if (!demo) withContext(Dispatchers.IO) { runCatching { File(dir, "${c.key}.air.json").writeText(a) } }
                }
            }
            c.loading = false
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

    /** Adds the phone's approximate location as the first place, or goes to it. */
    fun useMyLocation() {
        val mine = places.firstOrNull { it.mine }
        if (mine != null) { show(places.indexOf(mine)); refresh(city(mine)) }
        else add(Place("Your location", "", 0.0, 0.0, mine = true))
    }

    /** Location was refused: say so on the page that needed it. */
    fun locationRefused() { current?.problem = "Location wasn't allowed. Search for a city instead." }

    @SuppressLint("MissingPermission")
    private suspend fun locate(): Place? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val provider = when {
            Build.VERSION.SDK_INT >= 31 && lm.isProviderEnabled(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> null
        }
        val loc: Location = runCatching<Location?> {
            if (provider == null) null
            else withTimeoutOrNull(8000) {
                suspendCancellableCoroutine<Location?> { cont ->
                    val cancel = CancellationSignal()
                    cont.invokeOnCancellation { cancel.cancel() }
                    lm.getCurrentLocation(provider, cancel, context.mainExecutor) { cont.resume(it) }
                }
            } ?: lm.getLastKnownLocation(provider)
        }.getOrNull() ?: return null
        val name = withContext(Dispatchers.IO) { placeName(loc.latitude, loc.longitude) }
        return Place(name ?: "Your location", "", loc.latitude, loc.longitude, mine = true)
    }

    @Suppress("DEPRECATION")
    private fun placeName(lat: Double, lon: Double): String? = runCatching {
        if (!Geocoder.isPresent()) return null
        Geocoder(context, Locale.getDefault()).getFromLocation(lat, lon, 1)?.firstOrNull()?.let { it.locality ?: it.subAdminArea ?: it.adminArea }
    }.getOrNull()

    private fun get(url: String): String = Store.get(url)
}
