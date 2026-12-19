package com.hawez.iptv

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

// The apps of the TV for «Hawez Home» (Home.kt): every app that can be opened, from the TV's list (with its banner)
// and the phone-style list, once each, with Hawez Web (Web.kt) of this app; in the order the user set (HomeOrder), then by name, without the hidden ones
// unless "hidden" is asked; and the window «هەموو ئەپەکان» with all of them, the hidden ones dimmed.
object HomeApps {
    fun list(c: Context, hidden: Boolean = false): List<ResolveInfo> {
        val pm = c.packageManager
        fun of(cat: String) = try { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(cat), 0) } catch (_: Exception) { emptyList() }
        val seen = HashSet<String>()
        val off = HomeOrder.hidden(c)
        val order = HomeOrder.order(c)
        return (of(Intent.CATEGORY_LEANBACK_LAUNCHER) + of(Intent.CATEGORY_LAUNCHER))
            .filter { (it.activityInfo.packageName != c.packageName || it.activityInfo.name.endsWith(".WebActivity")) && seen.add(it.activityInfo.packageName) }
            .filter { hidden || it.activityInfo.packageName !in off }
            .sortedWith(compareBy({ order.indexOf(it.activityInfo.packageName).let { i -> if (i < 0) Int.MAX_VALUE else i } },
                { it.loadLabel(pm).toString().lowercase() }))
    }

    // «هەموو ئەپەکان»: a navy window over the home screen, six apps in a row; OK opens one, OK held or Menu gives
    // its options (HomeAppMenu.kt), Back closes it.
    fun all(a: HomeActivity, open: (ResolveInfo) -> Unit) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val y = Color.parseColor("#FFD400")
        val pm = a.packageManager
        val apps = list(a, true)
        val off = HomeOrder.hidden(a)
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val w = LinearLayout(a)
        w.orientation = LinearLayout.VERTICAL
        w.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFA122860.toInt(), 0xFC081230.toInt())).also {
            it.cornerRadius = 14 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        w.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(px(16f), 0, px(16f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(text(a, "هەموو ئەپەکان", 16f, Color.WHITE))
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(text(a, "ALL APPS · ${apps.size}", 11f, 0xCCFFFFFF.toInt()))
        w.addView(bar, LinearLayout.LayoutParams(-1, px(40f)))
        w.addView(View(a).also { it.setBackgroundColor(y) }, LinearLayout.LayoutParams(-1, px(2f)))
        val grid = GridLayout(a)
        grid.columnCount = 6
        grid.setPadding(px(10f), px(10f), px(10f), px(10f))
        val cell = (minOf(a.resources.displayMetrics.widthPixels - px(48f), px(912f)) - px(20f)) / 6
        var first: View? = null
        for (r in apps) {
            val box = FrameLayout(a)
            box.setPadding(px(4f), px(4f), px(4f), px(4f))
            val name = text(a, r.loadLabel(pm).toString(), 12f, Color.WHITE)
            val banner: Drawable? = try { r.activityInfo.loadBanner(pm) ?: r.activityInfo.applicationInfo.loadBanner(pm) } catch (_: Exception) { null }
            if (banner != null) box.addView(ImageView(a).also { it.setImageDrawable(banner) }, FrameLayout.LayoutParams(-1, -1))
            else {
                val col = LinearLayout(a)
                col.orientation = LinearLayout.VERTICAL
                col.gravity = Gravity.CENTER
                col.addView(ImageView(a).also { it.setImageDrawable(r.loadIcon(pm)) }, LinearLayout.LayoutParams(px(36f), px(36f)))
                col.addView(name)
                box.addView(col, FrameLayout.LayoutParams(-1, -1))
            }
            val s = StateListDrawable()
            s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().also { it.setColor(0x33FFD400); it.cornerRadius = 10 * dp; it.setStroke(px(3f), y) })
            s.addState(intArrayOf(), GradientDrawable().also { it.setColor(0x14FFFFFF); it.cornerRadius = 10 * dp; it.setStroke(px(1f), 0x3378AAFF) })
            box.background = s
            box.isFocusable = true
            box.isClickable = true
            box.setOnClickListener { d.dismiss(); open(r) }
            if (r.activityInfo.packageName in off) box.alpha = 0.45f
            val menu = { d.dismiss(); HomeAppMenu.show(a, r) { a.refreshApps() } }
            box.setOnLongClickListener { menu(); true }
            box.setOnKeyListener { _, k, e -> (k == android.view.KeyEvent.KEYCODE_MENU && e.action == android.view.KeyEvent.ACTION_UP).also { if (it) menu() } }
            grid.addView(box, GridLayout.LayoutParams().also { it.width = cell - px(8f); it.height = px(72f); it.setMargins(px(4f), px(4f), px(4f), px(4f)) })
            if (first == null) first = box
        }
        val sc = ScrollView(a)
        sc.addView(grid)
        w.addView(sc, LinearLayout.LayoutParams(-1, -1))
        val outer = FrameLayout(a)
        outer.addView(w, FrameLayout.LayoutParams(-1, -1).also { it.setMargins(px(24f), px(24f), px(24f), px(24f)) })
        d.setContentView(outer)
        d.window?.setBackgroundDrawable(ColorDrawable(0xB3000000.toInt()))
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        first?.requestFocus()
    }

    private fun text(c: Context, s: String, sp: Float, col: Int) = TextView(c).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(col)
        it.maxLines = 1
        it.gravity = Gravity.CENTER
        it.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(it)
    }
}

