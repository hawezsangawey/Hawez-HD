package com.hawez.iptv

import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import java.util.Calendar

// «ڕۆژمێری کوردی» (sample "plugins-3-calendar"): a month of the Kurdish calendar with the days of the other two in it, today
// in three calendars, the days left until Newroz and the next occasions. All of it is worked out on the TV.
// The Kurdish year begins with spring, as the Persian one, and counts 700 more than the year Newroz falls in.
object PlugDate {
    val MONTHS = listOf("خاکەلێوە", "گوڵان", "جۆزەردان", "پووشپەڕ", "گەلاوێژ", "خەرمانان", "ڕەزبەر", "گەڵاڕێزان", "سەرماوەز", "بەفرانبار", "ڕێبەندان", "ڕەشەمە")
    private val WEST = listOf("کانوونی دووەم", "شوبات", "ئازار", "نیسان", "ئایار", "حوزەیران", "تەمموز", "ئاب", "ئەیلوول", "تشرینی یەکەم", "تشرینی دووەم", "کانوونی یەکەم")
    // From Saturday, the first day of the week here.
    private val WEEK = listOf("شەممە", "یەکشەممە", "دووشەممە", "سێشەممە", "چوارشەممە", "پێنجشەممە", "هەینی")

    // The occasions by the Western calendar (month, day), and by the Hijri one.
    private val DAYS = mapOf((1 to 1) to "سەری ساڵی زایینی", (1 to 22) to "یادی کۆماری کوردستان", (3 to 5) to "ڕاپەڕین", (3 to 8) to "ڕۆژی جیهانیی ژنان",
        (3 to 16) to "یادی هەڵەبجە", (3 to 21) to "نەورۆز", (4 to 14) to "یادی ئەنفال", (4 to 22) to "ڕۆژنامەگەریی کوردی", (5 to 1) to "ڕۆژی کرێکاران",
        (12 to 17) to "ڕۆژی ئاڵای کوردستان")
    private val HOLY = mapOf((1 to 1) to "سەری ساڵی کۆچی", (1 to 10) to "عاشورا", (3 to 12) to "مەولوود", (7 to 27) to "ئیسرا و میعراج", (9 to 1) to "یەکەمی ڕەمەزان",
        (10 to 1) to "جەژنی ڕەمەزان", (12 to 10) to "جەژنی قوربان")

    private fun day(y: Int, m: Int, d: Int): Calendar = Calendar.getInstance().also { it.clear(); it.set(y, m - 1, d, 12, 0) }
    private fun after(c: Calendar, n: Int): Calendar = (c.clone() as Calendar).also { it.add(Calendar.DAY_OF_MONTH, n) }
    private fun gap(a: Calendar, b: Calendar) = Math.round((b.timeInMillis - a.timeInMillis) / 86_400_000.0).toInt()

    // The day of March on which the year begins in "gy" (the well-known reckoning of the jalaali calendar's leap years).
    fun spring(gy: Int): Int {
        val breaks = intArrayOf(-61, 9, 38, 199, 426, 686, 756, 818, 1111, 1181, 1210, 1635, 2060, 2097, 2192, 2262, 2324, 2394, 2456, 3178)
        val jy = gy - 621
        var leap = -14
        var jp = breaks[0]
        var jump = 0
        for (i in 1 until breaks.size) {
            jump = breaks[i] - jp
            if (jy < breaks[i]) break
            leap += jump / 33 * 8 + jump % 33 / 4
            jp = breaks[i]
        }
        val n = jy - jp
        leap += n / 33 * 8 + (n % 33 + 3) / 4
        if (jump % 33 == 4 && jump - n == 4) leap++
        return 20 + leap - (gy / 4 - (gy / 100 + 1) * 3 / 4 - 150)
    }

