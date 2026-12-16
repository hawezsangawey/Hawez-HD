package com.hawez.iptv

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

// Settings → Features → live scores: while matches of the panel's list are being played, a thin line at the top
// of the picture runs with their scores and minutes, as the panel writes them. The list is asked again every three
// minutes while a match is near or on, and not at all otherwise.
object Scores {
    private var bar: LinearLayout? = null
    private var words: TextView? = null
    private var asked = 0L

    // Every half minute (Live.kt).
    fun tick(a: Activity) {
        if (!Features.on(a, Features.SCORES)) { hide(); return }
        val now = System.currentTimeMillis()
        val near = Games.last.any { now > it.at - 10 * 60_000L && gameState(it.at, now) < 2 }
        if (near && SystemClock.elapsedRealtime() - asked > 3 * 60_000L) {
            asked = SystemClock.elapsedRealtime()
            Games.fetch(a) { draw(a) }
        }
        draw(a)
    }

    private fun draw(a: Activity) {
        // The line of a screen that is gone (the app started again) is let go.
        if (bar != null && bar?.context !== a) { bar = null; words = null }
        val now = System.currentTimeMillis()
        val on = Games.last.filter { gameState(it.at, now) == 1 }
        if (on.isEmpty() || !Features.on(a, Features.SCORES)) { hide(); return }
        val text = on.joinToString("        ") { g ->
            val score = if (g.sa.isEmpty() && g.sb.isEmpty()) "×" else g.sa.ifEmpty { "0" } + " - " + g.sb.ifEmpty { "0" }
            g.a + "  " + score + "  " + g.b + (if (g.min.isNotEmpty()) "  (" + g.min + ")" else "")
        }
        val t = words ?: make(a) ?: return
        if (t.text.toString() != text) {
            t.text = text
            Fonts.fit(t)
            t.isSelected = true
        }
    }

    // The line: a red label, then the words that run.
    private fun make(a: Activity): TextView? {
        val video = a.findViewById<FrameLayout?>(R.id.videoBox) ?: return null
        val d = a.resources.displayMetrics.density
        fun px(v: Float) = (v * d).toInt()
        val b = LinearLayout(a)
        b.gravity = Gravity.CENTER_VERTICAL
        b.layoutDirection = View.LAYOUT_DIRECTION_RTL
        b.background = GradientDrawable().also { it.setColor(Color.parseColor("#E6050D26")); it.cornerRadius = 0f }
        b.setPadding(px(8f), px(4f), px(8f), px(4f))
        val tag = TextView(a)
        tag.text = "ئەنجام"
        tag.setTextColor(Color.WHITE)
        tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        tag.typeface = Typeface.DEFAULT_BOLD
        tag.background = GradientDrawable().also { it.setColor(Color.parseColor("#E11D48")); it.cornerRadius = 6 * d }
        tag.setPadding(px(8f), px(1f), px(8f), px(1f))
        Fonts.fit(tag)
        b.addView(tag)
        val t = TextView(a)
        t.setTextColor(Color.WHITE)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        t.typeface = Typeface.DEFAULT_BOLD
        t.isSingleLine = true
        t.ellipsize = TextUtils.TruncateAt.MARQUEE
        t.marqueeRepeatLimit = -1
        t.isFocusable = false
        b.addView(t, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(10f) })
        val line = View(a)
        line.setBackgroundColor(Looks.now(a).accent)
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.addView(b, LinearLayout.LayoutParams(-1, -2))
        box.addView(line, LinearLayout.LayoutParams(-1, px(2f)))
        // Clear of the Hawez mark in the top corner.
        video.addView(box, FrameLayout.LayoutParams(-1, -2, Gravity.TOP).also { it.rightMargin = px(48f) })
        bar = box
        words = t
        return t
    }

    private fun hide() {
        bar?.let { (it.parent as? FrameLayout)?.removeView(it) }
        bar = null
        words = null
    }
}