// Thin line icons of the home screen (drawn on 24 × 24, as in the samples), in place of emoji. "color" can change,
// as when the remote stands on its button.
class HomeIcon(kind: String, var color: Int = Color.WHITE) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).also {
        it.style = Paint.Style.STROKE; it.strokeCap = Paint.Cap.ROUND; it.strokeJoin = Paint.Join.ROUND; it.strokeWidth = 1.8f
    }
    private val path = Path().also { shape(it, kind) }

    private fun shape(p: Path, kind: String) {
        fun box(l: Float, t: Float, r: Float, b: Float, c: Float) = p.addRoundRect(RectF(l, t, r, b), c, c, Path.Direction.CW)
        fun line(vararg xy: Float) { p.moveTo(xy[0], xy[1]); var k = 2; while (k < xy.size) { p.lineTo(xy[k], xy[k + 1]); k += 2 } }
        fun rays(r1: Float, r2: Float) = (0 until 8).forEach {
            val a = Math.toRadians(it * 45.0)
            line(12 + r1 * cos(a).toFloat(), 12 + r1 * sin(a).toFloat(), 12 + r2 * cos(a).toFloat(), 12 + r2 * sin(a).toFloat())
        }
        when (kind) {
            "tv" -> { box(3f, 6f, 21f, 18f, 2f); line(8f, 21f, 16f, 21f); line(9f, 3f, 12f, 6f, 15f, 3f) }
            "radio" -> { box(3f, 8f, 21f, 20f, 2f); p.addCircle(15.5f, 14f, 3f, Path.Direction.CW); line(6f, 12f, 10f, 12f); line(6f, 15f, 10f, 15f); line(7f, 8f, 17f, 3f) }
            "star" -> line(12f, 3f, 14.8f, 8.7f, 21f, 9.6f, 16.5f, 14f, 17.5f, 20.2f, 12f, 17.3f, 6.5f, 20.2f, 7.5f, 14f, 3f, 9.6f, 9.2f, 8.7f, 12f, 3f)
            "wifi" -> { for (r in listOf(4f, 8.5f, 13f)) p.addArc(RectF(12 - r, 20 - r, 12 + r, 20 + r), 225f, 90f); p.addCircle(12f, 19.5f, 0.6f, Path.Direction.CW) }
            "gear" -> { p.addCircle(12f, 12f, 3f, Path.Direction.CW); p.addCircle(12f, 12f, 6.5f, Path.Direction.CW); rays(6.5f, 9.5f) }
            "sun" -> { p.addCircle(12f, 12f, 4f, Path.Direction.CW); rays(6.5f, 9f) }
            "kid" -> { p.addCircle(12f, 8f, 4f, Path.Direction.CW); p.addArc(RectF(5f, 14f, 19f, 28f), 180f, 180f) }
            // For Hawez Web (Web.kt).
            "back" -> line(15f, 5f, 8f, 12f, 15f, 19f)
            "fwd" -> line(9f, 5f, 16f, 12f, 9f, 19f)
            "reload" -> { p.addArc(RectF(4f, 4f, 20f, 20f), 0f, 315f); line(20f, 4f, 20f, 9f, 15f, 9f) }
            "home" -> { line(4f, 11f, 12f, 4f, 20f, 11f, 20f, 20f, 4f, 20f, 4f, 11f); line(10f, 20f, 10f, 14f, 14f, 14f, 14f, 20f) }
            "tabs" -> { box(3f, 7f, 17f, 19f, 2f); line(7f, 4f, 19f, 4f); line(21f, 6f, 21f, 16f) }
            "menu" -> { line(4f, 7f, 20f, 7f); line(4f, 12f, 20f, 12f); line(4f, 17f, 20f, 17f) }
            "lock" -> { box(5f, 11f, 19f, 20f, 2f); p.addArc(RectF(8f, 4f, 16f, 12f), 180f, 180f); line(8f, 8f, 8f, 11f); line(16f, 8f, 16f, 11f) }
            "search" -> { p.addCircle(11f, 11f, 7f, Path.Direction.CW); line(16f, 16f, 21f, 21f) }
            "mark" -> line(6f, 3f, 18f, 3f, 18f, 21f, 12f, 17f, 6f, 21f, 6f, 3f)
            "plus" -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
            "down" -> { line(12f, 4f, 12f, 15f); line(7f, 10f, 12f, 15f, 17f, 10f); line(5f, 20f, 19f, 20f) }
            "mouse" -> line(5f, 3f, 19f, 10f, 13f, 12f, 11f, 18f, 5f, 3f)
            else -> { box(4f, 4f, 10f, 10f, 1.5f); box(14f, 4f, 20f, 10f, 1.5f); box(4f, 14f, 10f, 20f, 1.5f); box(14f, 14f, 20f, 20f, 1.5f) }
        }
    }

    override fun draw(c: Canvas) {
        val b = bounds
        val k = minOf(b.width(), b.height()) / 24f
        paint.color = color
        c.save()
        c.translate(b.left + (b.width() - 24 * k) / 2, b.top + (b.height() - 24 * k) / 2)
        c.scale(k, k)
        c.drawPath(path, paint)
        c.restore()
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// The weather of the city chosen in the first setup (Setup.kt), from Open-Meteo, read straight from the TV:
// nothing goes through the app's server. Kept for half an hour, so the home screen asks seldom.
object HomeWeather {
    private val days = listOf("یەک", "دوو", "سێ", "چوار", "پێنج", "هەینی", "شەممە")

    fun show(a: HomeActivity, box: LinearLayout, top: TextView) {
        val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        val keep = p.getString("home_wx", "") ?: ""
        if (keep.isNotEmpty() && System.currentTimeMillis() - p.getLong("home_wx_at", 0) < 30 * 60_000L) { draw(a, box, top, keep); return }
        val lat = p.getFloat("city_lat", 0f).let { if (it == 0f) 36.19f else it }
        val lon = p.getFloat("city_lon", 0f).let { if (it == 0f) 44.01f else it }
        Thread {
            val text = try {
                val c = URL(String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f" +
                    "&current=temperature_2m&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=5", lat, lon)).openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000
                c.inputStream.bufferedReader().readText()
            } catch (_: Exception) { "" }
            if (text.isNotEmpty()) p.edit().putString("home_wx", text).putLong("home_wx_at", System.currentTimeMillis()).apply()
            a.runOnUiThread { draw(a, box, top, text.ifEmpty { keep }) }
        }.start()
    }

    private fun draw(a: HomeActivity, box: LinearLayout, top: TextView, text: String) {
        val dp = a.resources.displayMetrics.density
        fun t(s: String, sp: Float, col: Int = Color.WHITE) = TextView(a).also { it.text = s; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); it.setTextColor(col); it.gravity = Gravity.CENTER; Fonts.fit(it) }
        box.removeAllViews()
        val j = try { JSONObject(text) } catch (_: Exception) { null }
        if (j == null) { box.addView(t("کەشوهەوا نییە", 14f), LinearLayout.LayoutParams(-1, -1)); return }
        val now = j.optJSONObject("current")?.optDouble("temperature_2m")?.let { Math.round(it).toString() + "°" } ?: "—"
        val city = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("city", "") ?: ""
        top.text = now
        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        head.addView(ImageView(a).also { it.setImageDrawable(HomeIcon("sun", Color.parseColor("#FFD400"))) }, LinearLayout.LayoutParams((40 * dp).toInt(), (40 * dp).toInt()))
        head.addView(t(now, 32f).also { it.typeface = Typeface.DEFAULT_BOLD }, LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = (10 * dp).toInt() })
        head.addView(t(city, 14f, 0xDDFFFFFF.toInt()), LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = (12 * dp).toInt() })
        box.addView(head)
        val d = j.optJSONObject("daily")
        val hi = d?.optJSONArray("temperature_2m_max")
        val lo = d?.optJSONArray("temperature_2m_min")
        val row = LinearLayout(a)
        val today = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK) - 1
        for (i in 1..4) {
            val c = LinearLayout(a)
            c.orientation = LinearLayout.VERTICAL
            c.gravity = Gravity.CENTER
            c.background = GradientDrawable().also { it.setColor(0x14FFFFFF); it.cornerRadius = 8 * dp }
            c.addView(t(days[(today + i) % 7], 11f))
            c.addView(t((hi?.optDouble(i)?.let { Math.round(it).toString() } ?: "—") + "°", 14f).also { it.typeface = Typeface.DEFAULT_BOLD })
            c.addView(t((lo?.optDouble(i)?.let { Math.round(it).toString() } ?: "—") + "°", 11f, 0xAAFFFFFF.toInt()))
            row.addView(c, LinearLayout.LayoutParams(0, (78 * dp).toInt(), 1f).also { if (i > 1) it.leftMargin = (6 * dp).toInt() })
        }
        box.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = (12 * dp).toInt() })
    }
}
package com.hawez.iptv

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.sin

