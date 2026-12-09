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
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// iCone: the look of the iCone Iron Pro receiver, chosen in Settings → Look. This file has its info bar: the chosen
// channel's logo and number in a silver cell with a point, and a glossy black bar with the name, the programme on now
// over a blue band, its times and the minutes left, the next one, the clock, the date, the weather, the facts of the
// stream with its strength, and the colour keys. It is the info bar when zapping ("bar" = icone, through infoFor in
// InfoLine.kt), and the foot of the iCone channel list (IconeList.kt, which also has the logo boxes and the
// weather). Every size is that of a drawing 1280 × 720 wide, times "s", so that it looks the same on each screen.

// How many pixels of the screen one pixel of the drawing is.
internal fun iconeScale(w: Int, h: Int): Float = minOf(h / 720f, w / 860f)

// The size of the screen the app draws on.
internal fun screenOf(a: Activity): Pair<Int, Int> {
    val v = a.window.decorView
    val m = a.resources.displayMetrics
    return if (v.width > 0 && v.height > 0) Pair(v.width, v.height) else Pair(m.widthPixels, m.heightPixels)
}

// A shape filled from top to bottom with "colors" at "stops": with a point on its right ("point" = how far it
// goes in, 0 for none), a light band slanting over its left ("shine" = its width, 0 for none), and a thin line
// along its top ("top") or its bottom ("bottom") when their colour is not 0.
internal class Shade(
    private val colors: IntArray, private val stops: FloatArray,
    var point: Float = 0f, var shine: Float = 0f, private val top: Int = 0, private val bottom: Int = 0
) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(c: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        c.save()
        c.translate(bounds.left.toFloat(), bounds.top.toFloat())
        val p = Path()
        p.moveTo(0f, 0f)
        p.lineTo(w - point, 0f)
        if (point > 0) p.lineTo(w, h / 2)
        p.lineTo(w - point, h)
        p.lineTo(0f, h)
        p.close()
        paint.style = Paint.Style.FILL
        paint.shader = LinearGradient(0f, 0f, 0f, h, colors, stops, Shader.TileMode.CLAMP)
        c.drawPath(p, paint)
        paint.shader = null
        if (shine > 0) {
            val l = Path()
            l.moveTo(0f, 0f)
            l.lineTo(shine, 0f)
            l.lineTo(shine * 0.45f, h)
            l.lineTo(0f, h)
            l.close()
            paint.shader = LinearGradient(0f, 0f, shine, 0f, 0x29FFFFFF, 0x0DFFFFFF, Shader.TileMode.CLAMP)
            c.drawPath(l, paint)
            paint.shader = null
        }
        if (top != 0) { paint.color = top; c.drawRect(0f, 0f, w - point, 1.5f, paint) }
        if (bottom != 0) { paint.color = bottom; c.drawRect(0f, h - 1.5f, w, h, paint) }
        c.restore()
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// The strength of the stream: a dark track with a blue part.
internal class Strength : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var v = 0

    fun set(p: Int) { v = p.coerceIn(0, 100); invalidateSelf() }

    override fun draw(c: Canvas) {
        val b = bounds
        paint.shader = null
        paint.color = Color.parseColor("#3A3F4A")
        c.drawRect(b, paint)
        val r = b.left + b.width() * v / 100f
        paint.shader = LinearGradient(0f, b.top.toFloat(), 0f, b.bottom.toFloat(), Color.parseColor("#5FC0FF"), Color.parseColor("#1F7FE0"), Shader.TileMode.CLAMP)
        c.drawRect(b.left.toFloat(), b.top.toFloat(), r, b.bottom.toFloat(), paint)
        paint.shader = null
        paint.style = Paint.Style.STROKE
        paint.color = Color.parseColor("#556070")
        c.drawRect(b, paint)
        paint.style = Paint.Style.FILL
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

class IconeBar(private val a: Activity, private val box: LinearLayout?) : InfoView {
    private val prefs = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private var s = 1f
    private var width = 0
    private val sizers = ArrayList<() -> Unit>()
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

    // All of it, as wide as the screen less its edges and 206 high: the cell at the left over the start of the bar.
    val root = FrameLayout(a)
    private val bar = LinearLayout(a)
    private val barShade = Shade(intArrayOf(0xED3E424C.toInt(), 0xF01E2026.toInt(), 0xF00A0B0E.toInt()), floatArrayOf(0f, 0.3f, 1f), top = 0x73FFFFFF)
    private val cell = LinearLayout(a)
    private val cellShade = Shade(intArrayOf(0xFFA7B2C6.toInt(), 0xFF6D7890.toInt(), 0xFF3D4860.toInt(), 0xFF27304A.toInt()), floatArrayOf(0f, 0.4f, 0.72f, 1f))
    private val logo = LogoBox(a)
    private val num = text(46f, "#FFFFFF", true)
    private val title = text(32f, "#FFFFFF", true)
    private val res = chip(true)
    private val codec = chip(false)
    private val sound = chip(false)
    private val star = text(20f, "#FFD400")
    private val net = NetIcon()
    private val netView = ImageView(a)
    private val nowBand = text(20f, "#FFFFFF")
    private val nowRange = text(17f, "#2FA8FF")
    private val clock = text(34f, "#FFFFFF", true)
    private val left = text(17f, "#2FA8FF")
    private val date = text(17f, "#AEB6C4")
    private val nextTitle = text(16f, "#AEB6C4")
    private val nextRange = text(17f, "#AEB6C4")
    private val sky = text(17f, "#AEB6C4")
    private val group = text(15f, "#AEB6C4")
    private val stream = text(15f, "#AEB6C4")
    private val qText = text(15f, "#FFFFFF")
    private val strength = Strength()
    private val strengthView = View(a)
    private var channel: Channel? = null

    // What is shown in place of the channel's own category (the list's open category), when it is set.
    var groupName: String? = null
    private var size = ""
    private var coding = ""
    private var frames = ""
    private var bps = 0L

    private fun px(v: Float) = (v * s).toInt()

    private fun text(base: Float, color: String, bold: Boolean = false): TextView {
        val t = TextView(a)
        t.setTextColor(Color.parseColor(color))
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        t.isSingleLine = true
        t.ellipsize = TextUtils.TruncateAt.END
        t.includeFontPadding = false
        sizers.add { t.setTextSize(TypedValue.COMPLEX_UNIT_PX, base * s) }
        return t
    }

    // A small label such as HD: filled white, or only its edge.
    private fun chip(full: Boolean): TextView {
        val t = text(13f, if (full) "#111111" else "#8B93A3", true)
        val g = GradientDrawable()
        sizers.add {
            g.cornerRadius = 3 * s
            g.setColor(if (full) Color.parseColor("#F2F4F8") else Color.TRANSPARENT)
            g.setStroke(maxOf(1, (1.5f * s).toInt()), Color.parseColor(if (full) "#F2F4F8" else "#8B93A3"))
            t.setPadding(px(5f), px(1f), px(5f), px(1f))
        }
        t.background = g
        t.visibility = View.GONE
        return t
    }

    private fun lp(w: Int, h: Int, weight: Float = 0f) = LinearLayout.LayoutParams(w, h, weight)

    // A line of the bar with three columns: the words (as wide as is left), the times (250) and the clock's (160).
    private fun columns(h: Float, a1: View, a2: View, a3: View): LinearLayout {
        val r = LinearLayout(a)
        r.gravity = Gravity.CENTER_VERTICAL
        r.addView(a1, lp(0, wrap, 1f))
        r.addView(a2, lp(0, wrap))
        r.addView(a3, lp(0, wrap))
        sizers.add {
            r.layoutParams = lp(-1, px(h))
            (a2.layoutParams as LinearLayout.LayoutParams).also { it.width = px(250f); it.marginStart = px(12f) }
            (a3.layoutParams as LinearLayout.LayoutParams).also { it.width = px(160f); it.marginStart = px(12f) }
        }
        return r
    }

    init {
        root.layoutDirection = View.LAYOUT_DIRECTION_LTR
        for (t in listOf(clock, date, sky)) t.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        nowBand.gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL
        nextTitle.gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL
        group.gravity = Gravity.LEFT or Gravity.CENTER_VERTICAL
        nowBand.paintFlags = nowBand.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        val band = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor("#1F86EA"), Color.parseColor("#176BC8"), Color.parseColor("#00176BC8")))
        nowBand.background = band
        num.setShadowLayer(4f, 0f, 2f, Color.parseColor("#99000000"))

        // The bar.
        bar.orientation = LinearLayout.VERTICAL
        bar.background = barShade
        val top = LinearLayout(a)
        top.gravity = Gravity.CENTER_VERTICAL
        top.addView(title, lp(0, wrap, 1f))
        for (v in listOf(res, codec, sound, star)) top.addView(v, lp(wrap, wrap))
        netView.setImageDrawable(net)
        top.addView(netView, lp(0, 0))
        bar.addView(top)
        bar.addView(columns(38f, nowBand, nowRange, clock))
        bar.addView(columns(24f, View(a), left, date))
        bar.addView(columns(26f, nextTitle, nextRange, sky))
        val info = LinearLayout(a)
        info.gravity = Gravity.CENTER_VERTICAL
        info.addView(group, lp(0, wrap, 1f))
        info.addView(stream, lp(wrap, wrap))
        info.addView(qText, lp(wrap, wrap))
        strengthView.background = strength
        info.addView(strengthView, lp(0, 0))
        bar.addView(info)
        val keys = LinearLayout(a)
        keys.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        for ((col, word) in listOf("#E0383E" to R.string.packages, "#21A35B" to R.string.radio_tv, "#F2C418" to R.string.edit, "#2B7DE9" to R.string.settings)) {
            val mark = View(a)
            mark.background = GradientDrawable().also { it.setColor(Color.parseColor(col)); sizers.add { it.cornerRadius = 2 * s } }
            val label = text(14f, "#DFE6F2")
            label.text = a.getString(word)
            Fonts.fit(label)
            keys.addView(mark, lp(0, 0))
            keys.addView(label, lp(wrap, wrap))
            sizers.add {
                mark.layoutParams = lp(px(24f), px(10f)).also { it.marginStart = px(30f) }
                (label.layoutParams as LinearLayout.LayoutParams).marginStart = px(7f)
            }
        }
        bar.addView(keys)
        sizers.add {
            bar.setPadding(px(54f), px(6f), px(20f), 0)
            barShade.shine = 420 * s
            top.layoutParams = lp(-1, px(50f))
            title.setPadding(px(40f), 0, px(8f), 0)
            for (v in listOf(res, codec, sound, star)) (v.layoutParams as LinearLayout.LayoutParams).marginStart = px(10f)
            netView.layoutParams = lp(px(30f), px(22f)).also { it.marginStart = px(10f) }
            nowBand.setPadding(px(10f), px(3f), px(10f), px(3f))
            info.layoutParams = lp(-1, px(26f)).also { it.topMargin = px(6f) }
            (qText.layoutParams as LinearLayout.LayoutParams).marginStart = px(12f)
            strengthView.layoutParams = lp(px(130f), px(10f)).also { it.marginStart = px(12f) }
            keys.layoutParams = lp(-1, px(26f))
        }

        // The cell.
        cell.gravity = Gravity.CENTER_VERTICAL
        cell.background = cellShade
        cell.addView(logo, lp(0, 0))
        cell.addView(num, lp(wrap, wrap))
        sizers.add {
            cellShade.point = 34 * s
            cell.setPadding(px(10f), 0, px(34f), 0)
            logo.layoutParams = lp(px(80f), px(60f))
            (num.layoutParams as LinearLayout.LayoutParams).marginStart = px(14f)
        }

        root.addView(bar)
        root.addView(cell)
        box?.let {
            it.removeAllViews()
            it.background = null
            it.setPadding(0, 0, 0, 0)
            it.layoutDirection = View.LAYOUT_DIRECTION_LTR
            it.addView(root)
        }
    }

    // How many pixels of the screen one pixel of the drawing is, as last laid out.
    val scale get() = s

    // Lays it out for a screen "w" × "h" wide, when that has changed.
    fun place(w: Int, h: Int) {
        val n = iconeScale(w, h)
        if (n == s && w == width) return
        s = n
        width = w
        for (f in sizers) f()
        val all = w - px(48f)
        bar.layoutParams = FrameLayout.LayoutParams(all - px(306f), px(206f)).also { it.leftMargin = px(306f) }
        cell.layoutParams = FrameLayout.LayoutParams(px(340f), px(82f))
        // As the info bar of the screen: at the bottom, 24 in from the left and 40 up.
        box?.let { b ->
            (b.layoutParams as? FrameLayout.LayoutParams)?.let {
                it.width = ViewGroup.LayoutParams.WRAP_CONTENT
                it.height = ViewGroup.LayoutParams.WRAP_CONTENT
                it.gravity = Gravity.BOTTOM or Gravity.LEFT
                it.setMargins(px(24f), 0, 0, px(40f))
                b.layoutParams = it
            }
            root.layoutParams = LinearLayout.LayoutParams(all, px(206f))
        }
        channel?.let { logo.set(it, s, 16 * s) }
        tick()
    }

    private fun set(t: TextView, v: String) {
        t.text = v
        Fonts.fit(t)
    }

    // A new channel: its number on the list, logo, name and whether it is a favourite.
    override fun channel(c: Channel, index: Int) {
        channel = c
        val (w, h) = screenOf(a)
        place(w, h)
        logo.set(c, s, 16 * s)
        num.text = (index + 1).toString()
        set(title, c.name)
        star.text = "★"
        star.visibility = if (c.url in Lists.favs(a)) View.VISIBLE else View.GONE
        facts("", "", "", "", false, false)
        rate(0)
        tick()
    }

    // What the player says of the picture and the sound; "" for what it does not know yet.
    override fun facts(size: String, coding: String, frames: String, audio: String, isHdr: Boolean, isLive: Boolean) {
        this.size = size
        this.coding = coding
        this.frames = frames
        val p = Regex("(\\d{3,4})p").find(size)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val label = when { p == 0 -> ""; p >= 2000 -> "4K"; p >= 1400 -> "2K"; p >= 1000 -> "FHD"; p >= 700 -> "HD"; else -> "SD" }
        for ((t, v) in listOf(res to label, codec to coding, sound to audio)) {
            t.text = v
            t.visibility = if (v.isEmpty()) View.GONE else View.VISIBLE
        }
        streamLine()
    }

    override fun rate(bps: Long) {
        this.bps = bps
        streamLine()
    }

    private fun streamLine() {
        val f = listOf(size.substringAfterLast(' '), coding, frames).filter { it.isNotEmpty() }
        val r = rateText(bps)
        stream.text = (if (f.isEmpty()) "" else "[" + f.joinToString(" · ") + "]") + (if (r.isEmpty()) "" else " $r")
    }

    // The strength every two seconds; the clock, the guide and the weather go with it.
    override fun meters(s: Int, q: Int) {
        qText.text = "$q%"
        strength.set(q)
        tick()
    }

    fun tick() {
        val now = System.currentTimeMillis()
        val twelve = prefs.getBoolean("clock12", false)
        val hm = SimpleDateFormat(if (twelve) "hh:mm a" else "HH:mm", Locale.US)
        val c = SpannableString(SimpleDateFormat(if (twelve) "hh:mm a" else "HH:mm", Locale.US).format(Date(now)).lowercase(Locale.ROOT))
        if (twelve) c.setSpan(RelativeSizeSpan(0.5f), c.length - 3, c.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        clock.text = c
        date.text = SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date(now))
        sky.text = Weather.now(a)
        netView.visibility = View.VISIBLE
        net.kind = netKind(a)
        val ch = channel
        set(group, groupName ?: ch?.group ?: "")
        val (on, next) = if (ch == null || !prefs.getBoolean("epg_on", true)) Pair(null, null) else Epg.of(ch, now)
        if (on != null) {
            set(nowBand, on.title)
            nowBand.background.alpha = 255
            nowRange.text = hm.format(Date(on.start)) + " ~ " + hm.format(Date(on.stop))
            set(left, ((on.stop - now + 59_999) / 60_000).toString() + " خولەک ماوە")
        } else {
            nowBand.text = ""
            nowBand.background.alpha = 0
            nowRange.text = ""
            left.text = ""
        }
        if (next != null) {
            set(nextTitle, next.title)
            nextRange.text = hm.format(Date(next.start)) + " ~ " + hm.format(Date(next.stop))
        } else {
            nextTitle.text = ""
            nextRange.text = ""
        }
    }
}
