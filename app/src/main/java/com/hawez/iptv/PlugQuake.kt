package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

// «بوومەلەرزە» (samples "plugins-4-earthquake" and "-5-"): the last week's earthquakes around Kurdistan, on a plain map and in a
// list, and a small card in the corner when a new one comes, from the size the viewer chose. The data is of EMSC (seismicportal.eu,
// CC BY 4.0, named in the window), or of USGS when EMSC does not answer; the TV asks them itself, not our server, every ten
// minutes and only while the plugin is installed. It comes minutes after the earthquake: it is news, not a warning.
object PlugQuake {
    class Quake(val id: String, val mag: Double, val lat: Double, val lon: Double, val at: Long)

    private const val S = 31.0; private const val N = 39.2; private const val W = 40.5; private const val E = 49.5
    private val PLACES = listOf("هەولێر" to (36.19 to 44.01), "سلێمانی" to (35.56 to 45.43), "دهۆک" to (36.87 to 42.99), "کەرکووک" to (35.47 to 44.39),
        "هەڵەبجە" to (35.18 to 45.99), "ڕانیە" to (36.25 to 44.88), "سۆران" to (36.65 to 44.55), "زاخۆ" to (37.14 to 42.68), "ئامێدی" to (37.09 to 43.49),
        "کەلار" to (34.63 to 45.32), "خانەقین" to (34.35 to 45.39), "مووسڵ" to (36.34 to 43.13), "بەغدا" to (33.31 to 44.37), "تکریت" to (34.61 to 43.68),
        "کرماشان" to (34.31 to 47.07), "سەرپێڵی زەهاو" to (34.46 to 45.86), "ئیلام" to (33.64 to 46.42), "سنە" to (35.31 to 46.99), "مەریوان" to (35.52 to 46.18),
        "سەقز" to (36.25 to 46.27), "مەهاباد" to (36.76 to 45.72), "ورمێ" to (37.55 to 45.08), "خۆی" to (38.55 to 44.95), "تەورێز" to (38.08 to 46.29),
        "وان" to (38.49 to 43.38), "هەکاری" to (37.57 to 43.74), "شڕنەخ" to (37.52 to 42.46), "قامیشلۆ" to (37.05 to 41.23), "هەمەدان" to (34.80 to 48.52),
        "خوڕەمئاباد" to (33.49 to 48.36), "بەدرە" to (33.11 to 45.94), "عەمارە" to (31.84 to 47.14))
    private val ON_MAP = setOf("هەولێر", "سلێمانی", "دهۆک", "کەرکووک", "هەڵەبجە", "مووسڵ", "کرماشان", "ورمێ", "وان", "سنە", "بەغدا")
    private val LEVELS = listOf(3.5f, 4f, 4.5f, 5f, 5.5f, 99f)

    private val main = Handler(Looper.getMainLooper())
    private var front: WeakReference<Activity>? = null
    private var asked = 0L
    private var last: List<Quake> = emptyList()

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private fun level(c: Context) = prefs(c).getFloat("quake_min", 4.5f)
    private fun levelText(v: Float) = if (v > 90) "کوژاوە" else String.format(Locale.US, "%.1f", v)
    fun short(c: Context) = level(c).let { if (it > 90) "بێ ئاگاداری" else "لە " + levelText(it) + " ەوە" }

    fun km(a: Double, b: Double, c: Double, d: Double): Int {
        val p = Math.PI / 180
        val h = Math.pow(Math.sin((c - a) * p / 2), 2.0) + Math.cos(a * p) * Math.cos(c * p) * Math.pow(Math.sin((d - b) * p / 2), 2.0)
        return Math.round(12742 * Math.asin(Math.sqrt(h))).toInt()
    }
    fun near(q: Quake) = PLACES.minByOrNull { km(q.lat, q.lon, it.second.first, it.second.second) }!!.first
    private fun mine(c: Context, q: Quake): Int {
        val p = prefs(c)
        return km(q.lat, q.lon, p.getFloat("city_lat", 0f).let { if (it == 0f) 36.19 else it.toDouble() }, p.getFloat("city_lon", 0f).let { if (it == 0f) 44.01 else it.toDouble() })
    }
    private fun ago(t: Long): String {
        val m = ((System.currentTimeMillis() - t) / 60_000).coerceAtLeast(0).toInt()
        return when { m < 60 -> "${Hijri.kd(m)} خولەک لەمەوبەر"; m < 1440 -> "${Hijri.kd(m / 60)} کاتژمێر لەمەوبەر"; else -> "${Hijri.kd(m / 1440)} ڕۆژ لەمەوبەر" }
    }
    private fun colour(m: Double) = if (m >= 4.5) 0xFFFF4D4D.toInt() else if (m >= 3.5) 0xFFFFB020.toInt() else 0xFF3BB4E8.toInt()

