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
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.View
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

// What the car's launcher (CarHome.kt) is drawn with: its signs, its speedometer, the map drawn in place of a live
// one, and the weather of the coming hours.

// A sign on a grid of 24 × 24. "tile": two colours of a rounded tile behind it, or none.
class CarIcon(private val kind: String, private val color: Int = Color.WHITE, private val tile: Pair<Int, Int>? = null) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private var fill = false

    private fun line(vararg f: Float) { path.moveTo(f[0], f[1]); var i = 2; while (i < f.size) { path.lineTo(f[i], f[i + 1]); i += 2 } }
    private fun box(l: Float, t: Float, r: Float, b: Float, c: Float) = path.addRoundRect(RectF(l, t, r, b), c, c, Path.Direction.CW)
    private fun dot(x: Float, y: Float, r: Float) = path.addCircle(x, y, r, Path.Direction.CW)

    init {
        when (kind) {
            "home" -> line(9f, 20f, 4f, 20f, 4f, 11f, 12f, 4f, 20f, 11f, 20f, 20f, 15f, 20f, 15f, 14f, 9f, 14f, 9f, 20f)
            "nav" -> { line(12f, 3f, 19f, 20f, 12f, 16f, 5f, 20f, 12f, 3f); path.close() }
            "cam" -> { line(4f, 8f, 8f, 8f, 9.5f, 5.5f, 14.5f, 5.5f, 16f, 8f, 20f, 8f, 20f, 19f, 4f, 19f, 4f, 8f); path.close(); dot(12f, 13f, 3.2f) }
            "set" -> { line(4f, 7f, 13f, 7f); line(17f, 7f, 20f, 7f); line(4f, 17f, 7f, 17f); line(11f, 17f, 20f, 17f); dot(15f, 7f, 2f); dot(9f, 17f, 2f) }
            "phone" -> {
                path.moveTo(6f, 3f); path.lineTo(9f, 3f); path.lineTo(11f, 8f); path.lineTo(8.5f, 9.8f); path.quadTo(10.2f, 13.8f, 14.2f, 15.5f)
                path.lineTo(16f, 13f); path.lineTo(21f, 15f); path.lineTo(21f, 18f); path.quadTo(21f, 21f, 18f, 21f)
                path.cubicTo(10f, 21f, 3f, 14f, 3f, 6f); path.quadTo(3f, 3f, 6f, 3f); path.close()
            }
            "music" -> { dot(7.5f, 17.5f, 2.8f); dot(17f, 15.5f, 2.8f); line(10.3f, 17.5f, 10.3f, 6f, 19.8f, 4f, 19.8f, 15.5f) }
            "loc" -> { dot(12f, 12f, 6.5f); line(12f, 2.5f, 12f, 5.5f); line(12f, 18.5f, 12f, 21.5f); line(2.5f, 12f, 5.5f, 12f); line(18.5f, 12f, 21.5f, 12f) }
            "work" -> { box(3.5f, 8f, 20.5f, 20f, 2.5f); line(9f, 8f, 9f, 5f, 15f, 5f, 15f, 8f); line(3.5f, 13f, 20.5f, 13f) }
            "find" -> { dot(11f, 11f, 6.5f); line(16f, 16f, 20f, 20f) }
            "moon" -> { path.arcTo(RectF(3f, 3f, 21f, 21f), 10.3f, 249.4f, true); path.arcTo(RectF(9f, 0f, 24f, 15f), 215.5f, -161f); path.close() }
            "sun" -> { dot(12f, 12f, 4.2f); for (i in 0 until 8) { val a = Math.toRadians(i * 45.0); val x = Math.cos(a).toFloat(); val y = Math.sin(a).toFloat()
                line(12 + 7 * x, 12 + 7 * y, 12 + 9 * x, 12 + 9 * y) } }
            "cloud", "rain", "snow" -> {
                val up = if (kind == "cloud") 0f else -3f
                path.moveTo(7f, 18.5f + up); path.cubicTo(1.8f, 18f + up, 1.8f, 10.4f + up, 6.6f, 9.9f + up)
                path.cubicTo(8f, 4.2f + up, 16.4f, 4.4f + up, 17.8f, 11.4f + up); path.cubicTo(22.4f, 11.8f + up, 22f, 18.4f + up, 17.2f, 18.5f + up); path.close()
                if (kind == "rain") { line(8.5f, 18.5f, 7.5f, 21.5f); line(12.5f, 18.5f, 11.5f, 21.5f); line(16.5f, 18.5f, 15.5f, 21.5f) }
                if (kind == "snow") for (x in listOf(8f, 12f, 16f)) dot(x, 20f, 0.5f)
            }
            "play" -> { line(8f, 5f, 19f, 12f, 8f, 19f, 8f, 5f); path.close(); fill = true }
            "pause" -> { line(8.5f, 5f, 8.5f, 19f); line(15.5f, 5f, 15.5f, 19f) }
            "next" -> { line(6f, 5f, 15f, 12f, 6f, 19f, 6f, 5f); path.close(); line(18f, 5f, 18f, 19f) }
            "x" -> { line(6f, 6f, 18f, 18f); line(18f, 6f, 6f, 18f) }
            else -> { box(4f, 4f, 10.5f, 10.5f, 1.8f); box(13.5f, 4f, 20f, 10.5f, 1.8f); box(4f, 13.5f, 10.5f, 20f, 1.8f); box(13.5f, 13.5f, 20f, 20f, 1.8f) }
        }
    }

    override fun draw(c: Canvas) {
        val b = RectF(bounds)
        val part = if (tile != null) {
            p.style = Paint.Style.FILL
            p.shader = LinearGradient(b.left, b.top, b.right, b.bottom, tile.first, tile.second, Shader.TileMode.CLAMP)
            c.drawRoundRect(b, b.width() * .32f, b.width() * .32f, p)
            p.shader = null
            .54f
        } else 1f
        val k = minOf(b.width(), b.height()) * part / 24
        c.save()
        c.translate(b.centerX() - 12 * k, b.centerY() - 12 * k)
        c.scale(k, k)
        p.style = if (fill) Paint.Style.FILL_AND_STROKE else Paint.Style.STROKE
        p.strokeWidth = if (kind == "pause") 3f else 1.9f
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

// The speedometer: up to 180 on three quarters of a round, pink to blue, with its numbers; «–» without a GPS.
class CarDial(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private var to = -1
    private var at = 0f
    private var shade: Shader? = null

    fun set(kmh: Int) { if (kmh != to) { to = kmh; invalidate() } }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { shade = null }

    override fun onDraw(c: Canvas) {
        val s = minOf(width, height) / 100f
        if (s <= 0) return
        c.save()
        c.translate((width - 100 * s) / 2, (height - 100 * s) / 2 + 5 * s)
        c.scale(s, s)
        box.set(7f, 7f, 93f, 93f)
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeWidth = 6.5f
        p.color = 0x24FFFFFF
        c.drawArc(box, 135f, 270f, false, p)
        val goal = maxOf(0, to).toFloat()
        if (at != goal) { at += (goal - at) * .25f; if (Math.abs(goal - at) < .4f) at = goal else postInvalidateDelayed(40) }
        if (at > 0) {
            p.shader = shade ?: SweepGradient(50f, 50f, intArrayOf(0xFF19D3FF.toInt(), 0xFF19D3FF.toInt(), 0xFFFF2E93.toInt(), 0xFFFF2E93.toInt(), 0xFF19D3FF.toInt(), 0xFF19D3FF.toInt()),
                floatArrayOf(0f, .14f, .3f, .4f, .72f, 1f)).also { shade = it }
            c.drawArc(box, 135f, 270f * minOf(1f, at / 180f), false, p)
            p.shader = null
        }
        p.strokeWidth = .8f
        for (i in 0..18) {
            val a = Math.toRadians(135.0 + i * 15)
            val x = Math.cos(a).toFloat(); val y = Math.sin(a).toFloat()
            val big = i % 3 == 0
            p.style = Paint.Style.STROKE
            p.color = if (big) 0xCCFFFFFF.toInt() else 0x59FFFFFF
            val r = if (big) 33.5f else 34.8f
            c.drawLine(50 + r * x, 50 + r * y, 50 + 36.5f * x, 50 + 36.5f * y, p)
            if (big) { p.style = Paint.Style.FILL; word(c, (i * 10).toString(), 50 + 28 * x, 51.7f + 28 * y, 4.8f, 0xA6FFFFFF.toInt(), false) }
        }
        p.style = Paint.Style.FILL
        word(c, if (to < 0) "–" else to.toString(), 50f, 58f, 23f, Color.WHITE, true)
        word(c, "km/h", 50f, 67f, 5.5f, 0xB3FFFFFF.toInt(), false)
        c.restore()
    }

    private fun word(c: Canvas, s: String, x: Float, y: Float, size: Float, col: Int, bold: Boolean) {
        p.color = col
        p.textAlign = Paint.Align.CENTER
        p.textSize = size
        p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        c.drawText(s, x, y, p)
    }
}

// A map only drawn: streets, a river and where the car is, for a screen without the live one.
class CarDrawnMap(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).also { it.strokeCap = Paint.Cap.ROUND; it.strokeJoin = Paint.Join.ROUND }

    override fun onDraw(c: Canvas) {
        c.drawColor(0xFF16245A.toInt())
        val s = maxOf(width / 900f, height / 620f)
        c.save()
        c.translate((width - 900 * s) / 2, (height - 620 * s) / 2)
        c.scale(s, s)
        p.style = Paint.Style.STROKE
        fun way(col: Int, w: Float, vararg f: Float) {
            val q = Path()
            q.moveTo(f[0], f[1]); q.cubicTo(f[2], f[3], f[4], f[5], f[6], f[7])
            p.color = col; p.strokeWidth = w
            c.drawPath(q, p)
        }
        way(0xFF15396F.toInt(), 90f, -40f, 600f, 240f, 520f, 520f, 700f, 940f, 540f)
        p.color = 0xFF273A7C.toInt(); p.strokeWidth = 9f
        for (i in -3..13) c.drawLine(i * 88f, -20f, i * 88f + 170, 760f, p)
        for (i in -2..10) c.drawLine(-20f, i * 82f + 60, 920f, i * 82f - 90, p)
        way(0xFF3A519E.toInt(), 22f, -20f, 250f, 200f, 180f, 420f, 260f, 920f, 60f)
        way(0xFF3A519E.toInt(), 22f, 330f, -20f, 360f, 240f, 480f, 420f, 470f, 720f)
        p.style = Paint.Style.FILL
        p.color = 0x474DA3FF
        c.drawCircle(428f, 390f, 44f, p)
        p.color = Color.WHITE
        c.drawPath(Path().also { it.moveTo(428f, 360f); it.lineTo(448f, 410f); it.lineTo(428f, 399f); it.lineTo(408f, 410f); it.close() }, p)
        c.restore()
    }
}