// The apps of the TV for «Hawez Home» (Home.kt): every app that can be opened, from the TV's list (with its banner)
// and the phone-style list, once each, with Hawez Web (Web.kt) of this app; in the order the user set (HomeOrder), then by name, without the hidden ones
// unless "hidden" is asked; and the window «هەموو ئەپەکان» with all of them, the hidden ones dimmed.
object HomeApps {
    fun list(c: Context, hidden: Boolean = false): List<ResolveInfo> {
        val pm = c.packageManager
        fun of(cat: String) = try { pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(cat), 0) } catch (_: Exception) { emptyList() }
        val seen = HashSet<String>()
        val off = HomeOrder.hidden(c)
        val order = HomeOrder.order(c)
        return (of(Intent.CATEGORY_LEANBACK_LAUNCHER) + of(Intent.CATEGORY_LAUNCHER))
            .filter { (it.activityInfo.packageName != c.packageName || it.activityInfo.name.endsWith(".WebActivity")) && seen.add(it.activityInfo.packageName) }
            .filter { hidden || it.activityInfo.packageName !in off }
            .sortedWith(compareBy({ order.indexOf(it.activityInfo.packageName).let { i -> if (i < 0) Int.MAX_VALUE else i } },
                { it.loadLabel(pm).toString().lowercase() }))
    }

    // «هەموو ئەپەکان»: a navy window over the home screen, six apps in a row; OK opens one, OK held or Menu gives
    // its options (HomeAppMenu.kt), Back closes it.
    fun all(a: HomeActivity, open: (ResolveInfo) -> Unit) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val y = Color.parseColor("#FFD400")
        val pm = a.packageManager
        val apps = list(a, true)
        val off = HomeOrder.hidden(a)
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val w = LinearLayout(a)
        w.orientation = LinearLayout.VERTICAL
        w.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFA122860.toInt(), 0xFC081230.toInt())).also {
            it.cornerRadius = 14 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        w.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(px(16f), 0, px(16f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(text(a, "هەموو ئەپەکان", 16f, Color.WHITE))
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(text(a, "ALL APPS · ${apps.size}", 11f, 0xCCFFFFFF.toInt()))
        w.addView(bar, LinearLayout.LayoutParams(-1, px(40f)))
        w.addView(View(a).also { it.setBackgroundColor(y) }, LinearLayout.LayoutParams(-1, px(2f)))
        val grid = GridLayout(a)
        grid.columnCount = 6
        grid.setPadding(px(10f), px(10f), px(10f), px(10f))
        val cell = (minOf(a.resources.displayMetrics.widthPixels - px(48f), px(912f)) - px(20f)) / 6
        var first: View? = null
        for (r in apps) {
            val box = FrameLayout(a)
            box.setPadding(px(4f), px(4f), px(4f), px(4f))
            val name = text(a, r.loadLabel(pm).toString(), 12f, Color.WHITE)
            val banner: Drawable? = try { r.activityInfo.loadBanner(pm) ?: r.activityInfo.applicationInfo.loadBanner(pm) } catch (_: Exception) { null }
            if (banner != null) box.addView(ImageView(a).also { it.setImageDrawable(banner) }, FrameLayout.LayoutParams(-1, -1))
            else {
                val col = LinearLayout(a)
                col.orientation = LinearLayout.VERTICAL
                col.gravity = Gravity.CENTER
                col.addView(ImageView(a).also { it.setImageDrawable(r.loadIcon(pm)) }, LinearLayout.LayoutParams(px(36f), px(36f)))
                col.addView(name)
                box.addView(col, FrameLayout.LayoutParams(-1, -1))
            }
            val s = StateListDrawable()
            s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().also { it.setColor(0x33FFD400); it.cornerRadius = 10 * dp; it.setStroke(px(3f), y) })
            s.addState(intArrayOf(), GradientDrawable().also { it.setColor(0x14FFFFFF); it.cornerRadius = 10 * dp; it.setStroke(px(1f), 0x3378AAFF) })
            box.background = s
            box.isFocusable = true
            box.isClickable = true
            box.setOnClickListener { d.dismiss(); open(r) }
            if (r.activityInfo.packageName in off) box.alpha = 0.45f
            val menu = { d.dismiss(); HomeAppMenu.show(a, r) { a.refreshApps() } }
            box.setOnLongClickListener { menu(); true }
            box.setOnKeyListener { _, k, e -> (k == android.view.KeyEvent.KEYCODE_MENU && e.action == android.view.KeyEvent.ACTION_UP).also { if (it) menu() } }
            grid.addView(box, GridLayout.LayoutParams().also { it.width = cell - px(8f); it.height = px(72f); it.setMargins(px(4f), px(4f), px(4f), px(4f)) })
            if (first == null) first = box
        }
        val sc = ScrollView(a)
        sc.addView(grid)
        w.addView(sc, LinearLayout.LayoutParams(-1, -1))
        val outer = FrameLayout(a)
        outer.addView(w, FrameLayout.LayoutParams(-1, -1).also { it.setMargins(px(24f), px(24f), px(24f), px(24f)) })
        d.setContentView(outer)
        d.window?.setBackgroundDrawable(ColorDrawable(0xB3000000.toInt()))
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        first?.requestFocus()
    }

    private fun text(c: Context, s: String, sp: Float, col: Int) = TextView(c).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(col)
        it.maxLines = 1
        it.gravity = Gravity.CENTER
        it.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(it)
    }
}

