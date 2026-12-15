package com.hawez.iptv

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.graphics.Outline
import android.view.ViewOutlineProvider
import coil.load
import android.widget.TextView

// The look of «شانی ئاینی» (Shoulder.kt), design «A»: deep green with a faint gold pattern, the prayer times in a
// glass card on the left with a small gold crescent counting down to the next call, the panel's adverts and the
// Telegram channel under them; under the picture the dhikr one at a time in a card (CgLine), the prayers (دوعا) in a
// running line, and the running line of the notices.
// Every size is in "u": one 960th of the screen's width (one 540th of its height for heights), so it looks the same
// on every screen. Everything is kept 2% inside the screen's edges, as some TVs cut a little of them away.
object ShoulderLook {
    const val GOLD = 0xFFC9A44C.toInt()
    const val GOLD_HI = 0xFFE9C76A.toInt()
    const val GOLD_LO = 0xFFB8902F.toInt()
    const val GREEN = 0xFF06281F.toInt()
    const val DEEP = 0xFF03170F.toInt()
    const val CREAM = 0xFFF3EBD2.toInt()

    fun goldBar(r: Float): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(GOLD_HI, GOLD_LO)).also { it.cornerRadius = r }

    fun round(fill: Int, r: Float, stroke: Int = 0, sw: Int = 0): GradientDrawable =
        GradientDrawable().also { it.setColor(fill); it.cornerRadius = r; if (sw > 0) it.setStroke(sw, stroke) }

    // The glass card: a little light from the top left, a gold edge.
    fun glass(r: Float, sw: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0x1FFFFFFF, 0x08FFFFFF)).also {
            it.cornerRadius = r
            it.setStroke(sw, 0x8CC9A44C.toInt())
        }

    // The font of the Quran and the dhikr (assets/quran/Amiri-Bold.ttf). Without it, the phone's own serif.
    private var amiri: Typeface? = null
    private var looked = false
    fun arabic(c: Context): Typeface {
        if (!looked) {
            looked = true
            amiri = try { Typeface.createFromAsset(c.assets, "quran/Amiri-Bold.ttf") } catch (_: Exception) { null }
        }
        return amiri ?: Typeface.create(Typeface.SERIF, Typeface.BOLD)
    }

    // Written with its vowel marks (Quran, hadith in Arabic): then it takes the Arabic font.
    fun marked(s: CharSequence): Boolean = s.any { it.code in 0x064B..0x0652 || it.code == 0x0670 }

    fun text(c: Context, px: Float, color: Int, bold: Boolean = false): TextView {
        val t = TextView(c)
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px)
        t.setTextColor(color)
        t.includeFontPadding = false
        t.setSingleLine(true)
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        return t
    }

    // A part of the shoulder put at its place, in pixels from the screen's top left.
    fun place(v: android.view.View, x: Int, y: Int, w: Int, hh: Int) {
        val lp = v.layoutParams as? FrameLayout.LayoutParams ?: FrameLayout.LayoutParams(w, hh)
        if (lp.width == w && lp.height == hh && lp.leftMargin == x && lp.topMargin == y) return
        lp.width = w
        lp.height = hh
        lp.leftMargin = x
        lp.topMargin = y
        lp.gravity = Gravity.TOP or Gravity.LEFT
        v.post { v.layoutParams = lp }
    }

    // The green of the prayers' tag (دوعا), as the gold bar is the dhikr's.
    fun greenBar(): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFF1E7A5A.toInt(), 0xFF0F4A36.toInt()))

    // Its corners cut round, "r" pixels.
    fun clip(v: View, r: Float) {
        v.clipToOutline = true
        v.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(w: View, o: Outline) { o.setRoundRect(0, 0, w.width, w.height, r) }
        }
    }

    // A line under the picture (Shoulder.kt): its tag on the right («📿 زیکر»…) and, for the notices, the clock on the
    // left in a small gold-edged shape, over the words, which run from edge to edge under them and come out right at
    // the clock's edge ("inset" keeps a card's words clear of the tag).
    fun lane(a: Context, u: Float, tag: View, run: View, deep: Boolean, end: TextView? = null, inset: Boolean = false): FrameLayout {
        fun px(v: Float) = (v * u).toInt()
        val l = FrameLayout(a)
        val fill = if (deep) DEEP else 0xFF0A3A2C.toInt()
        l.background = round(fill, 12 * u, if (deep) 0x73C9A44C else 0x8CC9A44C.toInt(), px(1f).coerceAtLeast(1))
        clip(l, 12 * u)
        l.addView(run, FrameLayout.LayoutParams(-1, -1).also { if (inset) { it.rightMargin = px(116f); it.leftMargin = px(12f) } })
        if (tag is TextView) tag.gravity = Gravity.CENTER
        tag.elevation = 2 * u
        l.addView(tag, FrameLayout.LayoutParams(px(104f), -1, Gravity.RIGHT))
        if (end != null) {
            val hold = FrameLayout(a)
            hold.background = round(fill, 0f)
            hold.elevation = 2 * u
            hold.setPadding(px(6f), px(3f), 0, px(3f))
            end.background = round(0x1FE9C76A, 8 * u, 0xB3C9A44C.toInt(), px(1f).coerceAtLeast(1))
            end.setPadding(px(9f), 0, px(9f), 0)
            hold.addView(end, FrameLayout.LayoutParams(-2, -1))
            l.addView(hold, FrameLayout.LayoutParams(-2, -1, Gravity.LEFT))
        }
        Fonts.watch(tag)
        return l
    }

    // The notices' tag: the Hawez H in its purple square, and «هاوێز», on gold.
    fun hawezTag(c: Context, u: Float): android.widget.LinearLayout {
        val t = android.widget.LinearLayout(c)
        t.layoutDirection = View.LAYOUT_DIRECTION_RTL
        t.gravity = Gravity.CENTER
        t.background = goldBar(0f)
        val mark = ImageView(c)
        mark.setImageResource(R.drawable.logo_h)
        mark.setPadding((3 * u).toInt(), (3 * u).toInt(), (3 * u).toInt(), (3 * u).toInt())
        mark.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF9B3FB5.toInt(), 0xFF3A3FB0.toInt())).also { it.cornerRadius = 5 * u }
        t.addView(mark, android.widget.LinearLayout.LayoutParams((19 * u).toInt(), (19 * u).toInt()))
        t.addView(text(c, 13 * u, GREEN, true).also { it.text = "هاوێز" }, android.widget.LinearLayout.LayoutParams(-2, -2).also { it.marginStart = (6 * u).toInt() })
        return t
    }

    // The largest size, "max" at most, at which a line of words, its vowel marks too, takes no more than three
    // quarters of "h" pixels: it sits in the middle of its line with room above and under it.
    fun fitH(t: TextView, max: Float, h: Int) {
        var px = max
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px)
        while (h > 0 && px > 8 && t.paint.fontMetrics.let { it.bottom - it.top } > h * 0.75f) { px *= 0.94f; t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px) }
    }

    // The kinds of the panel's lines, as the dhikr card names them.
    val KINDS = mapOf("zikr" to "زیکر", "ayah" to "ئایەت", "hadith" to "فەرموودە", "dua" to "دوعا", "name" to "ناوەکانی خوا")

    // A time of day in hours as "HH:MM".
    fun hm(x: Double): String {
        val m = Math.round(((x % 24) + 24) % 24 * 60).toInt() % (24 * 60)
        return String.format(java.util.Locale.US, "%02d:%02d", m / 60, m % 60)
    }
}