    // ---- the asking
    // Both answer in GeoJSON; the time is words at EMSC and a number at USGS.
    fun read(s: String): List<Quake> {
        val f = JSONObject(s).optJSONArray("features") ?: return emptyList()
        val out = ArrayList<Quake>()
        for (i in 0 until f.length()) try {
            val o = f.getJSONObject(i)
            val p = o.getJSONObject("properties")
            val g = o.getJSONObject("geometry").getJSONArray("coordinates")
            val t = p.get("time")
            val at = if (t is Number) t.toLong() else SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).also { it.timeZone = TimeZone.getTimeZone("UTC") }.parse(t.toString().take(19))!!.time
            val m = p.optDouble("mag")
            if (!m.isNaN()) out.add(Quake(o.optString("id").ifEmpty { "$at" }, m, g.getDouble(1), g.getDouble(0), at))
        } catch (_: Exception) {}
        return out.sortedByDescending { it.at }
    }

    private fun get(u: String): List<Quake> {
        val c = URL(u).openConnection() as HttpURLConnection
        c.connectTimeout = 9000
        c.readTimeout = 9000
        try {
            // 204: nothing there in this time.
            if (c.responseCode == 204) return emptyList()
            if (c.responseCode != 200) throw java.io.IOException("HTTP ${c.responseCode}")
            return read(c.inputStream.bufferedReader().use { it.readText() })
        } finally { c.disconnect() }
    }

    private fun ask(done: (List<Quake>?) -> Unit) {
        val from = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).also { it.timeZone = TimeZone.getTimeZone("UTC") }.format(Date(System.currentTimeMillis() - 7 * 86_400_000L))
        val q = "&starttime=$from&minlatitude=$S&maxlatitude=$N&minlongitude=$W&maxlongitude=$E&minmagnitude=2.5&orderby=time&limit=40"
        Thread {
            val l = try { get("https://www.seismicportal.eu/fdsnws/event/1/query?format=json$q") } catch (_: Exception) {
                try { get("https://earthquake.usgs.gov/fdsnws/event/1/query?format=geojson$q") } catch (_: Exception) { null } }
            main.post { if (l != null) last = l; done(l) }
        }.start()
    }

    // ---- the card for a new one
    private val tick = object : Runnable {
        override fun run() {
            val a = front?.get() ?: return
            main.postDelayed(this, 600_000)
            if (level(a) > 90) return
            asked = System.currentTimeMillis()
            ask { l -> l?.firstOrNull { it.mag >= level(a) }?.let { news(it) } }
        }
    }

    fun watch(a: Activity) {
        leave()
        if (!Plug.has(a, "quake") || a !is PlayerScreen) return
        front = WeakReference(a)
        main.postDelayed(tick, (600_000 - (System.currentTimeMillis() - asked)).coerceIn(20_000, 600_000))
    }

    fun leave() { main.removeCallbacks(tick); front = null }

    // Told once, and only while it is news (an hour) and not too far from the viewer's city.
    private fun news(q: Quake) {
        val a = front?.get() ?: return
        val p = prefs(a)
        if (System.currentTimeMillis() - q.at > 3_600_000 || p.getString("quake_told", "") == q.id || mine(a, q) > 600) return
        p.edit().putString("quake_told", q.id).apply()
        card(a, q)
    }

    private fun card(a: Activity, q: Quake) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        fun word(s: String, sp: Float, col: Int, bold: Boolean) = TextView(a).also {
            it.text = s; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); it.setTextColor(col); it.maxLines = 1; if (bold) it.typeface = android.graphics.Typeface.DEFAULT_BOLD; Fonts.fit(it) }
        val r = LinearLayout(a)
        r.layoutDirection = View.LAYOUT_DIRECTION_RTL
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(px(14f), px(12f), px(18f), px(12f))
        r.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF70E1E48.toInt(), 0xFA060E26.toInt())).also { it.cornerRadius = 14 * dp; it.setStroke(px(1f), 0x5978AAFF) }
        val n = word(String.format(Locale.US, "%.1f", q.mag), 20f, Color.WHITE, true)
        n.gravity = Gravity.CENTER
        n.background = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(colour(q.mag)); it.setStroke(px(4f), 0x40FFFFFF) }
        r.addView(n, LinearLayout.LayoutParams(px(56f), px(56f)))
        val c = LinearLayout(a)
        c.orientation = LinearLayout.VERTICAL
        c.addView(word("بوومەلەرزە نزیک ${near(q)}", 18f, Color.WHITE, true))
        c.addView(word("${ago(q.at)} · ${Hijri.kd(mine(a, q))} کم لە ${City.now(a)}ەوە", 13f, 0xFFB9C0DA.toInt(), false))
        r.addView(c, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(12f) })
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setContentView(r)
        d.window?.let {
            it.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            it.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            // The remote stays with the channel.
            it.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
            it.setGravity(Gravity.TOP or Gravity.RIGHT)
            it.attributes = it.attributes.also { p -> p.x = px(26f); p.y = px(24f) }
        }
        try { d.show() } catch (_: Exception) { return }
        main.postDelayed({ try { d.dismiss() } catch (_: Exception) {} }, 15_000)
    }

    // ---- the window
    // The places on a plain ground, by their true position, the earthquakes as rings; the one the remote is on stands out.
    private class Map(a: Activity) : View(a) {
        var list: List<Quake> = emptyList()
        var on: Quake? = null
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val dp = a.resources.displayMetrics.density
        private val ku = Skins.kurdish(a)
        private val home = City.now(a)
        override fun onDraw(c: Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            // Room at the sides, so the names at the edge are whole.
            val s = 32.6; val n = 39.0; val l = 41.6; val r = 48.4
            fun x(lon: Double) = ((lon - l) / (r - l) * w).toFloat()
            fun y(lat: Double) = ((n - lat) / (n - s) * h).toFloat()
            p.style = Paint.Style.FILL
            p.color = 0xFF081434.toInt()
            c.drawRoundRect(RectF(0f, 0f, w, h), 12 * dp, 12 * dp, p)
            c.save()
            c.clipRect(0f, 0f, w, h)
            p.color = 0x1A78AAFF
            p.strokeWidth = dp
            for (i in 42..48) c.drawLine(x(i.toDouble()), 0f, x(i.toDouble()), h, p)
            for (i in 33..38) c.drawLine(0f, y(i.toDouble()), w, y(i.toDouble()), p)
            for (q in list.reversed()) {
                val k = (q.mag * q.mag * 0.55).toFloat() * dp
                val col = colour(q.mag) and 0xFFFFFF
                val hot = q === on
                p.color = (if (hot) 0x66000000 else 0x2E000000) or col
                c.drawCircle(x(q.lon), y(q.lat), k * 2, p)
                p.color = (0xE6 shl 24) or col
                c.drawCircle(x(q.lon), y(q.lat), k * 0.75f, p)
                if (hot) { p.style = Paint.Style.STROKE; p.strokeWidth = 2 * dp; p.color = Color.WHITE; c.drawCircle(x(q.lon), y(q.lat), k * 2, p); p.style = Paint.Style.FILL }
            }
            p.typeface = ku
            p.textSize = 13 * dp
            p.textAlign = Paint.Align.CENTER
            for ((name, at) in PLACES) if (name in ON_MAP || name == home) {
                p.color = if (name == home) RxWin.YELLOW else Color.WHITE
                c.drawCircle(x(at.second), y(at.first), (if (name == home) 4 else 2.6f as Number).toFloat() * dp, p)
                c.drawText(name, x(at.second), y(at.first) - 7 * dp, p)
            }
            c.restore()
        }
    }

    fun show(a: Activity) {
        val w = RxWin(a, "بوومەلەرزە", "EMSC · USGS", .94f, listOf(RxWin.NONE to "▲ ▼ ڕووداو", RxWin.NONE to "◀ ▶ ئاستی ئاگادارکردنەوە", RxWin.BLUE to "گۆڕینی شار", RxWin.NONE to "BACK گەڕانەوە"))
        val wide = a.resources.displayMetrics.let { it.widthPixels / it.density } >= 600
        val row = LinearLayout(a)
        row.orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        val list = LinearLayout(a)
        list.orientation = LinearLayout.VERTICAL
        val map = Map(a)
        row.addView(list, if (wide) LinearLayout.LayoutParams(0, -2, 1f) else LinearLayout.LayoutParams(-1, -2))
        row.addView(map, (if (wide) LinearLayout.LayoutParams(0, w.px(320f), 1.05f) else LinearLayout.LayoutParams(-1, w.px(260f))).also { if (wide) it.marginStart = w.px(14f) else it.topMargin = w.px(10f) })
        w.body.addView(row, LinearLayout.LayoutParams(-1, -2))
        val lv = w.word("", 15f, RxWin.YELLOW, true)
        fun say() { lv.text = "◀  " + levelText(level(a)) + "  ▶" }
        fun step(d: Int) {
            val i = (LEVELS.indexOfFirst { it == level(a) }.let { if (it < 0) 2 else it } + d).coerceIn(0, LEVELS.size - 1)
            prefs(a).edit().putFloat("quake_min", LEVELS[i]).apply()
            say()
            watch(a)
        }
        fun fill(l: List<Quake>?) {
            list.removeAllViews()
            var first: View? = null
            val shown = (l ?: last).take(6)
            map.list = l ?: last
            map.on = shown.firstOrNull()
            map.invalidate()
            if (shown.isEmpty()) list.addView(w.word(if (l == null) "نەتوانرا زانیارییەکە بهێنرێت، ئینتەرنێت بپشکنە" else "لە ٧ ڕۆژی ڕابردوودا هیچ بوومەلەرزەیەکی دیار ڕووی نەداوە", 15f), LinearLayout.LayoutParams(-1, w.px(70f)))
            for (q in shown) {
                val r = w.line()
                r.setPadding(w.px(10f), 0, w.px(10f), 0)
                val n = w.word(String.format(Locale.US, "%.1f", q.mag), 14f, Color.WHITE, true)
                n.gravity = Gravity.CENTER
                n.background = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(colour(q.mag)) }
                r.addView(n, LinearLayout.LayoutParams(w.px(36f), w.px(36f)))
                val c = LinearLayout(a)
                c.orientation = LinearLayout.VERTICAL
                val t = w.word("نزیک ${near(q)}", 15f, Color.WHITE, true)
                val u = w.word("${ago(q.at)} · ${Hijri.kd(mine(a, q))} کم لە ${City.now(a)}ەوە", 11f, 0xFFB9C0DA.toInt())
                c.addView(t); c.addView(u)
                r.addView(c, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = w.px(10f) })
                w.focusable(r, listOf(t, u))
                val f = r.onFocusChangeListener
                r.setOnFocusChangeListener { v, has -> f?.onFocusChange(v, has); if (has) { map.on = q; map.invalidate() } }
                r.setOnClickListener { map.on = q; map.invalidate() }
                list.addView(r, LinearLayout.LayoutParams(-1, w.px(45f)).also { it.bottomMargin = w.px(5f) })
                if (first == null) first = r
            }
            val r = w.line()
            r.setPadding(w.px(12f), 0, w.px(12f), 0)
            val t = w.word("ئاگادارم بکەوە لە", 14f)
            r.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
            (lv.parent as? LinearLayout)?.removeView(lv)
            r.addView(lv)
            w.focusable(r, listOf(t, lv))
            r.setOnClickListener { step(if (level(a) > 90) -5 else 1) }
            list.addView(r, LinearLayout.LayoutParams(-1, w.px(40f)))
            say()
            (first ?: r).let { it.post { it.requestFocus() } }
        }
        w.press = { w.d.dismiss(); City.show(a) { show(a) } }
        w.d.setOnKeyListener { _, k, e ->
            when (k) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> { if (e.action == KeyEvent.ACTION_DOWN) step(if (k == KeyEvent.KEYCODE_DPAD_LEFT) 1 else -1); true }
                KeyEvent.KEYCODE_PROG_BLUE -> { if (e.action == KeyEvent.ACTION_DOWN) w.press(RxWin.BLUE); true }
                else -> false
            }
        }
        list.addView(w.word("⏳ …", 18f), LinearLayout.LayoutParams(-1, w.px(80f)))
        w.show()
        ask { if (w.d.isShowing) fill(it) }
    }
}
