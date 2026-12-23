package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.LinearLayout
import android.widget.TextView

// The two windows of Hawez VOD's player (VodPlayActivity.kt): the speed (N14), and «هێشتا سەیر دەکەیت؟» (N10).
object VodAsk {
    private fun px(a: Activity, v: Float) = (v * a.resources.displayMetrics.density).toInt()

    // N14: the speed, in a receiver window: "speed" is the one now, "pick" is told the one chosen.
    fun speeds(a: Activity, speed: Float, pick: (Float) -> Unit) {
        val all = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.background = GradientDrawable().also { g -> g.setColor(0xF20E1E48.toInt()); g.cornerRadius = px(a, 18f).toFloat(); g.setStroke(px(a, 1f), 0x4D78AAFF) }
        box.setPadding(px(a, 16f), px(a, 14f), px(a, 16f), px(a, 16f))
        val head = TextView(a)
        head.text = "خێرایی پەخش  ·  SPEED"
        head.setTextColor(Color.WHITE)
        head.typeface = Typeface.DEFAULT_BOLD
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        Fonts.fit(head)
        box.addView(head)
        val row = LinearLayout(a)
        row.layoutDirection = View.LAYOUT_DIRECTION_LTR
        var at: View? = null
        all.forEach { x ->
            val t = TextView(a)
            t.text = (if (x % 1f == 0f) x.toInt().toString() else x.toString()) + "×"
            t.gravity = Gravity.CENTER
            t.typeface = Typeface.DEFAULT_BOLD
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            t.isFocusable = true
            fun paint(has: Boolean) {
                t.setTextColor(if (has) 0xFF0A1A44.toInt() else Color.WHITE)
                t.background = GradientDrawable().also { g -> g.cornerRadius = px(a, 10f).toFloat(); g.setColor(if (has) 0xFFFFD400.toInt() else if (x == speed) 0x33FFD400 else 0x14FFFFFF) }
            }
            paint(false)
            t.setOnFocusChangeListener { _, has -> paint(has) }
            t.setOnClickListener {
                pick(x)
                d.dismiss()
            }
            row.addView(t, LinearLayout.LayoutParams(px(a, 84f), px(a, 54f)).also { m -> m.marginEnd = px(a, 8f) })
            if (x == speed) at = t
        }
        box.addView(row, LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = px(a, 12f) })
        d.setContentView(box)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.show()
        at?.post { at?.requestFocus() }
    }

    // N10: after three episodes by themselves, the next one waits for a yes; with no answer in a minute, back to VOD.
    fun still(a: Activity, go: () -> Unit, stop: () -> Unit) {
        val h = Handler(Looper.getMainLooper())
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.background = GradientDrawable().also { g -> g.setColor(0xF20E1E48.toInt()); g.cornerRadius = px(a, 18f).toFloat(); g.setStroke(px(a, 1f), 0x4D78AAFF) }
        box.setPadding(px(a, 28f), px(a, 22f), px(a, 28f), px(a, 22f))
        fun line(s: String, sp: Float, bold: Boolean) = TextView(a).also { t -> t.text = s; t.setTextColor(Color.WHITE); t.gravity = Gravity.CENTER
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); if (bold) t.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(t); box.addView(t) }
        line("هێشتا سەیر دەکەیت؟", 22f, true)
        val left = line("", 14f, false)
        var n = 60
        val tick = object : Runnable { override fun run() { left.text = "ئەڵقەی دواتر  ·  " + kurdishDigits(n.toString()) + " چرکە"; Fonts.fit(left); if (n-- <= 0) { d.dismiss(); if (!a.isFinishing) stop() } else h.postDelayed(this, 1000) } }
        val keys = LinearLayout(a)
        keys.layoutDirection = View.LAYOUT_DIRECTION_RTL
        listOf("بەڵێ، بەردەوام بە" to true, "نا، بوەستێنە" to false).forEach { (s, yes) ->
            val t = TextView(a)
            t.text = s
            t.gravity = Gravity.CENTER
            t.typeface = Typeface.DEFAULT_BOLD
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            t.isFocusable = true
            t.setPadding(px(a, 18f), px(a, 10f), px(a, 18f), px(a, 10f))
            t.setOnFocusChangeListener { _, has ->
                t.setTextColor(if (has) 0xFF0A1A44.toInt() else Color.WHITE)
                t.background = GradientDrawable().also { g -> g.cornerRadius = px(a, 10f).toFloat(); g.setColor(if (has) 0xFFFFD400.toInt() else 0x14FFFFFF) }
            }
            t.setOnClickListener { h.removeCallbacks(tick); d.dismiss(); if (yes) go() else stop() }
            t.setTextColor(Color.WHITE)
            Fonts.fit(t)
            keys.addView(t, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginEnd = px(a, 10f) })
        }
        box.addView(keys, LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = px(a, 16f) })
        d.setContentView(box)
        d.setCancelable(false)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.setOnDismissListener { h.removeCallbacks(tick) }
        d.show()
        h.post(tick)
        keys.getChildAt(0)?.post { keys.getChildAt(0)?.requestFocus() }
    }
}
