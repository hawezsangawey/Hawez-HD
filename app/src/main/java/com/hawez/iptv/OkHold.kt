package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

// Two keys held while a channel fills the screen, a ring at the bottom filling up meanwhile:
// - OK, three seconds: Hawez VOD (VodActivity.kt), as in samples H1/H2.
// - MENU, two seconds: for a remote with no coloured keys, a small window with four colours around OK: ▲ red, the
//   subtitles; ▶ green, the sound tracks (both in TrackMenu, Tracks.kt); ▼ yellow (Multi-View, or the sound and the
//   subtitles) and ◀ blue (Settings), as those keys of a remote. OK or Back close the window.
// A key let go sooner does what it always did: the press is given on to the app (MainActivity) as it came.
object OkHold {
    private const val OK_MS = 3000L
    private const val MENU_MS = 2000L
    // The key held: 1 OK, 2 MENU.
    private var what = 0
    private val hold get() = if (what == 1) OK_MS else MENU_MS
    private const val SHOW_MS = 400L
    private val h = Handler(Looper.getMainLooper())
    private var held = false
    private var opened = false
    private var passing = false
    private var downAt = 0L
    private var first: KeyEvent? = null
    private var ring: View? = null
    private var part: Ring? = null
    private var says: TextView? = null

    private fun isOk(k: Int) = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER
    private fun kind(k: Int) = if (isOk(k)) 1 else if (k == KeyEvent.KEYCODE_MENU) 2 else 0

    // Called first for every key. "full": a channel fills the screen and nothing else is being done.
    fun key(a: Activity, e: KeyEvent, full: Boolean): Boolean {
        val w = kind(e.keyCode)
        if (passing || w == 0) return false
        when (e.action) {
            KeyEvent.ACTION_DOWN -> {
                if (held) return w == what
                if (e.repeatCount != 0 || !full) return false
                held = true
                what = w
                opened = false
                downAt = SystemClock.uptimeMillis()
                first = KeyEvent(e)
                tick(a)
                return true
            }
            KeyEvent.ACTION_UP -> {
                if (!held || w != what) return false
                held = false
                h.removeCallbacksAndMessages(null)
                hideRing(a)
                val d = first
                first = null
                // Let go before the window came: the press goes on as before.
                if (!opened && d != null) {
                    passing = true
                    try { a.dispatchKeyEvent(d); a.dispatchKeyEvent(e) } finally { passing = false }
                }
                return true
            }
        }
        return false
    }

    private fun tick(a: Activity) {
        if (!held || opened) return
        val gone = SystemClock.uptimeMillis() - downAt
        if (gone >= hold) {
            // From here the key belongs to what it opened; its letting go is not waited for.
            opened = true
            held = false
            first = null
            hideRing(a)
            if (what == 1) VodActivity.open(a) else open(a)
            return
        }
        if (gone >= SHOW_MS) showRing(a, gone)
        h.postDelayed({ tick(a) }, 50)
    }

    // ---- the ring that fills while OK is held
    private class Ring(private val dp: Float) : Drawable() {
        var part = 0f
        var label = "OK"
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun draw(c: Canvas) {
            val w = 4 * dp
            val r = RectF(bounds)
            r.inset(w, w)
            p.style = Paint.Style.STROKE
            p.strokeWidth = w
            p.color = 0x4DFFFFFF
            c.drawOval(r, p)
            p.color = 0xFFFFD400.toInt()
            p.strokeCap = Paint.Cap.ROUND
            c.drawArc(r, -90f, 360f * part, false, p)
            p.style = Paint.Style.FILL
            p.color = Color.WHITE
            p.textSize = (if (label.length > 2) 7.5f else 10f) * dp
            p.typeface = Typeface.DEFAULT_BOLD
            p.textAlign = Paint.Align.CENTER
            c.drawText(label, r.centerX(), r.centerY() + 3.5f * dp, p)
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    private fun showRing(a: Activity, gone: Long) {
        val dp = a.resources.displayMetrics.density
        if (ring == null) {
            val box = LinearLayout(a)
            box.gravity = Gravity.CENTER_VERTICAL
            box.layoutDirection = View.LAYOUT_DIRECTION_RTL
            box.background = GradientDrawable().also { it.setColor(0xDD0E1218.toInt()); it.cornerRadius = 99 * dp }
            box.setPadding((8 * dp).toInt(), (6 * dp).toInt(), (14 * dp).toInt(), (6 * dp).toInt())
            val dot = View(a)
            val r = Ring(dp)
            dot.background = r
            box.addView(dot, LinearLayout.LayoutParams((36 * dp).toInt(), (36 * dp).toInt()))
            val t = TextView(a)
            t.setTextColor(Color.WHITE)
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            box.addView(t, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = (8 * dp).toInt() })
            val lp = FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            lp.bottomMargin = (48 * dp).toInt()
            (a.findViewById<ViewGroup>(android.R.id.content)).addView(box, lp)
            ring = box
            part = r
            says = t
        }
        val left = ((hold - gone + 999) / 1000).coerceAtLeast(1)
        part?.label = if (what == 1) "OK" else "MENU"
        part?.part = ((gone - SHOW_MS).toFloat() / (hold - SHOW_MS)).coerceIn(0f, 1f)
        ring?.invalidate()
        (ring as? ViewGroup)?.getChildAt(0)?.invalidate()
        says?.text = (if (what == 1) "Hawez VOD · ڕایبگرە… " else "ڕایبگرە… ") + kurdishDigits(left.toString())
        says?.let { Fonts.fit(it) }
    }

