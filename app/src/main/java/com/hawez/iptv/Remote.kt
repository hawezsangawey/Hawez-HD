package com.hawez.iptv

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView

// The digit a key of the remote stands for, or -1.
fun digitOf(key: Int): Int = when (key) {
    in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> key - KeyEvent.KEYCODE_0
    in KeyEvent.KEYCODE_NUMPAD_0..KeyEvent.KEYCODE_NUMPAD_9 -> key - KeyEvent.KEYCODE_NUMPAD_0
    else -> -1
}

// The place in the list (from 0) of a typed number, or -1 when the list has no such number.
fun numberPlace(typed: String, size: Int): Int {
    val n = typed.toIntOrNull() ?: return -1
    return if (n in 1..size) n - 1 else -1
}

// The keys of the remote beyond the arrows: the number keys go to a channel by its number (it is taken
// 1.5 seconds after the last digit, or at once with OK), 0 alone and LAST go back to the channel before,
// and the sound key opens the menu of sound and subtitles.
class Remote(
    private val a: Activity,
    private val list: () -> List<Channel>,
    private val go: (Channel) -> Unit,
    private val back: () -> Unit,
    private val tracks: () -> Unit
) {
    private val h = Handler(Looper.getMainLooper())
    private var typed = ""
    private var box: TextView? = null
    private val take = Runnable { commit() }

    fun typing() = typed.isNotEmpty()

    fun key(e: KeyEvent): Boolean {
        // ⏯ ⏪ ⏩ for timeshift, when Settings → Features has it (Shift.kt).
        if (Shift.key(a, e)) return true
        val d = digitOf(e.keyCode)
        if (d >= 0) {
            if (typed.isEmpty() && d == 0) { back(); return true }
            if (typed.length < 4) typed += d
            show(typed)
            h.removeCallbacks(take)
            h.postDelayed(take, 1500)
            return true
        }
        return when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                if (typing()) { h.removeCallbacks(take); commit(); true } else false
            KeyEvent.KEYCODE_LAST_CHANNEL -> { back(); true }
            KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK, KeyEvent.KEYCODE_CAPTIONS -> { tracks(); true }
            else -> false
        }
    }

    private fun commit() {
        val l = list()
        val i = numberPlace(typed, l.size)
        typed = ""
        if (i < 0) { show("نییە"); h.postDelayed({ hide() }, 900); return }
        hide()
        go(l[i])
    }

    private fun show(s: String) {
        val d = a.resources.displayMetrics.density
        var t = box
        if (t == null) {
            t = TextView(a)
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
            t.setTextColor(Color.parseColor("#FFD400"))
            t.typeface = Typeface.DEFAULT_BOLD
            t.gravity = Gravity.CENTER
            t.textDirection = View.TEXT_DIRECTION_LTR
            t.setPadding((22 * d).toInt(), (8 * d).toInt(), (22 * d).toInt(), (8 * d).toInt())
            val g = GradientDrawable()
            g.setColor(Color.parseColor("#D9101830"))
            g.cornerRadius = 16 * d
            g.setStroke((2 * d).toInt(), Color.parseColor("#FFD400"))
            t.background = g
            val lp = FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END)
            lp.setMargins(0, (24 * d).toInt(), (28 * d).toInt(), 0)
            a.findViewById<FrameLayout>(android.R.id.content).addView(t, lp)
            box = t
        }
        t.text = s
        Fonts.fit(t)
        t.bringToFront()
    }

    private fun hide() {
        box?.let { (it.parent as? FrameLayout)?.removeView(it) }
        box = null
    }
}

// Back closes the app only when pressed twice within two seconds, unless Settings says once is enough.
object ExitGuard {
    private var last = 0L

    fun twice(now: Long, before: Long) = now - before in 0..2000

    // True when the app may close now.
    fun press(a: Activity): Boolean {
        if (!a.getSharedPreferences("kurdtv", Activity.MODE_PRIVATE).getBoolean("dback", true)) return true
        val now = System.currentTimeMillis()
        if (twice(now, last)) return true
        last = now
        val d = a.resources.displayMetrics.density
        val t = TextView(a)
        t.text = "بۆ دەرچوون جارێکی تر Back دابگرە"
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        t.setTextColor(Color.WHITE)
        t.setPadding((22 * d).toInt(), (10 * d).toInt(), (22 * d).toInt(), (10 * d).toInt())
        val g = GradientDrawable()
        g.setColor(Color.parseColor("#E6101830"))
        g.cornerRadius = 24 * d
        g.setStroke((1.5f * d).toInt(), Color.parseColor("#66FFFFFF"))
        t.background = g
        Fonts.fit(t)
        val lp = FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        lp.bottomMargin = (40 * d).toInt()
        val root = a.findViewById<FrameLayout>(android.R.id.content)
        root.addView(t, lp)
        t.postDelayed({ root.removeView(t) }, 2000)
        return false
    }
}
