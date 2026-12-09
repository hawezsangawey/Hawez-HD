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
import androidx.media3.common.C
import androidx.media3.common.Player

// Settings → Features → timeshift: a live channel can be stopped and gone back in, as far as its server keeps
// it (the window of the stream; a minute at least). The keys: ⏯ (or ▶ and ⏸), ⏪ and ⏩ ten seconds; ⏩ at the
// end goes back to live. The same is in the MENU of the remote (Tracks.kt). A bar at the bottom shows how far
// behind live the picture is; it stays while the picture is stopped.
object Shift {
    private val h = Handler(Looper.getMainLooper())
    private var bar: LinearLayout? = null
    private var icon: TextView? = null
    private var behind: TextView? = null
    private var line: View? = null
    private var hideAt = 0L

    fun on(a: Activity) = Features.on(a, Features.SHIFT)

    // Whether the stream on air keeps a window that can be gone back in.
    fun can(p: Player?) = p != null && p.isCurrentMediaItemLive && p.isCurrentMediaItemSeekable &&
        p.duration != C.TIME_UNSET && p.duration > 60_000

    fun key(a: Activity, e: KeyEvent): Boolean {
        val k = e.keyCode
        val mine = k == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || k == KeyEvent.KEYCODE_MEDIA_PLAY || k == KeyEvent.KEYCODE_MEDIA_PAUSE ||
            k == KeyEvent.KEYCODE_MEDIA_REWIND || k == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD ||
            k == KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD || k == KeyEvent.KEYCODE_MEDIA_SKIP_FORWARD
        if (!mine || !on(a)) return false
        val p = (a as? PlayerScreen)?.exo() ?: return true
        when (k) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> toggle(a, p)
            KeyEvent.KEYCODE_MEDIA_PLAY -> if (!p.playWhenReady) toggle(a, p)
            KeyEvent.KEYCODE_MEDIA_PAUSE -> if (p.playWhenReady) toggle(a, p)
            KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_SKIP_BACKWARD -> move(a, p, -10_000)
            else -> move(a, p, 10_000)
        }
        return true
    }

    // What the MENU of the remote offers for it, when the channel on air can be gone back in.
    fun rows(a: Activity, p: Player): List<Pair<String, () -> Unit>> {
        if (!on(a) || !can(p)) return emptyList()
        return listOf(
            Pair(if (p.playWhenReady) "⏸  وەستاندن" else "▶  لێدان", { toggle(a, p) }),
            Pair("⏪  ١٠ چرکە بۆ دواوە", { move(a, p, -10_000) }),
            Pair("⏪⏪  ١ خولەک بۆ دواوە", { move(a, p, -60_000) }),
            Pair("🔴  گەڕانەوە بۆ ڕاستەوخۆ", { live(a, p) })
        )
    }

    private fun toggle(a: Activity, p: Player) {
        if (!can(p)) { Toastish.say(a, "ئەم کەناڵە ڕێگە بە وەستاندن و گەڕانەوە نادات"); return }
        p.playWhenReady = !p.playWhenReady
        show(a)
    }

    private fun move(a: Activity, p: Player, ms: Long) {
        if (!can(p)) { Toastish.say(a, "ئەم کەناڵە ڕێگە بە وەستاندن و گەڕانەوە نادات"); return }
        val to = p.currentPosition + ms
        if (to >= p.duration - 5_000) p.seekToDefaultPosition() else p.seekTo(maxOf(0L, to))
        show(a)
    }

    private fun live(a: Activity, p: Player) {
        p.seekToDefaultPosition()
        p.playWhenReady = true
        show(a)
    }

    // The bar at the bottom of the screen, drawn again twice a second while it is there.
    private fun show(a: Activity) {
        val d = a.resources.displayMetrics.density
        fun px(v: Float) = (v * d).toInt()
        if (bar?.context !== a) bar = null
        if (bar == null) {
            val b = LinearLayout(a)
            b.orientation = LinearLayout.VERTICAL
            b.layoutDirection = View.LAYOUT_DIRECTION_LTR
            b.background = Looks.card(a, 18f)
            b.setPadding(px(18f), px(10f), px(18f), px(12f))
            val top = LinearLayout(a)
            top.gravity = Gravity.CENTER_VERTICAL
            val i = TextView(a)
            i.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            i.setTextColor(Looks.now(a).accent)
            top.addView(i)
            val t = TextView(a)
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            t.setTextColor(Color.WHITE)
            t.typeface = Typeface.DEFAULT_BOLD
            top.addView(t, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(14f) })
            b.addView(top)
            val track = FrameLayout(a)
            track.background = GradientDrawable().also { it.setColor(Color.parseColor("#40FFFFFF")); it.cornerRadius = 3 * d }
            val fill = View(a)
            fill.background = GradientDrawable().also { it.setColor(Looks.now(a).accent); it.cornerRadius = 3 * d }
            track.addView(fill, FrameLayout.LayoutParams(-1, -1))
            b.addView(track, LinearLayout.LayoutParams(-1, px(6f)).also { it.topMargin = px(8f) })
            val lp = FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)
            lp.setMargins(px(40f), 0, px(40f), px(28f))
            a.findViewById<FrameLayout>(android.R.id.content).addView(b, lp)
            bar = b
            icon = i
            behind = t
            line = fill
        }
        bar?.bringToFront()
        hideAt = System.currentTimeMillis() + 4000
        h.removeCallbacksAndMessages(null)
        h.post(object : Runnable {
            override fun run() {
                val p = (a as? PlayerScreen)?.exo()
                if (a.isFinishing || p == null || !can(p) || (p.playWhenReady && System.currentTimeMillis() > hideAt)) { hide(a); return }
                val back = maxOf(0L, p.duration - p.currentPosition)
                val atLive = back < 8_000
                icon?.text = if (p.playWhenReady) "▶" else "⏸"
                behind?.text = if (atLive) "🔴 LIVE" else "-" + clock(back) + "   ·   ⏩ یان «گەڕانەوە بۆ ڕاستەوخۆ» لە MENU"
                Fonts.fit(behind!!)
                line?.pivotX = 0f
                line?.scaleX = (p.currentPosition.toFloat() / p.duration).coerceIn(0f, 1f)
                h.postDelayed(this, 500)
            }
        })
    }

    private fun hide(a: Activity) {
        h.removeCallbacksAndMessages(null)
        bar?.let { (it.parent as? FrameLayout)?.removeView(it) }
        bar = null
    }

    private fun clock(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) else String.format("%02d:%02d", s / 60, s % 60)
    }
}