// Thin line icons of the home screen (drawn on 24 × 24, as in the samples), in place of emoji. "color" can change,
// as when the remote stands on its button.
class HomeIcon(kind: String, var color: Int = Color.WHITE) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).also {
        it.style = Paint.Style.STROKE; it.strokeCap = Paint.Cap.ROUND; it.strokeJoin = Paint.Join.ROUND; it.strokeWidth = 1.8f
    }
    private val path = Path().also { shape(it, kind) }

    private fun shape(p: Path, kind: String) {
        fun box(l: Float, t: Float, r: Float, b: Float, c: Float) = p.addRoundRect(RectF(l, t, r, b), c, c, Path.Direction.CW)
        fun line(vararg xy: Float) { p.moveTo(xy[0], xy[1]); var k = 2; while (k < xy.size) { p.lineTo(xy[k], xy[k + 1]); k += 2 } }
        fun rays(r1: Float, r2: Float) = (0 until 8).forEach {
            val a = Math.toRadians(it * 45.0)
            line(12 + r1 * cos(a).toFloat(), 12 + r1 * sin(a).toFloat(), 12 + r2 * cos(a).toFloat(), 12 + r2 * sin(a).toFloat())
        }
        when (kind) {
            "tv" -> { box(3f, 6f, 21f, 18f, 2f); line(8f, 21f, 16f, 21f); line(9f, 3f, 12f, 6f, 15f, 3f) }
            "radio" -> { box(3f, 8f, 21f, 20f, 2f); p.addCircle(15.5f, 14f, 3f, Path.Direction.CW); line(6f, 12f, 10f, 12f); line(6f, 15f, 10f, 15f); line(7f, 8f, 17f, 3f) }
            "star" -> line(12f, 3f, 14.8f, 8.7f, 21f, 9.6f, 16.5f, 14f, 17.5f, 20.2f, 12f, 17.3f, 6.5f, 20.2f, 7.5f, 14f, 3f, 9.6f, 9.2f, 8.7f, 12f, 3f)
            "wifi" -> { for (r in listOf(4f, 8.5f, 13f)) p.addArc(RectF(12 - r, 20 - r, 12 + r, 20 + r), 225f, 90f); p.addCircle(12f, 19.5f, 0.6f, Path.Direction.CW) }
            "gear" -> { p.addCircle(12f, 12f, 3f, Path.Direction.CW); p.addCircle(12f, 12f, 6.5f, Path.Direction.CW); rays(6.5f, 9.5f) }
            // A crescent: the prayer times (Settings → کاتی بانگ).
            "moon" -> { p.arcTo(RectF(3f, 3f, 21f, 21f), 10.3f, 249.4f, true); p.arcTo(RectF(9f, 0f, 24f, 15f), 215.5f, -161f); p.close() }
            "sun" -> { p.addCircle(12f, 12f, 4f, Path.Direction.CW); rays(6.5f, 9f) }
            "kid" -> { p.addCircle(12f, 8f, 4f, Path.Direction.CW); p.addArc(RectF(5f, 14f, 19f, 28f), 180f, 180f) }
            // For Hawez Web (Web.kt).
            "back" -> line(15f, 5f, 8f, 12f, 15f, 19f)
            "fwd" -> line(9f, 5f, 16f, 12f, 9f, 19f)
            "reload" -> { p.addArc(RectF(4f, 4f, 20f, 20f), 0f, 315f); line(20f, 4f, 20f, 9f, 15f, 9f) }
            "home" -> { line(4f, 11f, 12f, 4f, 20f, 11f, 20f, 20f, 4f, 20f, 4f, 11f); line(10f, 20f, 10f, 14f, 14f, 14f, 14f, 20f) }
            "tabs" -> { box(3f, 7f, 17f, 19f, 2f); line(7f, 4f, 19f, 4f); line(21f, 6f, 21f, 16f) }
            "menu" -> { line(4f, 7f, 20f, 7f); line(4f, 12f, 20f, 12f); line(4f, 17f, 20f, 17f) }
            "lock" -> { box(5f, 11f, 19f, 20f, 2f); p.addArc(RectF(8f, 4f, 16f, 12f), 180f, 180f); line(8f, 8f, 8f, 11f); line(16f, 8f, 16f, 11f) }
            "search" -> { p.addCircle(11f, 11f, 7f, Path.Direction.CW); line(16f, 16f, 21f, 21f) }
            "mark" -> line(6f, 3f, 18f, 3f, 18f, 21f, 12f, 17f, 6f, 21f, 6f, 3f)
            "plus" -> { line(12f, 5f, 12f, 19f); line(5f, 12f, 19f, 12f) }
            "down" -> { line(12f, 4f, 12f, 15f); line(7f, 10f, 12f, 15f, 17f, 10f); line(5f, 20f, 19f, 20f) }
            "mouse" -> line(5f, 3f, 19f, 10f, 13f, 12f, 11f, 18f, 5f, 3f)
            else -> { box(4f, 4f, 10f, 10f, 1.5f); box(14f, 4f, 20f, 10f, 1.5f); box(4f, 14f, 10f, 20f, 1.5f); box(14f, 14f, 20f, 20f, 1.5f) }
        }
    }

    override fun draw(c: Canvas) {
        val b = bounds
        val k = minOf(b.width(), b.height()) / 24f
        paint.color = color
        c.save()
        c.translate(b.left + (b.width() - 24 * k) / 2, b.top + (b.height() - 24 * k) / 2)
        c.scale(k, k)
        c.drawPath(path, paint)
        c.restore()
    }

    override fun setAlpha(alpha: Int) { paint.alpha = alpha }
    override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// The weather of the city chosen in the first setup (Setup.kt), from Open-Meteo, read straight from the TV:
