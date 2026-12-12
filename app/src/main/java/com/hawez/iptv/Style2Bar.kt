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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// The second kind of style in Settings → Look ("style"): the channel list and the info bar drawn together
// (Style2List.kt), and the same bar alone while a channel fills the screen. "rich" is «کەپسوولی ڕەنگین» (Rich Pills), purple
// and blue in three separate blocks; "band" is «شریتی زێڕین» (Gold Band), black and gold in one long band. On a phone the usual
// style stays.
object Style2 {
    val styles = listOf(Pair("", "ستایلی بنەڕەت"), Pair("rich", "کەپسوولی ڕەنگین"), Pair("band", "شریتی زێڕین"))

    fun of(c: Context): String {
        if (PhoneLook.phone(c)) return ""
        val s = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("style", "") ?: ""
        return if (styles.any { it.first == s }) s else ""
    }

    // The picture size last seen on each channel ("FHD"), for the labels in the list; else read from its name.
    private val seen = HashMap<String, String>()

    fun saw(c: Channel, height: Int) {
        if (height > 0) seen[c.url] = sizeName(height)
    }

    fun sizeName(h: Int) = when { h >= 2000 -> "4K"; h >= 1000 -> "FHD"; h >= 700 -> "HD"; h > 0 -> "SD"; else -> "" }

    fun quality(c: Channel): String = seen[c.url] ?: Regex("\\b(4K|UHD|FHD|HD)\\b", RegexOption.IGNORE_CASE).find(c.name)
        ?.value?.uppercase(Locale.ROOT)?.replace("UHD", "4K") ?: ""

    // How far the programme on air has gone, 0 to 100.
    fun done(p: Prog?, now: Long) = if (p == null || p.stop <= p.start) 0 else ((now - p.start) * 100 / (p.stop - p.start)).toInt().coerceIn(0, 100)
}

