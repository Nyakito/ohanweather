package com.ohansoftwares.ohanweather

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The name under the app's icon, from a few set ones. Android won't let an app type its own
 * label, so each name is an activity-alias in the manifest and exactly one of them is on.
 * The first keeps the old ".MainActivity" component, so icons placed before renaming stay.
 */
object AppName {
    class Name(val alias: String, val label: String)

    val all = listOf(
        Name(".MainActivity", "OhanWeather"),
        Name(".AsWeather", "Weather"),
        Name(".AsForecast", "Forecast"),
        Name(".AsSky", "Sky "),
    )

    private fun component(c: Context, n: Name) = ComponentName(c.packageName, c.packageName + n.alias)

    /**
     * Picked but not yet switched. Turning off the alias the app was opened from closes its
     * screen at once, so the switch waits until you leave the app ([apply], from onStop).
     */
    @Volatile private var pending: Name? = null

    fun current(c: Context): Name = pending ?: inUse(c)

    fun choose(c: Context, n: Name) { pending = n.takeIf { it !== inUse(c) } }

    /** True when the name changed, for anything tied to the old alias (dynamic shortcuts). */
    fun apply(c: Context): Boolean { val n = pending ?: return false; pending = null; switch(c, n); return true }

    /** The system's switches are the truth, not a saved choice: backups restore prefs, not these. */
    private fun inUse(c: Context): Name = all.firstOrNull { n ->
        when (c.packageManager.getComponentEnabledSetting(component(c, n))) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> n === all[0]
            else -> false
        }
    } ?: all[0]

    /** Turns the new name on before the old one off, so there is never no icon. */
    private fun switch(c: Context, n: Name) {
        val pm = c.packageManager
        pm.setComponentEnabledSetting(component(c, n), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        all.filter { it !== n }.forEach {
            pm.setComponentEnabledSetting(component(c, it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }
}