// nothing goes through the app's server. Kept for half an hour, so the home screen asks seldom.
object HomeWeather {
    private val days = listOf("یەک", "دوو", "سێ", "چوار", "پێنج", "هەینی", "شەممە")

    fun show(a: HomeActivity, box: LinearLayout, top: TextView) {
        val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        val keep = p.getString("home_wx", "") ?: ""
        if (keep.isNotEmpty() && System.currentTimeMillis() - p.getLong("home_wx_at", 0) < 30 * 60_000L) { draw(a, box, top, keep); return }
        val lat = p.getFloat("city_lat", 0f).let { if (it == 0f) 36.19f else it }
        val lon = p.getFloat("city_lon", 0f).let { if (it == 0f) 44.01f else it }
        Thread {
            val text = try {
                val c = URL(String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f" +
                    "&current=temperature_2m&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=5", lat, lon)).openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000
                c.inputStream.bufferedReader().readText()
            } catch (_: Exception) { "" }
            if (text.isNotEmpty()) p.edit().putString("home_wx", text).putLong("home_wx_at", System.currentTimeMillis()).apply()
            a.runOnUiThread { draw(a, box, top, text.ifEmpty { keep }) }
        }.start()
    }

    private fun draw(a: HomeActivity, box: LinearLayout, top: TextView, text: String) {
        val dp = a.resources.displayMetrics.density
        fun t(s: String, sp: Float, col: Int = Color.WHITE) = TextView(a).also { it.text = s; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); it.setTextColor(col); it.gravity = Gravity.CENTER; Fonts.fit(it) }
        box.removeAllViews()
        val j = try { JSONObject(text) } catch (_: Exception) { null }
        if (j == null) { box.addView(t("کەشوهەوا نییە", 14f), LinearLayout.LayoutParams(-1, -1)); return }
        val now = j.optJSONObject("current")?.optDouble("temperature_2m")?.let { Math.round(it).toString() + "°" } ?: "—"
        val city = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("city", "") ?: ""
        top.text = now
        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        head.addView(ImageView(a).also { it.setImageDrawable(HomeIcon("sun", Color.parseColor("#FFD400"))) }, LinearLayout.LayoutParams((40 * dp).toInt(), (40 * dp).toInt()))
        head.addView(t(now, 32f).also { it.typeface = Typeface.DEFAULT_BOLD }, LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = (10 * dp).toInt() })
        head.addView(t(city, 14f, 0xDDFFFFFF.toInt()), LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = (12 * dp).toInt() })
        box.addView(head)
        val d = j.optJSONObject("daily")
        val hi = d?.optJSONArray("temperature_2m_max")
        val lo = d?.optJSONArray("temperature_2m_min")
        val row = LinearLayout(a)
        val today = java.util.Calendar.getInstance().get(java.util.Calendar.DAY_OF_WEEK) - 1
        for (i in 1..4) {
            val c = LinearLayout(a)
            c.orientation = LinearLayout.VERTICAL
            c.gravity = Gravity.CENTER
            c.background = GradientDrawable().also { it.setColor(0x14FFFFFF); it.cornerRadius = 8 * dp }
            c.addView(t(days[(today + i) % 7], 11f))
            c.addView(t((hi?.optDouble(i)?.let { Math.round(it).toString() } ?: "—") + "°", 14f).also { it.typeface = Typeface.DEFAULT_BOLD })
            c.addView(t((lo?.optDouble(i)?.let { Math.round(it).toString() } ?: "—") + "°", 11f, 0xAAFFFFFF.toInt()))
            row.addView(c, LinearLayout.LayoutParams(0, (78 * dp).toInt(), 1f).also { if (i > 1) it.leftMargin = (6 * dp).toInt() })
        }
        box.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = (12 * dp).toInt() })
    }
}