// A rounded bar: a track, and the part done in its colour, filled from the right as Kurdish is read.
class Fill(private val track: Int, private val color: Int, private val rtl: Boolean = true) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var value = 0

    fun set(v: Int) {
        value = v.coerceIn(0, 100)
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val b = RectF(bounds)
        val r = b.height() / 2f
        paint.color = track
        canvas.drawRoundRect(b, r, r, paint)
        paint.color = color
        val w = b.width() * value / 100f
        val left = if (rtl) b.right - w else b.left
        canvas.drawRoundRect(RectF(left, b.top, left + w, b.bottom), r, r, paint)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// One programme of the time line: a rounded box, and on the one on air a red line where the time now is.
class Slot(private val dp: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var color = 0
    var mark = -1f

    override fun draw(canvas: Canvas) {
        val b = RectF(bounds)
        paint.color = color
        canvas.drawRoundRect(b, 9 * dp, 9 * dp, paint)
        if (mark in 0f..1f) {
            paint.color = 0xFFE5484D.toInt()
            // The time line is read from the left, as the clock goes.
            val x = b.left + b.width() * mark
            canvas.drawRect(x - dp, b.top - 4 * dp, x + dp, b.bottom + 4 * dp, paint)
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// The info bar of the second kind of style ("rich" or "band"), built into "box": the channel; the guide with a
// time line of four programmes; the clock, six facts of the stream, and the S and Q bars.
class Style2Bar(private val a: Activity, private val box: LinearLayout, private val kind: String) : InfoView {
    private val band = kind == "band"
    private val dp = a.resources.displayMetrics.density
    private val prefs = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private val accent = if (band) GOLD else YELLOW
    private val ink = if (band) CREAM else Color.WHITE
    private val pale = if (band) 0xFFB8A878.toInt() else 0xFFB9C0DA.toInt()
    private val slotBack = if (band) 0xFF1A1712.toInt() else 0xFF222B52.toInt()
    private val track = if (band) 0xFF2A2418.toInt() else 0x38FFFFFF

    private val num: TextView
    private val logo = ImageView(a)
    private val name: TextView
    private val heart: TextView
    private val sub: TextView
    private val tags: List<TextView>
    private val nowTitle: TextView
    private val nowTime: TextView
    private val nowDone = Fill(track, accent)
    private val next: TextView
    private val slots = ArrayList<Triple<LinearLayout, TextView, TextView>>()
    private val clock: TextView
    private val date: TextView
    private val facts: List<TextView>
    private val barS = Fill(track, accent, false)
    private val barQ = Fill(track, if (band) CREAM else 0xFF2EB872.toInt(), false)
    private lateinit var tvS: TextView
    private lateinit var tvQ: TextView
    private var yellow: TextView? = null
    private var channel: Channel? = null
    private var at = 0

    private fun px(v: Float) = (v * dp).toInt()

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

    private fun row(rtl: Boolean = false): LinearLayout {
        val r = LinearLayout(a)
        r.gravity = Gravity.CENTER_VERTICAL
        r.layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        return r
    }

    private fun col(): LinearLayout {
        val c = LinearLayout(a)
        c.orientation = LinearLayout.VERTICAL
        return c
    }

    private fun wrap(start: Float = 0f, top: Float = 0f) = LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(start); it.topMargin = px(top) }
    private fun full(top: Float = 0f) = LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(top) }

    // A label of the picture or the sound: filled when the channel has it, only an outline when not.
    private fun tag(): TextView {
        val t = text(11f, accent, true)
        t.setPadding(px(6f), px(3f), px(6f), px(3f))
        return t
    }

    private fun lit(t: TextView, value: String, empty: String) {
        t.text = value.ifEmpty { empty }
        val on = value.isNotEmpty()
        t.background = if (on) round(accent, 6f) else round(0, 6f, if (band) 0xFF4A3F26.toInt() else 0x59FFFFFF, 1.2f)
        t.setTextColor(if (on) DARK else if (band) 0xFF6B5E3E.toInt() else 0x80FFFFFF.toInt())
        Fonts.fit(t)
    }

    // A fact of the stream: its value, and under it what it is.
    private fun fact(grid: LinearLayout, label: String): TextView {
        val c = col()
        val v = text(14f, ink, true)
        c.addView(v)
        c.addView(text(9.5f, accent, false, label), wrap(top = 2f))
        grid.addView(c, LinearLayout.LayoutParams(0, -2, 1f))
        return v
    }

    private fun meter(parent: LinearLayout, s: String, bar: Fill): TextView {
        val r = row()
        val k = text(12f, ink, true, s)
        k.minWidth = px(14f)
        r.addView(k)
        val v = View(a)
        v.background = bar
        r.addView(v, LinearLayout.LayoutParams(0, px(6f), 1f).also { it.marginStart = px(6f) })
        val t = text(12f, ink)
        t.minWidth = px(36f)
        t.gravity = Gravity.END
        r.addView(t, wrap(6f))
        parent.addView(r, full(5f))
        return t
    }

    // One block of the bar: on "rich" a card of its own, on "band" a part of the band.
    private fun block(weight: Float, back: Drawable?): LinearLayout {
        val b = col()
        b.background = back
        b.setPadding(px(14f), px(10f), px(14f), px(10f))
        if (box.childCount > 0) {
            if (band) {
                val line = View(a)
                line.setBackgroundColor(0x4DD4AF37)
                box.addView(line, LinearLayout.LayoutParams(px(1f), -1).also { it.topMargin = px(14f); it.bottomMargin = px(14f) })
            }
        }
        box.addView(b, LinearLayout.LayoutParams(0, -1, weight).also { if (!band && box.childCount > 0) it.marginStart = px(10f) })
        return b
    }

    init {
        box.removeAllViews()
        box.orientation = LinearLayout.HORIZONTAL
        box.layoutDirection = View.LAYOUT_DIRECTION_LTR
        box.gravity = Gravity.NO_GRAVITY
        if (band) {
            box.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xF71C1608.toInt(), 0xF7000000.toInt(), 0xF7000000.toInt())).also {
                it.cornerRadius = 46 * dp
                it.setStroke(px(2.5f), GOLD)
            }
            box.setPadding(px(18f), px(4f), px(14f), px(4f))
        } else {
            box.background = null
            box.setPadding(0, 0, 0, 0)
        }
        val navy = round(0xF0141A3A.toInt(), 22f)

        // The channel.
        val one = block(3f, if (band) null else GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xF29B3FB5.toInt(), 0xF23A3FB0.toInt())).also { it.cornerRadius = 22 * dp })
        val top = row()
        num = text(if (band) 22f else 20f, DARK, true)
        num.gravity = Gravity.CENTER
        if (band) {
            num.background = round(GOLD, 8f)
            num.setPadding(px(8f), px(4f), px(8f), px(4f))
            top.addView(num)
        } else {
            num.background = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(YELLOW) }
            top.addView(num, LinearLayout.LayoutParams(px(44f), px(44f)))
        }
        logo.scaleType = ImageView.ScaleType.FIT_CENTER
        logo.background = round(if (band) 0xFF151515.toInt() else 0x40FFFFFF, 10f)
        logo.setPadding(px(5f), px(5f), px(5f), px(5f))
        top.addView(logo, LinearLayout.LayoutParams(px(54f), px(40f)).also { it.marginStart = px(10f) })
        val who = col()
        val line = row()
        name = text(19f, ink, true)
        line.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
        heart = text(15f, 0xFFFF4F9A.toInt(), true, "♥︎")
        line.addView(heart, wrap(6f))
        who.addView(line, full())
        sub = text(11.5f, pale)
        who.addView(sub, full(4f))
        top.addView(who, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(10f) })
        one.addView(top, full())
        if (!band) one.addView(View(a), LinearLayout.LayoutParams(0, 0, 1f))
        val tagRow = row()
        tags = List(6) { tag() }
        for ((i, t) in tags.withIndex()) tagRow.addView(t, wrap(if (i == 0) 0f else 5f))
        one.addView(tagRow, full(if (band) 10f else 0f))
        if (band) {
            tvS = meter(one, "S", barS)
            tvQ = meter(one, "Q", barQ)
        }

        // The guide: on air, how far, after it, and four programmes in a row.
        val two = block(4.3f, if (band) null else navy)
        val onAir = row(true)
        onAir.addView(text(14f, accent, true, "ئێستا"))
        nowTitle = text(15f, ink, true)
        onAir.addView(nowTitle, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(8f) })
        nowTime = text(12f, pale)
        onAir.addView(nowTime, wrap(8f))
        two.addView(onAir, full())
        val done = View(a)
        done.background = nowDone
        two.addView(done, LinearLayout.LayoutParams(-1, px(5f)).also { it.topMargin = px(7f) })
        val after = row(true)
        next = text(12f, pale)
        after.addView(next, LinearLayout.LayoutParams(-1, -2))
        two.addView(after, full(6f))
        val line2 = row()
        for (k in 0..3) {
            val s = col()
            s.background = Slot(dp)
            s.setPadding(px(8f), px(5f), px(8f), px(5f))
            val t = text(10.5f, ink, true)
            val n = text(12f, ink, true)
            n.gravity = Gravity.END
            s.addView(t)
            s.addView(n, full(2f))
            line2.addView(s, LinearLayout.LayoutParams(0, -2, 1f).also { if (k > 0) it.marginStart = px(6f) })
            slots.add(Triple(s, t, n))
        }
        two.addView(line2, full(9f))
        if (!band) {
            val keys = row(true)
            for ((i, k) in listOf(0xFFE5484D, 0xFF2EB872, 0xFFF5C518, 0xFF2F7BF5).withIndex()) {
                val dot = View(a)
                dot.background = round(k.toInt(), 4f)
                keys.addView(dot, LinearLayout.LayoutParams(px(18f), px(11f)).also { if (i > 0) it.marginStart = px(14f) })
                val t = text(11.5f, ink, true, listOf("پۆلەکان", "♥︎ دڵخواز", "", "ڕێکخستن")[i])
                if (i == 2) yellow = t
                keys.addView(t, wrap(5f))
            }
            two.addView(keys, full(8f))
        }

        // The clock and the stream.
        val three = block(2.4f, if (band) null else navy)
        val head = row()
        if (!band) {
            val mark = ImageView(a)
            mark.setImageResource(R.drawable.logo_h)
            head.addView(mark, LinearLayout.LayoutParams(px(22f), px(20f)))
        }
        head.addView(View(a), LinearLayout.LayoutParams(0, 0, 1f))
        clock = text(30f, ink, true)
        head.addView(clock)
        three.addView(head, full())
        date = text(11.5f, accent)
        date.gravity = Gravity.END
        three.addView(date, full(3f))
        val g1 = row()
        val g2 = row()
        facts = listOf(fact(g1, "وێنە"), fact(g1, "خێرایی"), fact(g1, "کۆدێک"), fact(g2, "دەنگ"), fact(g2, "فرەیم"), fact(g2, "ڕەنگ"))
        three.addView(g1, full(6f))
        three.addView(g2, full(4f))
        if (!band) {
            tvS = meter(three, "S", barS)
            tvQ = meter(three, "Q", barQ)
        }
        facts("", "", "", "", false, false)
        Fonts.watch(box)
    }

    override fun channel(c: Channel, index: Int) {
        channel = c
        at = index
        num.text = if (band) String.format(Locale.US, "%04d", index + 1) else (index + 1).toString()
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

    override fun facts(size: String, coding: String, frames: String, audio: String, isHdr: Boolean, isLive: Boolean) {
        val h = Regex("(\\d{3,4})p").find(size)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        channel?.let { Style2.saw(it, h) }
        val codec = if (coding == "HEVC") "H.265" else if (coding == "AVC") "H.264" else coding
        val fps = frames.replace(" ", "")
        val kind = audio.substringBefore(" ")
        lit(tags[0], Style2.sizeName(h), "HD")
        lit(tags[1], codec, "Codec")
        lit(tags[2], fps, "fps")
        lit(tags[3], kind, "Audio")
        lit(tags[4], if (isHdr) "HDR" else "", "HDR")
        lit(tags[5], if (kind.startsWith("Dolby")) "Dolby" else "", "Dolby")
        show(facts[0], if (h > 0) "${h}p" else "")
        show(facts[2], coding)
        show(facts[3], audio)
        show(facts[4], fps)
        show(facts[5], if (h == 0) "" else if (isHdr) "HDR" else "SDR")
    }

    private fun show(t: TextView, v: String) {
        t.text = v.ifEmpty { "—" }
        t.alpha = if (v.isEmpty()) 0.45f else 1f
        Fonts.fit(t)
    }

    override fun rate(bps: Long) = show(facts[1], rateText(bps))

    override fun meters(s: Int, q: Int) {
        barS.set(s)
        barQ.set(q)
        tvS.text = "$s%"
        tvQ.text = "$q%"
        tick()
    }

    // The clock, the guide, the heart and the place in the list, with each reading of the bars.
    private fun tick() {
        val c = channel ?: return
        heart.visibility = if (c.url in Lists.favs(a)) View.VISIBLE else View.GONE
        val m = a as? MainActivity
        sub.text = if (m == null) "" else "${m.tvGroup.text} · ${at + 1}/${m.shown.size}"
        Fonts.fit(sub)
        val now = System.currentTimeMillis()
        val hm = SimpleDateFormat(if (prefs.getBoolean("clock12", false)) "h:mm" else "HH:mm", Locale.US)
        clock.text = hm.format(Date(now))
        date.text = DAYS[Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1] + " · " + SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(now))
        Fonts.fit(date)
        val guide = if (prefs.getBoolean("epg_on", true)) Epg.all(c) else emptyList()
        val (on, after) = nowNext(guide, now)
        nowTitle.text = on?.title ?: "زانیاری بەرنامە نییە"
        nowTime.text = if (on == null) "" else hm.format(Date(on.start)) + "–" + hm.format(Date(on.stop))
        nowDone.set(Style2.done(on, now))
        next.text = if (after == null) "" else "دواتر  " + hm.format(Date(after.start)) + " · " + after.title
        for (t in listOf(nowTitle, next)) Fonts.fit(t)
        // The one before the programme on air, that one, and the two after it.
        val i = guide.indexOfFirst { it.stop > now }
        val first = if (i < 0) guide.size else maxOf(0, if (guide[i].start <= now) i - 1 else i)
        for ((k, s) in slots.withIndex()) {
            val p = guide.getOrNull(first + k)
            s.first.visibility = if (p == null) View.INVISIBLE else View.VISIBLE
            if (p == null) continue
            val live = p.start <= now && now < p.stop
            (s.first.background as Slot).let {
                it.color = if (live) accent else slotBack
                it.mark = if (live) (now - p.start).toFloat() / (p.stop - p.start) else -1f
                it.invalidateSelf()
            }
            s.second.text = hm.format(Date(p.start))
            s.third.text = p.title
            for (t in listOf(s.second, s.third)) t.setTextColor(if (live) DARK else ink)
            Fonts.fit(s.third)
        }
    }

    companion object {
        private val GOLD = 0xFFD4AF37.toInt()
        private val CREAM = 0xFFF5EBD0.toInt()
        private val YELLOW = 0xFFFFE066.toInt()
        private val DARK = 0xFF14100A.toInt()
        private val DAYS = listOf("یەکشەممە", "دووشەممە", "سێشەممە", "چوارشەممە", "پێنجشەممە", "هەینی", "شەممە")
    }
}