    // The Kurdish year, month (1–12) and day of a day.
    fun of(c: Calendar): Triple<Int, Int, Int> {
        val d = day(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
        var y = d.get(Calendar.YEAR)
        var n = gap(day(y, 3, spring(y)), d)
        if (n < 0) { y--; n = gap(day(y, 3, spring(y)), d) }
        return if (n < 186) Triple(y + 700, n / 31 + 1, n % 31 + 1) else Triple(y + 700, (n - 186) / 30 + 7, (n - 186) % 30 + 1)
    }

    private fun first(ky: Int, m: Int) = after(day(ky - 700, 3, spring(ky - 700)), if (m <= 6) (m - 1) * 31 else 186 + (m - 7) * 30)
    private fun long(ky: Int, m: Int) = if (m < 12) gap(first(ky, m), first(ky, m + 1)) else gap(first(ky, 12), first(ky + 1, 1))

    fun short(): String = of(Calendar.getInstance()).let { "${Hijri.kd(it.third)}ی ${MONTHS[it.second - 1]}" }

    private fun event(a: Activity, c: Calendar): String? {
        DAYS[(c.get(Calendar.MONTH) + 1) to c.get(Calendar.DAY_OF_MONTH)]?.let { return it }
        return Hijri.of(a, c).let { HOLY[it.second to it.third] }
    }

    fun show(a: Activity) {
        val w = RxWin(a, "ڕۆژمێری کوردی", "Calendar", .94f, listOf(RxWin.NONE to "◀ ▶ مانگ", RxWin.NONE to "▲ ▼ ساڵ", RxWin.BLUE to "ئەمڕۆ", RxWin.NONE to "BACK گەڕانەوە"))
        val today = Calendar.getInstance().let { day(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)) }
        val now = of(today)
        var y = now.first
        var m = now.second
        val wide = a.resources.displayMetrics.let { it.widthPixels / it.density } >= 600
        val row = LinearLayout(a)
        row.orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        val month = LinearLayout(a)
        month.orientation = LinearLayout.VERTICAL
        val side = LinearLayout(a)
        side.orientation = LinearLayout.VERTICAL
        row.addView(month, if (wide) LinearLayout.LayoutParams(0, -2, 1f) else LinearLayout.LayoutParams(-1, -2))
        row.addView(side, (if (wide) LinearLayout.LayoutParams(w.px(206f), -2) else LinearLayout.LayoutParams(-1, -2)).also { if (wide) it.marginStart = w.px(14f) else it.topMargin = w.px(12f) })
        w.body.addView(row, LinearLayout.LayoutParams(-1, -2))
        fun mid(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = w.word(s, sp, col, bold).also { it.gravity = Gravity.CENTER }

        lateinit var draw: () -> Unit
        fun go(d: Int) {
            val n = y * 12 + (m - 1) + d
            // Within the years the reckoning is sure of.
            if (n / 12 !in 2600..2850) return
            y = n / 12; m = n % 12 + 1
            draw()
        }
        draw = {
            month.removeAllViews()
            val start = first(y, m)
            val len = long(y, m)
            val end = after(start, len - 1)
            val head = w.line()
            for ((s, d) in listOf("▶" to -1, "" to 0, "◀" to 1)) {
                val t = if (d == 0) w.word("${MONTHS[m - 1]}ی ${Hijri.kd(y)}", 19f, Color.WHITE, true) else w.word(s, 16f, RxWin.YELLOW)
                t.setPadding(w.px(8f), w.px(2f), w.px(8f), w.px(2f))
                if (d != 0) t.setOnClickListener { go(d) }
                t.isFocusable = false
                head.addView(t)
            }
            head.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
            head.addView(w.word(WEST[start.get(Calendar.MONTH)] + " – " + WEST[end.get(Calendar.MONTH)] + " " + Hijri.kd(end.get(Calendar.YEAR)), 12.5f, 0xFFB9C0DA.toInt()))
            month.addView(head)
            val names = w.line()
            for (n in WEEK) names.addView(mid(n, 11.5f, 0xFFB9C0DA.toInt()), LinearLayout.LayoutParams(0, -2, 1f))
            month.addView(names, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = w.px(6f) })
            // Saturday stands first: Calendar counts it as 7.
            val lead = start.get(Calendar.DAY_OF_WEEK) % 7
            for (r in 0 until (lead + len + 6) / 7) {
                val line = LinearLayout(a)
                for (k in 0 until 7) {
                    val n = r * 7 + k - lead + 1
                    val lp = LinearLayout.LayoutParams(0, w.px(39f), 1f).also { it.setMargins(w.px(2f), w.px(2f), w.px(2f), w.px(2f)) }
                    if (n !in 1..len) { line.addView(View(a), lp); continue }
                    val c = after(start, n - 1)
                    val is0 = gap(c, today) == 0
                    val ev = event(a, c) != null
                    val cell = w.line()
                    cell.gravity = Gravity.CENTER
                    cell.background = if (is0) w.box(RxWin.YELLOW, 8f, Color.WHITE) else if (ev) w.box(0x33FF5C7A, 8f, 0xB3FF5C7A.toInt()) else w.box(0x12FFFFFF, 8f, 0x3378AAFF)
                    cell.addView(mid(Hijri.kd(n), 17f, if (is0) RxWin.INK else Color.WHITE, true))
                    cell.addView(mid("${c.get(Calendar.DAY_OF_MONTH)}/${c.get(Calendar.MONTH) + 1}", 9.5f, if (is0) RxWin.INK else 0xA6FFFFFF.toInt()).also { it.textDirection = View.TEXT_DIRECTION_LTR },
                        LinearLayout.LayoutParams(-2, -2).also { it.marginStart = w.px(5f) })
                    line.addView(cell, lp)
                }
                month.addView(line)
            }
        }
        // Today in the three calendars, Newroz, and what comes next.
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(w.px(10f), w.px(8f), w.px(10f), w.px(8f))
        box.background = w.box(0x12FFFFFF, 12f, 0x4078AAFF)
        box.addView(mid(WEEK[today.get(Calendar.DAY_OF_WEEK) % 7], 14f, 0xFFB9C0DA.toInt()))
        box.addView(mid(Hijri.kd(now.third), 36f, RxWin.YELLOW, true))
        box.addView(mid("${MONTHS[now.second - 1]}ی ${Hijri.kd(now.first)}", 17f, Color.WHITE, true))
        box.addView(mid("${Hijri.kd(today.get(Calendar.DAY_OF_MONTH))}ی ${WEST[today.get(Calendar.MONTH)]}ی ${Hijri.kd(today.get(Calendar.YEAR))}", 12f, 0xFFB9C0DA.toInt()))
        box.addView(mid(Hijri.text(a, today), 12f, 0xFFB9C0DA.toInt()))
        side.addView(box, LinearLayout.LayoutParams(-1, -2))
        val nz = day(today.get(Calendar.YEAR), 3, 21).let { if (gap(today, it) < 0) day(today.get(Calendar.YEAR) + 1, 3, 21) else it }
        val left = gap(today, nz)
        side.addView(mid(if (left == 0) "نەورۆزتان پیرۆز بێت" else "${Hijri.kd(left)} ڕۆژ ماوە بۆ نەورۆز", 15f, RxWin.INK, true).also {
            it.background = w.box(RxWin.YELLOW, 10f); it.setPadding(0, w.px(7f), 0, w.px(7f)) }, LinearLayout.LayoutParams(-1, -2).also { it.setMargins(0, w.px(8f), 0, w.px(2f)) })
        var found = 0
        for (n in 0..200) {
            if (found == 3) break
            val e = event(a, after(today, n)) ?: continue
            found++
            val r = w.line()
            r.setPadding(w.px(10f), w.px(6f), w.px(10f), w.px(6f))
            r.background = w.box(0x12FFFFFF, 9f, 0x3378AAFF)
            r.addView(w.word(e, 12.5f), LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(w.word(if (n == 0) "ئەمڕۆ" else if (n == 1) "سبەی" else "${Hijri.kd(n)} ڕۆژ", 12.5f, RxWin.YELLOW, true))
            side.addView(r, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = w.px(5f) })
        }
        fun back() { y = now.first; m = now.second; draw() }
        w.press = { back() }
        w.d.setOnKeyListener { _, k, e ->
            // Read from the right: left is the month after.
            val d = when (k) { KeyEvent.KEYCODE_DPAD_LEFT -> 1; KeyEvent.KEYCODE_DPAD_RIGHT -> -1; KeyEvent.KEYCODE_DPAD_UP -> 12; KeyEvent.KEYCODE_DPAD_DOWN -> -12; else -> 0 }
            if (d != 0) { if (e.action == KeyEvent.ACTION_DOWN) go(d); true }
            else if (k == KeyEvent.KEYCODE_PROG_BLUE || k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER) { if (e.action == KeyEvent.ACTION_DOWN) back(); true }
            else false
        }
        draw()
        w.show()
    }
}
