package com.hawez.iptv

import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

// «هێشتا سەیر دەکەیت؟»: when a channel has played four hours with no key pressed, a card asks, with a minute
// counting down. OK goes on; "stop", or the minute running out, stops the picture and lets the TV sleep, and the
// card then offers to start again. Turned off in Settings → Features.
object Still {
    private const val QUIET = 4 * 60 * 60 * 1000L
    private const val WAIT = 60
    private var last = SystemClock.elapsedRealtime()
    private var card: Dialog? = null
    private val main = Handler(Looper.getMainLooper())

    // A key pressed, or the screen touched (MainActivity.onUserInteraction).
    fun touch() {
        last = SystemClock.elapsedRealtime()
    }

    // Looks once a minute, while the app is open.
    fun start(a: MainActivity) {
        val check = object : Runnable {
            override fun run() {
                if (a.isFinishing || a.isDestroyed) return
                val playing = a.onAir() != null && a.exo()?.playWhenReady == true
                if (playing && card == null && Features.on(a, Features.STILL) && SystemClock.elapsedRealtime() - last >= QUIET) ask(a)
                main.postDelayed(this, 60_000)
            }
        }
        main.postDelayed(check, 60_000)
    }

    private fun ask(a: MainActivity) {
        val d = a.resources.displayMetrics.density
        fun px(v: Float) = (v * d).toInt()
        fun text(s: String, sp: Float, color: Int, bold: Boolean = false): TextView {
            val t = TextView(a)
            t.text = s
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            t.setTextColor(color)
            t.gravity = Gravity.CENTER
            if (bold) t.typeface = Typeface.DEFAULT_BOLD
            Fonts.fit(t)
            return t
        }
        fun button(s: String, yellow: Boolean): TextView {
            val b = text(s, 16f, if (yellow) 0xFF0A1A44.toInt() else Color.WHITE, true)
            b.setPadding(px(10f), px(13f), px(10f), px(13f))
            b.isFocusable = true
            b.isClickable = true
            val fill = if (yellow) 0xFFFFE066.toInt() else 0x33FFFFFF
            b.background = GradientDrawable().also { it.setColor(fill); it.cornerRadius = 16 * d }
            b.setOnFocusChangeListener { v, has ->
                v.background = GradientDrawable().also { it.setColor(fill); it.cornerRadius = 16 * d; if (has) it.setStroke(px(3f), Color.WHITE) }
                v.animate().scaleX(if (has) 1.04f else 1f).scaleY(if (has) 1.04f else 1f).setDuration(120).start()
            }
            return b
        }

        val dialog = Dialog(a)
        card = dialog
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = FrameLayout(a)
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.layoutDirection = View.LAYOUT_DIRECTION_RTL
        box.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF50B1E5C.toInt(), 0xF50D2A7E.toInt())).also {
            it.cornerRadius = 30 * d
            it.setStroke(px(1.5f), 0x4DFFFFFF)
        }
        box.setPadding(px(22f), px(20f), px(22f), px(18f))
        root.addView(box, FrameLayout.LayoutParams(px(380f), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

        box.addView(text("🌙", 44f, Color.WHITE))
        val title = text("هێشتا سەیر دەکەیت؟", 24f, Color.WHITE, true)
        box.addView(title, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(8f) })
        val says = text("٤ کاتژمێرە هیچ دوگمەیەک نەگیراوە.\nئەگەر وەڵام نەدەیتەوە، پەخش دەوەستێت لە", 14f, 0xFFC9D3EE.toInt())
        says.setLineSpacing(0f, 1.25f)
        box.addView(says, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(10f) })
        val clock = text("1:00", 48f, 0xFFFFE066.toInt(), true)
        clock.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        box.addView(clock, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(6f) })
        val keys = LinearLayout(a)
        val go = button("OK · بەڵێ، بەردەوام بە", true)
        val stop = button("وەستاندن", false)
        keys.addView(go, LinearLayout.LayoutParams(0, -2, 1.15f))
        keys.addView(stop, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(10f) })
        box.addView(keys, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(14f) })
        Fonts.watch(box)

        var left = WAIT
        var stopped = false
        val tick = object : Runnable {
            override fun run() {
                if (!dialog.isShowing || stopped) return
                left--
                clock.text = "0:" + String.format("%02d", left.coerceAtLeast(0))
                if (left <= 0) halt() else main.postDelayed(this, 1000)
            }
            // The picture stops and the TV may sleep; the card says so and offers to start again.
            fun halt() {
                stopped = true
                a.hold(true)
                a.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                title.text = "پەخش وەستا"
                says.text = "بۆ ئەوەی ئینتەرنێت و کارەبا بەفیڕۆ نەچێت، پەخشەکە وەستێنرا."
                clock.visibility = View.GONE
                go.text = "OK · دەستپێکردنەوە"
                stop.visibility = View.GONE
                for (t in listOf(title, says, go)) Fonts.fit(t)
                go.requestFocus()
                // The receiver's sleep: the big clock on black (Standby.kt); a key wakes the channel again.
                dialog.window?.decorView?.visibility = View.INVISIBLE
                Standby.show(a) { if (dialog.isShowing) dialog.dismiss() }
            }
        }
        go.setOnClickListener { dialog.dismiss() }
        stop.setOnClickListener { if (!stopped) tick.halt() }
        dialog.setOnDismissListener {
            main.removeCallbacks(tick)
            card = null
            touch()
            // Back or OK: someone is there. A stopped live channel starts again from now.
            if (stopped) {
                a.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                a.exo()?.let { p -> if (p.isCurrentMediaItemLive) p.seekToDefaultPosition() }
                a.hold(false)
            }
        }
        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setDimAmount(0.45f)
        dialog.show()
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        go.requestFocus()
        main.postDelayed(tick, 1000)
    }
}