// The green behind everything, with eight-pointed stars in faint gold, as tiles of "size" pixels.
class StarBack(size: Int) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    init {
        val s = size.coerceAtLeast(8)
        val b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawColor(ShoulderLook.GREEN)
        val k = s / 60f
        val l = Paint(Paint.ANTI_ALIAS_FLAG)
        l.style = Paint.Style.STROKE
        l.strokeWidth = k
        l.color = 0x1FC9A44C
        val star = Path()
        val pts = floatArrayOf(30f, 4f, 37.6f, 22.4f, 56f, 30f, 37.6f, 37.6f, 30f, 56f, 22.4f, 37.6f, 4f, 30f, 22.4f, 22.4f)
        star.moveTo(pts[0] * k, pts[1] * k)
        var i = 2
        while (i < pts.size) { star.lineTo(pts[i] * k, pts[i + 1] * k); i += 2 }
        star.close()
        c.drawPath(star, l)
        c.save()
        c.rotate(45f, 30 * k, 30 * k)
        c.drawRect(14 * k, 14 * k, 46 * k, 46 * k, l)
        c.restore()
        c.drawCircle(30 * k, 30 * k, 6 * k, l)
        p.shader = BitmapShader(b, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }
    override fun draw(c: Canvas) { c.drawRect(bounds, p) }
    override fun setAlpha(a: Int) { p.alpha = a }
    override fun setColorFilter(f: ColorFilter?) { p.colorFilter = f }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.OPAQUE
}

