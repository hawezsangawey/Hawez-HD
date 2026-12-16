package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// iCone: the look of the iCone receiver (samples IB5, IB5b, IB5c), chosen in Settings → ڕووکار → «لیستی کەناڵەکان».
// This file has its info bar: a dark name strip, a glossy panel with the channel's logo and number in a slanted
// block, the Hawez H in a second block, the programme on now in blue over its progress, the next one, the times,
// the clock and the date; under them the category, the picture's size, the rate and the kind of stream, and the
// strength in yellow. It is the info bar when zapping (infoFor, InfoLine.kt), and the foot of the iCone list
// (IconeList.kt), where it stands to the right of the list with the playing channel's block out of the list.
// Every size is that of a drawing 1600 × 900 wide, times "s", inside 2% of free edge on every side.

// The size of the screen the app draws on.
internal fun screenOf(a: Activity): Pair<Int, Int> {
    val v = a.window.decorView
    val m = a.resources.displayMetrics
    return if (v.width > 0 && v.height > 0) Pair(v.width, v.height) else Pair(m.widthPixels, m.heightPixels)
}

// Where the drawing stands on a screen "w" × "h": its scale and its top left corner.
class IcFrame(w: Int, h: Int) {
    val s = minOf(w * 0.96f / 1600f, h * 0.96f / 900f)
    val ox = (w - 1600 * s) / 2
    val oy = (h - 900 * s) / 2
}

internal const val IC_BLUE = 0xFF41AAEE.toInt()
internal const val IC_GREY = 0xFFACACAC.toInt()

// A channel's logo as the receiver shows it: the picture alone, or the first word of the name when it has none.
internal class IcLogo(a: Context) : FrameLayout(a) {
    private val img = ImageView(a)
    private val word = TextView(a)

    init {
        img.scaleType = ImageView.ScaleType.FIT_CENTER
        addView(img, LayoutParams(-1, -1))
        word.gravity = Gravity.CENTER
        word.setTextColor(Color.WHITE)
        word.typeface = Typeface.DEFAULT_BOLD
        word.maxLines = 2
        addView(word, LayoutParams(-1, -1))
    }

    fun set(c: Channel, font: Float) {
        if (c.logo.isNotEmpty()) {
            word.visibility = View.GONE
            img.visibility = View.VISIBLE
            img.load(c.logo)
        } else {
            img.setImageDrawable(null)
            img.visibility = View.GONE
            word.visibility = View.VISIBLE
            word.text = c.name.trim().split(" ").firstOrNull { it.isNotEmpty() }?.take(7)?.uppercase(Locale.ROOT) ?: ""
            word.setTextSize(TypedValue.COMPLEX_UNIT_PX, font)
            Fonts.fit(word)
        }
    }
}

