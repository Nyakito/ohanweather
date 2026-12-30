package com.ohansoftwares.ohanweather

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.ohansoftwares.ohanweather.core.Geo
import com.ohansoftwares.ohanweather.core.OpenMeteo
import com.ohansoftwares.ohanweather.core.Place
import com.ohansoftwares.ohanweather.ui.Black
import com.ohansoftwares.ohanweather.ui.WeatherScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HomeActivity : ComponentActivity() {
    private lateinit var model: Model
    private var notifyThen: ((Boolean) -> Unit)? = null

    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) model.useMyLocation() else model.locationRefused()
    }

    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        notifyThen?.invoke(ok)
        notifyThen = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        // Debug builds only: `--ez widget true` shows the widget as the home screen would, for screenshots.
        if (BuildConfig.DEBUG && intent.getBooleanExtra("widget", false)) { widgetPreview(); return }
        // Debug builds only: `--ez demo true` shows a fixed set of cities and saves nothing, for screenshots.
        model = Model(applicationContext, lifecycleScope, demo = BuildConfig.DEBUG && intent.getBooleanExtra("demo", false))
        setContent { WeatherScreen(model, onLocate = ::locate, askNotify = ::notifications) }
        opened(intent)
        Alerts.sync(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (::model.isInitialized) opened(intent)
    }

    /** A geo: link from OhanCompass or a maps app. */
    private fun opened(i: Intent?) {
        if (i?.action != Intent.ACTION_VIEW) return
        val p = i.dataString?.let(Geo::parse) ?: return
        model.visit(p)
    }

    private fun locate() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) model.useMyLocation()
        else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    /** Asks for notifications the first time an alert is turned on. */
    private fun notifications(then: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) { then(true); return }
        notifyThen = then
        askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun widgetPreview() {
        val lisbon = Place("Lisbon", "", 38.7223, -9.1393)
        val frame = FrameLayout(this)
        setContent { AndroidView({ frame }, Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF3A3A3D))) }
        lifecycleScope.launch {
            val f = withContext(Dispatchers.IO) { runCatching { OpenMeteo.parseForecast(Store.get(OpenMeteo.forecastUrl(lisbon.lat, lisbon.lon))) }.getOrNull() }
            val me = this@HomeActivity
            val d = resources.displayMetrics.density
            val column = LinearLayout(me).apply { orientation = LinearLayout.VERTICAL; setPadding((16 * d).toInt(), (220 * d).toInt(), (16 * d).toInt(), 0) }
            val full = Widgets.fill(me, RemoteViews(packageName, R.layout.widget), lisbon, f, Store.temp(me), full = true)
            val small = Widgets.fill(me, RemoteViews(packageName, R.layout.widget_small), lisbon, f, Store.temp(me), full = false)
            column.addView(full.apply(me, column), LinearLayout.LayoutParams(-1, (176 * d).toInt()))
            column.addView(small.apply(me, column), LinearLayout.LayoutParams((176 * d).toInt(), (76 * d).toInt()).apply { topMargin = (20 * d).toInt() })
            frame.addView(column)
        }
    }

    override fun onResume() {
        super.onResume()
        if (::model.isInitialized) { model.show(model.page); model.recheck() }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) AppName.apply(this)
    }
}