// The crescent: a gold arc, open at the bottom, that fills from the last call to the next, with a soft glow.
class Crescent(c: Context) : View(c) {
    private var part = 0f
    private val track = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gold = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        for (p in listOf(track, gold)) { p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND }
        track.color = 0x1FFFFFFF
        gold.color = ShoulderLook.GOLD_HI
    }
    fun set(f: Float) {
        val v = f.coerceIn(0f, 1f)
        if (Math.abs(v - part) < 0.001f) return
        part = v
        invalidate()
    }
    override fun onDraw(cv: Canvas) {
        val s = minOf(width, height).toFloat()
        if (s <= 0f) return
        val st = s * 0.085f
        gold.strokeWidth = st
        track.strokeWidth = st
        gold.setShadowLayer(st * 0.7f, 0f, 0f, 0xB3E9C76A.toInt())
        val r = s / 2 - st
        box.set(width / 2f - r, height / 2f - r, width / 2f + r, height / 2f + r)
        cv.drawArc(box, 140f, 260f, false, track)
        if (part > 0f) cv.drawArc(box, 140f, 260f * part, false, gold)
    }
}

// Telegram's mark: a blue circle with a white paper plane.
class TgMark(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val plane = Path()
    override fun onDraw(cv: Canvas) {
        val s = minOf(width, height).toFloat()
        if (s <= 0f) return
        val k = s / 24f
        p.color = 0xFF2AABEE.toInt()
        cv.drawCircle(width / 2f, height / 2f, s / 2, p)
        plane.reset()
        val ox = (width - s) / 2
        val oy = (height - s) / 2
        val pts = floatArrayOf(5.5f, 11.8f, 16.5f, 7.5f, 17.3f, 8.4f, 15.4f, 17.2f, 14.4f, 17.7f, 11.6f, 15.6f, 10.2f, 16.9f, 9.6f, 17.2f, 9.8f, 14.3f, 15.1f, 9.5f, 8.5f, 13.6f, 5.7f, 12.7f)
        plane.moveTo(ox + pts[0] * k, oy + pts[1] * k)
        var i = 2
        while (i < pts.size) { plane.lineTo(ox + pts[i] * k, oy + pts[i + 1] * k); i += 2 }
        plane.close()
        p.color = Color.WHITE
        cv.drawPath(plane, p)
    }
}