    private fun hideRing(a: Activity) {
        val r = ring ?: return
        (r.parent as? ViewGroup)?.removeView(r)
        ring = null
        part = null
        says = null
    }

    // ---- the window with the four colours
    private fun open(a: Activity) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val yellow = if (Features.on(a, Features.MULTI)) "Multi-View" else "دەنگ و زمان"
        // Red and green are not keys here: 0 opens the subtitles, 1 the sound tracks.
        val keys = listOf(
            Triple(0, "▲ Subtitle", Pair(0xFFE5484D.toInt(), Color.WHITE)),
            Triple(1, "▶ Audio", Pair(0xFF2EB872.toInt(), Color.WHITE)),
            Triple(KeyEvent.KEYCODE_PROG_YELLOW, "▼ $yellow", Pair(0xFFF5C518.toInt(), 0xFF2B2200.toInt())),
            Triple(KeyEvent.KEYCODE_PROG_BLUE, "◀ ڕێکخستن", Pair(0xFF2F7BF5.toInt(), Color.WHITE))
        )
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val card = FrameLayout(a)
        card.background = GradientDrawable().also { it.setColor(0xEE0E1218.toInt()); it.cornerRadius = 24 * dp; it.setStroke(px(1f), 0x33FFFFFF) }
        val w = px(430f)
        val ht = px(290f)
        val places = listOf(Gravity.TOP or Gravity.CENTER_HORIZONTAL, Gravity.RIGHT or Gravity.CENTER_VERTICAL,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, Gravity.LEFT or Gravity.CENTER_VERTICAL)
        for ((i, k) in keys.withIndex()) {
            val t = TextView(a)
            t.text = k.second
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            t.typeface = Typeface.DEFAULT_BOLD
            t.setTextColor(k.third.second)
            t.gravity = Gravity.CENTER
            t.maxLines = 1
            t.background = GradientDrawable().also { it.setColor(k.third.first); it.cornerRadius = 16 * dp }
            t.setPadding(px(16f), px(12f), px(16f), px(12f))
            Fonts.fit(t)
            val lp = FrameLayout.LayoutParams(-2, -2, places[i])
            lp.setMargins(px(18f), px(18f), px(18f), px(18f))
            card.addView(t, lp)
        }
        val ok = TextView(a)
        ok.text = "OK"
        ok.setTextColor(Color.WHITE)
        ok.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        ok.typeface = Typeface.DEFAULT_BOLD
        ok.gravity = Gravity.CENTER
        ok.background = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(0x26FFFFFF); it.setStroke(px(1.5f), 0x66FFFFFF) }
        card.addView(ok, FrameLayout.LayoutParams(px(70f), px(70f), Gravity.CENTER))
        val root = FrameLayout(a)
        root.addView(card, FrameLayout.LayoutParams(w, ht, Gravity.CENTER))
        d.setContentView(root)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setDimAmount(0.25f)
        // OK may still be down when the window comes: only a new press of it closes the window.
        d.setOnKeyListener { _, code, ev ->
            if (isOk(code)) {
                if (ev.action == KeyEvent.ACTION_DOWN && ev.repeatCount == 0) d.dismiss()
                return@setOnKeyListener true
            }
            if (ev.action != KeyEvent.ACTION_DOWN || ev.repeatCount != 0) return@setOnKeyListener code != KeyEvent.KEYCODE_BACK
            val i = when (code) {
                KeyEvent.KEYCODE_DPAD_UP -> 0
                KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                KeyEvent.KEYCODE_DPAD_DOWN -> 2
                KeyEvent.KEYCODE_DPAD_LEFT -> 3
                else -> -1
            }
            if (i < 0) return@setOnKeyListener false
            d.dismiss()
            // The subtitles or the sound tracks of the channel on air; else the colour key, pressed and let go,
            // as the remote would send it.
            val c = keys[i].first
            a.window.decorView.post {
                val p = (a as? PlayerScreen)?.exo()
                when (c) {
                    0 -> TrackMenu.show(a, p, androidx.media3.common.C.TRACK_TYPE_TEXT)
                    1 -> TrackMenu.show(a, p, androidx.media3.common.C.TRACK_TYPE_AUDIO)
                    else -> {
                        a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, c))
                        a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, c))
                    }
                }
            }
            true
        }
        d.show()
    }
}
