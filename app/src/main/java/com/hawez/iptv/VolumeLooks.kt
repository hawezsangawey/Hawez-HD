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
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// The drawings of the sound's looks (VolumeBar.kt), kept apart so that each file stays short enough to paste whole.

// The looks of 20 Dec, each drawn whole on its view ("dp" already made smaller on a phone):
// v3 a dark band framed in yellow at the bottom (as the C1 skin), v4 a ring on the right, v5 a column of twenty
// pieces on the right, v6 a small capsule of ten dots at the top. "part" is the sound in hundredths.
internal class VolLook(private val kind: String, private val dp: Float, private val ku: Typeface?) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val yellow = Color.parseColor("#FFD400")
    private val pink = Color.parseColor("#FF6FAE")
    var part = 0
        set(v) { field = v.coerceIn(0, 100); invalidateSelf() }

    private fun speaker(c: Canvas, cx: Float, cy: Float, size: Float, col: Int) {
        val s = Speaker(col)
        s.off = part == 0
        s.setBounds((cx - size / 2).toInt(), (cy - size / 2).toInt(), (cx + size / 2).toInt(), (cy + size / 2).toInt())
        s.draw(c)
    }

    private fun words(c: Canvas, t: String, x: Float, y: Float, sp: Float, col: Int, bold: Boolean, align: Paint.Align) {
        p.shader = null
        p.style = Paint.Style.FILL
        p.textSize = sp * dp
        p.color = col
        p.textAlign = align
        p.typeface = if (Fonts.isKurdish(t) && ku != null) ku else Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
        c.drawText(t, x, y + p.textSize * .35f, p)
    }

    private fun round(c: Canvas, r: RectF, rad: Float, col: Int) { p.shader = null; p.style = Paint.Style.FILL; p.color = col; c.drawRoundRect(r, rad, rad, p) }

    override fun draw(c: Canvas) {
        val b = RectF(bounds)
        val num = if (part == 0) pink else yellow
        when (kind) {
            "v3" -> {
                round(c, b, 8 * dp, 0xEB0A0C10.toInt())
                p.style = Paint.Style.STROKE; p.strokeWidth = 2 * dp; p.color = Color.parseColor("#E9C33A")
                c.drawRoundRect(RectF(b.left + dp, b.top + dp, b.right - dp, b.bottom - dp), 8 * dp, 8 * dp, p)
                speaker(c, b.left + 35 * dp, b.centerY(), 30 * dp, Color.parseColor("#F2C21C"))
                val x0 = b.left + 66 * dp; val x1 = b.right - 90 * dp
                words(c, "VOLUME", x0, b.centerY() - 12 * dp, 12f, 0xFFDDDDDD.toInt(), false, Paint.Align.LEFT)
                words(c, "دەنگ", x1, b.centerY() - 12 * dp, 12f, 0xFFDDDDDD.toInt(), false, Paint.Align.RIGHT)
                val t = RectF(x0, b.centerY() + 6 * dp, x1, b.centerY() + 14 * dp)
                round(c, t, 4 * dp, 0xFF333C4A.toInt())
                if (part > 0) {
                    val f = RectF(t.left, t.top, t.left + t.width() * part / 100f, t.bottom)
                    p.shader = LinearGradient(f.left, 0f, f.right, 0f, Color.parseColor("#27D0F0"), Color.parseColor("#3E6CF0"), Shader.TileMode.CLAMP)
                    c.drawRoundRect(f, 4 * dp, 4 * dp, p)
                    p.shader = null
                }
                words(c, part.toString(), b.right - 20 * dp, b.centerY(), 30f, num, true, Paint.Align.RIGHT)
            }
            "v4" -> {
                p.style = Paint.Style.FILL
                p.shader = android.graphics.RadialGradient(b.centerX(), b.centerY(), b.width() / 2, 0xF2122860.toInt(), 0xF5081230.toInt(), Shader.TileMode.CLAMP)
                c.drawOval(b, p)
                p.shader = null
                p.style = Paint.Style.STROKE; p.strokeWidth = dp; p.color = 0x6678AAFF
                c.drawOval(RectF(b.left + dp / 2, b.top + dp / 2, b.right - dp / 2, b.bottom - dp / 2), p)
                val r = b.width() * .35f
                val arc = RectF(b.centerX() - r, b.centerY() - r, b.centerX() + r, b.centerY() + r)
                p.strokeWidth = 12 * dp; p.strokeCap = Paint.Cap.ROUND
                p.color = 0x1FFFFFFF
                c.drawArc(arc, 135f, 270f, false, p)
                if (part > 0) { p.color = yellow; c.drawArc(arc, 135f, 270f * part / 100f, false, p) }
                p.strokeCap = Paint.Cap.BUTT
                speaker(c, b.centerX(), b.top + b.height() * .37f, 24 * dp, Color.WHITE)
                words(c, part.toString(), b.centerX(), b.top + b.height() * .56f, 40f, num, true, Paint.Align.CENTER)
                words(c, "دەنگ", b.centerX(), b.top + b.height() * .75f, 12f, 0xBFFFFFFF.toInt(), false, Paint.Align.CENTER)
            }
            "v5" -> {
                p.style = Paint.Style.FILL
                p.shader = LinearGradient(b.left, 0f, b.right, 0f, 0xE62A5BD7.toInt(), 0xE6173A9A.toInt(), Shader.TileMode.CLAMP)
                c.drawRoundRect(b, 12 * dp, 12 * dp, p)
                p.shader = null
                round(c, RectF(b.left, b.top + 6 * dp, b.left + 3 * dp, b.bottom - 6 * dp), 1.5f * dp, yellow)
                words(c, part.toString(), b.centerX(), b.top + 22 * dp, 18f, num, true, Paint.Align.CENTER)
                val top = b.top + 42 * dp; val bottom = b.bottom - 44 * dp
                val n = 20; val step = (bottom - top) / n; val lit = Math.round(part * n / 100f)
                for (i in 0 until n) {
                    val y = bottom - (i + 1) * step
                    round(c, RectF(b.left + 12 * dp, y + 2 * dp, b.right - 12 * dp, y + step - 2 * dp), 3 * dp, if (i < lit) yellow else 0x26FFFFFF)
                }
                speaker(c, b.centerX(), b.bottom - 22 * dp, 22 * dp, Color.WHITE)
            }
            else -> {
                round(c, b, b.height() / 2, 0xEB0A1A44.toInt())
                p.style = Paint.Style.STROKE; p.strokeWidth = dp; p.color = 0x7378AAFF
                c.drawRoundRect(RectF(b.left + dp / 2, b.top + dp / 2, b.right - dp / 2, b.bottom - dp / 2), b.height() / 2, b.height() / 2, p)
                p.style = Paint.Style.FILL; p.color = yellow
                val cx = b.left + 8 * dp + 18 * dp
                c.drawCircle(cx, b.centerY(), 18 * dp, p)
                speaker(c, cx, b.centerY(), 20 * dp, Color.parseColor("#0A1A44"))
                val lit = Math.round(part * 10 / 100f)
                for (i in 0 until 10) {
                    p.color = if (i < lit) yellow else 0x2EFFFFFF
                    c.drawCircle(b.left + 64 * dp + i * 24 * dp, b.centerY(), 7 * dp, p)
                }
                words(c, part.toString(), b.right - 18 * dp, b.centerY(), 20f, if (part == 0) pink else Color.WHITE, true, Paint.Align.RIGHT)
            }
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// Sample V2f: a glass capsule, a pale track in it filling from below in yellow, the speaker at the top of the
// track and the number at the top of the yellow (in pink with a crossed speaker when the sound is off).
internal class Capsule(val dp: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val speaker = Speaker(Color.WHITE)
    var part = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidateSelf() }
    var shown = 0
        set(v) { field = v; speaker.off = v == 0; invalidateSelf() }

    override fun draw(c: Canvas) {
        val b = RectF(bounds)
        val r = b.width() / 2
        p.shader = LinearGradient(0f, b.top, 0f, b.bottom, 0x8C1E3C8C.toInt(), 0xBF081230.toInt(), Shader.TileMode.CLAMP)
        p.style = Paint.Style.FILL
        c.drawRoundRect(b, r, r, p)
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = dp
        p.color = 0x2EFFFFFF
        c.drawRoundRect(RectF(b.left + dp / 2, b.top + dp / 2, b.right - dp / 2, b.bottom - dp / 2), r, r, p)
        p.style = Paint.Style.FILL
        val g = 8 * dp
        val t = RectF(b.left + g, b.top + g, b.right - g, b.bottom - g)
        val tr = t.width() / 2
        p.color = 0x14FFFFFF
        c.drawRoundRect(t, tr, tr, p)
        // The yellow, at least a round end high.
        val top = maxOf(t.top, t.bottom - maxOf(t.width(), t.height() * part))
        if (part > 0f) {
            val f = RectF(t.left, top, t.right, t.bottom)
            p.setShadowLayer(9 * dp, 0f, 0f, 0x80FFD400.toInt())
            p.shader = LinearGradient(0f, f.bottom, 0f, f.top, intArrayOf(Color.parseColor("#F5A800"), Color.parseColor("#FFD400"), Color.parseColor("#FFE97A")),
                floatArrayOf(0f, .7f, 1f), Shader.TileMode.CLAMP)
            c.drawRoundRect(f, tr, tr, p)
            p.shader = null
            p.clearShadowLayer()
        }
        // The number, in the yellow when there is room, above it when not.
        p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        p.textSize = 20 * dp * (t.width() / (48 * dp)).coerceIn(.75f, 1f)
        p.textAlign = Paint.Align.CENTER
        val inYellow = t.bottom - top > p.textSize * 2
        p.color = when { shown == 0 -> Color.parseColor("#FF6FAE"); inYellow -> Color.parseColor("#0A1A44"); else -> Color.parseColor("#FFD400") }
        val y = if (inYellow) top + 10 * dp + p.textSize * .8f else top - 8 * dp
        c.drawText(shown.toString(), t.centerX(), y, p)
        // The speaker at the top of the track.
        val s = (t.width() * .42f).toInt()
        val sx = t.centerX().toInt() - s / 2
        val sy = (t.top + 10 * dp).toInt()
        speaker.setBounds(sx, sy, sx + s, sy + s)
        speaker.draw(c)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// Sample N3: twenty-four pieces rising from left to right, the lit ones yellow.
internal class Pieces : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    var part = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidateSelf() }

    override fun draw(c: Canvas) {
        val b = bounds
        val n = 24
        val gap = b.width() / (n * 7f)
        val w = (b.width() - gap * (n - 1)) / n
        val lit = Math.round(part * n)
        for (i in 0 until n) {
            val h = b.height() * (.28f + .72f * i / (n - 1))
            val x = b.left + i * (w + gap)
            p.color = if (i < lit) Color.parseColor("#FFD400") else 0x26FFFFFF
            c.drawRoundRect(RectF(x, b.bottom - h, x + w, b.bottom.toFloat()), w * .2f, w * .2f, p)
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// A speaker with sound waves; crossed out in pink when the sound is off.
internal class Speaker(val color: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var off = false
        set(v) {
            field = v
            invalidateSelf()
        }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val u = b.width() / 24f
        canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        canvas.scale(u, u)
        paint.color = if (off) Color.parseColor("#FF6FAE") else color
        paint.style = Paint.Style.FILL
        val p = Path()
        p.moveTo(3f, 9f); p.lineTo(7f, 9f); p.lineTo(12f, 5f); p.lineTo(12f, 19f); p.lineTo(7f, 15f); p.lineTo(3f, 15f); p.close()
        canvas.drawPath(p, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.strokeCap = Paint.Cap.ROUND
        if (off) {
            canvas.drawLine(16f, 9f, 22f, 15f, paint)
            canvas.drawLine(22f, 9f, 16f, 15f, paint)
        } else {
            canvas.drawArc(RectF(10f, 8f, 18f, 16f), -50f, 100f, false, paint)
            canvas.drawArc(RectF(8f, 4f, 22f, 20f), -50f, 100f, false, paint)
        }
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
