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
import android.graphics.drawable.Drawable
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// What the channel card (InfoKeys.kt) and the foot of the channel list (ListHead.kt) say beside the clock: the weather of the
// city chosen, from Open-Meteo, and the next prayer.
object SkyNow {
    private var asked = 0L
    // What was read last, and what it said: the degrees and the code.
    private var read = ""
    private var said: Pair<Int, Int>? = null

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)

    private fun where(c: Context): String {
        val lat = prefs(c).getFloat("city_lat", 0f).let { if (it == 0f) 36.19f else it }
        val lon = prefs(c).getFloat("city_lon", 0f).let { if (it == 0f) 44.01f else it }
        return String.format(Locale.US, "%.2f,%.2f", lat, lon)
    }

    // The degrees and the sign ("sun", "moon", "cloud", "rain", "snow") now, as last read; null when nothing is known. Asked for
    // again after half an hour (kept with the car's launcher, CarDraw.kt); what comes is seen at the next look.
    fun now(a: Activity): Pair<Int, String>? {
        val p = prefs(a)
        val place = where(a)
        val mine = p.getString("car_wx_for", "") == place
        val age = System.currentTimeMillis() - p.getLong("car_wx_at", 0)
        if ((!mine || age > 30 * 60_000L) && System.currentTimeMillis() - asked > 5 * 60_000L || !mine && System.currentTimeMillis() - asked > 20_000L) ask(a.applicationContext, place)
        // Too old to be called the weather of now.
        if (!mine || age > 3 * 3_600_000L) return null
        return try {
            val t = p.getString("car_wx", "") ?: ""
            if (t != read || said == null) {
                val o = JSONObject(t).getJSONObject("current")
                said = Math.round(o.getDouble("temperature_2m")).toInt() to o.getInt("weather_code")
                read = t
            }
            val (deg, code) = said ?: return null
            val hour = Date().let { SimpleDateFormat("H", Locale.US).format(it).toInt() }
            deg to when {
                code in 71..77 || code in 85..86 -> "snow"
                code >= 51 -> "rain"
                code >= 2 -> "cloud"
                hour in 6..17 -> "sun"
                else -> "moon"
            }
        } catch (_: Exception) { null }
    }

    private fun ask(c: Context, place: String) {
        asked = System.currentTimeMillis()
        Thread {
            val t = try {
                val u = URL("https://api.open-meteo.com/v1/forecast?latitude=${place.replace(",", "&longitude=")}&current=temperature_2m,weather_code" +
                    "&hourly=temperature_2m,weather_code&timezone=auto&forecast_days=2").openConnection() as HttpURLConnection
                u.connectTimeout = 8000; u.readTimeout = 8000
                try { u.inputStream.bufferedReader().readText() } finally { u.disconnect() }
            } catch (_: Exception) { "" }
            if (t.isNotEmpty()) prefs(c).edit().putString("car_wx", t).putString("car_wx_for", place).putLong("car_wx_at", System.currentTimeMillis()).apply()
        }.start()
    }

    fun clock(c: Context, t: Long): String = SimpleDateFormat(if (prefs(c).getBoolean("clock12", false)) "h:mm" else "HH:mm", Locale.US).format(Date(t))

    // The next prayer: its name, its time, and how long until it, as "0:23".
    fun prayer(c: Context): Triple<String, String, String> {
        val (n, at) = Prayer.next(c)
        val left = ((at - System.currentTimeMillis() + 59_999) / 60_000).toInt().coerceAtLeast(0)
        return Triple(Prayer.NAMES[n], clock(c, at), String.format(Locale.US, "%d:%02d", left / 60, left % 60))
    }
}

// The sign of the weather, or of the prayer ("moon"), in yellow and white on a grid of 24 × 24.
class SkyIcon(kind: String) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    var kind = kind
        set(v) { if (field != v) { field = v; invalidateSelf() } }

    override fun draw(c: Canvas) {
        val k = minOf(bounds.width(), bounds.height()) / 24f
        c.save()
        c.translate(bounds.exactCenterX() - 12 * k, bounds.exactCenterY() - 12 * k)
        c.scale(k, k)
        p.style = Paint.Style.FILL
        p.color = 0xFFFFE066.toInt()
        when (kind) {
            "sun" -> {
                c.drawCircle(12f, 12f, 5f, p)
                p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.strokeCap = Paint.Cap.ROUND
                for (i in 0 until 8) { val a = Math.toRadians(i * 45.0); val x = Math.cos(a).toFloat(); val y = Math.sin(a).toFloat(); c.drawLine(12 + 8 * x, 12 + 8 * y, 12 + 10 * x, 12 + 10 * y, p) }
            }
            "moon" -> c.drawPath(Path().also { it.arcTo(RectF(3f, 3f, 21f, 21f), 10.3f, 249.4f, true); it.arcTo(RectF(9f, 0f, 24f, 15f), 215.5f, -161f); it.close() }, p)
            else -> {
                if (kind == "cloud") c.drawCircle(9f, 8.5f, 4.2f, p)
                val up = if (kind == "cloud") 0f else -3f
                p.color = Color.WHITE
                c.drawPath(Path().also {
                    it.moveTo(8f, 19.5f + up); it.cubicTo(3f, 19f + up, 3f, 12.5f + up, 7.5f, 12f + up); it.cubicTo(9f, 7f + up, 16f, 7.3f + up, 17.5f, 13f + up)
                    it.cubicTo(22f, 13.3f + up, 21.8f, 19.3f + up, 17.5f, 19.5f + up); it.close() }, p)
                p.color = 0xFF7FD4FF.toInt()
                p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.strokeCap = Paint.Cap.ROUND
                if (kind == "rain") for (x in listOf(9f, 13f, 17f)) c.drawLine(x, 19f, x - 1, 22f, p)
                if (kind == "snow") for (x in listOf(8.5f, 12.5f, 16.5f)) c.drawPoint(x, 21f, p)
            }
        }
        c.restore()
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// The thin line of colours: on the upper edge of the channel card, and under the row the remote is on.
class ColorLine(private val dp: Float, private val side: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    companion object {
        fun draw(c: Canvas, p: Paint, l: Float, r: Float, y: Float, h: Float) {
            p.style = Paint.Style.FILL
            p.color = Color.WHITE
            p.shader = LinearGradient(l, 0f, r, 0f, intArrayOf(0x00FF2E93, 0xFFFF2E93.toInt(), 0xFFFFE066.toInt(), 0xFF19D3FF.toInt(), 0x0019D3FF), floatArrayOf(0f, .18f, .5f, .82f, 1f), Shader.TileMode.CLAMP)
            c.drawRoundRect(RectF(l, y, r, y + h), h / 2, h / 2, p)
            p.shader = null
        }
    }

    override fun draw(c: Canvas) = draw(c, p, bounds.left + side * dp, bounds.right - side * dp, bounds.top.toFloat(), 2.5f * dp)
    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}
