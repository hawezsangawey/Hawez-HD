package com.hawez.iptv

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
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

// Which network the device is on: 1 Wi-Fi, 2 a cable (or another that is not a phone network),
// 3 mobile data, 0 none.
@Suppress("DEPRECATION")
fun netKind(ctx: Context): Int = try {
    val cm = ctx.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    if (Build.VERSION.SDK_INT >= 23) {
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        when {
            caps == null -> 0
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 2
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 1
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> 3
            else -> 2
        }
    } else {
        when (cm.activeNetworkInfo?.type) {
            null -> 0
            ConnectivityManager.TYPE_WIFI -> 1
            ConnectivityManager.TYPE_MOBILE -> 3
            else -> 2
        }
    }
} catch (_: Exception) { 0 }

// The band of the Wi-Fi: " 5GHz", " 2.4GHz", or "" when it cannot be read.
@Suppress("DEPRECATION")
fun wifiBand(ctx: Context): String {
    val f = try { (ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).connectionInfo.frequency } catch (_: Exception) { 0 }
    return if (f > 4900) " 5GHz" else if (f > 2000) " 2.4GHz" else ""
}

// The network in words, as the card and Settings write it: "Wi-Fi 5GHz · 72%", "Ethernet"...
fun netWords(ctx: Context, kind: Int, band: Boolean): String {
    val pct = Meters.signal(ctx)
    return when (kind) {
        1 -> "Wi-Fi" + (if (band) wifiBand(ctx) else "") + " · $pct%"
        2 -> "Ethernet"
        3 -> "Mobile · $pct%"
        else -> "—"
    }
}

// A ring that is filled so far ("part", 0 to 1), in one colour on a pale one.
class Ring(private val dp: Float, private val color: String) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var part = 0f
        set(v) {
            field = v.coerceIn(0f, 1f)
            invalidateSelf()
        }

    override fun draw(canvas: Canvas) {
        val b = bounds
        val w = 10 * dp
        val box = RectF(b.left + w / 2, b.top + w / 2, b.right - w / 2, b.bottom - w / 2)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = w
        paint.strokeCap = Paint.Cap.ROUND
        paint.color = Color.parseColor("#26FFFFFF")
        canvas.drawArc(box, 0f, 360f, false, paint)
        paint.color = Color.parseColor(color)
        if (part > 0f) canvas.drawArc(box, -90f, 360f * part, false, paint)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// The bar of S or Q as the channel list has it (res/drawable/bar.xml): one line with round ends, filled as far as it is.
class Segments(private val dp: Float) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var value = 0
    private var color = Color.WHITE

    fun set(v: Int, c: String) {
        value = v.coerceIn(0, 100)
        color = Color.parseColor(c)
        invalidateSelf()
    }

    override fun draw(canvas: Canvas) {
        val b = RectF(bounds)
        val r = minOf(b.height() / 2, 4 * dp)
        paint.color = 0x33FFFFFF
        canvas.drawRoundRect(b, r, r, paint)
        if (value == 0) return
        paint.color = color
        canvas.drawRoundRect(RectF(b.left, b.top, b.left + maxOf(b.height(), b.width() * value / 100f), b.bottom), r, r, paint)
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

// The small signs of Settings, drawn in lines: 0 a person, 1 a screen with play, 2 a palette, 3 a lock, 4 Wi-Fi,
// 5 an arrow up, 6 a speech bubble, 7 "i", 8 a phone, 9 a paper plane, 10 a star.
class Sign(private val kind: Int) : Drawable() {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    var color = Color.parseColor("#FFE066")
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
        paint.color = color
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.strokeCap = Paint.Cap.ROUND
        paint.strokeJoin = Paint.Join.ROUND
        val p = android.graphics.Path()
        when (kind) {
            0 -> { canvas.drawCircle(12f, 8f, 4f, paint); canvas.drawArc(RectF(4f, 14f, 20f, 30f), 180f, 180f, false, paint) }
            1 -> { canvas.drawRoundRect(RectF(3f, 5f, 21f, 19f), 3f, 3f, paint); p.moveTo(10f, 9f); p.lineTo(15f, 12f); p.lineTo(10f, 15f); p.close() }
            2 -> { canvas.drawCircle(12f, 12f, 9f, paint); for ((x, y) in listOf(Pair(8f, 10f), Pair(12f, 7f), Pair(16f, 10f))) canvas.drawCircle(x, y, 1f, paint) }
            3 -> { canvas.drawRoundRect(RectF(5f, 11f, 19f, 21f), 2f, 2f, paint); canvas.drawArc(RectF(8f, 4f, 16f, 12f), 180f, 180f, false, paint); canvas.drawLine(8f, 8f, 8f, 11f, paint); canvas.drawLine(16f, 8f, 16f, 11f, paint) }
            4 -> { for (r in listOf(4f, 8f, 12f)) canvas.drawArc(RectF(12 - r, 20 - r, 12 + r, 20 + r), 225f, 90f, false, paint) }
            5 -> { canvas.drawLine(12f, 16f, 12f, 4f, paint); canvas.drawLine(6f, 10f, 12f, 4f, paint); canvas.drawLine(18f, 10f, 12f, 4f, paint); canvas.drawLine(4f, 20f, 20f, 20f, paint) }
            6 -> { p.moveTo(4f, 5f); p.lineTo(20f, 5f); p.lineTo(20f, 16f); p.lineTo(9f, 16f); p.lineTo(4f, 20f); p.close(); canvas.drawPath(p, paint); p.reset() }
            7 -> { canvas.drawCircle(12f, 12f, 9f, paint); canvas.drawLine(12f, 11f, 12f, 17f, paint); canvas.drawLine(12f, 7.5f, 12f, 8f, paint) }
            8 -> { p.moveTo(6f, 3f); p.lineTo(10f, 3f); p.lineTo(12f, 8f); p.lineTo(9f, 10f); p.quadTo(11f, 14f, 14f, 15f); p.lineTo(16f, 12f); p.lineTo(21f, 14f); p.lineTo(21f, 18f); p.quadTo(21f, 20f, 19f, 20f); p.quadTo(5f, 19f, 4f, 5f); p.quadTo(4f, 3f, 6f, 3f); canvas.drawPath(p, paint); p.reset() }
            10 -> { for (k in 0 until 10) { val r = if (k % 2 == 0) 10f else 4.2f; val t = Math.toRadians(-90.0 + k * 36); val x = 12f + r * Math.cos(t).toFloat(); val y = 12.5f + r * Math.sin(t).toFloat(); if (k == 0) p.moveTo(x, y) else p.lineTo(x, y) }; p.close(); canvas.drawPath(p, paint); p.reset() }
            9 -> { p.moveTo(3f, 11f); p.lineTo(21f, 3f); p.lineTo(15f, 21f); p.lineTo(12f, 14f); p.close(); canvas.drawPath(p, paint); p.reset(); canvas.drawLine(12f, 14f, 21f, 3f, paint) }
        }
        if (!p.isEmpty) {
            paint.style = Paint.Style.FILL
            canvas.drawPath(p, paint)
        }
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
