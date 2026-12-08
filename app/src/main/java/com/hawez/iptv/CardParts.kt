package com.hawez.iptv

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import java.util.Locale

// The small parts of the channel card (InfoCard.kt): how it names what the player says, and what it draws.

// The name of a picture's coding, from what the player says of it ("video/hevc" -> HEVC); "" when unknown.
fun codecName(mime: String?): String = when {
    mime == null -> ""
    mime.contains("hevc") || mime.contains("h265") -> "HEVC"
    mime.contains("avc") || mime.contains("h264") -> "H.264"
    mime.contains("av01") -> "AV1"
    mime.contains("vp9") -> "VP9"
    mime.contains("mpeg2") -> "MPEG-2"
    else -> ""
}

// The name of the sound and how many channels it has: "AAC 2.0", "Dolby 5.1"; "" when unknown.
fun audioName(mime: String?, channels: Int): String {
    val kind = when {
        mime == null -> return ""
        mime.contains("mp4a") || mime.contains("aac") -> "AAC"
        mime.contains("eac3") -> "Dolby+"
        mime.contains("ac3") -> "Dolby"
        mime.contains("mpeg") -> "MP3"
        mime.contains("opus") -> "Opus"
        else -> return ""
    }
    val ch = when {
        channels >= 6 -> " 5.1"
        channels == 2 -> " 2.0"
        channels == 1 -> " 1.0"
        else -> ""
    }
    return kind + ch
}

// A speed in bits a second as the card writes it: "6.8 Mbps", "850 kbps"; "" when unknown.
fun rateText(bps: Long): String = when {
    bps <= 0 -> ""
    bps >= 1_000_000 -> String.format(Locale.US, "%.1f Mbps", bps / 1_000_000.0)
    else -> String.format(Locale.US, "%d kbps", bps / 1000)
}

// Western digits written in the Kurdish way: 8/12 -> ٨/١٢.
fun kurdishDigits(s: String): String = s.map { if (it in '0'..'9') '٠' + (it - '0') else it }.joinToString("")

// Ten small squares, so many of them lit.
class Segments(private val dp: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var value = 0
    private var color = Color.WHITE

    fun set(v: Int, c: String) {
        value = v
        color = Color.parseColor(c)
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val gapPx = 2 * dp
        val w = (b.width() - 9 * gapPx) / 10f
        val lit = Math.round(value / 10f)
        for (i in 0 until 10) {
            paint.color = if (i < lit) color else Color.parseColor("#2EFFFFFF")
            val x = b.left + i * (w + gapPx)
            canvas.drawRoundRect(RectF(x, b.top.toFloat(), x + w, b.bottom.toFloat()), 2 * dp, 2 * dp, paint)
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// How far along the programme on now is: a yellow line on a pale one.
class Progress : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var value = 0

    fun set(v: Int) {
        value = v.coerceIn(0, 100)
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val r = b.height() / 2f
        paint.color = Color.parseColor("#38FFFFFF")
        canvas.drawRoundRect(RectF(b), r, r, paint)
        paint.color = Color.parseColor("#FFD400")
        canvas.drawRoundRect(RectF(b.left.toFloat(), b.top.toFloat(), b.left + b.width() * value / 100f, b.bottom.toFloat()), r, r, paint)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// The sign of the network: Wi-Fi (1, green), a cable (2, blue), mobile data (3, white), none (0).
class NetIcon : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var kind = 0
        set(v) {
            field = v
            invalidateSelf()
        }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val u = b.width() / 24f
        canvas.save()
        canvas.translate(b.left.toFloat(), b.top.toFloat())
        paint.strokeCap = Paint.Cap.ROUND
        when (kind) {
            1 -> {
                paint.color = Color.parseColor("#2EE59D")
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.4f * u
                for (r in listOf(4f, 8f, 12f)) {
                    canvas.drawArc(RectF((12 - r) * u, (20 - r) * u, (12 + r) * u, (20 + r) * u), 225f, 90f, false, paint)
                }
                paint.style = Paint.Style.FILL
                canvas.drawCircle(12 * u, 19.5f * u, 1.8f * u, paint)
            }
            2 -> {
                paint.color = Color.parseColor("#19D3FF")
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 2.2f * u
                canvas.drawRoundRect(RectF(4 * u, 5 * u, 20 * u, 16 * u), 2 * u, 2 * u, paint)
                canvas.drawLine(8 * u, 16 * u, 8 * u, 19 * u, paint)
                canvas.drawLine(16 * u, 16 * u, 16 * u, 19 * u, paint)
                canvas.drawLine(8 * u, 19 * u, 16 * u, 19 * u, paint)
                for (x in listOf(8f, 11f, 13f, 16f)) canvas.drawLine(x * u, 9 * u, x * u, 12 * u, paint)
            }
            3 -> {
                paint.color = Color.WHITE
                paint.style = Paint.Style.FILL
                val bars = listOf(Pair(3f, 15f), Pair(8.5f, 11f), Pair(14f, 7f), Pair(19.5f, 3f))
                for ((x, y) in bars) canvas.drawRoundRect(RectF(x * u, y * u, (x + 3.5f) * u, 20 * u), u, u, paint)
            }
        }
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
