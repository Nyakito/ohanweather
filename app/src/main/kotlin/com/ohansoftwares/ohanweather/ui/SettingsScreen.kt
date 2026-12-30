package com.ohansoftwares.ohanweather.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ohansoftwares.ohanweather.AppName
import com.ohansoftwares.ohanweather.Model
import com.ohansoftwares.ohanweather.core.SpeedUnit
import com.ohansoftwares.ohanweather.core.TempUnit
import kotlinx.coroutines.delay
import java.time.LocalTime

private const val THERMO = "M10 14.500V5a2 2 0 0 1 4 0v9.500a3.500 3.500 0 1 1-4 0zM12 11v6"
private const val WIND = "M3.500 9h11a2.500 2.500 0 1 0-2.500-2.500M3.500 13h15a2.500 2.500 0 1 1-2.500 2.500M3.500 17h7"
private const val SUNRISE = "M4 18h16M7.500 18a4.500 4.500 0 0 1 9 0M12 7.500V5M6 10l-1.500-1.500M18 10l1.500-1.500"
private const val DROP = "M12 3.500s-6 6.500-6 10.500a6 6 0 0 0 12 0c0-4-6-10.500-6-10.500z"

@Composable
fun SettingsScreen(model: Model, askNotify: ((Boolean) -> Unit) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val name = remember { NameState(context) }
    var note by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(note) { if (note != null) { delay(1600); note = null } }
    val morningAt = clockText(LocalTime.ofSecondOfDay(model.morningAt * 60L))

    SettingsPage(onBack, panels = {
        Panel(name.open, onClose = { name.open = false }, title = "App name") {
            NamePanel(name.current) { n -> AppName.choose(context, n); name.current = n; name.open = false; note = "${n.label} when you leave the app" }
        }
        AnimatedVisibility(note != null, Modifier.align(Alignment.TopCenter).systemBarsPadding().padding(top = 12.dp), enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.clip(CircleShape).background(Raised).padding(horizontal = 18.dp, vertical = 10.dp)) { Say(note ?: "", size = 14.sp, weight = 500) }
        }
    }) {
        Group("General") {
            NameSetting(name.current) { name.open = true }
        }
        Group("Units") {
            val c = model.temp == TempUnit.C
            Setting(THERMO, "Temperature", if (c) "Celsius · tap for Fahrenheit" else "Fahrenheit · tap for Celsius",
                onClick = { model.chooseTemp(if (c) TempUnit.F else TempUnit.C) }) { DotText(if (c) "°C" else "°F", size = 18.sp, color = Grey) }
            Rule()
            val km = model.speed == SpeedUnit.KMH
            Setting(WIND, "Wind, distance and rain", if (km) "km/h, km and mm" else "mph, miles and inches",
                onClick = { model.chooseSpeed(if (km) SpeedUnit.MPH else SpeedUnit.KMH) }) { Say(if (km) "METRIC" else "IMPERIAL", size = 12.sp, color = Grey, weight = 500) }
        }
        Group("Notifications") {
            SettingSwitch(SUNRISE, "Morning forecast", if (model.morning) "Every day at $morningAt" else "The day ahead, once each morning", model.morning) { on ->
                if (on) askNotify { ok -> if (ok) model.turnMorning(true) } else model.turnMorning(false)
            }
            if (model.morning) Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Pill("Earlier", dark = true) { model.moveMorning(-15) }
                DotText(morningAt, Modifier.weight(1f), size = 24.sp, align = TextAlign.Center)
                Pill("Later", dark = true) { model.moveMorning(15) }
            }
            Rule()
            val who = model.alertsFor
            SettingSwitch(DROP, "Rain alert", if (who != null) "When rain is about to start in $who" else "When rain is about to start where you are", model.rainAlert) { on ->
                if (on) askNotify { ok -> if (ok) model.turnRainAlert(true) } else model.turnRainAlert(false)
            }
            if ((model.morning || model.rainAlert) && model.autostart == false) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 12.dp).background(Raised, RoundedCornerShape(20.dp))
                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Say("Turn on Autostart", size = 15.sp, weight = 500)
                        Say("HyperOS holds these back until OhanWeather may start by itself", size = 13.sp, color = Grey)
                    }
                    Spacer(Modifier.width(8.dp))
                    Pill("Open") { model.openAutostart() }
                }
            }
        }
        About("OhanWeather", "https://github.com/Nyakito/ohanweather",
            "No accounts, no ads. Forecasts and air quality come from Open-Meteo.com, which is sent only a place's latitude and longitude.") { note = it }
    }
}
