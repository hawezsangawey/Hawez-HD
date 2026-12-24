package com.hawez.iptv

import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.KeyEvent
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.drawable.GradientDrawable
import java.util.Locale

// «گەڕانی کەناڵ» (Channel Search, sample 3): when the list is asked for again from Tools, a window as a receiver's
// scan: the channels of the new list go by with their numbers, the TV and the radio ones are counted, and at the end how
// many are new and how many are gone since the list before. The list itself comes as it always did (Loading.kt
// tells when it is here, or that it did not come); red or BACK closes the window at any time.
object ChannelSearch {
    private const val ROWS = 8
    private var open: Scan? = null

    fun show(a: MainActivity, start: () -> Unit) {
        open?.w?.d?.dismiss()
        Scan(a).show()
        start()
    }

    // The new list is here.
    fun found(a: MainActivity) { open?.takeIf { it.a === a }?.run(a.master) }

    fun failed() { open?.fail() }

    private class Scan(val a: MainActivity) {
        val w = RxWin(a, "🔍 گەڕانی کەناڵ", "Channel Search", .74f, listOf(RxWin.RED to "وەستان"))
        private val h = Handler(Looper.getMainLooper())
        private val before = a.master.map { it.name }.toSet()
        private val names = LinearLayout(a)
        private val tv = w.word("0", 32f, RxWin.YELLOW, true)
        private val radio = w.word("0", 32f, 0xFF7CC0FF.toInt(), true)
        private val news = w.word("", 14f, 0xFF7CFFB2.toInt())
        private val gone = w.word("", 14f, 0xFFB9C7EA.toInt())
        private val state = w.word("لیستی کەناڵەکان نوێ دەکرێتەوە…", 15f)
        private val pct = w.word("0%", 15f, bold = true)
        private val fill = View(a)
        private val track = FrameLayout(a)

        private fun count(n: TextView, s: String): View {
            val b = LinearLayout(a)
            b.orientation = LinearLayout.VERTICAL
            b.gravity = Gravity.CENTER
            b.background = w.box(0x1AFFFFFF, 12f)
            n.gravity = Gravity.CENTER
            b.addView(n)
            b.addView(w.word(s, 13f).also { it.gravity = Gravity.CENTER })
            return b
        }

        fun show() {
            open = this
            val row = w.line()
            row.gravity = Gravity.TOP
            names.orientation = LinearLayout.VERTICAL
            names.background = w.box(0x59000000, 12f)
            names.setPadding(w.px(14f), w.px(8f), w.px(14f), w.px(8f))
            row.addView(names, LinearLayout.LayoutParams(0, w.px(ROWS * 24f + 16f), 1.6f))
            val side = LinearLayout(a)
            side.orientation = LinearLayout.VERTICAL
            val two = w.line()
            two.addView(count(tv, "TV"), LinearLayout.LayoutParams(0, w.px(84f), 1f))
            two.addView(count(radio, "Radio"), LinearLayout.LayoutParams(0, w.px(84f), 1f).also { it.marginStart = w.px(10f) })
            side.addView(w.word("دۆزرایەوە", 14f))
            side.addView(two, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = w.px(8f) })
            side.addView(news, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = w.px(14f) })
            side.addView(gone, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = w.px(4f) })
            row.addView(side, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = w.px(18f) })
            w.body.addView(row)
            val low = w.line()
            low.addView(state, LinearLayout.LayoutParams(0, -2, 1f))
            pct.textDirection = View.TEXT_DIRECTION_LTR
            low.addView(pct)
            w.body.addView(low, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = w.px(14f) })
            track.background = w.box(0x26FFFFFF, 7f)
            fill.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFF173A9A.toInt(), 0xFF5AA2FF.toInt())).also { it.cornerRadius = w.px(7f).toFloat() }
            track.addView(fill, FrameLayout.LayoutParams(0, -1, Gravity.START))
            w.body.addView(track, LinearLayout.LayoutParams(-1, w.px(14f)).also { it.topMargin = w.px(6f) })
            w.press = { w.d.dismiss() }
            w.d.setOnKeyListener { _, k, e -> if (k == KeyEvent.KEYCODE_PROG_RED) { if (e.action == KeyEvent.ACTION_DOWN) w.d.dismiss(); true } else false }
            w.d.setOnDismissListener { h.removeCallbacksAndMessages(null); if (open === this) open = null }
            w.show()
        }

        private fun part(p: Int) {
            pct.text = "$p%"
            fill.layoutParams = fill.layoutParams.also { it.width = track.width * p / 100 }
        }

        // The channels go by in about three seconds, however many they are.
        fun run(list: List<Channel>) {
            h.removeCallbacksAndMessages(null)
            if (list.isEmpty()) { fail(); return }
            val steps = 60
            var at = 0
            val step = object : Runnable {
                override fun run() {
                    at++
                    val n = maxOf(1, list.size * at / steps)
                    val part = list.subList(0, n)
                    names.removeAllViews()
                    for (i in maxOf(0, n - ROWS) until n) {
                        val c = list[i]
                        val t = w.word((if (isRadio(c)) "📻 " else "") + String.format(Locale.US, "%03d", i + 1) + "   " + c.name, 14f, if (i == n - 1) RxWin.YELLOW else 0xE6FFFFFF.toInt())
                        t.maxLines = 1
                        names.addView(t, LinearLayout.LayoutParams(-1, w.px(24f)))
                    }
                    val r = part.count { isRadio(it) }
                    radio.text = r.toString()
                    tv.text = (n - r).toString()
                    part(at * 100 / steps)
                    if (at < steps) h.postDelayed(this, 50) else end(list)
                }
            }
            step.run()
        }

        private fun end(list: List<Channel>) {
            val now = list.map { it.name }.toSet()
            val more = now.count { it !in before }
            val less = before.count { it !in now }
            news.text = if (before.isEmpty()) "" else "🆕 کەناڵی نوێ: $more"
            gone.text = if (less == 0) "" else "لابراوە: $less"
            state.text = "✓ تەواو بوو: ${list.size} کەناڵ"
            for (t in listOf(news, gone, state)) Fonts.fit(t)
        }

        fun fail() {
            h.removeCallbacksAndMessages(null)
            state.text = "لیستەکە نەهات، ئینتەرنێت بپشکنە"
            state.setTextColor(0xFFFF8A8A.toInt())
            Fonts.fit(state)
        }
    }
}
