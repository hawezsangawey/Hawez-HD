package com.hawez.iptv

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
import android.graphics.drawable.Drawable
import android.view.View

// The small drawings of Settings on a screen that is touched (SettingsTouch.kt, SettingsGlass.kt): the coloured tile
// with a white sign before each row, the switch, and the pictures of the looks of a phone and a tablet.

// A rounded tile of one colour, light to dark, with a sign drawn on a grid of 24 × 24.
class SetIcon(private val kind: String, private val tint: Char) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    companion object {
        private val COLORS = mapOf(
            'b' to (0xFF4C8DFF to 0xFF2A5BD7), 'o' to (0xFFFFB547 to 0xFFF28A17), 'p' to (0xFFB57BFF to 0xFF7B3FE4),
            'g' to (0xFF3FD98A to 0xFF1BA35F), 'r' to (0xFFFF7A93 to 0xFFE0355B), 'c' to (0xFF3FD5F0 to 0xFF1593C4),
            'k' to (0xFF8A96B8 to 0xFF5B678C), 'y' to (0xFFFFD84D to 0xFFE0A800))

        // The sign and the colour of a row by its name, for the rows that only say their name.
        private val BY_NAME = listOf("خێرایی" to "gauge c", "زیکر" to "beads y", "شەو" to "moon p", "سووک" to "leaf g", "EPG" to "list b",
            "کاتژمێر" to "clock p", "ژێرنووس" to "list p", "پڕ بە شاشە" to "full c", "یاری" to "bell r", "بیرخستنەوە" to "bell o", "هەڵکردنی" to "play g",
            "کردنەوەی" to "play o", "Back" to "back k", "دەنگ" to "sound c", "Buffer" to "down b", "نوێکردنەوە" to "down g", "ژماردن" to "clock b", "ژمێردراو" to "moon g")

