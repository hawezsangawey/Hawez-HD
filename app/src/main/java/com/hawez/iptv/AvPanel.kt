package com.hawez.iptv

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// What the window of the sound and the subtitles (Tracks.kt) and the page of the subtitles' look (SubsPage.kt) are
// built with: signs, words, rows, chips and the line of keys, in the colours of the look chosen (Looks.kt).

// A sign on a grid of 24 × 24.
class AvIcon(private val kind: String, private val color: Int = Color.WHITE) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    private fun line(vararg f: Float) { path.moveTo(f[0], f[1]); var i = 2; while (i < f.size) { path.lineTo(f[i], f[i + 1]); i += 2 } }
    private fun box(l: Float, t: Float, r: Float, b: Float, c: Float) = path.addRoundRect(RectF(l, t, r, b), c, c, Path.Direction.CW)
    private fun dot(x: Float, y: Float, r: Float) = path.addCircle(x, y, r, Path.Direction.CW)

    init {
        when (kind) {
            "sound" -> {
                line(4f, 9.5f, 7.5f, 9.5f, 12f, 5.5f, 12f, 18.5f, 7.5f, 14.5f, 4f, 14.5f, 4f, 9.5f); path.close()
                path.addArc(RectF(11f, 9f, 17f, 15f), -45f, 90f); path.addArc(RectF(8.5f, 5.5f, 21.5f, 18.5f), -45f, 90f)
            }
            "subs" -> { box(3f, 5f, 21f, 19f, 3f); line(7f, 11f, 11f, 11f); line(14f, 11f, 17f, 11f); line(7f, 15f, 14f, 15f) }
            "none" -> { dot(12f, 12f, 8f); line(6.5f, 6.5f, 17.5f, 17.5f) }
            "set" -> { line(4f, 7f, 13f, 7f); line(17f, 7f, 20f, 7f); line(4f, 17f, 7f, 17f); line(11f, 17f, 20f, 17f); dot(15f, 7f, 2f); dot(9f, 17f, 2f) }
            "size" -> { line(3f, 18f, 8f, 6f, 13f, 18f); line(4.8f, 14f, 11.2f, 14f); line(15f, 18f, 18f, 11f, 21f, 18f); line(16.2f, 15.5f, 19.8f, 15.5f) }
            "color" -> { path.moveTo(12f, 3f); path.cubicTo(16f, 8f, 18f, 10.5f, 18f, 14f); path.arcTo(RectF(6f, 8f, 18f, 20f), 0f, 180f); path.cubicTo(6f, 10.5f, 8f, 8f, 12f, 3f); path.close() }
            "back" -> box(3f, 7f, 21f, 17f, 2f)
            "edge" -> { line(6f, 19f, 12f, 5f, 18f, 19f); line(8.5f, 14f, 15.5f, 14f) }
            "place" -> { box(4f, 4f, 20f, 20f, 3f); line(8f, 16f, 16f, 16f) }
            "check" -> line(5f, 12.5f, 9.5f, 17f, 19f, 7.5f)
            "clock" -> { dot(12f, 12f, 8.5f); line(12f, 7.5f, 12f, 12f, 15f, 14f) }
            "left" -> line(14.5f, 6f, 8.5f, 12f, 14.5f, 18f)
            else -> line(9.5f, 6f, 15.5f, 12f, 9.5f, 18f)
        }
    }

    override fun draw(c: Canvas) {
        val b = bounds
        val k = minOf(b.width(), b.height()) / 24f
        c.save()
        c.translate(b.exactCenterX() - 12 * k, b.exactCenterY() - 12 * k)
        c.scale(k, k)
        p.style = Paint.Style.STROKE
        p.strokeWidth = if (kind == "check") 3f else 2f
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.color = color
        c.drawPath(path, p)
        c.restore()
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

class AvUi(val a: Activity) {
    companion object { const val PALE = 0xBFFFFFFF.toInt() }

    private val dm = a.resources.displayMetrics
    val touch = a.packageManager.hasSystemFeature("android.hardware.touchscreen")
    // A screen held upright.
    val tall = dm.heightPixels > dm.widthPixels
    // Drawn on a screen 540 high; not smaller than a finger and an eye need on a phone.
    val k = maxOf(minOf(dm.widthPixels, dm.heightPixels) / 540f, dm.density * .85f)
    private val lang = Lang.code(a)
    val rtl = lang != "en"
    val dir = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
    val look = Looks.now(a)

    fun u(v: Float) = (v * k + .5f).toInt()
    fun say(ku: String, ar: String, en: String) = when (lang) { "ar" -> ar; "en" -> en; else -> ku }

    // The colours of the channel card, all but solid.
    fun panel(r: Float) = GradientDrawable(GradientDrawable.Orientation.TL_BR, IntArray(look.bar.size) { look.bar[it] and 0xFFFFFF or (0xF2 shl 24) }).also {
        it.cornerRadius = r * k; it.setStroke(maxOf(1, u(1.5f)), look.barEdge)
    }

    fun glass(fill: Int, r: Float, edge: Int = 0) = GradientDrawable().also {
        it.setColor(fill); it.cornerRadius = r * k; if (edge != 0) it.setStroke(maxOf(1, u(1.5f)), edge)
    }

    // As it is, and with the remote or a finger on it.
    fun lit(r: Float) = StateListDrawable().also {
        it.addState(intArrayOf(android.R.attr.state_focused), glass(0x42FFFFFF, r, Color.WHITE))
        it.addState(intArrayOf(android.R.attr.state_pressed), glass(0x42FFFFFF, r, Color.WHITE))
        it.addState(intArrayOf(), glass(0x1AFFFFFF, r))
    }

    fun word(s: String, size: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * k)
        it.setTextColor(col)
        it.isSingleLine = true
        it.ellipsize = TextUtils.TruncateAt.END
        it.includeFontPadding = false
        it.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(it)
    }

    fun line() = LinearLayout(a).also { it.gravity = Gravity.CENTER_VERTICAL; it.layoutDirection = dir }
    fun icon(kind: String, col: Int = Color.WHITE) = ImageView(a).also { it.setImageDrawable(AvIcon(kind, col)) }
    fun box(w: Float, h: Float, start: Float = 0f) = LinearLayout.LayoutParams(u(w), u(h)).also { it.marginStart = u(start) }
    fun gap() = View(a) to LinearLayout.LayoutParams(0, 1, 1f)

    // A round tick in the colour that stands out, or an empty ring.
    fun mark(on: Boolean) = ImageView(a).also {
        if (on) { it.background = glass(look.accent, 12f); it.setImageDrawable(AvIcon("check", look.ink)); val g = u(4.5f); it.setPadding(g, g, g, g) }
        else it.background = glass(Color.TRANSPARENT, 12f, 0x80FFFFFF.toInt())
    }

    fun chip(s: String) = word(s, 11f, Color.WHITE, true).also {
        it.background = glass(0x29FFFFFF, 6f)
        it.setPadding(u(7f), u(3f), u(7f), u(3f))
        it.textDirection = View.TEXT_DIRECTION_LTR
    }

    // A row: a sign, its name, and what stands at its end. With no "go" it only says something.
    fun row(sign: View, name: String, end: List<View>, size: Float = 17f, go: (() -> Unit)? = null): LinearLayout {
        val r = line()
        r.setPadding(u(13f), 0, u(13f), 0)
        r.addView(sign, box(24f, 24f))
        r.addView(word(name, size), LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = u(11f) })
        for (v in end) r.addView(v, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = u(7f) })
        if (go == null) { r.background = glass(0x12FFFFFF, 13f); r.alpha = .65f; return r }
        r.background = lit(13f)
        r.isFocusable = true
        r.isClickable = true
        r.setOnClickListener { go() }
        return r
    }

    // What the keys of the remote do; nothing on a screen that is touched.
    fun keys(vararg l: Pair<String, String>): View {
        val r = line()
        r.gravity = Gravity.CENTER
        if (touch) { r.visibility = View.GONE; return r }
        l.forEachIndexed { i, (key, what) ->
            val b = word(key, 10.5f, 0xE6FFFFFF.toInt(), true)
            b.background = glass(Color.TRANSPARENT, 4f, 0xB3FFFFFF.toInt())
            b.setPadding(u(6f), u(3f), u(6f), u(3f))
            b.textDirection = View.TEXT_DIRECTION_LTR
            r.addView(b, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = if (i == 0) 0 else u(16f) })
            r.addView(word(what, 13f, 0xCCFFFFFF.toInt()), LinearLayout.LayoutParams(-2, -2).also { it.marginStart = u(6f) })
        }
        return r
    }
}
