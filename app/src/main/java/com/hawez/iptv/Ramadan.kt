package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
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
import java.util.Calendar
import java.util.Locale

// The Hijri date, worked out on the TV (the tabular Islamic calendar). It can differ from the moon sighting by a
// day, so a day or two earlier or later is chosen in «ئاگادارکردنەوەی بانگ» (PrayerAlert.kt): pref hijri_shift.
object Hijri {
    val MONTHS = listOf("موحەڕەم", "سەفەر", "ڕەبیعی یەکەم", "ڕەبیعی دووەم", "جەمادی یەکەم", "جەمادی دووەم",
        "ڕەجەب", "شەعبان", "ڕەمەزان", "شەوال", "زولقیعدە", "زولحیججە")

    fun shift(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getInt("hijri_shift", 0)

    // Year, month (1–12) and day of a day of the Gregorian calendar.
    fun of(c: Context, day: Calendar = Calendar.getInstance()): Triple<Int, Int, Int> {
        val d = day.clone() as Calendar
        d.add(Calendar.DAY_OF_MONTH, shift(c))
        var y = d.get(Calendar.YEAR); var m = d.get(Calendar.MONTH) + 1
        val dd = d.get(Calendar.DAY_OF_MONTH)
        if (m <= 2) { y -= 1; m += 12 }
        val a = y / 100
        val b = 2 - a + a / 4
        val jd = (365.25 * (y + 4716)).toLong() + (30.6001 * (m + 1)).toLong() + dd + b - 1524
        var l = jd - 1948440 + 10632
        val n = (l - 1) / 10631
        l = l - 10631 * n + 354
        val j = ((10985 - l) / 5316) * ((50 * l) / 17719) + (l / 5670) * ((43 * l) / 15238)
        l = l - ((30 - j) / 15) * ((17719 * j) / 50) - (j / 16) * ((15238 * j) / 43) + 29
        val mo = (24 * l) / 709
        val da = l - (709 * mo) / 24
        val ye = 30 * n + j - 30
        return Triple(ye.toInt(), mo.toInt(), da.toInt())
    }

    fun text(c: Context, day: Calendar = Calendar.getInstance()): String {
        val (y, m, d) = of(c, day)
        return "${kd(d)}ی ${MONTHS[(m - 1).coerceIn(0, 11)]} ${kd(y)}"
    }

    fun kd(n: Int) = n.toString().map { if (it in '0'..'9') '٠' + (it - '0') else it }.joinToString("")
}

// Ramadan (sample P2): in the month of Ramadan, the time left to the iftar (maghrib) by day and to the suhoor's end
// (imsak, ten minutes before fajr) by night. Shown on the home screen's prayer page (HomeSky.kt), in a window of
// its own, and as a reminder before the iftar (PrayerAlert.kt). Turned off with pref ramadan_on.
object Ramadan {
    const val IMSAK = 10
    private val Y = Color.parseColor("#FFD400")

    fun on(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getBoolean("ramadan_on", true) && Hijri.of(c).second == 9

    private fun midnight(now: Long, add: Int) = Calendar.getInstance().also {
        it.timeInMillis = now; it.add(Calendar.DAY_OF_MONTH, add)
        it.set(Calendar.HOUR_OF_DAY, 0); it.set(Calendar.MINUTE, 0); it.set(Calendar.SECOND, 0); it.set(Calendar.MILLISECOND, 0)
    }

    // Today's imsak and iftar, in milliseconds.
    fun day(c: Context, now: Long = System.currentTimeMillis(), add: Int = 0): Pair<Long, Long> {
        val d = midnight(now, add)
        val t = Prayer.times(c, d)
        return d.timeInMillis + (t[0] - IMSAK) * 60_000L to d.timeInMillis + t[3] * 60_000L
    }

    // What is counted down now: its name and its time. Null outside Ramadan (unless "always", for the preview).
    fun next(c: Context, now: Long = System.currentTimeMillis(), always: Boolean = false): Pair<String, Long>? {
        if (!always && !on(c)) return null
        val (imsak, iftar) = day(c, now)
        return when {
            now < imsak -> "ماوە بۆ پارشێو" to imsak
            now < iftar -> "ماوە بۆ بەربانگ" to iftar
            else -> "ماوە بۆ پارشێو" to day(c, now, 1).first
        }
    }

    fun left(ms: Long): String { val s = maxOf(0L, ms / 1000); return String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60) }

