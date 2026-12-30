package com.ohansoftwares.ohanweather.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ohansoftwares.ohanweather.Model
import com.ohansoftwares.ohanweather.core.Age
import com.ohansoftwares.ohanweather.core.Day
import com.ohansoftwares.ohanweather.core.Forecast
import com.ohansoftwares.ohanweather.core.SpeedUnit
import com.ohansoftwares.ohanweather.core.TempUnit
import com.ohansoftwares.ohanweather.core.Units
import com.ohansoftwares.ohanweather.core.Wmo
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun WeatherScreen(model: Model, onLocate: () -> Unit) {
    var places by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Black)) {
        val f = model.forecast
        when {
            model.place == null -> Welcome(onLocate = onLocate, onSearch = { places = true })
            f == null -> Waiting(model)
            else -> Pull(model) { Main(model, f, onPlaces = { places = true }, onSettings = { settings = true }) }
        }
        Panel(places, onClose = { if (model.place != null) places = false }, title = "Place") {
            PlacePicker(model, onLocate = { onLocate(); places = false }, onDone = { places = false })
        }
        Panel(settings, onClose = { settings = false }, title = "Units") {
            Caption("Temperature", Modifier.padding(start = 6.dp, bottom = 8.dp))
            Choice(listOf(TempUnit.C, TempUnit.F), model.temp, { if (it == TempUnit.C) "°C" else "°F" }, Modifier.fillMaxWidth()) { model.chooseTemp(it) }
            Spacer(Modifier.height(16.dp))
            Caption("Wind", Modifier.padding(start = 6.dp, bottom = 8.dp))
            Choice(listOf(SpeedUnit.KMH, SpeedUnit.MPH), model.speed, Units::speedName, Modifier.fillMaxWidth()) { model.chooseSpeed(it) }
            Spacer(Modifier.height(20.dp))
            Say("Forecasts come from Open-Meteo.com. Only the place's latitude and longitude are sent.", size = 13.sp, color = Faint)
            Spacer(Modifier.height(16.dp))
            Pill("Done", Modifier.fillMaxWidth()) { settings = false }
        }
    }
}

/** Pull down from the top to refresh: a dot spinner follows your finger. */
@Composable
private fun Pull(model: Model, content: @Composable () -> Unit) {
    var pull by remember { mutableFloatStateOf(0f) }
    val limit = 260f
    val conn = remember(model) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pull > 0 && available.y < 0) { val used = maxOf(available.y, -pull); pull += used; return Offset(0f, used) }
                return Offset.Zero
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0) { pull = (pull + available.y * 0.5f).coerceAtMost(limit); return Offset(0f, available.y) }
                return Offset.Zero
            }
            override suspend fun onPreFling(available: Velocity): Velocity {
                if (pull > limit * 0.6f) model.refresh()
                pull = 0f
                return Velocity.Zero
            }
        }
    }
    val shown by animateFloatAsState(if (model.loading) limit * 0.6f else pull, label = "pull")
    Box(Modifier.fillMaxSize().nestedScroll(conn)) {
        Box(Modifier.offset(y = (shown / 3).dp)) { content() }
        if (shown > 4f) Spinner(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = (shown / 6).dp), spinning = model.loading, progress = shown / limit)
    }
}

@Composable
private fun Spinner(modifier: Modifier, spinning: Boolean, progress: Float) {
    val t by rememberInfiniteTransition(label = "spin").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "a")
    Canvas(modifier.size(36.dp).rotate(if (spinning) t else progress * 270f)) {
        val n = 8
        for (k in 0 until n) {
            val a = Math.toRadians(k * 360.0 / n)
            val r = size.width * 0.36f
            val on = spinning || k < (progress * n).roundToInt()
            drawCircle(if (on) White.copy(alpha = 0.25f + 0.75f * k / n) else Faint, 2.6.dp.toPx(), Offset(center.x + r * kotlin.math.cos(a).toFloat(), center.y + r * kotlin.math.sin(a).toFloat()))
        }
    }
}

