package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// «گۆڕینی شار» (sample W2): the city of the weather and of the prayer times, chosen again at any time after the
// first setup (Setup.kt keeps the same three values: city, city_lat, city_lon). Under the cities, the way the
// prayer times are counted and a few minutes earlier or later. Opened from the receiver menu's weather
// (Plugins.kt), Settings → ڕووکار (SettingsScreen.kt) and the launcher's settings (HomeSettings.kt).
object City {
    private val Y = Color.parseColor("#FFD400")
    private val INK = Color.parseColor("#0A1A44")
    val ALL = listOf(
        "هەولێر" to (36.19 to 44.01), "سلێمانی" to (35.56 to 45.43), "دهۆک" to (36.87 to 42.99), "کەرکووک" to (35.47 to 44.39),
        "هەڵەبجە" to (35.18 to 45.99), "زاخۆ" to (37.14 to 42.68), "ڕانیە" to (36.25 to 44.88), "سۆران" to (36.65 to 44.55),
        "کۆیە" to (36.08 to 44.63), "چەمچەماڵ" to (35.53 to 44.83), "ئاکرێ" to (36.74 to 43.89), "کەلار" to (34.63 to 45.32),
        "خانەقین" to (34.35 to 45.39), "مووسڵ" to (36.34 to 43.13), "بەغدا" to (33.31 to 44.37), "بەسرە" to (30.51 to 47.78))

    fun now(c: Context) = (c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("city", "") ?: "").ifEmpty { "هەولێر" }

