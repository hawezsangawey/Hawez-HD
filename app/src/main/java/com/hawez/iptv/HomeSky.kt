package com.hawez.iptv

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.lifecycle.Lifecycle
import java.util.Calendar
import java.util.Locale

// The weather window of the home screen (Home.kt), as in the sample W1: two pages, the weather (HomeWeather)
// and the prayer times (Prayer.kt), turning one into the other every ten seconds. In the quarter of an hour
// before a prayer it stays on the prayer times. The title and two small marks on the bar say which page it is.
// When the city is changed (City.kt), both pages are drawn again for it.
object HomeSky {
    private const val TURN = 10_000L
    private const val HOLD = 15 * 60_000L
    private val Y = Color.parseColor("#FFD400")
    private val INK = Color.parseColor("#0A1A44")

    fun show(a: HomeActivity, w: LinearLayout, body: LinearLayout, top: TextView) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
            it.text = s; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); it.setTextColor(col); it.maxLines = 1
            if (bold) it.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(it)
        }

        // The bar of the window: its name, and the two marks before the English name.
        val bar = w.getChildAt(0) as LinearLayout
        val title = bar.getChildAt(0) as TextView
        val en = bar.getChildAt(bar.childCount - 1) as TextView
        val dots = LinearLayout(a)
        dots.gravity = Gravity.CENTER_VERTICAL
        val marks = List(2) { View(a) }
        marks.forEach { dots.addView(it, LinearLayout.LayoutParams(px(6f), px(6f)).also { p -> p.marginStart = px(4f) }) }
        bar.addView(dots, bar.childCount - 1, LinearLayout.LayoutParams(-2, -2).also { it.marginEnd = px(8f) })

        body.removeAllViews()
        val frame = FrameLayout(a)
        body.addView(frame, LinearLayout.LayoutParams(-1, -1))
        val wx = LinearLayout(a)
        wx.orientation = LinearLayout.VERTICAL
        val pr = LinearLayout(a)
        pr.orientation = LinearLayout.VERTICAL
        pr.visibility = View.GONE
        for (v in listOf(wx, pr)) { v.cameraDistance = 9000 * dp; frame.addView(v, FrameLayout.LayoutParams(-1, -1)) }

        // The prayer page: the next prayer and the time left, then the five, the next in yellow.
        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        head.addView(ImageView(a).also { it.setImageDrawable(Moon(Y)) }, LinearLayout.LayoutParams(px(24f), px(24f)))
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        val nextName = word("", 11f, 0xBFFFFFFF.toInt())
        val left = word("", 20f, Y, true)
        left.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        left.textDirection = View.TEXT_DIRECTION_LTR
        col.addView(nextName)
        col.addView(left)
        head.addView(col, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(8f) })
        val place = word("", 12f)
        head.addView(place)
        pr.addView(head, LinearLayout.LayoutParams(-1, px(42f)))
        val rows = List(5) { i ->
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(px(8f), 0, px(8f), 0)
            val n = word(Prayer.NAMES[i], 12f)
            val t = word("", 12f, Color.WHITE, true)
            t.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            r.addView(n)
            r.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
            r.addView(t)
            pr.addView(r, LinearLayout.LayoutParams(-1, px(20f)).also { it.topMargin = px(1.5f) })
            Triple(r, n, t)
        }

        var city = City.now(a)
        HomeWeather.show(a, wx, top)
        var onPrayer = false
        var since = 0L

        fun paintBar() {
            title.text = if (onPrayer) "کاتەکانی بانگ" else "کەشوهەوا"
            en.text = if (onPrayer) "PRAYER" else "WEATHER"
            Fonts.fit(title)
            marks.forEachIndexed { i, m ->
                val on = (i == 1) == onPrayer
                m.background = GradientDrawable().also { it.cornerRadius = 3 * dp; it.setColor(if (on) Y else 0x59FFFFFF) }
                m.layoutParams = (m.layoutParams as LinearLayout.LayoutParams).also { it.width = px(if (on) 16f else 6f) }
            }
        }

        fun paintPrayer(now: Long) {
            val (i, at) = Prayer.next(a, now)
            val s = (at - now) / 1000
            nextName.text = "بانگی داهاتوو · ${Prayer.NAMES[i]}"
            left.text = String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
            // In Ramadan: the time left to the iftar, or to the suhoor's end (Ramadan.kt).
            Ramadan.next(a, now)?.let { (what, end) -> nextName.text = "☾ $what"; left.text = Ramadan.left(end - now) }
            place.text = City.now(a)
            val today = Prayer.times(a, Calendar.getInstance())
            rows.forEachIndexed { k, (r, n, t) ->
                val next = k == i
                t.text = Prayer.hm(today[k])
                r.background = if (next) GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Y, Color.parseColor("#F5B800"))).also { it.cornerRadius = 6 * dp } else null
                n.setTextColor(if (next) INK else Color.WHITE)
                t.setTextColor(if (next) INK else Color.WHITE)
            }
        }

        // One page turns into the other: it turns away on its side and the other turns in.
        fun flip(toPrayer: Boolean) {
            if (toPrayer == onPrayer) return
            onPrayer = toPrayer
            val out = if (toPrayer) wx else pr
            val into = if (toPrayer) pr else wx
            out.animate().rotationY(90f).alpha(0f).setDuration(260).withEndAction {
                out.visibility = View.GONE; out.rotationY = 0f; out.alpha = 1f
                into.rotationY = -90f; into.alpha = 0f; into.visibility = View.VISIBLE
                into.animate().rotationY(0f).alpha(1f).setDuration(260).start()
            }.start()
            paintBar()
        }

        val clock = Handler(Looper.getMainLooper())
        val tick = object : Runnable {
            override fun run() {
                // While another app is in front, the page waits.
                if (!a.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) { clock.postDelayed(this, 5000); return }
                val now = System.currentTimeMillis()
                if (City.now(a) != city) { city = City.now(a); HomeWeather.show(a, wx, top) }
                paintPrayer(now)
                val near = Prayer.next(a, now).second - now < HOLD
                if (near) flip(true)
                else if (now - since >= TURN) { since = now; flip(!onPrayer) }
                clock.postDelayed(this, 1000)
            }
        }
        frame.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) { since = System.currentTimeMillis(); clock.removeCallbacks(tick); clock.post(tick) }
            override fun onViewDetachedFromWindow(v: View) = clock.removeCallbacks(tick)
        })
        paintBar()
        paintPrayer(System.currentTimeMillis())
        if (frame.isAttachedToWindow) { since = System.currentTimeMillis(); clock.post(tick) }
    }

    // A thin crescent for the prayer page.
    private class Moon(val color: Int) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).also { it.style = Paint.Style.STROKE; it.strokeWidth = 1.8f; it.strokeJoin = Paint.Join.ROUND }
        // The outline of a round, less a round set up and to the side of it.
        private val path = Path().also {
            it.addCircle(12f, 12f, 9f, Path.Direction.CW)
            it.op(Path().also { o -> o.addCircle(16.5f, 8f, 7.5f, Path.Direction.CW) }, Path.Op.DIFFERENCE)
        }

        override fun draw(c: Canvas) {
            val b = bounds
            val k = minOf(b.width(), b.height()) / 24f
            paint.color = color
            c.save()
            c.translate(b.left + (b.width() - 24 * k) / 2, b.top + (b.height() - 24 * k) / 2)
            c.scale(k, k)
            c.drawPath(path, paint)
            c.restore()
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
