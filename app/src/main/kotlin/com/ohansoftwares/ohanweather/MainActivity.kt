package com.ohansoftwares.ohanweather

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.ohansoftwares.ohanweather.ui.WeatherScreen

class MainActivity : ComponentActivity() {
    private lateinit var model: Model

    private val ask = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) model.useMyLocation() else model.locationRefused()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        // Debug builds only: `--ez demo true` shows a fixed set of cities and saves nothing, for screenshots.
        model = Model(applicationContext, lifecycleScope, demo = BuildConfig.DEBUG && intent.getBooleanExtra("demo", false))
        setContent { WeatherScreen(model, onLocate = ::locate) }
    }

    private fun locate() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) model.useMyLocation()
        else ask.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }

    override fun onResume() {
        super.onResume()
        model.show(model.page)
    }
}