        fun of(name: String): SetIcon {
            val (k, c) = (BY_NAME.firstOrNull { it.first in name }?.second ?: "grid k").split(" ")
            return SetIcon(k, c[0])
        }
    }

    private fun line(vararg f: Float) { path.moveTo(f[0], f[1]); var i = 2; while (i < f.size) { path.lineTo(f[i], f[i + 1]); i += 2 } }
    private fun box(l: Float, t: Float, r: Float, b: Float, c: Float) = path.addRoundRect(RectF(l, t, r, b), c, c, Path.Direction.CW)
    private fun dot(x: Float, y: Float, r: Float) = path.addCircle(x, y, r, Path.Direction.CW)

    private fun draw() {
        when (kind) {
            "sun" -> { dot(12f, 12f, 4f); for (i in 0 until 8) { val t = Math.toRadians(i * 45.0); val x = Math.cos(t).toFloat(); val y = Math.sin(t).toFloat()
                line(12 + 7 * x, 12 + 7 * y, 12 + 9 * x, 12 + 9 * y) } }
            "globe" -> { dot(12f, 12f, 8.5f); line(3.5f, 12f, 20.5f, 12f); path.addOval(RectF(8f, 3.5f, 16f, 20.5f), Path.Direction.CW) }
            "play" -> { box(3f, 5f, 21f, 19f, 3f); line(10f, 9.5f, 14.5f, 12f, 10f, 14.5f, 10f, 9.5f) }
            "moon" -> { path.arcTo(RectF(3f, 3f, 21f, 21f), 10.3f, 249.4f, true); path.arcTo(RectF(9f, 0f, 24f, 15f), 215.5f, -161f); path.close() }
            "plug" -> { box(4f, 4f, 11f, 11f, 2f); box(13f, 4f, 20f, 11f, 2f); box(4f, 13f, 11f, 20f, 2f); line(16.5f, 13.5f, 16.5f, 19.5f); line(13.5f, 16.5f, 19.5f, 16.5f) }
            "lock" -> { box(5f, 11f, 19f, 20f, 2.5f); path.moveTo(8f, 11f); path.lineTo(8f, 8f); path.arcTo(RectF(8f, 4f, 16f, 12f), 180f, 180f); path.lineTo(16f, 11f) }
            "wifi" -> { path.addArc(RectF(1f, 6.5f, 23f, 28.5f), 225f, 90f); path.addArc(RectF(5.5f, 11f, 18.5f, 24f), 225f, 90f); dot(12f, 17.6f, 0.8f) }
            "down" -> { line(12f, 4f, 12f, 15f); line(7.5f, 11f, 12f, 15.5f, 16.5f, 11f); line(5f, 20f, 19f, 20f) }
            "chat" -> line(4f, 5f, 20f, 5f, 20f, 16f, 10f, 16f, 6f, 20f, 6f, 16f, 4f, 16f, 4f, 5f)
            "info" -> { dot(12f, 12f, 8.5f); line(12f, 11f, 12f, 16f); dot(12f, 8f, 0.4f) }
            "clock" -> { dot(12f, 12f, 8.5f); line(12f, 7.5f, 12f, 12f, 15f, 14f) }
            "list" -> { for (y in listOf(6f, 12f, 18f)) { line(8f, y, 20f, y); dot(4.2f, y, 0.4f) } }
            "bell" -> { path.moveTo(6f, 16f); path.lineTo(6f, 11f); path.arcTo(RectF(6f, 5f, 18f, 17f), 180f, 180f); path.lineTo(18f, 16f); path.lineTo(19.5f, 18f); path.lineTo(4.5f, 18f); path.close(); line(10f, 21f, 14f, 21f) }
            "key" -> { dot(8f, 15f, 4f); line(11f, 12f, 19f, 4f); line(16f, 7f, 18.5f, 9.5f) }
            "car" -> { line(4f, 17f, 4f, 12f, 6f, 11f, 7.5f, 6.5f, 16.5f, 6.5f, 18f, 11f, 20f, 12f, 20f, 17f, 4f, 17f); line(6f, 11f, 18f, 11f); dot(7.5f, 17.5f, 1.4f); dot(16.5f, 17.5f, 1.4f) }
            "gauge" -> { path.addArc(RectF(3.5f, 4.5f, 20.5f, 21.5f), 140f, 260f); line(12f, 13f, 15.5f, 9f) }
            "leaf" -> { path.moveTo(5f, 19f); path.quadTo(3f, 6f, 20f, 4f); path.quadTo(20f, 19f, 8f, 16f); line(5f, 20f, 13f, 11f) }
            "beads" -> { for (i in 0 until 8) { val t = Math.toRadians(i * 45.0 + 22.5); dot(12 + 5.6f * Math.cos(t).toFloat(), 10 + 5.6f * Math.sin(t).toFloat(), 1f) }; line(12f, 17f, 12f, 21f) }
            "sound" -> { line(4f, 9.5f, 7.5f, 9.5f, 12f, 6f, 12f, 18f, 7.5f, 14.5f, 4f, 14.5f, 4f, 9.5f); path.addArc(RectF(10.5f, 7.5f, 18f, 16.5f), -55f, 110f) }
            "full" -> { line(4f, 9f, 4f, 5f, 8f, 5f); line(16f, 5f, 20f, 5f, 20f, 9f); line(4f, 15f, 4f, 19f, 8f, 19f); line(20f, 15f, 20f, 19f, 16f, 19f) }
            "back" -> { line(9f, 5f, 4f, 10f, 9f, 15f); path.moveTo(4f, 10f); path.lineTo(15f, 10f); path.arcTo(RectF(10f, 10f, 20f, 19f), -90f, 180f); path.lineTo(10f, 19f) }
            "menu" -> { line(4f, 7f, 20f, 7f); line(4f, 12f, 20f, 12f); line(4f, 17f, 20f, 17f) }
            "user" -> { dot(12f, 8.5f, 4f); path.addArc(RectF(5f, 14.5f, 19f, 27f), 180f, 180f) }
            else -> { box(4f, 4f, 10f, 10f, 1.5f); box(14f, 4f, 20f, 10f, 1.5f); box(4f, 14f, 10f, 20f, 1.5f); box(14f, 14f, 20f, 20f, 1.5f) }
        }
    }

    override fun draw(c: Canvas) {
        val b = RectF(bounds)
        val (l, d) = COLORS[tint] ?: COLORS.getValue('k')
        p.style = Paint.Style.FILL
        p.shader = LinearGradient(b.left, b.top, b.right, b.bottom, l.toInt(), d.toInt(), Shader.TileMode.CLAMP)
        val r = b.width() * 0.31f
        c.drawRoundRect(b, r, r, p)
        p.shader = null
        if (path.isEmpty) draw()
        val k = b.width() * 0.6f / 24
        c.save()
        c.translate(b.centerX() - 12 * k, b.centerY() - 12 * k)
        c.scale(k, k)
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2f
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.color = Color.WHITE
        c.drawPath(path, p)
        c.restore()
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// The switch: green when on, its knob at the end the writing goes to; it slides when it is touched.
class Knob(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var at = 0f
    var on = false
        private set

    fun set(v: Boolean, slide: Boolean = false) { on = v; if (!slide) at = if (v) 1f else 0f; invalidate() }

    override fun onDraw(c: Canvas) {
        val goal = if (on) 1f else 0f
        if (at != goal) {
            at += (goal - at) * 0.35f
            if (Math.abs(goal - at) < 0.03f) at = goal
            postInvalidateOnAnimation()
        }
        val r = height / 2f
        p.color = 0x3DFFFFFF
        c.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), r, r, p)
        p.color = 0xFF22C55E.toInt()
        p.alpha = (255 * at).toInt()
        c.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), r, r, p)
        p.color = Color.WHITE
        val part = if (layoutDirection == LAYOUT_DIRECTION_RTL) 1 - at else at
        c.drawCircle(r + (width - 2 * r) * part, r, r * 0.84f, p)
    }
}

