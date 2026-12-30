package com.ohansoftwares.ohanweather.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ohansoftwares.ohanweather.City
import com.ohansoftwares.ohanweather.Model
import com.ohansoftwares.ohanweather.core.Age
import com.ohansoftwares.ohanweather.core.Air
import com.ohansoftwares.ohanweather.core.Day
import com.ohansoftwares.ohanweather.core.Forecast
import com.ohansoftwares.ohanweather.core.Hour
import com.ohansoftwares.ohanweather.core.Places
import com.ohansoftwares.ohanweather.core.Rain
import com.ohansoftwares.ohanweather.core.Sky
import com.ohansoftwares.ohanweather.core.SpeedUnit
import com.ohansoftwares.ohanweather.core.SunArc
import com.ohansoftwares.ohanweather.core.TempUnit
import com.ohansoftwares.ohanweather.core.Units
import com.ohansoftwares.ohanweather.core.Wmo
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun WeatherScreen(model: Model, onLocate: () -> Unit, askNotify: ((Boolean) -> Unit) -> Unit) {
    var places by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Black)) {
        if (model.places.isEmpty()) Welcome(onLocate = onLocate, onSearch = { places = true })
        else {
            val pager = rememberPagerState(model.page) { model.places.size }
            // Swiping shows a page; adding a place elsewhere moves the pager to it.
            LaunchedEffect(pager.settledPage) { model.show(pager.settledPage) }
            LaunchedEffect(model.page, model.places.size) { if (pager.currentPage != model.page) pager.scrollToPage(model.page) }
            HorizontalPager(pager, Modifier.fillMaxSize(), key = { model.places.getOrNull(it)?.let(Places::key) ?: it }) { i ->
                val place = model.places.getOrNull(i) ?: return@HorizontalPager
                val c = model.city(place)
                val f = c.forecast
                if (f == null) Waiting(c, onRetry = { model.refresh(c) })
                else Pull(c, onRefresh = { model.refresh(c) }) {
                    Main(model, c, f, active = pager.settledPage == i, index = i, onPlaces = { places = true }, onSettings = { settings = true })
                }
            }
        }
        model.visiting?.let { v ->
            BackHandler { model.closeVisit() }
            Box(Modifier.fillMaxSize().background(Black)) {
                val f = v.forecast
                if (f == null) Waiting(v, onRetry = { model.refresh(v) })
                else Pull(v, onRefresh = { model.refresh(v) }) {
                    Main(model, v, f, active = true, index = 0, onPlaces = {}, onSettings = {}, visit = Visit(model::closeVisit, model::saveVisit))
                }
            }
        }
        Panel(places, onClose = { if (model.places.isNotEmpty()) places = false }, title = "Places") {
            PlacePicker(model, onLocate = { onLocate(); places = false }, onDone = { places = false })
        }
        Panel(settings, onClose = { settings = false }, title = "Settings") {
            Caption("Temperature", Modifier.padding(start = 6.dp, bottom = 8.dp))
            Choice(listOf(TempUnit.C, TempUnit.F), model.temp, { if (it == TempUnit.C) "°C" else "°F" }, Modifier.fillMaxWidth()) { model.chooseTemp(it) }
            Spacer(Modifier.height(16.dp))
            Caption("Wind, distance and rain", Modifier.padding(start = 6.dp, bottom = 8.dp))
            Choice(listOf(SpeedUnit.KMH, SpeedUnit.MPH), model.speed, { if (it == SpeedUnit.KMH) "km/h · km · mm" else "mph · mi · in" }, Modifier.fillMaxWidth()) { model.chooseSpeed(it) }
            Spacer(Modifier.height(22.dp))
            Caption("Notifications", Modifier.padding(start = 6.dp, bottom = 4.dp))
            val who = model.alertsFor
            Switch("Morning forecast", if (model.morning) "Every day at ${clockText(LocalTime.ofSecondOfDay(model.morningAt * 60L))}" else "The day ahead, once each morning", model.morning) { on ->
                if (on) askNotify { ok -> if (ok) model.turnMorning(true) } else model.turnMorning(false)
            }
            if (model.morning) Row(Modifier.fillMaxWidth().padding(start = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("Earlier", dark = true) { model.moveMorning(-15) }
                DotText(clockText(LocalTime.ofSecondOfDay(model.morningAt * 60L)), Modifier.weight(1f), size = 26.sp, align = TextAlign.Center)
                Pill("Later", dark = true) { model.moveMorning(15) }
            }
            Switch("Rain alert", if (who != null) "When rain is about to start in $who" else "When rain is about to start where you are", model.rainAlert) { on ->
                if (on) askNotify { ok -> if (ok) model.turnRainAlert(true) } else model.turnRainAlert(false)
            }
            if ((model.morning || model.rainAlert) && model.autostart == false) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().background(Raised, androidx.compose.foundation.shape.RoundedCornerShape(22.dp)).padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Say("Turn on Autostart", size = 15.sp, weight = 500)
                        Say("HyperOS holds these back until OhanWeather may start by itself", size = 13.sp, color = Grey)
                    }
                    Spacer(Modifier.width(8.dp))
                    Pill("Open") { model.openAutostart() }
                }
            }
            Spacer(Modifier.height(14.dp))
            Say("Forecasts and air quality come from Open-Meteo.com. Only the place's latitude and longitude are sent.", size = 13.sp, color = Faint)
            Spacer(Modifier.height(16.dp))
            Pill("Done", Modifier.fillMaxWidth()) { settings = false }
        }
    }
}