// The weather of the coming hours, from Open-Meteo, as the launcher of the TV asks it (HomeApps.kt): kept half an hour.
object CarSky {
    class Hour(val h: Int, val temp: Int, val sign: String)

    private fun sign(code: Int, h: Int) = when {
        code in 71..77 || code in 85..86 -> "snow"
        code >= 51 -> "rain"
        code >= 3 -> "cloud"
        h in 6..17 -> "sun"
        else -> "moon"
    }

    // "done" is told, on the main thread, now and three of the coming hours; nothing when it cannot be read.
    fun ask(a: HomeActivity, done: (List<Hour>) -> Unit) {
        val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        val lat = p.getFloat("city_lat", 0f).let { if (it == 0f) 36.19f else it }
        val lon = p.getFloat("city_lon", 0f).let { if (it == 0f) 44.01f else it }
        val where = String.format(Locale.US, "%.2f,%.2f", lat, lon)
        val keep = p.getString("car_wx", "") ?: ""
        val fresh = p.getString("car_wx_for", "") == where && System.currentTimeMillis() - p.getLong("car_wx_at", 0) < 30 * 60_000L
        if (keep.isNotEmpty() && fresh) { done(read(keep)); return }
        Thread {
            val t = try {
                val c = URL("https://api.open-meteo.com/v1/forecast?latitude=${where.replace(",", "&longitude=")}&current=temperature_2m,weather_code" +
                    "&hourly=temperature_2m,weather_code&timezone=auto&forecast_days=2").openConnection() as HttpURLConnection
                c.connectTimeout = 8000; c.readTimeout = 8000
                try { c.inputStream.bufferedReader().readText() } finally { c.disconnect() }
            } catch (_: Exception) { "" }
            if (t.isNotEmpty()) p.edit().putString("car_wx", t).putString("car_wx_for", where).putLong("car_wx_at", System.currentTimeMillis()).apply()
            a.runOnUiThread { if (!a.isDestroyed) done(read(t)) }
        }.start()
    }

    private fun read(t: String): List<Hour> = try {
        val o = JSONObject(t)
        val now = o.getJSONObject("current")
        val hour = now.getString("time").substring(11, 13).toInt()
        val all = o.getJSONObject("hourly")
        val temps = all.getJSONArray("temperature_2m")
        val codes = all.getJSONArray("weather_code")
        listOf(Hour(hour, Math.round(now.getDouble("temperature_2m")).toInt(), sign(now.getInt("weather_code"), hour))) +
            listOf(2, 5, 10).map { hour + it }.map { Hour(it % 24, Math.round(temps.getDouble(it)).toInt(), sign(codes.getInt(it), it % 24)) }
    } catch (_: Exception) { emptyList() }
}
