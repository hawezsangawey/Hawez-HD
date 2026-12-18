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
import android.widget.LinearLayout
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
// 0 held opens the last channels, 9 held or TV the nine-channel window, INFO the channel's card, and the sound key the menu of sound and subtitles.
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
    // 0 alone goes back to the channel before; held, it opens «دوایین کەناڵەکان» (Recall.kt).
    private val prev = Runnable { back() }
    private var infoAt = 0L

    fun typing() = typed.isNotEmpty()

    fun key(e: KeyEvent): Boolean {
        // ⏯ ⏪ ⏩ for timeshift, when Settings → Features has it (Shift.kt).
        if (Shift.key(a, e)) return true
        val d = digitOf(e.keyCode)
        if (d >= 0) {
            if (typed.isEmpty() && d == 0) {
                h.removeCallbacks(prev)
                if (e.repeatCount == 0) h.postDelayed(prev, 650)
                else if (e.repeatCount == 1) (a as? MainActivity)?.let { Recall.show(it) }
                return true
            }
            // 9 held: «لیستی ٩ کەناڵ» (Grid9.kt), in place of the 9 typed.
            if (d == 9 && e.repeatCount >= 1) {
                if (e.repeatCount == 1 && typed == "9") { h.removeCallbacks(take); typed = ""; hide(); (a as? MainActivity)?.let { Grid9.show(it) } }
                return true
            }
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
            KeyEvent.KEYCODE_INFO -> { info(); true }
            KeyEvent.KEYCODE_TV -> { (a as? MainActivity)?.let { Grid9.show(it) }; true }
            KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK, KeyEvent.KEYCODE_CAPTIONS -> { tracks(); true }
            else -> false
        }
    }

    // INFO: the channel's card; INFO again within five seconds, the long one (Recall.kt).
    private fun info() {
        val m = a as? MainActivity ?: return
        val now = System.currentTimeMillis()
        val full = m.findViewById<View?>(R.id.panel)?.visibility != View.VISIBLE
        if (now - infoAt < 5000 || !full) { infoAt = 0L; Recall.info(m) }
        else { infoAt = now; m.setFullscreen(true) }
    }

    private fun commit() {
        val l = list()
        // 900: «کەناڵی ٩٠٠», the films of Hawez VOD at their times (VodLiveActivity.kt), unless the list is that long.
        if (typed == "900" && l.size < 900) { typed = ""; hide(); VodLiveActivity.start(a); return }
        val i = numberPlace(typed, l.size)
        typed = ""
        if (i < 0) { show("نییە"); h.postDelayed({ hide() }, 900); return }
        hide()
        go(l[i])
    }

    // The number typed, in red LED digits as on a receiver's front, "_" for each digit still to come,
    // and under it the channel it will open.
    private var name: TextView? = null

    private fun show(s: String) {
        val d = a.resources.displayMetrics.density
        var t = box
        if (t == null) {
            val card = LinearLayout(a)
            card.orientation = LinearLayout.VERTICAL
            card.gravity = Gravity.CENTER_HORIZONTAL
            card.setPadding((18 * d).toInt(), (8 * d).toInt(), (18 * d).toInt(), (10 * d).toInt())
            val g = GradientDrawable()
            g.setColor(Color.parseColor("#F2050505"))
            g.cornerRadius = 12 * d
            g.setStroke((2 * d).toInt(), Color.parseColor("#55FF2A2A"))
            card.background = g
            t = TextView(a)
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 40f)
            t.setTextColor(Color.parseColor("#FF2A2A"))
            t.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            t.letterSpacing = .25f
            t.setShadowLayer(14 * d, 0f, 0f, Color.parseColor("#CCFF2A2A"))
            t.gravity = Gravity.CENTER
            t.textDirection = View.TEXT_DIRECTION_LTR
            card.addView(t)
            val n = TextView(a)
            n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            n.setTextColor(Color.parseColor("#FFD400"))
            n.gravity = Gravity.CENTER
            n.maxLines = 1
            card.addView(n)
            name = n
            val lp = FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END)
            lp.setMargins(0, (24 * d).toInt(), (28 * d).toInt(), 0)
            a.findViewById<FrameLayout>(android.R.id.content).addView(card, lp)
            box = t
        }
        val digits = s.all { it.isDigit() }
        t.text = if (digits) s.padEnd(if (s.length < 3) 3 else 4, '_') else s
        t.setTextColor(Color.parseColor(if (digits) "#FF2A2A" else "#FFD400"))
        if (!digits) Fonts.fit(t)
        val l = list()
        val i = if (digits) numberPlace(s, l.size) else -1
        val vod = s == "900" && l.size < 900
        name?.text = if (i >= 0) l[i].name else if (vod) "سینەمای Hawez · VOD" else ""
        name?.visibility = if (i >= 0 || vod) View.VISIBLE else View.GONE
        (t.parent as? View)?.bringToFront()
    }

    private fun hide() {
        (box?.parent as? View)?.let { (it.parent as? FrameLayout)?.removeView(it) }
        box = null
        name = null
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