// A line that runs across its lane without stopping, from the left edge to the right, as Kurdish is read.
// The words are drawn once and moved, so it runs smoothly at the screen's own rate (Android's marquee does not).
class RunLine(c: Context, private val speed: Float) : FrameLayout(c) {
    val words: TextView = TextView(c)
    private var run: ValueAnimator? = null
    // The largest size of the words; they are made smaller when they would not keep inside the line.
    var max = 0f
    init {
        clipChildren = true
        layoutDirection = LAYOUT_DIRECTION_LTR
        words.setSingleLine(true)
        words.includeFontPadding = true
        addView(words, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.LEFT or Gravity.TOP))
    }
    fun say(s: CharSequence) {
        if (words.text.toString() == s.toString() && run != null) return
        words.text = s
        post { start() }
    }
    // The letters themselves, marks and all (an Arabic font's own height is much taller than its letters), are kept
    // to four fifths of the line's height and put in its middle.
    private fun start() {
        run?.cancel()
        val wide = width.toFloat()
        val high = height
        if (wide <= 0f || high <= 0) { post { start() }; return }
        val ink = android.graphics.Rect()
        val t = words.text.toString()
        var px = if (max > 0f) max else words.textSize
        while (true) {
            words.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px)
            words.paint.getTextBounds(t, 0, t.length, ink)
            if (px <= 8f || ink.height() <= high * 0.8f) break
            px *= 0.94f
        }
        words.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED)
        val len = words.measuredWidth.toFloat()
        (words.layoutParams as LayoutParams).let { it.width = words.measuredWidth; it.height = words.measuredHeight }
        words.requestLayout()
        val base = words.paddingTop - words.paint.fontMetricsInt.top
        words.translationY = high / 2f - (base + (ink.top + ink.bottom) / 2f)
        val a = ValueAnimator.ofFloat(-len, wide)
        a.duration = ((wide + len) / speed * 1000).toLong().coerceAtLeast(12000)
        a.repeatCount = ValueAnimator.INFINITE
        a.interpolator = LinearInterpolator()
        a.addUpdateListener { words.translationX = it.animatedValue as Float }
        a.start()
        run = a
    }
    fun stop() { run?.cancel(); run = null }
    override fun onDetachedFromWindow() { stop(); super.onDetachedFromWindow() }
}

// The panel's adverts under the prayer times: its pictures, one after another, each for its own seconds, with a
// small «ڕیکلام» on it and a dot for each. When it has come, the next picture slides in from the right over the old
// one, which moves a little away and fades, and settles from a slight zoom. A picture once come is kept by the app.
class AdBox(c: Context, private val u: Float) : FrameLayout(c) {
    private val pics = listOf(ImageView(c), ImageView(c))
    private var front = 0
    private val dots = android.widget.LinearLayout(c)
    private var urls: List<String> = emptyList()
    private var secs: List<Int> = emptyList()
    private var at = 0
    private var since = 0L

    init {
        for (p in pics) { p.scaleType = ImageView.ScaleType.CENTER_CROP; addView(p, LayoutParams(-1, -1)) }
        val tag = ShoulderLook.text(c, 9 * u, Color.WHITE)
        tag.text = "ڕیکلام"
        Fonts.fit(tag)
        tag.background = ShoulderLook.round(0x59000000, 6 * u)
        tag.setPadding((6 * u).toInt(), (1 * u).toInt(), (6 * u).toInt(), (1 * u).toInt())
        addView(tag, LayoutParams(-2, -2, Gravity.TOP or Gravity.LEFT).also { it.leftMargin = (6 * u).toInt(); it.topMargin = (6 * u).toInt() })
        // Above the pictures, whichever is in front.
        tag.elevation = 1f
        dots.elevation = 1f
        dots.layoutDirection = LAYOUT_DIRECTION_LTR
        addView(dots, LayoutParams(-2, -2, Gravity.TOP or Gravity.RIGHT).also { it.rightMargin = (9 * u).toInt(); it.topMargin = (10 * u).toInt() })
        foreground = ShoulderLook.round(0, 14 * u, 0x99C9A44C.toInt(), (1 * u).toInt().coerceAtLeast(1))
        ShoulderLook.clip(this, 14 * u)
        elevation = 6 * u
    }