    // The window of sample P2. Opened from «ئاگادارکردنەوەی بانگ» (at any time, to see it) and from the weather.
    fun show(a: Activity) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
            it.text = s; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); it.setTextColor(col); it.maxLines = 1
            it.gravity = Gravity.CENTER; if (bold) it.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(it)
        }
        fun digits(t: TextView) { t.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD); t.textDirection = View.TEXT_DIRECTION_LTR }

        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val win = LinearLayout(a)
        win.orientation = LinearLayout.VERTICAL
        win.layoutDirection = View.LAYOUT_DIRECTION_RTL
        win.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#122860"), Color.parseColor("#081230"))).also {
            it.cornerRadius = 18 * dp; it.setStroke(px(1f), 0x80FFD400.toInt())
        }
        win.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(px(18f), 0, px(18f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(word("☾ ڕەمەزانی پیرۆز", 17f, Color.WHITE, true))
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(word("${Hijri.text(a)} · ${City.now(a)}", 13f, 0xE6FFFFFF.toInt()))
        win.addView(bar, LinearLayout.LayoutParams(-1, px(46f)))
        win.addView(View(a).also { it.setBackgroundColor(Y) }, LinearLayout.LayoutParams(-1, px(2f)))

        val what = word("", 16f, 0xD9FFFFFF.toInt())
        win.addView(what, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(16f) })
        val big = word("", 64f, Y, true)
        digits(big)
        big.setShadowLayer(24f, 0f, 0f, 0x59FFD400)
        win.addView(big, LinearLayout.LayoutParams(-1, -2))
        // How much of the fast (or of the night) has gone.
        val track = FrameLayout(a)
        track.background = GradientDrawable().also { it.setColor(0x1FFFFFFF); it.cornerRadius = 5 * dp }
        val fill = View(a)
        fill.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Color.parseColor("#F5B800"), Y)).also { it.cornerRadius = 5 * dp }
        track.addView(fill, FrameLayout.LayoutParams(0, -1, Gravity.START))
        win.addView(track, LinearLayout.LayoutParams(-1, px(10f)).also { it.setMargins(px(40f), px(6f), px(40f), px(16f)) })

        val row = LinearLayout(a)
        val t = Prayer.times(a, Calendar.getInstance())
        for ((name, min, gold) in listOf(Triple("پارشێو (ئیمساک)", t[0] - IMSAK, false), Triple("بانگی بەیانی", t[0], false), Triple("بەربانگ (ئێوارە)", t[3], true))) {
            val col = LinearLayout(a)
            col.orientation = LinearLayout.VERTICAL
            col.addView(word(name, 14f, 0xCCFFFFFF.toInt()))
            col.addView(word(Prayer.hm(min), 34f, if (gold) Y else Color.WHITE, true).also { digits(it) })
            row.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        }
        win.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.bottomMargin = px(14f) })
        val note = if (on(a)) "١٠ خولەک پێش بەربانگ ئاگادارت دەکاتەوە · BACK گەڕانەوە"
            else "ئێستا ڕەمەزان نییە: ئەمە پیشاندانە · لە مانگی ڕەمەزاندا خۆی چالاک دەبێت"
        val foot = word(note, 12f, 0xD9FFFFFF.toInt())
        foot.setPadding(0, px(8f), 0, px(8f))
        foot.setBackgroundColor(0x4D000000)
        win.addView(foot, LinearLayout.LayoutParams(-1, -2))

        val outer = FrameLayout(a)
        outer.setBackgroundColor(0x8C000008.toInt())
        val m = a.resources.displayMetrics
        outer.addView(win, FrameLayout.LayoutParams(minOf((m.widthPixels * .8f).toInt(), px(640f)), -2, Gravity.CENTER))
        d.setContentView(outer)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val main = Handler(Looper.getMainLooper())
        val tick = object : Runnable {
            override fun run() {
                if (!d.isShowing) return
                val now = System.currentTimeMillis()
                val (name, at) = next(a, now, true) ?: return
                what.text = name
                big.text = left(at - now)
                // From the start of this stretch (the last imsak or iftar) to its end.
                val (im, ift) = day(a, now)
                val from = when { now < im -> day(a, now, -1).second; now < ift -> im; else -> ift }
                val part = ((now - from).toFloat() / maxOf(1L, at - from)).coerceIn(0f, 1f)
                fill.layoutParams = fill.layoutParams.also { it.width = (track.width * part).toInt() }
                main.postDelayed(this, 1000)
            }
        }
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        win.post(tick)
    }
}
