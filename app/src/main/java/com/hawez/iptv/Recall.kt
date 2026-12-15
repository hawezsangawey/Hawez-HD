package com.hawez.iptv

import android.app.Dialog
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Two windows of a satellite receiver, over the picture (Remote.kt opens them):
// «دوایین کەناڵەکان» (RECALL, 0 held): the last ten channels watched, newest first; OK opens one.
// The long info bar (INFO twice): the channel, the programme on now with its time and how far it is,
// then what comes next and after, and what the picture and sound are.
object Recall {
    private val yellow = Color.parseColor("#FFD400")
    private val ink = Color.parseColor("#0A1A44")

    private fun text(a: MainActivity, s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(col)
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        it.maxLines = 2
        Fonts.fit(it)
    }

    // A navy window with a blue title bar and a yellow line, in a see-through dialog; returns the dialog and body.
    private fun window(a: MainActivity, title: String, small: String, width: Float, at: Int): Pair<Dialog, LinearLayout> {
        val dp = a.resources.displayMetrics.density
        val w = LinearLayout(a)
        w.orientation = LinearLayout.VERTICAL
        w.layoutDirection = View.LAYOUT_DIRECTION_RTL
        w.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF70E1E48.toInt(), 0xFA060E26.toInt())).also {
            it.cornerRadius = 16 * dp; it.setStroke((1 * dp).toInt(), 0x5978AAFF)
        }
        w.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding((14 * dp).toInt(), 0, (14 * dp).toInt(), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(text(a, title, 16f))
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(text(a, small, 12f, 0xD9FFFFFF.toInt()).also { it.textDirection = View.TEXT_DIRECTION_LTR })
        w.addView(bar, LinearLayout.LayoutParams(-1, (40 * dp).toInt()))
        w.addView(View(a).also { it.setBackgroundColor(yellow) }, LinearLayout.LayoutParams(-1, (2 * dp).toInt()))
        val b = LinearLayout(a)
        b.orientation = LinearLayout.VERTICAL
        b.setPadding((12 * dp).toInt(), (8 * dp).toInt(), (12 * dp).toInt(), (8 * dp).toInt())
        w.addView(b, LinearLayout.LayoutParams(-1, -2))
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val outer = FrameLayout(a)
        val m = (24 * dp).toInt()
        outer.addView(w, FrameLayout.LayoutParams((width * dp).toInt().coerceAtMost(a.resources.displayMetrics.widthPixels - 2 * m), -2, at).also {
            it.setMargins(m, m, m, m)
        })
        d.setContentView(outer)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setDimAmount(0f)
        return d to b
    }

    private fun open(d: Dialog) {
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    // RECALL: the last channels watched.
    fun show(a: MainActivity) {
        val dp = a.resources.displayMetrics.density
        val urls = Lists.recent(a)
        val chans = urls.mapNotNull { u -> a.master.firstOrNull { it.url == u } }.take(10)
        if (chans.isEmpty()) { a.say("هێشتا هیچ کەناڵێک سەیر نەکراوە"); return }
        val (d, b) = window(a, "🕘 دوایین کەناڵەکان", "Recall · ${chans.size}", 400f, Gravity.START or Gravity.CENTER_VERTICAL)
        var first: View? = null
        for ((i, c) in chans.withIndex()) {
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding((12 * dp).toInt(), 0, (12 * dp).toInt(), 0)
            val n = a.shown.indexOfFirst { it.url == c.url }.let { if (it < 0) a.master.indexOf(c) else it }
            val num = text(a, String.format(Locale.US, "%03d", n + 1), 14f, yellow, true)
            num.textDirection = View.TEXT_DIRECTION_LTR
            r.addView(num, LinearLayout.LayoutParams((40 * dp).toInt(), -2))
            val logo = ImageView(a)
            logo.scaleType = ImageView.ScaleType.FIT_CENTER
            logo.background = GradientDrawable().also { it.setColor(0x1FFFFFFF); it.cornerRadius = 5 * dp }
            if (c.logo.isNotEmpty()) logo.load(c.logo)
            r.addView(logo, LinearLayout.LayoutParams((40 * dp).toInt(), (24 * dp).toInt()).also { it.marginStart = (6 * dp).toInt() })
            val name = text(a, c.name, 15f)
            name.maxLines = 1
            r.addView(name, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = (10 * dp).toInt() })
            val when_ = text(a, if (i == 0) "ئێستا" else "#${i + 1}", 12f, 0xCCFFFFFF.toInt())
            r.addView(when_)
            val s = StateListDrawable()
            s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(yellow, Color.parseColor("#F5B800"))).also { it.cornerRadius = 10 * dp })
            s.addState(intArrayOf(), GradientDrawable().also { it.setColor(0x0DFFFFFF); it.cornerRadius = 10 * dp })
            r.background = s
            r.isFocusable = true
            r.isClickable = true
            r.setOnFocusChangeListener { _, has ->
                val col = if (has) ink else Color.WHITE
                name.setTextColor(col); when_.setTextColor(if (has) ink else 0xCCFFFFFF.toInt()); num.setTextColor(if (has) ink else yellow)
            }
            r.setOnClickListener { d.dismiss(); a.playFound(c) }
            b.addView(r, LinearLayout.LayoutParams(-1, (38 * dp).toInt()).also { it.topMargin = (3 * dp).toInt() })
            if (i == 1 || (first == null && chans.size == 1)) first = r
        }
        b.addView(text(a, "OK کردنەوە  ·  BACK دەرچوون", 12f, 0xB3FFFFFF.toInt()).also { it.gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).also { it.topMargin = (6 * dp).toInt() })
        open(d)
        (first ?: b.getChildAt(0))?.requestFocus()
    }

    // INFO twice: the long info bar at the bottom.
    fun info(a: MainActivity) {
        val c = a.onAir() ?: return
        val dp = a.resources.displayMetrics.density
        val n = a.shown.indexOfFirst { it.url == c.url }
        val clock = SimpleDateFormat("HH:mm", Locale.US)
        val (d, b) = window(a, (if (n >= 0) String.format(Locale.US, "%03d  ", n + 1) else "") + c.name,
            clock.format(Date()), 900f, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        val now = System.currentTimeMillis()
        val all = Epg.all(c).filter { it.stop > now }.take(3)
        val row = LinearLayout(a)
        val left = LinearLayout(a)
        left.orientation = LinearLayout.VERTICAL
        val p = all.firstOrNull { it.start <= now }
        if (p != null) {
            // The time, and the programme's kind in its colour when the guide tells it (Genre.kt).
            val when_ = LinearLayout(a)
            when_.gravity = Gravity.CENTER_VERTICAL
            when_.addView(text(a, "ئێستا · " + clock.format(Date(p.start)) + " – " + clock.format(Date(p.stop)), 13f, yellow))
            Genre.chip(a, p)?.let { when_.addView(it, LinearLayout.LayoutParams(-2, -2).also { l -> l.marginStart = (8 * dp).toInt() }) }
            left.addView(when_)
            left.addView(text(a, p.title, 19f, Color.WHITE, true))
            val track = FrameLayout(a)
            track.background = GradientDrawable().also { it.setColor(0x26FFFFFF); it.cornerRadius = 3 * dp }
            val fill = View(a)
            val kind = Genre.of(p)
            fill.background = (if (kind != null) GradientDrawable().also { it.setColor(kind.color) } else GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.parseColor("#FF2E93"), Color.parseColor("#19D3FF")))).also { it.cornerRadius = 3 * dp }
            val part = ((now - p.start).toFloat() / (p.stop - p.start).coerceAtLeast(1)).coerceIn(0f, 1f)
            track.addView(fill, FrameLayout.LayoutParams(0, -1, Gravity.START))
            track.post { fill.layoutParams = fill.layoutParams.also { it.width = (track.width * part).toInt() } }
            left.addView(track, LinearLayout.LayoutParams(-1, (6 * dp).toInt()).also { it.topMargin = (8 * dp).toInt() })
        } else left.addView(text(a, "خشتەی بەرنامە بۆ ئەم کەناڵە نییە", 15f, 0xCCFFFFFF.toInt()))
        val v = a.exo()?.videoFormat
        val facts = listOfNotNull(v?.let { "${it.height}p" }, v?.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US),
            a.exo()?.audioFormat?.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US), c.group.ifEmpty { null })
        left.addView(text(a, facts.joinToString("  ·  "), 12f, 0xB3FFFFFF.toInt()).also { it.textDirection = View.TEXT_DIRECTION_LTR },
            LinearLayout.LayoutParams(-2, -2).also { it.topMargin = (8 * dp).toInt() })
        row.addView(left, LinearLayout.LayoutParams(0, -2, 2f))
        val right = LinearLayout(a)
        right.orientation = LinearLayout.VERTICAL
        right.setPadding((14 * dp).toInt(), 0, 0, 0)
        for ((k, q) in all.filter { it.start > now }.take(2).withIndex()) {
            val at = LinearLayout(a)
            at.gravity = Gravity.CENTER_VERTICAL
            at.addView(text(a, (if (k == 0) "دواتر · " else "پاشان · ") + clock.format(Date(q.start)), 12f, 0xCCFFFFFF.toInt()))
            Genre.chip(a, q)?.let { at.addView(it, LinearLayout.LayoutParams(-2, -2).also { l -> l.marginStart = (6 * dp).toInt() }) }
            right.addView(at, LinearLayout.LayoutParams(-2, -2).also { if (k > 0) it.topMargin = (8 * dp).toInt() })
            right.addView(text(a, q.title, 15f))
        }
        row.addView(View(a).also { it.setBackgroundColor(0x33FFFFFF) }, LinearLayout.LayoutParams((1 * dp).toInt(), -1))
        row.addView(right, LinearLayout.LayoutParams(0, -2, 1f))
        b.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = (4 * dp).toInt() })
        // Any key closes it; it goes by itself after ten seconds.
        b.isFocusable = true
        d.setOnKeyListener { _, _, e -> if (e.action == android.view.KeyEvent.ACTION_UP) d.dismiss(); true }
        open(d)
        b.requestFocus()
        b.postDelayed({ if (d.isShowing) d.dismiss() }, 10_000)
    }
}