    // The adverts of the panel ([{u, s}]); none: the box is not shown.
    fun set(l: org.json.JSONArray?) {
        val nu = ArrayList<String>()
        val ns = ArrayList<Int>()
        for (i in 0 until (l?.length() ?: 0)) {
            val o = l!!.optJSONObject(i) ?: continue
            val x = o.optString("u")
            if (x.startsWith("https://")) { nu.add(x); ns.add(o.optInt("s", 8).coerceIn(3, 60)) }
        }
        visibility = if (nu.isEmpty()) GONE else VISIBLE
        if (nu == urls) { secs = ns; return }
        urls = nu
        secs = ns
        at = 0
        since = 0L
        dots.removeAllViews()
        if (urls.size > 1) for (i in urls.indices) dots.addView(View(context), android.widget.LinearLayout.LayoutParams((4 * u).toInt(), (4 * u).toInt()).also { it.marginStart = (4 * u).toInt() })
    }

    // Every second (Shoulder.kt): the next picture when this one's time is up.
    fun tick(now: Long) {
        if (urls.isEmpty()) return
        if (since != 0L && now - since < secs[at] * 1000L) return
        val first = since == 0L
        if (!first) at = (at + 1) % urls.size
        since = now
        val old = pics[front]
        val new = pics[1 - front]
        if (first) { old.load(urls[at]); old.alpha = 1f; new.alpha = 0f; dot(); return }
        new.load(urls[at]) {
            listener(onSuccess = { _, _ ->
                front = 1 - front
                new.bringToFront()
                val w = width.toFloat()
                new.translationX = w
                new.alpha = 1f
                new.scaleX = 1.08f
                new.scaleY = 1.08f
                new.animate().translationX(0f).setDuration(650).setInterpolator(android.view.animation.DecelerateInterpolator(1.6f))
                    .withEndAction { new.animate().scaleX(1f).scaleY(1f).setDuration(900).start() }.start()
                old.animate().translationX(-w * 0.35f).alpha(0f).setDuration(650).withEndAction { old.translationX = 0f }.start()
                dot()
            })
        }
    }

    private fun dot() {
        for (i in 0 until dots.childCount) {
            val d = dots.getChildAt(i)
            d.background = ShoulderLook.round(if (i == at) Color.WHITE else 0x80FFFFFF.toInt(), 2 * u)
            d.layoutParams = d.layoutParams.also { it.width = ((if (i == at) 14 else 4) * u).toInt() }
        }
    }
}

// The card of the dhikr: one line of the panel at a time, as large as fits on one line ("max" pixels at most); a new
// one comes up from under the old one, which goes up and away. Lines with vowel marks take the Arabic font.
class CgLine(c: Context, private val u: Float, private val max: Float) : FrameLayout(c) {
    val words: TextView = ShoulderLook.text(c, max, ShoulderLook.CREAM, true)
    private var said = ""

    init {
        layoutDirection = LAYOUT_DIRECTION_RTL
        clipChildren = true
        words.includeFontPadding = true
        words.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        words.textDirection = TEXT_DIRECTION_RTL
        addView(words, LayoutParams(-1, -1))
    }

    private fun put(x: String) {
        words.text = x
        val ar = ShoulderLook.marked(x)
        words.typeface = if (ar) ShoulderLook.arabic(context) else Typeface.DEFAULT_BOLD
        if (!ar) Fonts.fit(words)
        var px = max
        words.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px)
        ShoulderLook.fitH(words, max, height)
        px = words.textSize
        val room = width - 8 * u
        while (room > 0 && px > 10 * u && words.paint.measureText(x) > room) { px -= u; words.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, px) }
    }

    fun show(x: String) {
        if (said == x) return
        val first = said.isEmpty() || width == 0
        said = x
        if (first) { put(x); post { put(x) }; return }
        val d = 16 * u
        words.animate().cancel()
        words.animate().translationY(-d).alpha(0f).setDuration(220).withEndAction {
            put(x)
            words.translationY = d
            words.animate().translationY(0f).alpha(1f).setDuration(320).start()
        }.start()
    }
}
