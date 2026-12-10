package com.hawez.iptv

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Region
import android.graphics.Shader
import android.os.Build
import android.view.View

// The small drawings of the phone look's buttons (PhoneLook.kt), drawn on a grid of 24 by 24 as the icons of
// the samples: lines, or filled where "filled" is set (a favourite's heart).
class Glyph(c: Context, private val kind: Int) : View(c) {
    var color = Color.WHITE
        set(v) { field = v; invalidate() }
    var filled = false
        set(v) { field = v; invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val box = RectF()

    init {
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
    }

    private fun line(vararg f: Float) {
        path.moveTo(f[0], f[1])
        var i = 2
        while (i < f.size) { path.lineTo(f[i], f[i + 1]); i += 2 }
    }

    private fun shape(vararg f: Float) { line(*f); path.close() }

    private fun round(l: Float, t: Float, r: Float, b: Float, rad: Float) {
        box.set(l, t, r, b)
        path.addRoundRect(box, rad, rad, Path.Direction.CW)
    }

    private fun dot(x: Float, y: Float, r: Float) = path.addCircle(x, y, r, Path.Direction.CW)

    override fun onDraw(cv: Canvas) {
        val s = minOf(width, height) / 24f
        if (s <= 0f) return
        cv.save()
        cv.translate((width - 24 * s) / 2, (height - 24 * s) / 2)
        cv.scale(s, s)
        path.reset()
        var fill = filled
        when (kind) {
            HOME -> shape(3f, 11f, 12f, 4f, 21f, 11f, 21f, 20f, 15f, 20f, 15f, 14f, 9f, 14f, 9f, 20f, 3f, 20f)
            SPORT -> { dot(12f, 12f, 9f); shape(12f, 7f, 16f, 10f, 14.5f, 14.5f, 9.5f, 14.5f, 8f, 10f) }
            RADIO -> {
                round(3f, 9f, 21f, 20f, 2f)
                line(7f, 9f, 17f, 4f)
                dot(8f, 14.5f, 2f)
                line(14f, 13f, 18f, 13f)
                line(14f, 16f, 18f, 16f)
            }
            HEART -> {
                path.moveTo(12f, 20f)
                path.cubicTo(5f, 15.6f, 3f, 12f, 3f, 8.6f)
                path.cubicTo(3f, 5.6f, 5.4f, 3.6f, 8f, 3.6f)
                path.cubicTo(9.8f, 3.6f, 11.2f, 4.6f, 12f, 6f)
                path.cubicTo(12.8f, 4.6f, 14.2f, 3.6f, 16f, 3.6f)
                path.cubicTo(18.6f, 3.6f, 21f, 5.6f, 21f, 8.6f)
                path.cubicTo(21f, 12f, 19f, 15.6f, 12f, 20f)
                path.close()
            }
            SETTINGS -> {
                line(4f, 6f, 14f, 6f); line(18f, 6f, 20f, 6f)
                line(4f, 12f, 8f, 12f); line(12f, 12f, 20f, 12f)
                line(4f, 18f, 16f, 18f)
                dot(16f, 6f, 2f); dot(10f, 12f, 2f); dot(18f, 18f, 2f)
            }
            SEARCH -> { dot(11f, 11f, 7f); line(16f, 16f, 20f, 20f) }
            GRID -> { round(4f, 4f, 10f, 10f, 1.6f); round(14f, 4f, 20f, 10f, 1.6f); round(4f, 14f, 10f, 20f, 1.6f); round(14f, 14f, 20f, 20f, 1.6f) }
            FULL -> { line(4f, 9f, 4f, 4f, 9f, 4f); line(15f, 4f, 20f, 4f, 20f, 9f); line(4f, 15f, 4f, 20f, 9f, 20f); line(20f, 15f, 20f, 20f, 15f, 20f) }
            PLAY -> { shape(7f, 4f, 20f, 12f, 7f, 20f); fill = true }
            PAUSE -> { round(6f, 4f, 10f, 20f, 1f); round(14f, 4f, 18f, 20f, 1f); fill = true }
            SOUND, MUTE -> {
                shape(4f, 10f, 4f, 14f, 8f, 14f, 13f, 18f, 13f, 6f, 8f, 10f)
                if (kind == SOUND) {
                    path.moveTo(16f, 9f); path.quadTo(18f, 12f, 16f, 15f)
                    path.moveTo(18.5f, 6.5f); path.quadTo(22f, 12f, 18.5f, 17.5f)
                } else {
                    line(16f, 9.5f, 21f, 14.5f); line(21f, 9.5f, 16f, 14.5f)
                }
            }
            CLOSE -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
            EQ -> { round(5f, 11f, 8.5f, 20f, 1.7f); round(10.3f, 4f, 13.7f, 20f, 1.7f); round(15.5f, 8f, 19f, 20f, 1.7f); fill = true }
        }
        p.color = color
        p.strokeWidth = 1.9f
        p.style = if (fill) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        cv.drawPath(path, p)
        cv.restore()
    }

    companion object {
        const val HOME = 0
        const val SPORT = 1
        const val RADIO = 2
        const val HEART = 3
        const val SETTINGS = 4
        const val SEARCH = 5
        const val GRID = 6
        const val FULL = 7
        const val PLAY = 8
        const val PAUSE = 9
        const val SOUND = 10
        const val MUTE = 11
        const val CLOSE = 12
        const val EQ = 13
    }
}

// The screen behind the phone look: its colours from top to bottom and its soft lights, as in the samples:
// deep blue with a pink and a blue light (Classic Glass), or blue to violet with pink, blue and yellow lights
// that show through the glass (Liquid Glass).
class Backdrop(c: Context, private val glass: Boolean) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun onDraw(cv: Canvas) = paint(cv, width.toFloat(), height.toFloat())

