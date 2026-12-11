package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// The channel card "gold" (Settings → the info bar → «ڕەسیڤەری ڕەش و زێڕ»): a satellite receiver's bar in black
// and gold, in three rows. On top: the number and the name, the labels of the picture and the sound (gold when
// the channel has them, pale when not), the day, the date and the clock. In the middle: the logo, the guide (now
// and next, with their times and how far the one on air has gone), six facts of the stream, and the Q and S bars.
// At the bottom: the four colour keys of the remote, the network, and the Hawez H with its name. Its colours are
// its own, whatever the look chosen. A phone has no remote and less room: there the bottom row is left out.
class InfoGold(private val a: Activity, private val box: LinearLayout) : InfoView {
    private val dp = a.resources.displayMetrics.density
    private val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val match = ViewGroup.LayoutParams.MATCH_PARENT
    private val prefs = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)

    private val num: TextView
    private val name: TextView
    private val heart: TextView
    private val tags: Map<String, TextView>
    private val day: TextView
    private val date: TextView
    private val clock: TextView
    private val logo: ImageView
    private val nowTime: TextView
    private val nowTitle: TextView
    private val nowDone = Line(GOLD, true)
    private val nextTime: TextView
    private val nextTitle: TextView
    private val facts: List<TextView>
    private val barQ = Line(0xFFF2C94C.toInt())
    private val barS = Line(0xFFA87A22.toInt())
    private val tvQ: TextView
    private val tvS: TextView
    private var netText: TextView? = null
    private var yellow: TextView? = null
    private var channel: Channel? = null
    private var bps = 0L

    private fun px(v: Float) = (v * dp).toInt()
    private fun sz(tv: Float, phone: Float) = if (big) tv else phone

    private fun text(sp: Float, color: Int, bold: Boolean = false, s: String = ""): TextView {
        val t = TextView(a)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(color)
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        t.includeFontPadding = false
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(t)
        return t
    }

    private fun round(fill: Int, r: Float, stroke: Int? = null, w: Float = 1f) = GradientDrawable().also {
        it.setColor(fill)
        it.cornerRadius = r * dp
        if (stroke != null) it.setStroke(px(w), stroke)
    }

    private fun row(): LinearLayout {
        val r = LinearLayout(a)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        return r
    }

    // One of the three rows: black, in a faint gold frame.
    private fun panel(r: LinearLayout): LinearLayout {
        r.background = round(Color.BLACK, 14f, 0x29D4AF37)
        r.setPadding(px(sz(14f, 10f)), px(sz(8f, 6f)), px(sz(14f, 10f)), px(sz(8f, 6f)))
        return r
    }

    private fun at(start: Float) = LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = px(start) }
    private fun add(r: LinearLayout, v: View, start: Float) = r.addView(v, at(start))
    private fun gap(r: LinearLayout) = r.addView(View(a), LinearLayout.LayoutParams(0, 0, 1f))

    // A label on top: gold letters in a gold frame when the channel has it, pale when not.
    private fun tag(s: String): TextView {
        val t = text(sz(11f, 9f), GOLD, true, s)
        t.setPadding(px(5f), px(2f), px(5f), px(2f))
        lit(t, false)
        return t
    }

    private fun lit(t: TextView, on: Boolean) {
        t.background = round(Color.BLACK, 5f, if (on) GOLD else 0xFF3A3220.toInt())
        t.setTextColor(if (on) GOLD else 0xFF6B5E3E.toInt())
    }

    // A fact of the stream, in its small dark box; pale while the player has not told it.
    private fun fact(): TextView {
        val t = text(sz(13f, 11f), CREAM, false)
        t.gravity = Gravity.CENTER
        t.background = round(0xFF111111.toInt(), 7f)
        t.setPadding(px(4f), px(3f), px(4f), px(3f))
        return t
    }

    private fun show(t: TextView, value: String, empty: String) {
        t.text = value.ifEmpty { empty }
        t.setTextColor(if (value.isEmpty()) 0xFF6B5E3E.toInt() else 0xFFE8CF7A.toInt())
        Fonts.fit(t)
    }

    init {
        box.removeAllViews()
        box.orientation = LinearLayout.VERTICAL
        box.layoutDirection = View.LAYOUT_DIRECTION_LTR
        box.background = round(0xF7000000.toInt(), 22f, 0x73D4AF37)
        val pad = px(sz(12f, 8f))
        box.setPadding(pad, pad, pad, pad)

        // The top row: number and name; the labels; the day, the date and the clock.
        val top = panel(row())
        num = text(sz(24f, 18f), GOLD, true)
        top.addView(num)
        name = text(sz(24f, 18f), CREAM, true)
        name.maxWidth = px(sz(300f, 160f))
        add(top, name, sz(16f, 10f))
        heart = text(sz(18f, 15f), GOLD, true, "♥︎")
        add(top, heart, 8f)
        gap(top)
        val labels = row()
        tags = listOf("HD", "4K", "HDR", "EPG", "DOLBY", "5.1").associateWith { tag(it) }
        for ((i, t) in tags.values.withIndex()) if (i == 0) labels.addView(t) else add(labels, t, 6f)
        top.addView(labels)
        val when_ = LinearLayout(a)
        when_.orientation = LinearLayout.VERTICAL
        when_.gravity = Gravity.CENTER_HORIZONTAL
        day = text(sz(12f, 10f), MUTED)
        date = text(sz(12f, 10f), MUTED)
        when_.addView(day)
        when_.addView(date, LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = px(2f) })
        add(top, when_, sz(22f, 12f))
        clock = text(sz(26f, 19f), CREAM, true)
        add(top, clock, sz(16f, 10f))
        box.addView(top, LinearLayout.LayoutParams(match, wrap))

        // The middle row: logo, guide, facts, bars.
        val mid = panel(row())
        logo = ImageView(a)
        logo.scaleType = ImageView.ScaleType.FIT_CENTER
        logo.background = round(Color.BLACK, 10f, GOLD, 1.5f)
        logo.setPadding(px(5f), px(5f), px(5f), px(5f))
        mid.addView(logo, LinearLayout.LayoutParams(px(sz(76f, 54f)), px(sz(50f, 36f))))
        // The guide, read from the right as Kurdish is.
        val guide = LinearLayout(a)
        guide.orientation = LinearLayout.VERTICAL
        guide.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val nowRow = row()
        nowTitle = text(sz(14f, 12f), CREAM, true)
        nowTime = text(sz(13f, 11f), CREAM)
        nowRow.addView(nowTitle, LinearLayout.LayoutParams(0, wrap, 1f))
        add(nowRow, nowTime, 8f)
        guide.addView(nowRow, LinearLayout.LayoutParams(match, wrap))
        val done = View(a)
        done.background = nowDone
        guide.addView(done, LinearLayout.LayoutParams(match, px(5f)).also { it.topMargin = px(5f); it.bottomMargin = px(5f) })
        val nextRow = row()
        nextTitle = text(sz(13f, 11f), MUTED)
        nextTime = text(sz(13f, 11f), MUTED)
        nextRow.addView(nextTitle, LinearLayout.LayoutParams(0, wrap, 1f))
        add(nextRow, nextTime, 8f)
        guide.addView(nextRow, LinearLayout.LayoutParams(match, wrap))
        mid.addView(guide, LinearLayout.LayoutParams(px(sz(300f, 170f)), wrap).also { it.marginStart = px(sz(16f, 10f)) })
        // Six facts, three by two.
        val grid = LinearLayout(a)
        grid.orientation = LinearLayout.VERTICAL
        facts = List(6) { fact() }
        for (r in 0..1) {
            val line = row()
            for (k in 0..2) line.addView(facts[r * 3 + k], LinearLayout.LayoutParams(0, wrap, 1f).also { if (k > 0) it.marginStart = px(5f) })
            grid.addView(line, LinearLayout.LayoutParams(match, wrap).also { if (r > 0) it.topMargin = px(5f) })
        }
        mid.addView(grid, LinearLayout.LayoutParams(px(sz(300f, 190f)), wrap).also { it.marginStart = px(sz(16f, 10f)) })
        val meters = LinearLayout(a)
        meters.orientation = LinearLayout.VERTICAL
        tvQ = meter(meters, "Q", barQ)
        tvS = meter(meters, "S", barS)
        mid.addView(meters, LinearLayout.LayoutParams(0, wrap, 1f).also { it.marginStart = px(sz(16f, 10f)) })
        box.addView(mid, LinearLayout.LayoutParams(match, wrap).also { it.topMargin = px(sz(8f, 6f)) })

        if (big) foot()
        facts("", "", "", "", false, false)
        now = WeakReference(this)
    }

    // "Q", a bar, and the number after it.
    private fun meter(col: LinearLayout, s: String, bar: Line): TextView {
        val r = row()
        val k = text(13f, CREAM, true, s)
        k.minWidth = px(14f)
        r.addView(k)
        val v = View(a)
        v.background = bar
        r.addView(v, LinearLayout.LayoutParams(0, px(7f), 1f).also { it.marginStart = px(8f) })
        val t = text(13f, CREAM)
        t.minWidth = px(36f)
        t.gravity = Gravity.END
        add(r, t, 8f)
        col.addView(r, LinearLayout.LayoutParams(match, wrap).also { if (col.childCount > 0) it.topMargin = px(9f) })
        return t
    }

    // The bottom row, on a television only: from the right, the four keys; then the network, and the Hawez H.
    private fun foot() {
        val r = panel(row())
        r.layoutDirection = View.LAYOUT_DIRECTION_RTL
        for ((i, k) in listOf(0xFFE5484D, 0xFF2EB872, 0xFFF5C518, 0xFF2F7BF5).withIndex()) {
            val one = row()
            val dot = View(a)
            dot.background = round(k.toInt(), 4f)
            one.addView(dot, LinearLayout.LayoutParams(px(22f), px(14f)))
            val t = text(14f, CREAM, true, listOf("پۆلەکان", "♥︎ دڵخواز", "", "ڕێکخستن")[i])
            if (i == 2) yellow = t
            add(one, t, 6f)
            if (i == 0) r.addView(one) else add(r, one, 20f)
        }
        gap(r)
        val net = text(13f, MUTED)
        r.addView(net)
        netText = net
        val brand = row()
        brand.layoutDirection = View.LAYOUT_DIRECTION_LTR
        val mark = ImageView(a)
        mark.setImageResource(R.drawable.logo_h)
        brand.addView(mark, LinearLayout.LayoutParams(px(20f), px(18f)))
        add(brand, text(14f, GOLD, true, brandName), 6f)
        add(r, brand, 18f)
        box.addView(r, LinearLayout.LayoutParams(match, wrap).also { it.topMargin = px(8f) })
    }

    // A new channel: its number, name and logo, and what the yellow key does.
    override fun channel(c: Channel, index: Int) {
        channel = c
        num.text = String.format(Locale.US, "%04d", index + 1)
        name.text = c.name
        Fonts.fit(name)
        if (c.logo.isEmpty()) logo.setImageDrawable(null) else logo.load(c.logo)
        yellow?.let {
            it.text = if (Features.on(a, Features.MULTI)) "Multi-View" else "دەنگ و زمان"
            Fonts.fit(it)
        }
        facts("", "", "", "", false, false)
        rate(0)
        tick()
    }

    // What the player says of the picture and the sound.
    override fun facts(size: String, coding: String, frames: String, audio: String, isHdr: Boolean, isLive: Boolean) {
        val h = Regex("(\\d{3,4})p").find(size)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        lit(tags.getValue("HD"), h in 700..1999)
        lit(tags.getValue("4K"), h >= 2000)
        lit(tags.getValue("HDR"), isHdr)
        val kind = audio.substringBefore(" ")
        lit(tags.getValue("DOLBY"), kind.startsWith("Dolby"))
        lit(tags.getValue("5.1"), audio.endsWith("5.1"))
        show(facts[0], if (h > 0) "${h}p" else "", "—p")
        show(facts[2], if (coding == "HEVC") "H.265" else coding, "Codec")
        show(facts[3], kind, "Audio")
        show(facts[4], frames.replace(" ", ""), "fps")
        show(facts[5], if (h == 0) "" else if (isHdr) "HDR" else "SDR", "HDR")
    }

    // The bitrate of the stream (bits a second; 0 = unknown), in the second fact and after the network.
    override fun rate(bps: Long) {
        this.bps = bps
        show(facts[1], rateText(bps), "Mbps")
        network()
    }

    // The Q and S bars, every two seconds; the clock, the guide and the heart go with them.
    override fun meters(s: Int, q: Int) {
        barQ.set(q)
        barS.set(s)
        tvQ.text = "$q%"
        tvS.text = "$s%"
        tick()
    }

    // The gold heart, when the channel on air is a favourite.
    fun marks() {
        val c = channel
        heart.visibility = if (c != null && c.url in Lists.favs(a)) View.VISIBLE else View.GONE
    }

    private fun tick() {
        marks()
        network()
        val now = System.currentTimeMillis()
        val hm = SimpleDateFormat(if (prefs.getBoolean("clock12", false)) "h:mm" else "HH:mm", Locale.US)
        clock.text = hm.format(Date(now))
        day.text = DAYS[Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1]
        date.text = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(now))
        Fonts.fit(day)
        val c = channel
        val (on, after) = if (c == null || !prefs.getBoolean("epg_on", true)) Pair(null, null) else Epg.of(c, now)
        lit(tags.getValue("EPG"), on != null || after != null)
        nowTitle.text = on?.title ?: "—"
        nowTime.text = if (on == null) "" else hm.format(Date(on.start)) + " – " + hm.format(Date(on.stop))
        nowDone.set(if (on == null) 0 else ((now - on.start) * 100 / (on.stop - on.start)).toInt())
        nextTitle.text = after?.title ?: ""
        nextTime.text = if (after == null) "" else hm.format(Date(after.start)) + " – " + hm.format(Date(after.stop))
        for (t in listOf(nowTitle, nextTitle)) Fonts.fit(t)
    }

    private fun network() {
        val t = netText ?: return
        val kind = netKind(a)
        val r = rateText(bps)
        t.text = netWords(a, kind, false) + if (r.isEmpty()) "" else " · $r"
        Fonts.fit(t)
    }

    // A rounded bar: a dark track, and the part done in its colour.
    class Line(private val color: Int, private val rtl: Boolean = false) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private var value = 0

        fun set(v: Int) {
            value = v.coerceIn(0, 100)
            invalidateSelf()
        }

        override fun draw(canvas: Canvas) {
            val b = RectF(bounds)
            val r = b.height() / 2f
            paint.color = 0xFF1E1A12.toInt()
            canvas.drawRoundRect(b, r, r, paint)
            paint.color = color
            val w = b.width() * value / 100f
            // Filled from the side the eye starts at: the right, for the guide, read from the right.
            val left = if (rtl) b.right - w else b.left
            canvas.drawRoundRect(RectF(left, b.top, left + w, b.bottom), r, r, paint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    companion object {
        // The card on the screen now, for the keys (barKey, InfoKeys.kt).
        var now: WeakReference<InfoGold>? = null
        private val GOLD = 0xFFD4AF37.toInt()
        private val CREAM = 0xFFF5EBD0.toInt()
        private val MUTED = 0xFFC9B98A.toInt()
        private val DAYS = listOf("یەکشەممە", "دووشەممە", "سێشەممە", "چوارشەممە", "پێنجشەممە", "هەینی", "شەممە")
    }
}