// The shapes of the bar, drawn from the top of the drawing's line 600: the strip, the panel, the slanted blocks,
// the progress, the strength and the labels of the stream. "list": the bar of the list (it starts at 400).
internal class IcBack(private val list: Boolean) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    var s = 1f
    var ox = 0f
    var done = 0
    var q = 0
    var hd = false
    var ac3 = false
    var net = false
    var hints = false

    private fun x(v: Float) = ox + v * s
    private fun y(v: Float) = (v - 600) * s
    private fun grad(top: Float, bottom: Float, c1: Int, c2: Int) =
        LinearGradient(0f, y(top), 0f, y(bottom), c1, c2, Shader.TileMode.CLAMP)

    private fun shape(c: Canvas, pts: List<Pair<Float, Float>>, top: Float, bottom: Float, c1: Int, c2: Int) {
        val path = Path()
        pts.forEachIndexed { i, (px, py) -> if (i == 0) path.moveTo(px, y(py)) else path.lineTo(px, y(py)) }
        path.close()
        p.shader = grad(top, bottom, c1, c2)
        c.drawPath(path, p)
        p.shader = null
    }

    private fun line(c: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, col: Int, w: Float = 1.5f) {
        p.color = col
        p.strokeWidth = w * s
        c.drawLine(x1, y(y1), x2, y(y2), p)
    }

    private fun rr(c: Canvas, l: Float, t: Float, r: Float, b: Float, rad: Float, col: Int, stroke: Boolean = false) {
        p.color = col
        p.style = if (stroke) Paint.Style.STROKE else Paint.Style.FILL
        p.strokeWidth = 2 * s
        c.drawRoundRect(RectF(x(l), y(t), x(r), y(b)), rad * s, rad * s, p)
        p.style = Paint.Style.FILL
    }

    override fun draw(c: Canvas) {
        val w = bounds.width().toFloat()
        val from = if (list) x(400f) else 0f
        // The name strip and the panel, from edge to edge.
        p.shader = grad(618f, 684f, 0xD7060A08.toInt(), 0xE10A0C08.toInt())
        c.drawRect(from, y(618f), w, y(684f), p)
        p.shader = grad(684f, 842f, 0xF52A2C29.toInt(), 0xFA040503.toInt())
        c.drawRect(from, y(684f), w, y(842f), p)
        p.shader = null
        line(c, from, 684f, w, 684f, 0xFF464844.toInt(), 1f)
        if (list) {
            // The playing channel's block out of the list, and the kite with the H.
            shape(c, listOf(0f to 620f, x(400f) to 620f, x(330f) to 722f, 0f to 722f), 620f, 722f, 0xFF3C3E3B.toInt(), 0xFF1E201D.toInt())
            shape(c, listOf(x(400f) to 620f, x(472f) to 684f, x(400f) to 845f, x(262f) to 722f), 620f, 845f, 0xFF30322F.toInt(), 0xFF080907.toInt())
            line(c, x(400f), 620f, x(262f), 722f, 0xFF555753.toInt())
            line(c, x(262f), 722f, x(400f), 845f, 0xFF282A27.toInt())
            line(c, x(400f), 620f, x(472f), 684f, 0xFF555753.toInt())
        } else {
            shape(c, listOf(0f to 684f, x(345f) to 684f, x(265f) to 842f, 0f to 842f), 684f, 842f, 0xFF424441.toInt(), 0xFF1A1C19.toInt())
            shape(c, listOf(x(345f) to 684f, x(470f) to 684f, x(400f) to 842f, x(265f) to 842f), 684f, 842f, 0xFF2C2E2B.toInt(), 0xFF090A08.toInt())
            line(c, x(345f), 684f, x(265f), 842f, 0xFF5A5C58.toInt())
            line(c, x(470f), 684f, x(400f), 842f, 0xFF464844.toInt())
        }
        // The programme's progress.
        rr(c, 465f, 740f, 1112f, 746f, 2f, 0xFF141B21.toInt())
        if (done > 0) rr(c, 465f, 740f, 465f + 647f * done / 100f, 746f, 2f, IC_BLUE)
        // The strength.
        rr(c, 1452f, 812f, 1563f, 832f, 10f, 0xFF141414.toInt())
        rr(c, 1452f, 812f, 1563f, 832f, 10f, 0xFF6E6E6E.toInt(), true)
        if (q > 0) rr(c, 1456f, 816f, 1456f + 103f * q / 100f, 828f, 6f, 0xFFF0F000.toInt())
        line(c, from, 842f, w, 842f, 0xFF1E1E1C.toInt(), 2f)
        icons(c)
        if (hints) for ((i, col) in listOf(0xFFE5484D, 0xFF2EB872, 0xFFF5C518, 0xFF2F7BF5).withIndex()) {
            p.color = col.toInt()
            c.drawRoundRect(RectF(x(pillAt[i]), y(860f), x(pillAt[i] + 46f), y(877f)), 8 * s, 8 * s, p)
        }
    }

    // Where each colour key's pill starts; its word stands after it (IconeBar puts the words).
    val pillAt = floatArrayOf(1012f, 1162f, 1300f, 1452f)

    // HD, AC3, subtitles, teletext, a lock, the paid mark and the network: lit when the channel has them.
    private fun icons(c: Canvas) {
        val dim = 0xFF3A3A36.toInt()
        val x0 = 1322f
        val cy = 651f
        rr(c, x0, cy - 11, x0 + 40, cy + 11, 4f, if (hd) 0xFF4E4E46.toInt() else 0xFF242421.toInt())
        rr(c, x0 + 48, cy - 11, x0 + 90, cy + 11, 4f, if (ac3) 0xFF4E4E46.toInt() else 0xFF242421.toInt())
        p.typeface = Typeface.DEFAULT_BOLD
        p.textAlign = Paint.Align.CENTER
        p.textSize = 15 * s
        p.color = if (hd) 0xFFF0F0F0.toInt() else dim
        c.drawText("HD", x(x0 + 20), y(cy + 5.5f), p)
        p.textSize = 12 * s
        p.color = if (ac3) 0xFFF0F0F0.toInt() else dim
        c.drawText("AC3", x(x0 + 69), y(cy + 4.5f), p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2 * s
        p.color = dim
        for ((k, ix) in listOf(x0 + 98, x0 + 128).withIndex()) {
            c.drawRoundRect(RectF(x(ix), y(cy - 9), x(ix + 22), y(cy + 9)), 2 * s, 2 * s, p)
            for (j in 0 until (if (k == 0) 3 else 2)) c.drawLine(x(ix + 5), y(cy - 4 + j * 4), x(ix + 17 - if (j == 2) 6 else 0), y(cy - 4 + j * 4), p)
        }
        val lx = x0 + 164
        c.drawArc(RectF(x(lx + 2), y(cy - 12), x(lx + 12), y(cy + 2)), 180f, 180f, false, p)
        c.drawCircle(x(x0 + 200), y(cy), 11 * s, p)
        p.style = Paint.Style.FILL
        c.drawRoundRect(RectF(x(lx), y(cy - 2), x(lx + 14), y(cy + 10)), 2 * s, 2 * s, p)
        p.textSize = 14 * s
        c.drawText("$", x(x0 + 200), y(cy + 5), p)
        p.style = Paint.Style.STROKE
        p.color = if (net) 0xFFE6E6E6.toInt() else dim
        for (r in listOf(14f, 9f, 4f)) c.drawArc(RectF(x(x0 + 234 - r), y(cy + 6 - r), x(x0 + 234 + r), y(cy + 6 + r)), 225f, 90f, false, p)
        p.style = Paint.Style.FILL
        p.textAlign = Paint.Align.LEFT
        p.typeface = null
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// The bar itself. "box": the info bar of the screen it goes in when zapping, null in the list.
class IconeBar(private val a: Activity, private val box: LinearLayout?, private val list: Boolean = false) : InfoView {
    private val prefs = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private var f = IcFrame(1600, 900)
    private var width = 0
    private val places = ArrayList<() -> Unit>()
    private val back = IcBack(list)

    // From the drawing's line 600 down to 850 (890 in the list, with the colour keys).
    val root = FrameLayout(a)
    private val logo = IcLogo(a)
    private val mark = ImageView(a)
    private val num = text(if (list) 56f else 58f, Color.WHITE)
    private val title = text(52f, Color.WHITE)
    private val now = text(40f, IC_BLUE)
    private val next = text(24f, IC_GREY)
    private val range = text(25f, IC_BLUE)
    private val left = text(25f, IC_BLUE)
    private val nextRange = text(25f, IC_GREY)
    private val clock = text(28f, Color.WHITE, true)
    private val date = text(22f, Color.WHITE)
    private val info = text(25f, 0xFFE1E1E1.toInt())
    private val qText = text(25f, 0xFFECEC00.toInt())
    private var channel: Channel? = null

    // What is shown in place of the channel's own category (the list's open category), when it is set.
    var groupName: String? = null
    private var size = ""
    private var bps = 0L

    private fun px(v: Float) = (v * f.s).toInt()

    private fun text(base: Float, color: Int, bold: Boolean = false): TextView {
        val t = TextView(a)
        t.setTextColor(color)
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        t.isSingleLine = true
        t.ellipsize = TextUtils.TruncateAt.END
        t.includeFontPadding = false
        t.gravity = Gravity.CENTER_VERTICAL or Gravity.LEFT
        places.add { t.setTextSize(TypedValue.COMPLEX_UNIT_PX, base * f.s) }
        return t
    }

    // "v" at x, y (its middle line) of the drawing, "w" wide and "h" high; "end": x is where it ends.
    private fun put(v: View, x: Float, y: Float, w: Float, h: Float, end: Boolean = false) {
        root.addView(v)
        places.add {
            v.layoutParams = FrameLayout.LayoutParams(px(w), px(h)).also {
                it.leftMargin = (f.ox + (if (end) x - w else x) * f.s).toInt()
                it.topMargin = px(y - h / 2 - 600)
            }
        }
        if (end && v is TextView) v.gravity = Gravity.CENTER_VERTICAL or Gravity.RIGHT
    }

    init {
        root.layoutDirection = View.LAYOUT_DIRECTION_LTR
        root.background = back
        num.setShadowLayer(4f, 0f, 2f, 0x99000000.toInt())
        mark.setImageResource(R.drawable.logo_h)
        mark.scaleType = ImageView.ScaleType.FIT_CENTER
        val nameX = if (list) 512f else 57f
        put(title, nameX, 650f, 1300f - nameX, 62f)
        if (list) {
            put(logo, 15f, 672f, 85f, 80f)
            put(num, 118f, 672f, 140f, 70f)
            put(mark, 340f, 720f, 60f, 50f)
        } else {
            put(logo, 15f, 757f, 85f, 85f)
            put(num, 120f, 757f, 140f, 70f)
            put(mark, 340f, 760f, 60f, 50f)
        }
        put(now, 488f, 713f, 630f, 48f)
        put(next, 463f, 775f, 650f, 30f)
        put(range, 1131f, 709f, 300f, 30f)
        put(left, 1131f, 745f, 300f, 30f)
        put(nextRange, 1131f, 775f, 300f, 30f)
        put(clock, 1568f, 713f, 160f, 34f, true)
        put(date, 1568f, 746f, 160f, 28f, true)
        put(info, 1384f, 822f, 900f, 30f, true)
        put(qText, 1390f, 822f, 62f, 30f)
        if (list) {
            back.hints = true
            for ((i, word) in listOf("پۆلەکان", "دڵخواز", "ڕیزکردن", "ڕێکخستن").withIndex()) {
                val t = text(20f, Color.WHITE)
                t.text = word
                Fonts.fit(t)
                put(t, back.pillAt[i] + 54f, 868f, 96f, 28f)
            }
        }
        box?.let {
            it.removeAllViews()
            it.background = null
            it.setPadding(0, 0, 0, 0)
            it.layoutDirection = View.LAYOUT_DIRECTION_LTR
            it.addView(root)
        }
    }

    // How many pixels of the screen one pixel of the drawing is, as last laid out.
    val scale get() = f.s
    val frame get() = f

    // Lays it out for a screen "w" × "h", when that has changed.
    fun place(w: Int, h: Int) {
        if (w == width && f.s == IcFrame(w, h).s) return
        f = IcFrame(w, h)
        width = w
        back.s = f.s
        back.ox = f.ox
        for (p in places) p()
        val high = px(if (list) 290f else 250f)
        if (list) root.layoutParams = FrameLayout.LayoutParams(w, high).also { it.topMargin = (f.oy).toInt() + px(600f) }
        box?.let { b ->
            (b.layoutParams as? FrameLayout.LayoutParams)?.let {
                it.width = ViewGroup.LayoutParams.MATCH_PARENT
                it.height = ViewGroup.LayoutParams.WRAP_CONTENT
                it.gravity = Gravity.BOTTOM
                it.setMargins(0, 0, 0, f.oy.toInt() + px(50f))
                b.layoutParams = it
            }
            root.layoutParams = LinearLayout.LayoutParams(w, high)
        }
        root.invalidate()
        channel?.let { logo.set(it, 18 * f.s) }
        tick()
    }

    private fun set(t: TextView, v: String) {
        t.text = v
        Fonts.fit(t)
    }

    override fun channel(c: Channel, index: Int) {
        channel = c
        val (w, h) = screenOf(a)
        place(w, h)
        logo.set(c, 18 * f.s)
        num.text = (index + 1).toString()
        set(title, c.name)
        facts("", "", "", "", false, false)
        rate(0)
        tick()
    }

    override fun facts(size: String, coding: String, frames: String, audio: String, isHdr: Boolean, isLive: Boolean) {
        this.size = size
        val p = Regex("(\\d{3,4})p").find(size)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        back.hd = p >= 700
        back.ac3 = audio.contains("AC3", true) || audio.contains("AC-3", true)
        root.invalidate()
        infoLine()
    }

    override fun rate(bps: Long) {
        this.bps = bps
        infoLine()
    }

    // [category] | width×height | the rate | the kind of stream.
    private fun infoLine() {
        val v = (a as? PlayerScreen)?.exo()?.videoFormat
        val dims = if (v != null && v.width > 0 && v.height > 0) "${v.width}×${v.height}" else size
        val u = channel?.url?.lowercase(Locale.ROOT) ?: ""
        val kind = when { ".m3u8" in u -> "HLS"; ".mpd" in u -> "DASH"; ".ts" in u -> "TS"; u.isEmpty() -> ""; else -> "LIVE" }
        val g = groupName ?: channel?.group ?: ""
        val parts = listOf(dims, rateText(bps), kind).filter { it.isNotEmpty() }
        set(info, (if (g.isEmpty()) "" else "[$g]  |  ") + parts.joinToString("  |  "))
    }

    // The strength every two seconds; the clock and the guide go with it.
    override fun meters(s: Int, q: Int) {
        qText.text = "$q%"
        back.q = q
        back.net = netKind(a) != 0
        root.invalidate()
        tick()
    }

    fun tick() {
        val t = System.currentTimeMillis()
        val twelve = prefs.getBoolean("clock12", false)
        val hm = SimpleDateFormat(if (twelve) "hh:mm a" else "HH:mm", Locale.US)
        clock.text = hm.format(Date(t)).lowercase(Locale.ROOT)
        date.text = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(t))
        val ch = channel
        val (on, nx) = if (ch == null || !prefs.getBoolean("epg_on", true)) Pair(null, null) else Epg.of(ch, t)
        if (on != null) {
            set(now, on.title)
            range.text = hm.format(Date(on.start)) + " ~ " + hm.format(Date(on.stop))
            left.text = "->" + ((on.stop - t + 59_999) / 60_000) + " Min"
            back.done = Style2.done(on, t)
        } else {
            now.text = "No Information"
            range.text = ""
            left.text = ""
            back.done = 0
        }
        if (nx != null) {
            set(next, nx.title)
            nextRange.text = hm.format(Date(nx.start)) + " ~ " + hm.format(Date(nx.stop))
        } else {
            next.text = ""
            nextRange.text = ""
        }
        root.invalidate()
    }
}
