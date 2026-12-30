package com.ohansoftwares.ohanweather

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.util.TypedValue
import android.widget.RemoteViews
import com.ohansoftwares.ohanweather.core.Forecast
import com.ohansoftwares.ohanweather.core.Place
import com.ohansoftwares.ohanweather.core.SkyDots
import com.ohansoftwares.ohanweather.core.TempUnit
import com.ohansoftwares.ohanweather.core.Units
import com.ohansoftwares.ohanweather.core.Wmo
import java.time.Duration
import java.time.LocalDateTime
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.ceil

/** The home-screen widget: your first place, now and the next five hours. */
class WeatherWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        Widgets.update(c)
        Alerts.sync(c)
    }

    override fun onEnabled(c: Context) {
        Alerts.sync(c)
        // A widget added long after the app was last opened: fetch now rather than wait for the hourly refresh.
        val p = Store.widgetPlace(c) ?: return
        if (System.currentTimeMillis() - Store.fetchedAt(c, p) > 3_600_000L) {
            val done = goAsync()
            thread { try { Store.fetch(c, p); Widgets.update(c) } finally { done.finish() } }
        }
    }

    override fun onDisabled(c: Context) = Alerts.sync(c)

    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, options: Bundle) = Widgets.update(c)
}

object Widgets {
    fun update(c: Context) {
        val m = AppWidgetManager.getInstance(c)
        val ids = m.getAppWidgetIds(ComponentName(c, WeatherWidget::class.java))
        if (ids.isEmpty()) return
        val p = Store.widgetPlace(c)
        m.updateAppWidget(ids, build(c, p, p?.let { Store.cached(c, it) }, Store.temp(c)))
    }

    fun build(c: Context, p: Place?, f: Forecast?, u: TempUnit): RemoteViews {
        val full = fill(c, RemoteViews(c.packageName, R.layout.widget), p, f, u, full = true)
        if (Build.VERSION.SDK_INT < 31) return full
        val small = fill(c, RemoteViews(c.packageName, R.layout.widget_small), p, f, u, full = false)
        return RemoteViews(mapOf(SizeF(110f, 40f) to small, SizeF(220f, 100f) to full))
    }

    fun fill(c: Context, v: RemoteViews, p: Place?, f: Forecast?, u: TempUnit, full: Boolean): RemoteViews {
        val open = PendingIntent.getActivity(c, 0, Intent(c, HomeActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        v.setOnClickPendingIntent(R.id.root, open)
        if (p == null || f == null) {
            v.setTextViewText(R.id.place, "OhanWeather")
            if (full) v.setTextViewText(R.id.words, if (p == null) "Open the app to choose a place" else "Waiting for the forecast")
            v.setImageViewBitmap(R.id.temp, temperature(c, "--", if (full) 46f else 30f))
            v.setImageViewBitmap(R.id.sky, sky(c, com.ohansoftwares.ohanweather.core.Sky.PARTLY, true, if (full) 52f else 40f))
            return v
        }
        val clock = LocalDateTime.now(f.zone)
        // A saved forecast's "now" goes stale; past an hour and a half, the hour on the clock says more.
        val fresh = abs(Duration.between(f.now.time, clock).toMinutes()) < 90
        val hour = f.next(1, clock).firstOrNull()
        val temp = if (fresh || hour == null) f.now.temp else hour.temp
        val code = if (fresh || hour == null) f.now.code else hour.code
        val day = if (fresh || hour == null) f.now.day else hour.day
        val cond = Wmo.of(code)
        v.setTextViewText(R.id.place, p.name)
        v.setImageViewBitmap(R.id.temp, temperature(c, Units.tempText(temp, u), if (full) 46f else 30f))
        v.setImageViewBitmap(R.id.sky, sky(c, cond.sky, day, if (full) 52f else 40f))
        v.setContentDescription(R.id.root, "${p.name}, ${Units.tempText(temp, u)}, ${cond.words}")
        if (!full) return v
        v.setTextViewText(R.id.words, cond.words)
        f.today(clock)?.let { d -> v.setTextViewText(R.id.range, "${Units.tempText(d.high, u)} / ${Units.tempText(d.low, u)}") }
        val next = f.next(6, clock).drop(1)
        val ids = listOf(R.id.h1t to R.id.h1v, R.id.h2t to R.id.h2v, R.id.h3t to R.id.h3v, R.id.h4t to R.id.h4v, R.id.h5t to R.id.h5v)
        ids.forEachIndexed { i, (t, value) ->
            val h = next.getOrNull(i)
            v.setTextViewText(t, h?.let { "%02d".format(it.time.hour) } ?: "")
            v.setTextViewText(value, h?.let { Units.tempText(it.temp, u) } ?: "")
        }
        return v
    }

    private fun px(c: Context, sp: Float, unit: Int = TypedValue.COMPLEX_UNIT_SP) = TypedValue.applyDimension(unit, sp, c.resources.displayMetrics)

    /** The temperature in the family's dot-matrix digits, with a round degree sign (Doto draws it as a cross). */
    fun temperature(c: Context, text: String, sp: Float): Bitmap {
        val size = px(c, sp)
        val dots = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = c.resources.getFont(R.font.doto); textSize = size; color = Color.WHITE
            fontVariationSettings = "'wght' 900"
        }
        val round = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = c.resources.getFont(R.font.space_grotesk); textSize = size; color = Color.WHITE }
        val digits = text.removeSuffix("°")
        val deg = if (text.endsWith("°")) "°" else ""
        val w1 = dots.measureText(digits)
        val w = w1 + round.measureText(deg)
        val fm = dots.fontMetrics
        val b = Bitmap.createBitmap(ceil(w).toInt() + 2, ceil(fm.descent - fm.ascent).toInt(), Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        cv.drawText(digits, 0f, -fm.ascent, dots)
        if (deg.isNotEmpty()) cv.drawText(deg, w1, -fm.ascent, round)
        return b
    }

    /** The app's dot-matrix sky, as a picture. */
    fun sky(c: Context, s: com.ohansoftwares.ohanweather.core.Sky, day: Boolean, dp: Float): Bitmap {
        val size = px(c, dp, TypedValue.COMPLEX_UNIT_DIP).toInt()
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val cv = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val g = SkyDots.frame(s, day)
        val pitch = size.toFloat() / SkyDots.N
        for (j in 0 until SkyDots.N) for (i in 0 until SkyDots.N) {
            val v = g[j][i]
            p.color = when (v) { 1 -> Color.WHITE; 2 -> 0xFFA0A0A4.toInt(); else -> 0x14FFFFFF }
            cv.drawCircle((i + 0.5f) * pitch, (j + 0.5f) * pitch, pitch * if (v == 0) 0.22f else 0.38f, p)
        }
        return b
    }
}