    // Also drawn by CornerMask, over the corners of the picture.
    fun paint(cv: Canvas, w: Float, h: Float) {
        if (w <= 0f || h <= 0f) return
        val colors = if (glass) intArrayOf(0xFF142F7A.toInt(), 0xFF1C3E96.toInt(), 0xFF3A2C7A.toInt())
        else intArrayOf(0xFF07163A.toInt(), 0xFF0B2F7A.toInt(), 0xFF0E5A8F.toInt())
        p.shader = LinearGradient(0f, 0f, w * 0.35f, h, colors, floatArrayOf(0f, if (glass) 0.4f else 0.55f, 1f), Shader.TileMode.CLAMP)
        cv.drawRect(0f, 0f, w, h, p)
        // Each light: where it is (parts of the width and the height), how wide (part of the width), its colour.
        val lights = if (glass) arrayOf(
            floatArrayOf(1f, 0.45f, 0.42f), floatArrayOf(0f, 0.78f, 0.5f), floatArrayOf(0.62f, 1f, 0.36f)
        ) else arrayOf(floatArrayOf(0.95f, 0.02f, 0.55f), floatArrayOf(0.02f, 0.95f, 0.6f))
        val tints = if (glass) intArrayOf(0xBFFF2E93.toInt(), 0xB319D3FF.toInt(), 0x73FFE066) else intArrayOf(0x80FF2E93.toInt(), 0x6619D3FF)
        for (i in lights.indices) {
            val l = lights[i]
            val r = l[2] * w
            p.shader = RadialGradient(l[0] * w, l[1] * h, r, intArrayOf(tints[i], tints[i] and 0x00FFFFFF), null, Shader.TileMode.CLAMP)
            cv.drawCircle(l[0] * w, l[1] * h, r, p)
        }
        p.shader = null
    }
}

// Rounds the corners of the picture, which a video surface cannot do itself: it paints the screen behind
// (Backdrop) over the four corners of the picture's box, and draws the thin edge around it. "radii" are the
// corners as Path.addRoundRect takes them (top left, top right, bottom right, bottom left; x and y).
class CornerMask(c: Context, private val back: Backdrop, private val radii: FloatArray, private val edge: Int, private val edgeW: Float) : View(c) {
    private val clip = Path()
    private val line = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        clip.reset()
        box.set(0f, 0f, w, h)
        clip.addRoundRect(box, radii, Path.Direction.CW)
        cv.save()
        if (Build.VERSION.SDK_INT >= 26) cv.clipOutPath(clip)
        else @Suppress("DEPRECATION") cv.clipPath(clip, Region.Op.DIFFERENCE)
        cv.translate(-left.toFloat(), -top.toFloat())
        back.paint(cv, back.width.toFloat(), back.height.toFloat())
        cv.restore()
        if (edgeW <= 0f) return
        val o = edgeW / 2
        clip.reset()
        box.set(o, o, w - o, h - o)
        clip.addRoundRect(box, FloatArray(8) { maxOf(0f, radii[it] - o) }, Path.Direction.CW)
        line.style = Paint.Style.STROKE
        line.strokeWidth = edgeW
        line.color = edge
        cv.drawPath(clip, line)
    }
}

// A thin bar of how far the programme on now has gone (0 to 1), filled from the side the writing starts.
class Thin(c: Context, private val fillColor: Int, private val track: Int) : View(c) {
    var part = 0f
        set(v) { field = v.coerceIn(0f, 1f); invalidate() }
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = h / 2
        p.color = track
        box.set(0f, 0f, w, h)
        cv.drawRoundRect(box, r, r, p)
        if (part <= 0f) return
        val f = w * part
        if (layoutDirection == LAYOUT_DIRECTION_RTL) box.set(w - f, 0f, w, h) else box.set(0f, 0f, f, h)
        p.color = fillColor
        cv.drawRoundRect(box, r, r, p)
    }
}
