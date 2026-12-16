package com.hawez.iptv

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale

// Two windows of the receiver's menu (ReceiverMenu.kt):
// «زانیاری سیگناڵ» (Signal Information): big S and Q bars, and what the player knows of the channel on air,
// read again every second while it is open.
// «کەشوهەوا» (Weather): the city chosen in the first setup (Setup.kt), now and for five days. It is asked of
// Open-Meteo straight from the TV, not of our server, so Cloudflare's daily share is not touched.
object Plugins {
    private val yellow = Color.parseColor("#FFD400")

    private fun text(a: Context, s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(col)
        it.gravity = Gravity.CENTER
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(it)
    }

    private fun window(a: MainActivity, title: String, small: String, width: Float): Pair<Dialog, LinearLayout> {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val w = LinearLayout(a)
        w.orientation = LinearLayout.VERTICAL
        w.layoutDirection = View.LAYOUT_DIRECTION_RTL
        w.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF70E1E48.toInt(), 0xFA060E26.toInt())).also {
            it.cornerRadius = 16 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        w.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(px(16f), 0, px(16f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(text(a, title, 17f))
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(text(a, small, 13f, 0xD9FFFFFF.toInt()).also { it.textDirection = View.TEXT_DIRECTION_LTR })
        w.addView(bar, LinearLayout.LayoutParams(-1, px(44f)))
        w.addView(View(a).also { it.setBackgroundColor(yellow) }, LinearLayout.LayoutParams(-1, px(2f)))
        val b = LinearLayout(a)
        b.orientation = LinearLayout.VERTICAL
        b.setPadding(px(18f), px(12f), px(18f), px(12f))
        w.addView(b, LinearLayout.LayoutParams(-1, -2))
        w.addView(text(a, "BACK گەڕانەوە", 12f, 0xB3FFFFFF.toInt()), LinearLayout.LayoutParams(-1, -2).also { it.bottomMargin = px(8f) })
        w.isFocusable = true
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val outer = FrameLayout(a)
        outer.setBackgroundColor(0x8C000008.toInt())
        outer.addView(w, FrameLayout.LayoutParams(minOf(px(width), a.resources.displayMetrics.widthPixels - px(32f)), -2, Gravity.CENTER))
        d.setContentView(outer)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        w.requestFocus()
        return d to b
    }

    // A long bar filled to "part" (0–100) in the colours given.
    private fun meter(a: Context, dp: Float): Pair<FrameLayout, View> {
        val track = FrameLayout(a)
        track.background = GradientDrawable().also { it.setColor(0x26FFFFFF); it.cornerRadius = 6 * dp }
        val fill = View(a)
        track.addView(fill, FrameLayout.LayoutParams(0, -1, Gravity.START))
        return track to fill
    }

    // «زانیاری سیگناڵ».
    fun signal(a: MainActivity) {
        val c = a.onAir()
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val (d, b) = window(a, "📶 زانیاری سیگناڵ", "Signal Information", 680f)
        val n = if (c == null) -1 else a.shown.indexOfFirst { it.url == c.url }
        b.addView(text(a, (if (n >= 0) String.format(Locale.US, "%03d  ", n + 1) else "") + (c?.name ?: "—"), 18f, Color.WHITE, true)
            .also { it.gravity = Gravity.START; it.textDirection = View.TEXT_DIRECTION_LTR })
        val lines = ArrayList<Triple<TextView, FrameLayout, View>>()
        for ((name, cols) in listOf("S · بەهێزی تۆڕ" to intArrayOf(Color.parseColor("#2EE59D"), Color.parseColor("#19D3FF")),
                "Q · کوالیتی پەخش" to intArrayOf(Color.parseColor("#FFD400"), Color.parseColor("#FF2E93")))) {
            val row = LinearLayout(a)
            row.addView(text(a, name, 15f).also { it.gravity = Gravity.START }, LinearLayout.LayoutParams(0, -2, 1f))
            val v = text(a, "", 15f, Color.WHITE, true)
            row.addView(v)
            b.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(10f) })
            val (track, fill) = meter(a, dp)
            fill.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, cols).also { it.cornerRadius = 6 * dp }
            b.addView(track, LinearLayout.LayoutParams(-1, px(18f)).also { it.topMargin = px(4f) })
            lines.add(Triple(v, track, fill))
        }
        // The facts, two to a line.
        val grid = LinearLayout(a)
        grid.orientation = LinearLayout.VERTICAL
        b.addView(grid, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(12f) })
        val main = Handler(Looper.getMainLooper())
        val tick = object : Runnable {
            override fun run() {
                if (!d.isShowing) return
                val s = Meters.signal(a)
                val q = Meters.quality(a, s)
                for ((i, l) in lines.withIndex()) {
                    val p = if (i == 0) s else q
                    l.first.text = "$p%"
                    l.third.layoutParams = l.third.layoutParams.also { it.width = l.second.width * p.coerceIn(0, 100) / 100 }
                }
                val p = a.exo()
                val v = p?.videoFormat
                val au = p?.audioFormat
                val buf = if (p == null) 0L else (p.totalBufferedDuration / 1000)
                val kind = c?.url?.lowercase(Locale.US)?.let { u -> when { ".m3u8" in u -> "HLS (m3u8)"; ".mpd" in u -> "DASH (mpd)"; u.startsWith("rtmp") -> "RTMP"; else -> "HTTP" } } ?: "—"
                val facts = listOf(
                    "Resolution" to (v?.let { "${it.width}×${it.height}" } ?: "—"),
                    "Codec" to listOfNotNull(v?.sampleMimeType?.substringAfter('/'), au?.sampleMimeType?.substringAfter('/')).joinToString(" · ").uppercase(Locale.US).ifEmpty { "—" },
                    "FPS" to (v?.frameRate?.takeIf { it > 0 }?.let { String.format(Locale.US, "%.0f", it) } ?: "—"),
                    "Bitrate" to (v?.bitrate?.takeIf { it > 0 }?.let { String.format(Locale.US, "%.1f Mbps", it / 1_000_000f) } ?: "—"),
                    "Buffer" to "$buf s",
                    "Protocol" to kind,
                    "Audio" to (au?.let { (if (it.channelCount >= 6) "5.1" else if (it.channelCount == 2) "Stereo" else "Mono") + (if (it.sampleRate > 0) " · ${it.sampleRate / 1000}kHz" else "") } ?: "—"),
                    "DRM" to (c?.drm?.ifEmpty { "—" } ?: "—"))
                grid.removeAllViews()
                for (k in facts.indices step 2) {
                    val row = LinearLayout(a)
                    for ((key, value) in facts.subList(k, k + 2)) {
                        val cell = LinearLayout(a)
                        cell.layoutDirection = View.LAYOUT_DIRECTION_LTR
                        cell.setPadding(px(10f), px(6f), px(10f), px(6f))
                        cell.background = GradientDrawable().also { it.setColor(0x0DFFFFFF); it.cornerRadius = 8 * dp }
                        cell.addView(text(a, key, 13f, 0xB3FFFFFF.toInt()))
                        cell.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
                        cell.addView(text(a, value, 14f, Color.WHITE, true))
                        row.addView(cell, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(if (row.childCount > 0) 8f else 0f) })
                    }
                    grid.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(5f) })
                }
                main.postDelayed(this, 1000)
            }
        }
        b.post(tick)
    }

    // Open-Meteo's weather codes, as an icon and a word.
    private fun sky(code: Int): Pair<String, String> = when (code) {
        0 -> "☀" to "ساماڵ"
        1, 2 -> "🌤" to "کەمێک هەور"
        3 -> "☁" to "هەوری"
        45, 48 -> "🌫" to "تەم"
        in 51..57 -> "🌦" to "نمە باران"
        in 61..67, in 80..82 -> "🌧" to "باران"
        in 71..77, 85, 86 -> "🌨" to "بەفر"
        in 95..99 -> "⛈" to "هەورە تریشقە"
        else -> "🌡" to ""
    }

    // «کەشوهەوا»: now, and five days.
    fun weather(a: MainActivity) {
        val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        val city = (p.getString("city", "") ?: "").ifEmpty { "هەولێر" }
        val lat = p.getFloat("city_lat", 0f).let { if (it == 0f) 36.19f else it }
        val lon = p.getFloat("city_lon", 0f).let { if (it == 0f) 44.01f else it }
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val (d, b) = window(a, "☁ کەشوهەوا · $city", "5 ڕۆژ", 760f)
        // Under the weather: the city, to change it (City.kt); the window opens again for the new one.
        fun cityRow() {
            val t = text(a, "📍 گۆڕینی شار · کاتی بانگ", 15f, Color.WHITE, true)
            t.setPadding(0, px(10f), 0, px(10f))
            val s = StateListDrawable()
            s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().also { it.setColor(yellow); it.cornerRadius = 12 * dp; it.setStroke(px(2f), Color.WHITE) })
            s.addState(intArrayOf(), GradientDrawable().also { it.setColor(0x12FFFFFF); it.cornerRadius = 12 * dp; it.setStroke(px(1f), 0x4078AAFF) })
            t.background = s
            t.isFocusable = true
            t.isClickable = true
            t.setOnFocusChangeListener { _, has -> t.setTextColor(if (has) Color.parseColor("#0A1A44") else Color.WHITE) }
            t.setOnClickListener { d.dismiss(); City.show(a) { weather(a) } }
            b.addView(t, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(12f) })
            t.requestFocus()
            // In Ramadan, its window beside (Ramadan.kt).
            if (Ramadan.on(a)) {
                val r = text(a, "☾ ڕەمەزان · کاتی بەربانگ و پارشێو", 15f, Color.WHITE, true)
                r.setPadding(0, px(10f), 0, px(10f))
                r.background = s.constantState?.newDrawable()
                r.isFocusable = true
                r.isClickable = true
                r.setOnFocusChangeListener { _, has -> r.setTextColor(if (has) Color.parseColor("#0A1A44") else Color.WHITE) }
                r.setOnClickListener { Ramadan.show(a) }
                b.addView(r, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(8f) })
            }
        }
        val wait = text(a, "⏳ …", 18f)
        b.addView(wait)
        val main = Handler(Looper.getMainLooper())
        Thread {
            val o = try {
                val u = String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f" +
                    "&current=temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code,apparent_temperature" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset&timezone=auto&forecast_days=5", lat, lon)
                val k = URL(u).openConnection() as HttpURLConnection
                k.connectTimeout = 8000
                k.readTimeout = 8000
                JSONObject(k.inputStream.bufferedReader().use { it.readText() }).also { k.disconnect() }
            } catch (_: Exception) { null }
            main.post {
                if (!d.isShowing) return@post
                b.removeAllViews()
                if (o == null) { b.addView(text(a, "کەشوهەوا نەهات، ئینتەرنێت بپشکنە", 16f)); cityRow(); return@post }
                val cur = o.optJSONObject("current")
                val day = o.optJSONObject("daily")
                // Now: the big degrees and the sky, beside them sunrise, sunset, damp and wind.
                val top = LinearLayout(a)
                top.gravity = Gravity.CENTER_VERTICAL
                val (icon, word) = sky(cur?.optInt("weather_code") ?: -1)
                top.addView(text(a, icon, 54f))
                val big = LinearLayout(a)
                big.orientation = LinearLayout.VERTICAL
                big.addView(text(a, Math.round(cur?.optDouble("temperature_2m") ?: 0.0).toString() + "°", 48f, Color.WHITE, true).also { it.textDirection = View.TEXT_DIRECTION_LTR })
                big.addView(text(a, word + " · هەستکردن " + Math.round(cur?.optDouble("apparent_temperature") ?: 0.0) + "°", 13f, 0xCCFFFFFF.toInt()))
                top.addView(big, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(12f) })
                top.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
                val side = LinearLayout(a)
                side.orientation = LinearLayout.VERTICAL
                fun hm(s: String?) = s?.substringAfter('T') ?: "—"
                for (t in listOf("🌅 خۆرهەڵاتن  " + hm(day?.optJSONArray("sunrise")?.optString(0)),
                        "🌇 خۆرئاوابوون  " + hm(day?.optJSONArray("sunset")?.optString(0)),
                        "💧 شێ  " + (cur?.optInt("relative_humidity_2m") ?: 0) + "%",
                        "💨 با  " + Math.round(cur?.optDouble("wind_speed_10m") ?: 0.0) + " km/h"))
                    side.addView(text(a, t, 14f).also { it.gravity = Gravity.START })
                top.addView(side)
                b.addView(top)
                // Five days, today in yellow.
                val row = LinearLayout(a)
                val names = listOf("یەکشەممە", "دووشەممە", "سێشەممە", "چوارشەممە", "پێنجشەممە", "هەینی", "شەممە")
                val cal = Calendar.getInstance()
                for (i in 0 until 5) {
                    val (ic, _) = sky(day?.optJSONArray("weather_code")?.optInt(i) ?: -1)
                    val today = i == 0
                    val cell = LinearLayout(a)
                    cell.orientation = LinearLayout.VERTICAL
                    cell.gravity = Gravity.CENTER_HORIZONTAL
                    cell.setPadding(0, px(8f), 0, px(8f))
                    cell.background = GradientDrawable().also { it.setColor(if (today) yellow else 0x12FFFFFF); it.cornerRadius = 12 * dp }
                    val col = if (today) Color.parseColor("#0A1A44") else Color.WHITE
                    cell.addView(text(a, if (today) "ئەمڕۆ" else names[(cal.get(Calendar.DAY_OF_WEEK) - 1 + i) % 7], 13f, col, true))
                    cell.addView(text(a, ic, 28f))
                    cell.addView(text(a, Math.round(day?.optJSONArray("temperature_2m_max")?.optDouble(i) ?: 0.0).toString() + "°  " +
                        Math.round(day?.optJSONArray("temperature_2m_min")?.optDouble(i) ?: 0.0) + "°", 14f, col, true).also { it.textDirection = View.TEXT_DIRECTION_LTR })
                    row.addView(cell, LinearLayout.LayoutParams(0, -2, 1f).also { if (i > 0) it.marginStart = px(8f) })
                }
                b.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(12f) })
                cityRow()
            }
        }.start()
    }
}
