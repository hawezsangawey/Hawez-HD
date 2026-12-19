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
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// «گۆڕینی شار» (sample W2): the city of the weather and of the prayer times, chosen again at any time after the
// first setup (Setup.kt keeps the same three values: city, city_lat, city_lon). The cities and towns by
// governorate; under them, today's prayer times (their counting is in Settings → کاتی بانگ, SettingsPrayer.kt). Opened from the receiver menu's weather
// (Plugins.kt), Settings → کاتی بانگ (SettingsPrayer.kt) and the launcher's settings (HomeSettings.kt).
object City {
    private val Y = Color.parseColor("#FFD400")
    private val INK = Color.parseColor("#0A1A44")
    // The cities and towns, by governorate: name, latitude, longitude.
    val GROUPS = listOf(
        "هەولێر" to listOf("هەولێر" to (36.19 to 44.01), "سۆران" to (36.65 to 44.55), "کۆیە" to (36.08 to 44.63), "شەقڵاوە" to (36.40 to 44.32),
            "خەبات" to (36.27 to 43.67), "مەخموور" to (35.78 to 43.58), "چۆمان" to (36.64 to 44.89), "ڕەواندز" to (36.61 to 44.52),
            "تەقتەق" to (35.89 to 44.59), "مێرگەسۆر" to (36.84 to 44.31), "بنەسڵاوە" to (36.15 to 44.14)),
        "سلێمانی" to listOf("سلێمانی" to (35.56 to 45.43), "ڕانیە" to (36.25 to 44.88), "چەمچەماڵ" to (35.53 to 44.83), "کەلار" to (34.63 to 45.32),
            "سەیدسادق" to (35.35 to 45.87), "عەربەت" to (35.43 to 45.58), "پێنجوێن" to (35.62 to 45.94), "دوکان" to (35.95 to 44.95),
            "قەڵادزێ" to (36.18 to 45.13), "چوارتا" to (35.72 to 45.58), "ماوەت" to (35.90 to 45.41), "بازیان" to (35.60 to 45.14),
            "سەنگاو" to (35.27 to 45.17), "دەربەندیخان" to (35.11 to 45.69), "کفری" to (34.69 to 44.96)),
        "هەڵەبجە" to listOf("هەڵەبجە" to (35.18 to 45.99), "خورماڵ" to (35.31 to 46.05)),
        "دهۆک" to listOf("دهۆک" to (36.87 to 42.99), "زاخۆ" to (37.14 to 42.68), "ئاکرێ" to (36.74 to 43.89), "ئامێدی" to (37.09 to 43.49),
            "سێمێل" to (36.86 to 42.85), "بەردەڕەش" to (36.50 to 43.59), "شێخان" to (36.69 to 43.35)),
        "کەرکووک و خانەقین" to listOf("کەرکووک" to (35.47 to 44.39), "دووز خورماتوو" to (34.89 to 44.63), "خانەقین" to (34.35 to 45.39)),
        "عێراق" to listOf("مووسڵ" to (36.34 to 43.13), "بەغدا" to (33.31 to 44.37), "بەسرە" to (30.51 to 47.78)))
    val ALL = GROUPS.flatMap { it.second }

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
        for ((gname, list) in GROUPS) {
          body.addView(word(gname, 14f, Y, true).also { it.gravity = Gravity.START }, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(12f) })
          for (k in list.indices step cols) {
            val row = LinearLayout(a)
            for ((i, c) in list.subList(k, minOf(k + cols, list.size)).withIndex()) {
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
        }

        // Today's prayer times here; the way of counting and each prayer's minutes are in Settings → کاتی بانگ.
        body.addView(word("🕌 کاتی بانگ · ڕێکخستنی لە ڕێکخستن ← کاتی بانگ ـە", 14f, Y, true).also { it.gravity = Gravity.START },
            LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(14f) })
        val today = Prayer.times(a, java.util.Calendar.getInstance())
        body.addView(word(Prayer.NAMES.indices.joinToString("   ·   ") { "${Prayer.NAMES[it]} ${Prayer.hm(today[it])}" }, 12f, 0xB3FFFFFF.toInt()),
            LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(8f) })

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
