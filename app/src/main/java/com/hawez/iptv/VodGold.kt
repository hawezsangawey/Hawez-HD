package com.hawez.iptv

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load

// «تاجی زێڕین», the royal look of Hawez VOD: what its pages are made of (VodActivity.kt, VodInfo.kt, VodEpisodes.kt).
// Everything is measured from the screen: "k" is 1 on a TV, more on a large tablet, less on a small phone.
class VodGold(val a: Activity) {
    companion object {
        const val Y = 0xFFFFD400.toInt()
        const val INK = 0xFF0A1A44.toInt()
        const val NIGHT = 0xFF050B1E.toInt()
        const val SOFT = 0xFFC9D3EE.toInt()
        private val GR = intArrayOf(0xFF7C2D12.toInt(), 0xFF1E3A8A.toInt(), 0xFF4C1D95.toInt(), 0xFF064E3B.toInt(), 0xFF7F1D1D.toInt(), 0xFF0C4A6E.toInt())
    }

    private val m = a.resources.displayMetrics
    val w = m.widthPixels / m.density
    val h = m.heightPixels / m.density
    val tall = h > w
    val k = (if (tall) w / 400f else minOf(h / 540f, w / 960f)).coerceIn(.8f, 1.6f)
    // An old or weak device: the posters are not turned.
    val weak = (a.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice

    fun dp(v: Float) = (v * k * m.density).toInt()

    fun text(s: String, sp: Float, c: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also { t ->
        t.text = s
        t.setTextColor(c)
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, sp * k * m.scaledDensity)
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(t)
    }
    fun put(t: TextView, s: String) { if (t.text.toString() != s) { t.text = s; Fonts.fit(t) } }

    fun round(c: Int, r: Float, stroke: Float = 0f, sc: Int = 0) =
        GradientDrawable().also { g -> g.setColor(c); g.cornerRadius = dp(r).toFloat(); if (stroke > 0) g.setStroke(dp(stroke), sc) }

    fun gold(r: Float) = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFFFFF1A6.toInt(), 0xFFD9A100.toInt(), 0xFFFFE36B.toInt(), 0xFFA87400.toInt()))
        .also { g -> g.cornerRadius = dp(r).toFloat() }

    fun crown() = View(a).also { it.background = VodCrown() }

    // The page's ground: the picture of the film chosen, so small that it is soft when it fills the screen, under a
    // dark blue shade. "paint" changes it.
    inner class Back(root: FrameLayout) {
        private val pic = ImageView(a)
        private var on = ""
        init {
            root.setBackgroundColor(NIGHT)
            pic.scaleType = ImageView.ScaleType.CENTER_CROP
            pic.alpha = .55f
            root.addView(pic, FrameLayout.LayoutParams(-1, -1))
            root.addView(View(a).also { v -> v.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xC0050B1E.toInt(), 0x80050B1E.toInt(), 0xF5050B1E.toInt())) }, FrameLayout.LayoutParams(-1, -1))
        }
        fun paint(u: String) {
            if (u == on) return
            on = u
            if (u.isEmpty()) pic.setImageDrawable(null) else pic.load(u) { size(28, 40); crossfade(400) }
        }
    }

    // One button of a row: glass, or yellow ("main"); the one the remote is on is yellow with a white ring.
    fun button(s: String, main: Boolean = false, act: (TextView) -> Unit): TextView {
        val t = text(s, 15f, if (main) INK else Color.WHITE, true)
        t.gravity = Gravity.CENTER
        t.isFocusable = true
        t.maxLines = 1
        t.setPadding(dp(18f), 0, dp(18f), 0)
        t.minHeight = dp(38f)
        val idle = if (main) round(Y, 10f) else round(0x26FFFFFF, 10f, 1f, 0x38FFFFFF)
        t.background = idle
        t.setOnFocusChangeListener { _, has ->
            t.background = if (has) round(Y, 10f, 2.5f, Color.WHITE) else idle
            t.setTextColor(if (has || main) INK else Color.WHITE)
        }
        t.setOnClickListener { act(t) }
        return t
    }

    // One of several, of which one is chosen (a category, a season): paint(chip, chosen).
    fun chip(s: String, act: () -> Unit): TextView {
        val t = text(s, 13f, Color.WHITE)
        t.gravity = Gravity.CENTER
        t.isFocusable = true
        t.maxLines = 1
        t.setPadding(dp(15f), dp(6f), dp(15f), dp(6f))
        t.setOnFocusChangeListener { _, _ -> paint(t, t.isSelected) }
        t.setOnClickListener { act() }
        paint(t, false)
        return t
    }
    fun paint(t: TextView, on: Boolean) {
        t.isSelected = on
        t.setTextColor(if (t.hasFocus()) INK else if (on) Y else Color.WHITE)
        t.background = if (t.hasFocus()) round(Y, 99f, 2f, Color.WHITE) else if (on) round(0x1FFFD400, 99f, 1.5f, Y) else round(0x1AFFFFFF, 99f, 1f, 0x29FFFFFF)
    }

    // A small word in a box: «دۆبلاژ», «نوێ» …
    fun tag(s: String) = text(s, 11f).also { t -> t.setPadding(dp(7f), dp(1f), dp(7f), dp(1f)); t.background = round(0, 5f, 1f, 0x73FFFFFF) }

    // A card: its picture, its name at the foot, how much was watched, ✓ when watched to the end, «نوێ», and its
    // place in the ten best on a golden coin. The view's tag is its name.
    fun card(pic: String, name: String, i: Int, part: Float = 0f, seen: Boolean = false, fresh: Boolean = false, small: String = ""): FrameLayout {
        val c = FrameLayout(a)
        c.background = round(GR[i % GR.size], 10f)
        c.clipToOutline = true
        val img = ImageView(a)
        img.scaleType = ImageView.ScaleType.CENTER_CROP
        if (pic.isNotEmpty()) img.load(pic) { crossfade(true) }
        c.addView(img, FrameLayout.LayoutParams(-1, -1))
        if (seen) c.addView(View(a).also { v -> v.setBackgroundColor(0x80050B1E.toInt()) }, FrameLayout.LayoutParams(-1, -1))
        val foot = LinearLayout(a)
        foot.orientation = LinearLayout.VERTICAL
        foot.gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
        foot.setPadding(dp(8f), dp(28f), dp(8f), dp(if (part > 0f) 12f else 9f))
        foot.background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xE6000000.toInt(), 0x99000000.toInt(), 0))
        val n = text(name, 14f, bold = true)
        n.maxLines = 2
        n.gravity = Gravity.CENTER
        n.ellipsize = TextUtils.TruncateAt.END
        foot.addView(n)
        if (small.isNotEmpty()) foot.addView(text(small, 11f, SOFT).also { t -> t.maxLines = 1 })
        c.addView(foot, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        if (seen) c.addView(text("✓", 20f, Y, true).also { t -> t.gravity = Gravity.CENTER; t.background = round(0x66050B1E, 99f, 2f, Y) }, FrameLayout.LayoutParams(dp(40f), dp(40f), Gravity.CENTER))
        if (fresh) c.addView(text("نوێ", 11f, INK, true).also { t -> t.background = round(Y, 5f); t.setPadding(dp(8f), dp(1f), dp(8f), dp(1f)) },
            FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.RIGHT).also { l -> l.setMargins(0, dp(7f), dp(7f), 0) })
        if (part > 0f) {
            val track = LinearLayout(a)
            track.layoutDirection = View.LAYOUT_DIRECTION_LTR
            track.setBackgroundColor(0x55FFFFFF)
            track.addView(View(a).also { v -> v.setBackgroundColor(Y) }, LinearLayout.LayoutParams(0, -1, part))
            track.addView(View(a), LinearLayout.LayoutParams(0, -1, 1f - part))
            c.addView(track, FrameLayout.LayoutParams(-1, dp(4f), Gravity.BOTTOM))
        }
        c.tag = foot
        return c
    }

    // A card of a row, for the remote: a golden ring round the one it is on. "place": its coin (0: none).
    fun rowCard(c: FrameLayout, w: Float, h: Float, place: Int = 0, on: () -> Unit, act: () -> Unit): View {
        c.isFocusable = true
        val out = FrameLayout(a)
        out.clipChildren = false
        out.clipToPadding = false
        out.setPadding(dp(5f), dp(12f), dp(10f), dp(5f))
        out.addView(c, FrameLayout.LayoutParams(dp(w), dp(h)))
        if (place > 0) {
            val coin = text(place.toString(), 17f, INK, true)
            coin.gravity = Gravity.CENTER
            coin.includeFontPadding = false
            coin.background = gold(99f).also { g -> g.setStroke(dp(1.5f), NIGHT) }
            out.addView(coin, FrameLayout.LayoutParams(dp(36f), dp(36f), Gravity.TOP or Gravity.RIGHT).also { l -> l.setMargins(0, -dp(9f), -dp(7f), 0) })
        }
        c.setOnFocusChangeListener { _, has ->
            c.foreground = if (has) round(0, 10f, 3.5f, Y) else null
            out.animate().scaleX(if (has) 1.05f else 1f).scaleY(if (has) 1.05f else 1f).setDuration(140).start()
            if (has) on()
        }
        c.setOnClickListener { act() }
        return out
    }

    // A line that may be wider than the screen, moved by a finger or by the remote.
    fun side(row: View): HorizontalScrollView {
        val s = HorizontalScrollView(a)
        s.isHorizontalScrollBarEnabled = false
        s.layoutDirection = View.LAYOUT_DIRECTION_RTL
        s.addView(row)
        return s
    }

    // A row: its name (a crown before the first ones), and its cards.
    fun row(to: LinearLayout, title: String, l: List<View>, crown: Boolean = false) {
        if (l.isEmpty()) return
        val side = dp(if (tall) 14f else 32f)
        if (title.isNotEmpty()) {
            val h = LinearLayout(a)
            h.gravity = Gravity.CENTER_VERTICAL
            if (crown) h.addView(crown(), LinearLayout.LayoutParams(dp(22f), dp(17f)).also { it.marginEnd = dp(8f) })
            h.addView(text(title, 17f, bold = true))
            h.setPadding(side, 0, side, 0)
            to.addView(h, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(20f) })
        }
        val line = LinearLayout(a)
        line.layoutDirection = View.LAYOUT_DIRECTION_RTL
        line.clipChildren = false
        line.setPadding(side, 0, side, dp(4f))
        l.forEach { line.addView(it) }
        val s = side(line)
        s.isFillViewport = true
        to.addView(s, LinearLayout.LayoutParams(-1, -2))
        s.post { if (!s.hasFocus()) s.scrollTo(line.width, 0) }
    }
}

// The crown over the poster chosen.
class VodCrown : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val s = Path()
    override fun draw(c: Canvas) {
        val b = bounds
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        val r = h * .085f
        p.color = VodGold.Y
        s.rewind()
        s.moveTo(w * .16f, h * .80f); s.lineTo(w * .06f, h * .30f); s.lineTo(w * .30f, h * .55f); s.lineTo(w * .5f, h * .14f)
        s.lineTo(w * .70f, h * .55f); s.lineTo(w * .94f, h * .30f); s.lineTo(w * .84f, h * .80f); s.close()
        c.save()
        c.translate(b.left.toFloat(), b.top.toFloat())
        c.drawPath(s, p)
        c.drawRect(w * .16f, h * .86f, w * .84f, h * .97f, p)
        c.drawCircle(w * .06f, h * .26f, r, p)
        c.drawCircle(w * .5f, h * .10f, r, p)
        c.drawCircle(w * .94f, h * .26f, r, p)
        c.restore()
    }
    override fun setAlpha(a: Int) { p.alpha = a }
    override fun setColorFilter(f: ColorFilter?) { p.colorFilter = f }
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
