package com.ohansoftwares.ohanweather

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.app.Notification
import com.ohansoftwares.ohanweather.core.Brief
import com.ohansoftwares.ohanweather.core.Rain
import java.time.LocalDateTime
import java.time.ZonedDateTime
import kotlin.concurrent.thread

/** The morning forecast, the rain alert, and the background refresh that feeds them and the widget. */
object Alerts {
    const val MORNING = "com.ohansoftwares.ohanweather.MORNING"
    private const val JOB = 1
    private const val CH_MORNING = "morning"
    private const val CH_RAIN = "rain"
    private const val HOUR = 3_600_000L

    fun channels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_MORNING, "Morning forecast", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "The day's weather, once each morning"
        })
        nm.createNotificationChannel(NotificationChannel(CH_RAIN, "Rain alert", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When rain is about to start where you are"
        })
    }

    /** Call after any change: sets or clears the morning alarm and the background refresh. */
    fun sync(c: Context) {
        scheduleMorning(c)
        scheduleJob(c)
    }

    private fun morningIntent(c: Context) = PendingIntent.getBroadcast(
        c, 1, Intent(c, AlertReceiver::class.java).setAction(MORNING), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** The next time the clock shows [minutes] after midnight, at least a minute from now. */
    fun nextAt(minutes: Int, now: ZonedDateTime = ZonedDateTime.now()): ZonedDateTime {
        var t = now.toLocalDate().atStartOfDay(now.zone).plusMinutes(minutes.toLong())
        if (!t.isAfter(now.plusMinutes(1))) t = t.plusDays(1)
        return t
    }

    private fun scheduleMorning(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val pi = morningIntent(c)
        if (!Store.morningOn(c)) { am.cancel(pi); return }
        // Inexact within ten minutes, so no special alarm permission is needed and the battery is spared.
        am.setWindow(AlarmManager.RTC_WAKEUP, nextAt(Store.morningAt(c)).toInstant().toEpochMilli(), 10 * 60_000L, pi)
    }

    fun hasWidgets(c: Context) = AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, WeatherWidget::class.java)).isNotEmpty()

    private fun scheduleJob(c: Context) {
        val js = c.getSystemService(JobScheduler::class.java)
        if (!Store.rainOn(c) && !hasWidgets(c)) { js.cancel(JOB); return }
        // The rain alert needs a closer look than the widget.
        val every = if (Store.rainOn(c)) HOUR / 2 else HOUR
        if (js.getPendingJob(JOB)?.intervalMillis == every) return
        runCatching {
            js.schedule(
                JobInfo.Builder(JOB, ComponentName(c, RefreshJob::class.java))
                    .setPeriodic(every, 10 * 60_000L)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build(),
            )
        }
    }

    private fun opener(c: Context) = PendingIntent.getActivity(
        c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE,
    )

    private fun post(c: Context, id: Int, channel: String, title: String, text: String) {
        val nm = c.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return
        channels(c)
        val n = Notification.Builder(c, channel)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(opener(c))
            .setAutoCancel(true)
            .setCategory(if (channel == CH_RAIN) Notification.CATEGORY_REMINDER else Notification.CATEGORY_RECOMMENDATION)
            .build()
        nm.notify(id, n)
    }

    /** Runs off the main thread: the freshest forecast we can get, then the notification. */
    fun morning(c: Context) {
        val p = Store.alertPlace(c) ?: return
        val f = Store.recent(c, p, HOUR) ?: return
        val (title, body) = Brief.morning(p.name, f, Store.temp(c), LocalDateTime.now(f.zone))
        post(c, 1, CH_MORNING, title, body)
        Widgets.update(c)
    }

    /** Runs off the main thread, from the background refresh. */
    fun refresh(c: Context) {
        val seen = HashSet<String>()
        Store.widgetPlace(c)?.let { p -> seen += p.encode(); Store.fetch(c, p) }
        if (Store.rainOn(c)) {
            val p = Store.alertPlace(c)
            if (p != null) {
                val f = if (p.encode() in seen) Store.cached(c, p) else Store.fetch(c, p)
                if (f != null) checkRain(c, p.name, f)
            }
        }
        Widgets.update(c)
    }

    private fun checkRain(c: Context, name: String, f: com.ohansoftwares.ohanweather.core.Forecast) {
        val prefs = Store.prefs(c)
        val now = System.currentTimeMillis()
        // One alert per shower: wait three hours before the next.
        if (now - prefs.getLong("rainAlertAt", 0) < 3 * HOUR) return
        val minutes = Rain.soon(f.quarters, LocalDateTime.now(f.zone)) ?: return
        post(c, 2, CH_RAIN, Rain.soonWords(minutes), "In $name. Take a coat or an umbrella.")
        prefs.edit().putLong("rainAlertAt", now).apply()
    }
}

/** The morning alarm, and setting alarms again after a restart or an update. */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        when (i.action) {
            Alerts.MORNING -> {
                val done = goAsync()
                thread {
                    try { runCatching { Alerts.morning(c) }.onFailure { android.util.Log.w("OhanWeather", "morning failed", it) } } finally {
                        Alerts.sync(c) // tomorrow's
                        done.finish()
                    }
                }
            }
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> Alerts.sync(c)
        }
    }
}

/** Every half hour or hour, while the widget or the rain alert is in use. */
class RefreshJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        thread {
            runCatching { Alerts.refresh(applicationContext) }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters) = true
}
