package com.hawez.iptv

import android.app.Activity
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.net.TrafficStats
import android.os.Process
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.media3.common.util.UnstableApi
import java.util.Locale

// «Quick Signal»: a small window over the channel, at the top on the left, for the one who wants to see how the line is: the
// speed of the last minute as a line, and the picture's size, frames, coding, bitrate and what is kept ahead. Read once a second,
// and only while it is on (Plug.kt) and a channel's screen is in front.
@OptIn(UnstableApi::class)
object PlugSignal {
    private var view: Panel? = null

    fun watch(a: Activity) {
        leave()
        if (a !is PlayerScreen || !Plug.has(a, "signal") || !Features.on(a, Plug.SIGNAL)) return
        val root = a.findViewById<FrameLayout>(android.R.id.content) ?: return
        val dp = a.resources.displayMetrics.density
        val v = Panel(a)
        root.addView(v, FrameLayout.LayoutParams((214 * dp).toInt(), (112 * dp).toInt(), Gravity.TOP or Gravity.LEFT).also {
            it.leftMargin = (22 * dp).toInt(); it.topMargin = (18 * dp).toInt() })
        view = v
        // Not over the opening screen (Splash.kt).
        v.alpha = 0f
        v.animate().alpha(1f).setStartDelay(1800).setDuration(300).start()
    }

    fun leave() {
        val v = view ?: return
        view = null
        (v.parent as? ViewGroup)?.removeView(v)
    }

    private class Panel(private val a: PlayerScreen) : View(a) {
        private val dp = a.resources.displayMetrics.density
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        // Megabits of each of the last sixty seconds.
        private val speed = ArrayDeque<Float>()
        private var bytes = -1L
        private var at = 0L
        private val tick = object : Runnable {
            override fun run() {
                val b = TrafficStats.getUidRxBytes(Process.myUid())
                val t = System.currentTimeMillis()
                if (bytes >= 0 && b >= bytes && t > at) {
                    speed.addLast((b - bytes) * 8f / 1000 / (t - at))
                    while (speed.size > 60) speed.removeFirst()
                }
                bytes = b
                at = t
                invalidate()
                postDelayed(this, 1000)
            }
        }

        init { isFocusable = false; isClickable = false }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); post(tick) }
        override fun onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow() }

        private fun say(c: Canvas, s: String, x: Float, y: Float, col: Int, size: Float, bold: Boolean = false, end: Boolean = false) {
            p.style = Paint.Style.FILL
            p.color = col
            p.textSize = size * dp
            p.typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            p.textAlign = if (end) Paint.Align.RIGHT else Paint.Align.LEFT
            c.drawText(s, x * dp, y * dp, p)
        }

        override fun onDraw(c: Canvas) {
            val w = width / dp
            p.style = Paint.Style.FILL
            p.color = 0xC2060E26.toInt()
            c.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), 10 * dp, 10 * dp, p)
            val e = a.exo()
            val v = e?.videoFormat
            val now = speed.lastOrNull() ?: 0f
            say(c, String.format(Locale.US, "%.1f", now), 10f, 24f, 0xFFFFD400.toInt(), 19f, true)
            say(c, "Mb/s", 10f + p.measureText(String.format(Locale.US, "%.1f", now)) / dp + 4, 24f, 0xFFB9C0DA.toInt(), 10f)
            val keep = ((e?.totalBufferedDuration ?: 0L) / 1000).toInt()
            say(c, "Buffer ${keep}s", w - 10, 22f, if (keep >= 5) 0xFF2EE59D.toInt() else if (keep >= 2) 0xFFFFB020.toInt() else 0xFFFF5C5C.toInt(), 12f, true, true)
            // The line: as high as the fastest second of the minute.
            val top = 32f * dp
            val foot = 74f * dp
            val most = maxOf(1f, speed.maxOrNull() ?: 1f)
            if (speed.size > 1) {
                val g = Path()
                val step = (width - 20 * dp) / 59
                val x0 = width - 10 * dp - (speed.size - 1) * step
                speed.forEachIndexed { i, s -> val y = foot - (foot - top) * s / most; if (i == 0) g.moveTo(x0, y) else g.lineTo(x0 + i * step, y) }
                p.style = Paint.Style.STROKE
                p.strokeWidth = 2 * dp
                p.color = 0xFF19D3FF.toInt()
                c.drawPath(g, p)
                g.lineTo(width - 10 * dp, foot)
                g.lineTo(x0, foot)
                g.close()
                p.style = Paint.Style.FILL
                p.color = 0x3319D3FF
                c.drawPath(g, p)
            }
            p.color = 0x33FFFFFF
            c.drawRect(10 * dp, foot, width - 10 * dp, foot + dp, p)
            val size = if (v != null && v.height > 0) "${v.width}×${v.height}" else "—"
            val fps = if (v != null && v.frameRate > 0) String.format(Locale.US, "%.0f fps", v.frameRate) else ""
            say(c, listOf(size, fps, codecName(v?.sampleMimeType)).filter { it.isNotEmpty() }.joinToString("  "), 10f, 90f, Color.WHITE, 11f, true)
            val rate = rateText(maxOf(v?.bitrate ?: 0, 0).toLong())
            say(c, listOf(streamKind(a.onAir()?.url ?: ""), rate, audioName(e?.audioFormat?.sampleMimeType, e?.audioFormat?.channelCount ?: 0)).filter { it.isNotEmpty() }.joinToString("  "), 10f, 104f, 0xFFB9C0DA.toInt(), 10.5f)
        }
    }
}
