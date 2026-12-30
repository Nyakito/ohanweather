package com.ohansoftwares.ohanweather

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings

/**
 * Xiaomi's HyperOS won't start an app in the background, even for an alarm it set,
 * until Autostart is on for it. Android has no public way to ask, so this reads
 * HyperOS's own switch where it can.
 */
object Hyper {
    private const val AUTOSTART = 10008

    val isXiaomi: Boolean get() = Build.MANUFACTURER.equals("Xiaomi", true) || Build.BRAND.equals("Redmi", true) || Build.BRAND.equals("POCO", true)

    /** True or false on HyperOS when it can tell; null elsewhere or when it can't. */
    fun autostart(c: Context): Boolean? {
        if (!isXiaomi) return null
        return runCatching {
            val ops = c.getSystemService(AppOpsManager::class.java)
            val m = AppOpsManager::class.java.getMethod("checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java)
            (m.invoke(ops, AUTOSTART, c.applicationInfo.uid, c.packageName) as Int) == AppOpsManager.MODE_ALLOWED
        }.getOrNull()
    }

    /** The Autostart list in HyperOS's Security app, or the app's own settings when that isn't there. */
    fun openAutostart(c: Context) {
        val list = Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", c.packageName, null))
        for (i in listOf(list, details)) if (runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}