    fun show(a: Activity, done: () -> Unit = {}) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
            it.text = s; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); it.setTextColor(col); it.maxLines = 1
            it.gravity = Gravity.CENTER; if (bold) it.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(it)
        }
        fun round(col: Int, r: Float, edge: Int = 0) = GradientDrawable().also {
            it.setColor(col); it.cornerRadius = r * dp; if (edge != 0) it.setStroke(px(1f), edge)
        }
        fun focusable(v: View, words: List<TextView>, normal: GradientDrawable) {
            val s = StateListDrawable()
            s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Y, Color.parseColor("#F5B800"))).also { it.cornerRadius = 12 * dp; it.setStroke(px(2f), Color.WHITE) })
            s.addState(intArrayOf(), normal)
            v.background = s
            v.isFocusable = true
            v.isClickable = true
            val cols = words.map { it.currentTextColor }
            v.setOnFocusChangeListener { _, has -> words.forEachIndexed { i, t -> t.setTextColor(if (has) INK else cols[i]) } }
        }

        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val win = LinearLayout(a)
        win.orientation = LinearLayout.VERTICAL
        win.layoutDirection = View.LAYOUT_DIRECTION_RTL
        win.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#122860"), Color.parseColor("#081230"))).also {
            it.cornerRadius = 16 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        win.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(px(18f), 0, px(18f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(word("📍 گۆڕینی شار", 17f, Color.WHITE, true))
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(word("CITY · کەشوهەوا و کاتی بانگ", 12f, 0xCCFFFFFF.toInt()))
        win.addView(bar, LinearLayout.LayoutParams(-1, px(46f)))
        win.addView(View(a).also { it.setBackgroundColor(Y) }, LinearLayout.LayoutParams(-1, px(2f)))
        val body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(px(16f), px(12f), px(16f), px(12f))
        val sc = ScrollView(a)
        sc.isVerticalScrollBarEnabled = false
        sc.addView(body)
        win.addView(sc, LinearLayout.LayoutParams(-1, 0, 1f))

        val cur = now(a)
        body.addView(word("شاری ئێستا: $cur · شارێکی تر هەڵبژێرە، کەشوهەوا و کاتی بانگ یەکسەر دەگۆڕێن.", 13f, 0xD9FFFFFF.toInt()).also {
            it.gravity = Gravity.START; it.maxLines = 2 })
        var first: View? = null
        val cols = 4
        for (k in ALL.indices step cols) {
            val row = LinearLayout(a)
            for ((i, c) in ALL.subList(k, minOf(k + cols, ALL.size)).withIndex()) {
                val (name, ll) = c
                val on = name == cur
                val t = word((if (on) "✓ " else "") + name, 15f, Color.WHITE, true)
                focusable(t, listOf(t), if (on) round(0x33FFD400, 12f, Y) else round(0x10FFFFFF, 12f, 0x4078AAFF))
                t.setOnClickListener {
                    p.edit().putString("city", name).putFloat("city_lat", ll.first.toFloat()).putFloat("city_lon", ll.second.toFloat())
                        .remove("home_wx").remove("home_wx_at").apply()
                    Toastish.say(a, "📍 $name")
                    d.dismiss()
                }
                if (on || first == null) first = t
                row.addView(t, LinearLayout.LayoutParams(0, px(44f), 1f).also { if (i > 0) it.marginStart = px(8f) })
            }
            body.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(8f) })
        }

        // The prayer times: the way of counting and minutes earlier or later; ◀ ▶ change them.
        fun stepper(label: String, value: () -> String, step: (Int) -> Unit) {
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(px(14f), 0, px(14f), 0)
            val n = word(label, 14f)
            val v = word(value(), 14f, Y, true)
            r.addView(n)
            r.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
            r.addView(v)
            focusable(r, listOf(n, v), round(0x10FFFFFF, 12f, 0x4078AAFF))
            r.setOnKeyListener { _, k, e ->
                if (e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                when (k) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { step(1); v.text = value(); true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { step(-1); v.text = value(); true }
                    else -> false
                }
            }
            r.setOnClickListener { step(1); v.text = value() }
            body.addView(r, LinearLayout.LayoutParams(-1, px(42f)).also { it.topMargin = px(8f) })
        }
        body.addView(word("🕌 کاتی بانگ", 14f, Y, true).also { it.gravity = Gravity.START },
            LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(14f) })
        stepper("ڕێگەی ژماردن", { "◀ ${Prayer.way(a).name} ▶" }) { by ->
            val i = Prayer.WAYS.indexOf(Prayer.way(a))
            p.edit().putString("prayer_way", Prayer.WAYS[((i + by) % Prayer.WAYS.size + Prayer.WAYS.size) % Prayer.WAYS.size].key).apply()
        }
        stepper("پێش یان دوا خستن", { Prayer.shift(a).let { "◀ ${if (it > 0) "+" else ""}$it خولەک ▶" } }) { by ->
            p.edit().putInt("prayer_shift", (Prayer.shift(a) + by).coerceIn(-15, 15)).apply()
        }
        val today = Prayer.times(a, java.util.Calendar.getInstance())
        body.addView(word(Prayer.NAMES.indices.joinToString("   ·   ") { "${Prayer.NAMES[it]} ${Prayer.hm(today[it])}" }, 12f, 0xB3FFFFFF.toInt()),
            LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(8f) })

        // The prayer alerts and Ramadan (PrayerAlert.kt), opened from here.
        val more = LinearLayout(a)
        more.gravity = Gravity.CENTER
        val mw = word("🔔 ئاگادارکردنەوەی بانگ و ڕەمەزان  ›", 14f, Color.WHITE, true)
        more.addView(mw)
        focusable(more, listOf(mw), round(0x10FFFFFF, 12f, 0x4078AAFF))
        more.setOnClickListener { d.setOnDismissListener(null); d.dismiss(); PrayerAlert.settings(a, done) }
        body.addView(more, LinearLayout.LayoutParams(-1, px(42f)).also { it.topMargin = px(10f) })

        val foot = word("▲ ▼ ◀ ▶ هەڵبژاردن   ·   OK دانان   ·   BACK گەڕانەوە", 12f, 0xB3FFFFFF.toInt())
        foot.setPadding(0, px(7f), 0, px(7f))
        foot.setBackgroundColor(0x59000000)
        win.addView(foot, LinearLayout.LayoutParams(-1, -2))

        val outer = FrameLayout(a)
        outer.setBackgroundColor(0x8C000008.toInt())
        val m = a.resources.displayMetrics
        outer.addView(win, FrameLayout.LayoutParams(minOf((m.widthPixels * .8f).toInt(), px(760f)), (m.heightPixels * .86f).toInt(), Gravity.CENTER))
        d.setContentView(outer)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        // Closing it, after a city or the prayer counting changed, lets the window behind draw again.
        d.setOnDismissListener { done() }
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        first?.requestFocus()
    }
}