// A small picture of a look of the phone ("wide": of the tablet): "" the usual one, "classic", "glass".
class LookMini(private val kind: String, private val wide: Boolean, private val dp: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(c: Canvas) {
        val b = RectF(bounds)
        val r = 16 * dp
        val col = when (kind) {
            "glass" -> intArrayOf(0xFF142F7A.toInt(), 0xFF3A2C7A.toInt(), 0xFF8E2C78.toInt())
            "classic" -> intArrayOf(0xFF07163A.toInt(), 0xFF0B2F7A.toInt(), 0xFF0E5A8F.toInt())
            else -> intArrayOf(0xFF10131F.toInt(), 0xFF10131F.toInt(), 0xFF1C3E96.toInt())
        }
        p.shader = LinearGradient(b.left, b.top, b.right, b.bottom, col, null, Shader.TileMode.CLAMP)
        c.drawRoundRect(b, r, r, p)
        p.shader = null
        fun box(l: Float, t: Float, rt: Float, bt: Float, fill: Int, rad: Float = 5f) {
            p.color = fill
            c.drawRoundRect(RectF(b.left + b.width() * l, b.top + b.height() * t, b.left + b.width() * rt, b.top + b.height() * bt), rad * dp, rad * dp, p)
        }
        val pic = 0xFF2E7D4F.toInt()
        val pale = if (kind == "glass") 0x52FFFFFF else 0x33FFFFFF
        if (wide) {
            for (i in 0 until 5) box(.05f, .09f + i * .17f, .37f, .22f + i * .17f, pale)
            box(.42f, .09f, .95f, .6f, pic)
            box(.42f, .67f, .95f, .85f, pale)
        } else when (kind) {
            "glass" -> {
                box(.06f, .06f, .94f, .34f, pic)
                for (i in 0 until 4) box(if (i % 2 == 0) .06f else .52f, .4f + (i / 2) * .22f, if (i % 2 == 0) .48f else .94f, .58f + (i / 2) * .22f, pale)
                box(.2f, .87f, .8f, .95f, 0x80FFFFFF.toInt(), 8f)
            }
            "classic" -> {
                box(.1f, .06f, .9f, .34f, pic)
                for (i in 0 until 4) box(.1f, .4f + i * .115f, .9f, .49f + i * .115f, pale)
                box(.06f, .87f, .94f, .95f, 0x66FFFFFF, 8f)
            }
            else -> {
                box(0f, .3f, 1f, .62f, pic, 0f)
                for (i in 0 until 5) box(.08f, .08f + i * .17f, .62f, .2f + i * .17f, if (i == 1) 0xFFFFE066.toInt() else 0xD90B2F7A.toInt())
            }
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
