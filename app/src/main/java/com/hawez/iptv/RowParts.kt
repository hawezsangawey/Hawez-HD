package com.hawez.iptv

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.style.ReplacementSpan
import android.widget.ImageView
import coil.load
import java.text.Normalizer

// The parts of a row of the channel list (ChannelAdapter, Channels.kt).

// The soft gold of the channel on air.
const val SOFT_GOLD = 0xFFF3D98B.toInt()

// A row in the colours of the look (Looks.kt); with the remote on it, brighter, with the line of colours under it. The
// channel on air ("air") has a thin gold line at its left and a faint light beside it.
class RowSkin(private val look: Skin, private val dp: Float, private val air: Boolean) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private var on = false

    override fun isStateful() = true
    override fun onStateChange(state: IntArray): Boolean {
        val now = state.any { it == android.R.attr.state_focused || it == android.R.attr.state_pressed }
        if (now == on) return false
        on = now
        invalidateSelf()
        return true
    }

    override fun draw(c: Canvas) {
        val w = if (on) 2 * dp else dp
        val b = RectF(bounds.left + w / 2, bounds.top + w / 2, bounds.right - w / 2, bounds.bottom - w / 2)
        val r = 16 * dp
        p.style = Paint.Style.FILL
        p.color = Color.WHITE
        p.shader = LinearGradient(0f, b.top, 0f, b.bottom, if (on) look.onTop else look.rowTop, if (on) look.onBottom else look.rowBottom, Shader.TileMode.CLAMP)
        c.drawRoundRect(b, r, r, p)
        if (air && !on) {
            p.shader = LinearGradient(b.left, 0f, b.left + b.width() * .55f, 0f, 0x38F3D98B, 0x00F3D98B, Shader.TileMode.CLAMP)
            c.drawRoundRect(b, r, r, p)
        }
        p.shader = null
        p.style = Paint.Style.STROKE
        p.strokeWidth = w
        p.color = if (on) look.onEdge else look.rowEdge
        c.drawRoundRect(b, r, r, p)
        if (on && !Looks.lightOn(look)) ColorLine.draw(c, p, b.left + 22 * dp, b.right - 22 * dp, bounds.bottom - 2.5f * dp, 2.5f * dp)
        if (air) {
            val h = bounds.height() * .24f
            p.style = Paint.Style.FILL
            p.color = Color.WHITE
            p.shader = LinearGradient(0f, bounds.top + h, 0f, bounds.bottom - h, 0xFFFFF0B8.toInt(), 0xFFD9AE4A.toInt(), Shader.TileMode.CLAMP)
            c.drawRoundRect(RectF(bounds.left + dp, bounds.top + h, bounds.left + 4.5f * dp, bounds.bottom - h), 2 * dp, 2 * dp, p)
            p.shader = null
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// A channel's logo on a white tile; on a dark one when the logo itself is white (looked at once, when it comes).
object LogoTile {
    private val pale = HashMap<String, Boolean>()

    private fun back(v: ImageView, r: Float, url: String) {
        val d = v.resources.displayMetrics.density
        v.background = when {
            url.isEmpty() -> GradientDrawable().also { it.setColor(0x1FFFFFFF) }
            pale[url] == true -> GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF22356F.toInt(), 0xFF0E1B45.toInt()))
            else -> GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.WHITE, 0xFFE3E9F8.toInt()))
        }.also { it.cornerRadius = r * d }
    }

    fun put(v: ImageView, url: String, r: Float) {
        v.tag = url
        back(v, r, url)
        if (url.isEmpty()) { v.setImageDrawable(null); return }
        if (url in pale) { v.load(url) { allowHardware(false) }; return }
        v.load(url) {
            allowHardware(false)
            listener(onSuccess = { _, found ->
                if (v.tag == url) {
                    pale[url] = try { white(found.drawable) } catch (_: Exception) { false }
                    if (pale[url] == true) back(v, r, url)
                }
            })
        }
    }

    // Mostly white or nearly so, with the rest of it clear.
    private fun white(d: Drawable?): Boolean {
        val b = (d as? BitmapDrawable)?.bitmap ?: return false
        val s = Bitmap.createScaledBitmap(b, 24, 24, true)
        val px = IntArray(24 * 24)
        s.getPixels(px, 0, 24, 0, 0, 24, 24)
        val seen = px.filter { Color.alpha(it) > 110 }
        if (seen.isEmpty() || seen.size > px.size * .93f) return false
        return seen.count { Color.red(it) > 200 && Color.green(it) > 200 && Color.blue(it) > 200 } > seen.size * .5f
    }
}

// How sharp a channel is: HD, FHD, 4K. Told by its name, until it was opened once: then by its picture, kept in "quality".
object Quality {
    private val WORDS = listOf("SD", "HD", "FHD", "4K")
    private val COLORS = listOf(0xB3FFFFFF.toInt(), 0xFF7FD4FF.toInt(), 0xFFFFE066.toInt(), 0xFFFF7AB8.toInt())
    private val K4 = Regex("\\b(4K|UHD)\\b")
    private val FHD = Regex("\\b(FHD|1080P?)\\b")
    private val HD = Regex("HD\\b")
    private var kept: HashMap<String, Int>? = null

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("quality", Context.MODE_PRIVATE)
    private fun key(url: String) = Integer.toHexString(url.hashCode())

    private fun map(c: Context): HashMap<String, Int> = kept ?: HashMap<String, Int>().also { m ->
        for ((k, v) in prefs(c).all) if (v is Int) m[k] = v
        kept = m
    }

    // The picture on air is "h" lines high. A stream begins low and grows: the best one seen is kept.
    fun learn(c: Context, ch: Channel?, h: Int) {
        if (ch == null || h <= 0 || isRadio(ch)) return
        val t = when { h >= 2000 -> 3; h >= 1000 -> 2; h >= 700 -> 1; else -> 0 }
        val k = key(ch.url)
        if (t <= (map(c)[k] ?: -1)) return
        map(c)[k] = t
        prefs(c).edit().putInt(k, t).apply()
    }

    // The word and its colour; null when nothing tells.
    fun of(c: Context, ch: Channel): Pair<String, Int>? {
        val n = Normalizer.normalize(ch.name, Normalizer.Form.NFKC).uppercase()
        val t = map(c)[key(ch.url)] ?: when {
            K4.containsMatchIn(n) -> 3
            FHD.containsMatchIn(n) -> 2
            HD.containsMatchIn(n) -> 1
            else -> return null
        }
        return WORDS[t] to COLORS[t]
    }
}

// A word on a small pale tile, inside a text.
class Tag(private val dp: Float, private val col: Int) : ReplacementSpan() {
    private val back = Paint(Paint.ANTI_ALIAS_FLAG).also { it.color = 0x26FFFFFF }

    override fun getSize(p: Paint, t: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int = (p.measureText(t, start, end) * .92f + 15 * dp).toInt()

    override fun draw(c: Canvas, t: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, p: Paint) {
        val size = p.textSize
        val old = p.color
        p.textSize = size * .92f
        val w = p.measureText(t, start, end) + 14 * dp
        val h = p.textSize + 6 * dp
        val mid = (top + bottom) / 2f
        c.drawRoundRect(RectF(x, mid - h / 2, x + w, mid + h / 2), 7 * dp, 7 * dp, back)
        p.color = col
        c.drawText(t!!, start, end, x + 7 * dp, mid - (p.descent() + p.ascent()) / 2, p)
        p.textSize = size
        p.color = old
    }
}