/** The place's own clock, ticking while it's on screen. */
@Composable
private fun rememberClock(zone: ZoneId): LocalDateTime {
    val t by produceState(LocalDateTime.now(zone), zone) { while (true) { value = LocalDateTime.now(zone); delay(30_000) } }
    return t
}

/** Pull down from the top to refresh: a dot spinner follows your finger. */
@Composable
private fun Pull(c: City, onRefresh: () -> Unit, content: @Composable () -> Unit) {
    var pull by remember { mutableFloatStateOf(0f) }
    val limit = 260f
    val conn = remember(c) {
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
                if (pull > limit * 0.6f) onRefresh()
                pull = 0f
                return Velocity.Zero
            }
        }
    }
    val shown by animateFloatAsState(if (c.loading) limit * 0.6f else pull, label = "pull")
    Box(Modifier.fillMaxSize().nestedScroll(conn)) {
        Box(Modifier.offset(y = (shown / 3).dp)) { content() }
        if (shown > 4f) Spinner(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = (shown / 6).dp), spinning = c.loading, progress = shown / limit)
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

/** What a shared place's page has instead of the usual buttons. */
private class Visit(val close: () -> Unit, val save: () -> Unit)

@Composable
private fun Switch(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().press(title, sink = 0.98f) { onChange(!on) }.padding(start = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Say(title, size = 16.sp)
            Say(detail, size = 13.sp, color = Grey)
        }
        Toggle(on, onChange = onChange)
    }
}

