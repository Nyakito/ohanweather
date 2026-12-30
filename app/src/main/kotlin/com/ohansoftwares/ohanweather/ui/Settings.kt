package com.ohansoftwares.ohanweather.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ohansoftwares.ohanweather.AppName
import com.ohansoftwares.ohanweather.R

// Settings, laid out like N files: a big title, captioned groups of icon rows, and an
// About card. Ohan's own rules on top: switches are white, red stays for live things,
// and the app's name is something you pick here.

private const val CHEVRON = "M9.500 6l6 6-6 6"
private const val CODE = "M8.500 7 3.500 12l5 5M15.500 7l5 5-5 5"
private const val NAME = "M4 18.500 8.500 5.500h1L14 18.500M5.700 14h6.600M16 9.500h4.500M16 14h4.500M16 18.500h4.500"
private const val SHIELD = "M12 3.500 5 6v5.500c0 4.500 3 7.800 7 9 4-1.200 7-4.500 7-9V6zM9 12l2 2 4-4"

/** A full page over the app, with its own back. [panels] sit above it. */
@Composable
fun SettingsPage(onBack: () -> Unit, panels: @Composable BoxScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    BackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize().background(Black)) {
        Column(Modifier.fillMaxSize().systemBarsPadding()) {
            Header("Settings", onBack = onBack)
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                content()
                Spacer(Modifier.height(28.dp))
            }
        }
        panels()
    }
}

/** A caption and a card of rows; put a [Rule] between rows. */
@Composable
fun Group(caption: String, content: @Composable ColumnScope.() -> Unit) {
    Spacer(Modifier.height(20.dp))
    Caption(caption, Modifier.padding(start = 6.dp, bottom = 9.dp))
    Column(Modifier.fillMaxWidth().card(24.dp), content = content)
}

/** One row: a line icon, a title, a grey line under it, and a chevron or a control. */
@Composable
fun Setting(
    icon: String, title: String, detail: String? = null, enabled: Boolean = true, onClick: (() -> Unit)? = null,
    end: @Composable RowScope.() -> Unit = { if (onClick != null) Icon(CHEVRON, size = 18.dp, color = Faint) },
) {
    Row(
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.4f)
            .then(if (onClick != null) Modifier.press(title, enabled = enabled, sink = 0.98f, onClick = onClick) else Modifier)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, size = 20.dp, color = Grey)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Say(title, size = 16.sp)
            if (detail != null) Say(detail, size = 13.sp, color = Grey)
        }
        Spacer(Modifier.width(12.dp))
        end()
    }
}

/** A row with a switch; the whole row flips it. */
@Composable
fun SettingSwitch(icon: String, title: String, detail: String?, on: Boolean, onChange: (Boolean) -> Unit) =
    Setting(icon, title, detail, onClick = { onChange(!on) }) { Toggle(on, onChange = onChange) }

/** "App name", opening [NamePanel]. */
@Composable
fun NameSetting(name: AppName.Name, onClick: () -> Unit) =
    Setting(NAME, "App name", name.label, onClick = onClick)

/** The set names, with a tick on the one in use. */
@Composable
fun ColumnScope.NamePanel(chosen: AppName.Name, onChoose: (AppName.Name) -> Unit) {
    Say("The name under the icon on your home screen. Your launcher may move the icon when it changes.", size = 14.sp, color = Grey)
    Spacer(Modifier.height(12.dp))
    Column(Modifier.fillMaxWidth().card(24.dp, Raised)) {
        AppName.all.forEachIndexed { i, n ->
            if (i > 0) Rule()
            Item(n.label, onClick = { onChoose(n) }) { if (n === chosen) Icon(Icons.CHECK, size = 20.dp) }
        }
    }
}

/** The About card, then where the code lives and what the app keeps to itself. */
@Composable
fun About(brand: String, repo: String, privacy: String, onNote: (String) -> Unit) {
    val context = LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    fun open(url: String) {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) { onNote("No browser to open it") }
    }
    Group("About") {
        Column(Modifier.fillMaxWidth().padding(vertical = 26.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(68.dp).clip(RoundedCornerShape(22.dp)).background(Black), contentAlignment = Alignment.Center) {
                Image(painterResource(R.drawable.icon_front), null, Modifier.size(96.dp))
            }
            Spacer(Modifier.height(16.dp))
            DotText(brand, size = 26.sp)
            Spacer(Modifier.height(4.dp))
            Say("Version $version", size = 13.sp, color = Grey)
            Spacer(Modifier.height(18.dp))
            Rule()
            Spacer(Modifier.height(16.dp))
            Say("Made by", size = 12.sp, color = Grey)
            Say("Ohan Softwares", size = 15.sp, weight = 500)
        }
    }
    Spacer(Modifier.height(10.dp))
    Column(Modifier.fillMaxWidth().card(24.dp)) {
        Setting(SHIELD, "Privacy", privacy)
        Rule()
        Setting(CODE, "Source code", "Free and open, GPL-3.0", onClick = { open(repo) })
        Rule()
        Setting(Icons.MESSAGE, "Report a problem", "Opens the issues page", onClick = { open("$repo/issues") })
    }
}

/** State for the name panel, kept with the page. */
class NameState(context: android.content.Context) {
    var current by mutableStateOf(AppName.current(context))
    var open by mutableStateOf(false)
}