@Composable
private fun Main(model: Model, f: Forecast, onPlaces: () -> Unit, onSettings: () -> Unit) {
    val now = f.now
    val cond = Wmo.of(now.code)
    val t = model.temp
    val today = f.today
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).press("Change place", sink = 0.97f, onClick = onPlaces).padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (model.place?.mine == true) { Icon(Icons.PIN, size = 18.dp, color = Grey); Spacer(Modifier.width(6.dp)) }
                Say(model.place?.name ?: "", size = 20.sp, weight = 500, lines = 1)
            }
            RoundButton(Icons.SETTINGS, "Units", size = 44.dp, onClick = onSettings)
        }
        val age = Age.words(model.fetchedAt, System.currentTimeMillis())
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (model.problem != null) { LiveDot(size = 6.dp); Spacer(Modifier.width(8.dp)) }
            val where = model.place?.detail?.takeIf { it.isNotBlank() }?.let { "$it · " } ?: ""
            Say(model.problem ?: "${where}Updated $age", size = 13.sp, color = if (model.problem != null) Grey else Faint, lines = 1)
        }

        // Now
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            DotText(Units.tempText(now.temp, t), Modifier.weight(1f), size = 112.sp)
            SkyIcon(cond.sky, now.day, 116.dp)
        }
        Say(cond.words, Modifier.padding(horizontal = 20.dp), size = 24.sp, weight = 500)
        Say(
            "Feels ${Units.tempText(now.feels, t)}" + (today?.let { " · High ${Units.tempText(it.high, t)} · Low ${Units.tempText(it.low, t)}" } ?: ""),
            Modifier.padding(horizontal = 20.dp, vertical = 4.dp), size = 15.sp, color = Grey,
        )

        Spacer(Modifier.height(28.dp))
        Caption("Next 24 hours", Modifier.padding(start = 24.dp, bottom = 10.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(f.next(24)) { h ->
                val first = h == f.next(1).firstOrNull()
                Column(Modifier.width(62.dp).card(22.dp, if (first) Raised else Card).padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Say(if (first) "Now" else h.time.hour.toString().padStart(2, '0'), size = 13.sp, color = if (first) White else Grey, weight = 500)
                    Spacer(Modifier.height(8.dp))
                    SkyIcon(Wmo.of(h.code).sky, h.day, 30.dp, faintDots = false)
                    Spacer(Modifier.height(8.dp))
                    DotText(Units.tempText(h.temp, t), size = 18.sp)
                    Spacer(Modifier.height(4.dp))
                    Say(if (h.rain >= 20) "${h.rain}%" else " ", size = 12.sp, color = Grey)
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        Caption("Next 7 days", Modifier.padding(start = 24.dp, bottom = 10.dp))
        Week(f.days.take(8), t, Modifier.padding(horizontal = 16.dp))

        Spacer(Modifier.height(24.dp))
        Caption("Details", Modifier.padding(start = 24.dp, bottom = 10.dp))
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Detail("Wind", "${Units.speed(now.wind, model.speed)}", Units.speedName(model.speed), "From the ${Units.windPoint(now.windFrom)}", Modifier.weight(1f)) {
                    // An arrow pointing where the wind blows to.
                    Icon("M12 4v16M6.500 14.500 12 20l5.500-5.500", Modifier.rotate(now.windFrom.toFloat()), size = 22.dp, color = Grey)
                }
                Detail("Humidity", "${now.humidity}", "%", Units.humidityWords(now.humidity), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Detail("UV index", "${now.uv.roundToInt()}", "", Units.uvWords(today?.uv ?: now.uv) + " today", Modifier.weight(1f))
                Detail("Pressure", "${now.pressure.roundToInt()}", "hPa", if (now.pressure >= 1013) "High" else "Low", Modifier.weight(1f))
            }
            if (today?.sunrise != null && today.sunset != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Detail("Sunrise", today.sunrise.toString(), "", "", Modifier.weight(1f))
                Detail("Sunset", today.sunset.toString(), "", "", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(24.dp))
        Say("Weather data by Open-Meteo.com", Modifier.fillMaxWidth(), size = 12.sp, color = Faint, align = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
    }
}

/** Seven rows, each with a dotted bar from the week's lowest to highest temperature. */
@Composable
private fun Week(days: List<Day>, t: TempUnit, modifier: Modifier) {
    val lo = days.minOfOrNull { it.low } ?: 0.0
    val hi = days.maxOfOrNull { it.high } ?: 1.0
    Column(modifier.card()) {
        days.forEachIndexed { i, d ->
            if (i > 0) Rule()
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Say(dayName(d.date, i), Modifier.width(58.dp), size = 16.sp, weight = if (i == 0) 500 else 400)
                SkyIcon(Wmo.of(d.code).sky, true, 26.dp, faintDots = false)
                Say(if (d.rain >= 20) "${d.rain}%" else "", Modifier.width(48.dp), size = 13.sp, color = Grey, align = TextAlign.End)
                Spacer(Modifier.width(10.dp))
                Say(Units.tempText(d.low, t), Modifier.width(38.dp), size = 15.sp, color = Grey, align = TextAlign.End)
                Range(lo, hi, d.low, d.high, Modifier.weight(1f).height(14.dp).padding(horizontal = 10.dp))
                Say(Units.tempText(d.high, t), Modifier.width(38.dp), size = 15.sp)
            }
        }
    }
}

@Composable
private fun Range(lo: Double, hi: Double, a: Double, b: Double, modifier: Modifier) {
    Canvas(modifier) {
        val n = 16
        val span = (hi - lo).coerceAtLeast(1.0)
        val from = ((a - lo) / span * (n - 1)).roundToInt(); val to = ((b - lo) / span * (n - 1)).roundToInt()
        val pitch = size.width / n
        for (k in 0 until n) drawCircle(if (k in from..to) White else Raised, pitch * 0.3f, Offset((k + 0.5f) * pitch, size.height / 2))
    }
}

private fun dayName(d: LocalDate, i: Int) = if (i == 0) "Today" else d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())

@Composable
private fun Detail(title: String, value: String, unit: String, words: String, modifier: Modifier, extra: (@Composable () -> Unit)? = null) {
    Column(modifier.card(22.dp).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caption(title, Modifier.weight(1f))
            extra?.invoke()
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            DotText(value, size = 30.sp)
            if (unit.isNotEmpty()) Say(" $unit", size = 14.sp, color = Grey)
        }
        if (words.isNotEmpty()) Say(words, size = 13.sp, color = Grey)
    }
}

@Composable
private fun Welcome(onLocate: () -> Unit, onSearch: () -> Unit) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(28.dp), verticalArrangement = Arrangement.Center) {
        SkyIcon(com.ohansoftwares.ohanweather.core.Sky.PARTLY, true, 120.dp)
        Spacer(Modifier.height(24.dp))
        DotText("Weather", size = 40.sp)
        Spacer(Modifier.height(12.dp))
        Say("See the forecast where you are, or for any city.", size = 17.sp, color = Grey)
        Spacer(Modifier.height(28.dp))
        Pill("Use my location", Modifier.fillMaxWidth(), onClick = onLocate)
        Spacer(Modifier.height(10.dp))
        Pill("Search for a city", Modifier.fillMaxWidth(), dark = true, onClick = onSearch)
    }
}

@Composable
private fun Waiting(model: Model) {
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        if (model.problem == null) {
            Spinner(Modifier, spinning = true, progress = 1f)
            Spacer(Modifier.height(16.dp))
            Say("Getting the forecast for ${model.place?.name ?: ""}", color = Grey, align = TextAlign.Center)
        } else {
            Empty("OFFLINE", model.problem ?: "")
            Pill("Try again", dark = true) { model.refresh() }
        }
    }
}

@Composable
private fun PlacePicker(model: Model, onLocate: () -> Unit, onDone: () -> Unit) {
    var q by remember { mutableStateOf("") }
    Field(q, { q = it; model.search(it) }, "Search for a city", lead = Icons.SEARCH)
    Spacer(Modifier.height(12.dp))
    Item("Use my location", "Approximate, from the phone", onClick = onLocate) { Icon(Icons.PIN, color = Grey) }
    LazyColumn(Modifier.heightIn(max = 380.dp)) {
        items(model.results) { p ->
            Item(p.name, p.detail.ifEmpty { null }, onClick = { model.choose(p); onDone() })
        }
    }
    if (q.isNotBlank() && !model.searching && model.results.isEmpty()) Say("No places called “${q.trim()}”.", Modifier.padding(20.dp), color = Grey)
}