@Composable
private fun Main(model: Model, c: City, f: Forecast, active: Boolean, index: Int, onPlaces: () -> Unit, onSettings: () -> Unit, visit: Visit? = null) {
    val now = f.now
    val cond = Wmo.of(now.code)
    val t = model.temp
    val clock = rememberClock(f.zone)
    val today = f.today(clock)
    val hours = f.next(24, clock)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            if (visit != null) {
                RoundButton(Icons.CLOSE, "Close", size = 44.dp, onClick = visit.close)
                Spacer(Modifier.width(12.dp))
                Say(c.place.name, Modifier.weight(1f), size = 20.sp, weight = 500, lines = 1)
                Pill("Save place", onClick = visit.save)
            } else {
                Row(Modifier.weight(1f).press("Places", sink = 0.97f, onClick = onPlaces).padding(vertical = 8.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (c.place.mine) { Icon(Icons.PIN, size = 18.dp, color = Grey); Spacer(Modifier.width(6.dp)) }
                    Say(c.place.name, size = 20.sp, weight = 500, lines = 1)
                }
                RoundButton(Icons.PLUS, "Add a place", size = 44.dp, onClick = onPlaces)
                Spacer(Modifier.width(8.dp))
                RoundButton(Icons.SETTINGS, "Settings", size = 44.dp, onClick = onSettings)
            }
        }
        val age = Age.words(c.fetchedAt, System.currentTimeMillis())
        Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            if (c.problem != null) { LiveDot(size = 6.dp); Spacer(Modifier.width(8.dp)) }
            val where = c.place.detail.takeIf { it.isNotBlank() }?.let { "$it · " } ?: ""
            Say(c.problem ?: "${where}Updated $age", Modifier.weight(1f), size = 13.sp, color = if (c.problem != null) Grey else Faint, lines = 1)
            if (model.places.size > 1 && visit == null) PageDots(model, index)
        }

        // Now
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 28.dp), verticalAlignment = Alignment.CenterVertically) {
            DotText(Units.tempText(now.temp, t), Modifier.weight(1f), size = 112.sp)
            SkyIcon(cond.sky, now.day, 116.dp, moving = active)
        }
        Say(cond.words, Modifier.padding(horizontal = 20.dp), size = 24.sp, weight = 500)
        Say(
            "Feels ${Units.tempText(now.feels, t)}" + (today?.let { " · High ${Units.tempText(it.high, t)} · Low ${Units.tempText(it.low, t)}" } ?: ""),
            Modifier.padding(horizontal = 20.dp, vertical = 4.dp), size = 15.sp, color = Grey,
        )

        Spacer(Modifier.height(28.dp))
        Caption("Next 24 hours", Modifier.padding(start = 24.dp, bottom = 10.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(hours) { h ->
                val first = h == hours.firstOrNull()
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
        val sky = cond.sky
        RainCard(hours.take(12), model.speed, wetNow = sky == Sky.RAIN || sky == Sky.DRIZZLE || sky == Sky.STORM, Modifier.padding(horizontal = 16.dp))

        Spacer(Modifier.height(24.dp))
        Caption("Next 7 days", Modifier.padding(start = 24.dp, bottom = 10.dp))
        Week(f.days.filter { !it.date.isBefore(clock.toLocalDate()) }.take(7), t, Modifier.padding(horizontal = 16.dp))

        if (today != null) {
            Spacer(Modifier.height(24.dp))
            SunCard(today, f.days.firstOrNull { it.date == today.date.plusDays(1) }, clock, Modifier.padding(horizontal = 16.dp))
        }

        c.air?.let {
            Spacer(Modifier.height(10.dp))
            AirCard(it, Modifier.padding(horizontal = 16.dp))
        }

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
            val vis = now.visibility; val dew = now.dew; val cloud = now.cloud
            if (vis != null && dew != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val (v, u) = Units.distanceText(vis, model.speed).split(' ').let { it[0] to it.getOrElse(1) { "" } }
                Detail("Visibility", v, u, Units.visibilityWords(vis), Modifier.weight(1f))
                Detail("Dew point", Units.tempText(dew, t), "", Units.dewWords(dew, now.temp), Modifier.weight(1f))
            }
            if (cloud != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Detail("Cloud cover", "$cloud", "%", Units.cloudWords(cloud), Modifier.weight(1f))
                val mm = f.hours.filter { it.time.toLocalDate() == clock.toLocalDate() }.sumOf { it.mm }
                val inches = model.speed == SpeedUnit.MPH
                Detail(
                    "Rain today", if (inches) "%.2f".format(Locale.ROOT, mm / 25.4) else "%.1f".format(Locale.ROOT, mm), if (inches) "in" else "mm",
                    if (mm < 0.1) "Dry day" else "Across the day", Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(24.dp))
        Say("Weather data by Open-Meteo.com", Modifier.fillMaxWidth(), size = 12.sp, color = Faint, align = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
    }
}

/** One dot per saved place; the phone's own location is a small pin. */
@Composable
private fun PageDots(model: Model, index: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        model.places.forEachIndexed { i, p ->
            val color = if (i == index) White else Faint
            if (p.mine) Icon(Icons.PIN, size = 11.dp, color = color, stroke = 2.4f)
            else Box(Modifier.size(6.dp).clip(CircleShape).background(color))
        }
    }
}

/** The next twelve hours of rain as columns of dots: taller is heavier, brighter is likelier. */
@Composable
private fun RainCard(hours: List<Hour>, u: SpeedUnit, wetNow: Boolean, modifier: Modifier) {
    val rows = 5
    fun level(mm: Double) = when { mm < 0.1 -> 0; mm < 0.5 -> 1; mm < 1.0 -> 2; mm < 2.5 -> 3; mm < 5.0 -> 4; else -> 5 }
    Column(modifier.fillMaxWidth().card().padding(18.dp)) {
        Caption("Rain")
        Spacer(Modifier.height(6.dp))
        Say(Rain.summary(hours, wetNow), size = 17.sp, weight = 500)
        val most = hours.maxOfOrNull { it.mm } ?: 0.0
        if (most >= 0.1) Say(
            "Up to " + (if (u == SpeedUnit.MPH) "%.2f in".format(Locale.ROOT, most / 25.4) else "%.1f mm".format(Locale.ROOT, most)) + " in an hour",
            size = 13.sp, color = Grey,
        )
        Spacer(Modifier.height(16.dp))
        Canvas(Modifier.fillMaxWidth().height(70.dp)) {
            val n = hours.size.coerceAtLeast(1)
            val pitchX = size.width / n
            val pitchY = size.height / rows
            val r = minOf(pitchX, pitchY) * 0.3f
            hours.forEachIndexed { i, h ->
                val lit = level(h.mm)
                val color = if (h.rain >= 50) White else Grey
                for (k in 0 until rows) {
                    val on = k < lit
                    drawCircle(if (on) color else Raised, r, Offset((i + 0.5f) * pitchX, size.height - (k + 0.5f) * pitchY))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            hours.forEachIndexed { i, h ->
                Say(if (i % 3 == 0) (if (i == 0) "Now" else h.time.hour.toString().padStart(2, '0')) else "", Modifier.weight(1f), size = 12.sp, color = Faint, align = TextAlign.Center, lines = 1)
            }
        }
    }
}

/** The sun's path from sunrise to sunset, with where it is now. */
@Composable
private fun SunCard(today: Day, tomorrow: Day?, clock: LocalDateTime, modifier: Modifier) {
    val now = clock.toLocalTime()
    val frac = SunArc.fraction(today.sunrise, today.sunset, now)
    val light = SunArc.daylight(today.sunrise, today.sunset)
    Column(modifier.fillMaxWidth().card().padding(18.dp)) {
        Caption("Sun")
        Spacer(Modifier.height(6.dp))
        val line = when {
            frac == null -> if (today.sunrise == null) "No sunrise today" else "Daylight all day"
            frac < 0 -> "Sunrise in " + until(now, today.sunrise!!)
            frac <= 1 -> "Sunset in " + until(now, today.sunset!!)
            tomorrow?.sunrise != null -> "Sunrise tomorrow at ${clockText(tomorrow.sunrise!!)}"
            else -> "The sun has set"
        }
        Say(line, size = 17.sp, weight = 500)
        Spacer(Modifier.height(14.dp))
        Canvas(Modifier.fillMaxWidth().height(96.dp)) {
            val pad = 10.dp.toPx()
            val base = size.height - 6.dp.toPx()
            val rx = size.width / 2 - pad * 2
            val ry = base - pad
            val cx = size.width / 2
            val dots = 31
            val at = (frac ?: -1.0).toFloat()
            for (k in 0 until dots) {
                val p = k / (dots - 1f)
                val a = PI * (1 - p)
                val passed = frac != null && p <= at
                drawCircle(if (passed) White else Raised, 2.4.dp.toPx(), Offset(cx + rx * cos(a).toFloat(), base - ry * sin(a).toFloat()))
            }
            // The horizon.
            val step = 9.dp.toPx()
            var x = pad / 2
            while (x < size.width) { drawCircle(Faint, 1.2.dp.toPx(), Offset(x, base)); x += step }
            if (frac != null) {
                val p = at.coerceIn(0f, 1f)
                val a = PI * (1 - p)
                val up = at in 0f..1f
                drawCircle(if (up) White else Faint, 7.dp.toPx(), Offset(cx + rx * cos(a).toFloat(), base - ry * sin(a).toFloat()))
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) { Say("Sunrise", size = 12.sp, color = Faint); Say(today.sunrise?.let(::clockText) ?: "None", size = 15.sp) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Say("Daylight", size = 12.sp, color = Faint); Say(light?.let(SunArc::words) ?: "", size = 15.sp)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) { Say("Sunset", size = 12.sp, color = Faint); Say(today.sunset?.let(::clockText) ?: "None", size = 15.sp) }
        }
    }
}

private fun clockText(t: LocalTime) = "%02d:%02d".format(t.hour, t.minute)
private fun until(a: LocalTime, b: LocalTime): String {
    val d = Duration.between(a, b)
    return if (d.toHours() > 0) "${d.toHours()} h ${d.toMinutesPart()} min" else "${d.toMinutes().coerceAtLeast(1)} min"
}

/** Air quality on the US AQI scale, with a dotted gauge from 0 to 300. */
@Composable
private fun AirCard(a: Air, modifier: Modifier) {
    Column(modifier.fillMaxWidth().card().padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caption("Air quality", Modifier.weight(1f))
            Say("US AQI", size = 12.sp, color = Faint)
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            DotText("${a.aqi}", size = 30.sp, color = if (a.danger) Red else White)
            Spacer(Modifier.width(10.dp))
            Say(a.words, Modifier.padding(bottom = 4.dp), size = 17.sp, weight = 500)
        }
        Say(a.advice, size = 13.sp, color = Grey)
        Spacer(Modifier.height(14.dp))
        Canvas(Modifier.fillMaxWidth().height(10.dp)) {
            val n = 30
            val pitch = size.width / n
            val lit = (a.aqi / 10.0).roundToInt().coerceIn(1, n)
            for (k in 0 until n) drawCircle(if (k < lit) (if (a.danger) Red else White) else Raised, pitch * 0.3f, Offset((k + 0.5f) * pitch, size.height / 2))
        }
        Spacer(Modifier.height(6.dp))
        // Each mark sits under its own dot on the 0 to 300 scale.
        Layout({ listOf(0, 50, 100, 150, 200, 300).forEach { Say("$it", size = 11.sp, color = Faint) } }, Modifier.fillMaxWidth()) { ms, box ->
            val ps = ms.map { it.measure(box.copy(minWidth = 0)) }
            val w = box.maxWidth
            layout(w, ps.maxOf { it.height }) {
                listOf(0, 50, 100, 150, 200, 300).forEachIndexed { i, v ->
                    val x = (v / 300f * w - ps[i].width / 2f).roundToInt().coerceIn(0, w - ps[i].width)
                    ps[i].place(x, 0)
                }
            }
        }
        val parts = listOfNotNull(a.pm25?.let { "PM2.5 ${it.roundToInt()}" }, a.pm10?.let { "PM10 ${it.roundToInt()}" }, a.ozone?.let { "Ozone ${it.roundToInt()}" }, a.no2?.let { "NO₂ ${it.roundToInt()}" })
        if (parts.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Say(parts.joinToString(" · ") + " μg/m³", size = 13.sp, color = Grey)
        }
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
        SkyIcon(Sky.PARTLY, true, 120.dp, moving = true)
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
private fun Waiting(c: City, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        if (c.problem == null) {
            Spinner(Modifier, spinning = true, progress = 1f)
            Spacer(Modifier.height(16.dp))
            Say("Getting the forecast for ${c.place.name}", color = Grey, align = TextAlign.Center)
        } else {
            Empty("OFFLINE", c.problem ?: "")
            Pill("Try again", dark = true, onClick = onRetry)
        }
    }
}

@Composable
private fun PlacePicker(model: Model, onLocate: () -> Unit, onDone: () -> Unit) {
    var q by remember { mutableStateOf("") }
    // The list shows each place's weather, so fetch any that haven't been opened yet.
    LaunchedEffect(Unit) { model.places.forEach { p -> model.city(p).let { c -> if (c.forecast == null) model.refresh(c) } } }
    Field(q, { q = it; model.search(it) }, "Search for a city", lead = Icons.SEARCH)
    Spacer(Modifier.height(8.dp))
    if (q.isBlank()) {
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            if (model.places.none { it.mine }) item {
                Item("Use my location", "Approximate, from the phone", onClick = onLocate) { Icon(Icons.PIN, color = Grey) }
            }
            items(model.places, key = { Places.key(it) }) { p ->
                val i = model.places.indexOf(p)
                val c = model.city(p)
                val f = c.forecast
                Item(p.name, if (p.mine) "Your location" else p.detail.ifEmpty { null }, onClick = { model.show(i); onDone() }) {
                    if (f != null) {
                        SkyIcon(Wmo.of(f.now.code).sky, f.now.day, 26.dp, faintDots = false)
                        Spacer(Modifier.width(10.dp))
                        DotText(Units.tempText(f.now.temp, model.temp), Modifier.width(52.dp), size = 18.sp)
                    }
                    if (model.places.size > 1) RoundButton(Icons.CLOSE, "Remove ${p.name}", size = 36.dp) { model.remove(p) }
                }
            }
        }
    } else {
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            items(model.results) { p ->
                val saved = model.places.any { Places.key(it) == Places.key(p) }
                Item(p.name, p.detail.ifEmpty { null }, onClick = { model.add(p); onDone() }) {
                    if (saved) Icon(Icons.CHECK, size = 20.dp, color = Grey)
                }
            }
        }
        if (!model.searching && model.results.isEmpty()) Say("No places called “${q.trim()}”.", Modifier.padding(20.dp), color = Grey)
    }
}
