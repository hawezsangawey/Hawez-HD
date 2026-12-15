package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.sin

// «Radio Visualizer», as on a receiver playing a radio station: moving bars in the app's pink and blue along the
// bottom, the station's logo and name in a card at the top, and the clock. It lies over the station's own
// picture (the panel's, or its logo), so that still shows behind it. The bars only move with the music's beat
// in look: the app does not listen to the sound itself, which would need the microphone permission.
object RadioViz {
    private var view: FrameLayout? = null

    // Over the radio box while a station plays; gone for a TV channel.
    fun on(a: Activity, box: ViewGroup, c: Channel, at: Int) {
        off()
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val root = FrameLayout(a)
        root.isClickable = false
        root.isFocusable = false
        val bars = Bars(a)
        root.addView(bars, FrameLayout.LayoutParams(-1, -1).also { it.topMargin = px(0f) })

        // The card: logo, name, «Radio», and the clock beside it.
        val card = LinearLayout(a)
        card.gravity = Gravity.CENTER_VERTICAL
        card.layoutDirection = View.LAYOUT_DIRECTION_RTL
        card.setPadding(px(12f), px(10f), px(16f), px(10f))
        card.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xD90E1E48.toInt(), 0xE6060E26.toInt())).also {
            it.cornerRadius = 16 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        val logo = ImageView(a)
        logo.scaleType = ImageView.ScaleType.FIT_CENTER
        logo.background = GradientDrawable().also { it.setColor(0x1FFFFFFF); it.cornerRadius = 10 * dp }
        logo.setPadding(px(4f), px(4f), px(4f), px(4f))
        if (c.logo.isNotEmpty()) logo.load(c.logo)
        card.addView(logo, LinearLayout.LayoutParams(px(56f), px(56f)))
        val words = LinearLayout(a)
        words.orientation = LinearLayout.VERTICAL
        val name = TextView(a)
        name.text = c.name
        name.setTextColor(Color.WHITE)
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        name.typeface = Typeface.DEFAULT_BOLD
        name.maxLines = 1
        Fonts.fit(name)
        words.addView(name)
        val tag = TextView(a)
        tag.text = "📻 ڕادیۆ · Radio"
        tag.setTextColor(Color.parseColor("#FFD400"))
        tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        Fonts.fit(tag)
        words.addView(tag)
        card.addView(words, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(12f) })
        val clock = TextView(a)
        clock.setTextColor(Color.WHITE)
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
        clock.typeface = Typeface.DEFAULT_BOLD
        clock.textDirection = View.TEXT_DIRECTION_LTR
        card.addView(clock, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(22f) })
        root.addView(card, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.START).also { it.setMargins(px(24f), px(24f), px(24f), 0) })
        val time = object : Runnable {
            override fun run() {
                clock.text = SimpleDateFormat("HH:mm", Locale.US).format(Date())
                root.postDelayed(this, 30_000)
            }
        }
        time.run()
        box.addView(root, at.coerceIn(0, box.childCount), ViewGroup.LayoutParams(-1, -1))
        view = root
    }

    fun off() {
        view?.let { v -> (v.parent as? ViewGroup)?.removeView(v) }
        view = null
    }

    // Forty bars along the bottom third, each rising and falling on its own slow waves.
    private class Bars(c: Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val start = System.currentTimeMillis()
        private val n = 40

        override fun onDraw(cv: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0 || h <= 0) return
            val base = h * .94f
            val top = h * .62f
            if (p.shader == null) p.shader = LinearGradient(0f, top, 0f, base,
                Color.parseColor("#FF2E93"), Color.parseColor("#19D3FF"), Shader.TileMode.CLAMP)
            val t = (System.currentTimeMillis() - start) / 1000.0
            val gap = w * .006f
            val bw = (w * .8f - gap * (n - 1)) / n
            var x = w * .1f
            for (i in 0 until n) {
                val v = (.35 + .25 * sin(t * 3.1 + i * .7) + .2 * sin(t * 5.3 + i * 1.9) + .15 * sin(t * 1.7 + i * .3)).coerceIn(.06, 1.0)
                val y = base - (base - top) * v.toFloat()
                cv.drawRoundRect(RectF(x, y, x + bw, base), bw / 2, bw / 2, p)
                x += bw + gap
            }
            postInvalidateDelayed(50)
        }
    }
}
