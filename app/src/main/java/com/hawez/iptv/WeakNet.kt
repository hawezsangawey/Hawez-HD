package com.hawez.iptv

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

// When the line is too slow for the picture on air (a picture of 720 lines or more, while the Q bar stays
// under 45%, about 2 Mbit, for ten seconds), a small card says so in the top corner of the screen, with a
// red signal sign. The picture goes on playing and the card goes away by itself. It is said once for a
// channel in ten minutes.
object WeakNet {
    private const val LOW = 45
    private const val TIMES = 5
    private const val QUIET = 10 * 60 * 1000L
    private const val TEXT = "بینەری بەڕێز هێڵی ئینتەرنێتەکەت لاوازە کوالێتی بەرز گونجاو نییە بۆ تۆ"
    private var low = 0
    private var lastUrl: String? = null
    private var lastAt = 0L
    private var card: View? = null
    private val hand = Handler(Looper.getMainLooper())

    // Called with each reading of the bars (every two seconds): q, the height of the picture on air, its channel.
    fun check(a: Activity, q: Int, height: Int, url: String?) {
        if (url == null || height < 720 || q <= 0 || q >= LOW) {
            low = 0
            return
        }
        if (++low < TIMES) return
        low = 0
        val now = System.currentTimeMillis()
        if (url == lastUrl && now - lastAt < QUIET) return
        lastUrl = url
        lastAt = now
        show(a)
    }

    private fun show(a: Activity) {
        val root = a.findViewById<ViewGroup?>(android.R.id.content) ?: return
        val dp = a.resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        card?.let { root.removeView(it) }

        val c = LinearLayout(a)
        c.layoutDirection = View.LAYOUT_DIRECTION_RTL
        c.gravity = Gravity.CENTER_VERTICAL
        c.setPadding(px(14), px(12), px(16), px(12))
        c.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#F20A1A44"), Color.parseColor("#F2102A6E"))).also {
            it.cornerRadius = 20 * dp
            it.setStroke(px(2), Color.parseColor("#99E5484D"))
        }

        // The signal sign: four bars rising, only the first lit, in red.
        val sign = LinearLayout(a)
        sign.layoutDirection = View.LAYOUT_DIRECTION_LTR
        sign.gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        sign.background = GradientDrawable().also { it.setColor(Color.parseColor("#26E5484D")); it.cornerRadius = 14 * dp }
        sign.setPadding(px(10), px(10), px(10), px(10))
        for ((k, h) in intArrayOf(8, 14, 20, 26).withIndex()) {
            val b = View(a)
            b.background = GradientDrawable().also {
                it.setColor(Color.parseColor(if (k == 0) "#E5484D" else "#40FFFFFF"))
                it.cornerRadius = 2 * dp
            }
            sign.addView(b, LinearLayout.LayoutParams(px(5), px(h)).also { it.marginStart = if (k == 0) 0 else px(3) })
        }
        c.addView(sign, LinearLayout.LayoutParams(px(52), px(48)))

        val t = TextView(a)
        t.text = TEXT
        t.setTextColor(Color.WHITE)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        t.typeface = Typeface.DEFAULT_BOLD
        t.setLineSpacing(0f, 1.15f)
        Fonts.fit(t)
        c.addView(t, LinearLayout.LayoutParams(px(300), ViewGroup.LayoutParams.WRAP_CONTENT).also { it.marginStart = px(12) })

        val lp = FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.RIGHT)
        lp.setMargins(0, px(20), px(20), 0)
        c.alpha = 0f
        c.translationY = -12 * dp
        root.addView(c, lp)
        card = c
        c.animate().alpha(1f).translationY(0f).setDuration(300).start()
        hand.removeCallbacksAndMessages(null)
        hand.postDelayed({
            c.animate().alpha(0f).setDuration(400).withEndAction { root.removeView(c); if (card === c) card = null }.start()
        }, 7000)
    }
}
