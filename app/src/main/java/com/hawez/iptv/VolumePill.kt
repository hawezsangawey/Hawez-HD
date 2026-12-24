package com.hawez.iptv

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout

// The sound's level as a capsule (Volume 3): the first of the looks (VolumeBar.kt), at the bottom of the screen; and while the
// channel's card is there, whichever look was chosen, just over the card (under a card at the top), so neither covers the other.
internal class VolumePill(private val a: Activity, private val dp: Float, private val ku: Typeface?) : Drawable() {
    private val look = Looks.now(a)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val off = Color.parseColor("#FF6FAE")
    // The device's own sound cannot be changed: a word in place of the level.
    var fixed = false
    var part = 0
        set(v) { field = v.coerceIn(0, 100); invalidateSelf() }

    companion object {
        const val W = 420f
        const val H = 54f

        // Where the card that is on the screen begins and ends, in the pixels of "root"; null: there is none.
        private fun card(a: Activity, root: View): Pair<Int, Int>? {
            val box = a.findViewById<View>(R.id.infoBar) as? ViewGroup ?: return null
            if (box.visibility != View.VISIBLE || box.height == 0) return null
            val r = IntArray(2); val b = IntArray(2)
            root.getLocationInWindow(r)
            box.getLocationInWindow(b)
            val top = b[1] - r[1]
            // Sent off the screen (PhoneFull.kt).
            if (top >= root.height || top + box.height <= 0) return null
            if (box.height < root.height * .7f) return top to top + box.height
            // A card drawn on a view as large as the screen: where its drawing begins (SkinR.kt and the others), or its last part.
            val v = box.getChildAt(box.childCount - 1) ?: return null
            if (v is SkinView) {
                val y = when (v.look) { is SkinR -> 632f; is SkinSplit -> 592f; is SkinClassic -> 624f; is SkinWheel -> 412f; else -> 400f }
                val f = IcFrame(v.width, v.height)
                return top + (f.oy + y * f.s).toInt() to root.height
            }
            return top + v.top to root.height
        }

        // Moves "v" beside the card; false when no card is on the screen.
        fun place(a: Activity, root: View, v: View): Boolean {
            val (top, bottom) = card(a, root) ?: return false
            val lp = v.layoutParams as FrameLayout.LayoutParams
            val gap = (12 * a.resources.displayMetrics.density).toInt()
            val y = if (top - gap - lp.height >= gap) top - gap - lp.height else minOf(bottom + gap, root.height - lp.height - gap)
            move(v, lp, Gravity.TOP, y, 0)
            return true
        }

        // With no card: at the bottom.
        fun rest(v: View, up: Int) = move(v, v.layoutParams as FrameLayout.LayoutParams, Gravity.BOTTOM, 0, up)

        private fun move(v: View, lp: FrameLayout.LayoutParams, g: Int, top: Int, bottom: Int) {
            val all = g or Gravity.CENTER_HORIZONTAL
            if (lp.gravity == all && lp.topMargin == top && lp.bottomMargin == bottom) return
            lp.gravity = all
            lp.topMargin = top
            lp.bottomMargin = bottom
            v.layoutParams = lp
        }
    }

    override fun draw(c: Canvas) {
        val b = RectF(bounds)
        val r = b.height() / 2
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(b.left, b.top, b.right, b.bottom, IntArray(look.bar.size) { look.bar[it] and 0xFFFFFF or (0xF2 shl 24) }, null, Shader.TileMode.CLAMP)
        c.drawRoundRect(b, r, r, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1.5f * dp
        p.color = look.barEdge
        c.drawRoundRect(RectF(b.left + dp, b.top + dp, b.right - dp, b.bottom - dp), r, r, p)
        p.style = Paint.Style.FILL
        p.color = look.accent
        val x = b.left + 27 * dp
        c.drawCircle(x, b.centerY(), 18.5f * dp, p)
        val s = Speaker(look.ink)
        s.off = part == 0
        s.setBounds((x - 11 * dp).toInt(), (b.centerY() - 11 * dp).toInt(), (x + 11 * dp).toInt(), (b.centerY() + 11 * dp).toInt())
        s.draw(c)
        val left = b.left + 62 * dp
        if (fixed) {
            val t = Lang.tr(a, "دەنگ بە ڕیمۆتی تیڤییەکە بگۆڕە")
            p.color = Color.WHITE
            p.textSize = 17 * dp
            p.textAlign = Paint.Align.CENTER
            p.typeface = if (Fonts.isKurdish(t) && ku != null) ku else Typeface.DEFAULT
            c.drawText(t, (left + b.right - 20 * dp) / 2, b.centerY() + 6 * dp, p)
            return
        }
        val right = b.right - 72 * dp
        val h = 4.5f * dp
        p.color = 0x33FFFFFF
        c.drawRoundRect(RectF(left, b.centerY() - h, right, b.centerY() + h), h, h, p)
        val at = left + (right - left) * part / 100f
        if (part > 0) {
            p.shader = LinearGradient(left, 0f, right, 0f, Color.parseColor("#F5A800"), Color.parseColor("#FFE066"), Shader.TileMode.CLAMP)
            c.drawRoundRect(RectF(left, b.centerY() - h, at, b.centerY() + h), h, h, p)
            p.shader = null
        }
        p.color = Color.WHITE
        c.drawCircle(at, b.centerY(), 9 * dp, p)
        p.color = if (part == 0) off else Color.WHITE
        p.textSize = 22 * dp
        p.textAlign = Paint.Align.RIGHT
        p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        c.drawText(part.toString(), b.right - 20 * dp, b.centerY() + 8 * dp, p)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
