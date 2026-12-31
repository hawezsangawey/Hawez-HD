package com.hawez.iptv

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Region
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlin.math.roundToInt

// Edit mode over the whole screen on a TV and in a car (a phone and a tablet keep EditUi.kt): the list, the picture small
// beside it, and what can be done to the channel along the foot (EditLook.kt draws it, Editor.kt does it).
// ▲ ▼ the channel, CH+ CH− seven at once, ◀ ▶ the deed, OK does it; a number typed goes to that channel.
class EditScreen(private val a: MainActivity, private val ed: Editor) {
    private val d = EditData()
    private var root: Face? = null
    // The channel chosen, by its address: it is found again wherever it goes.
    private var url = ""
    private var resetAt = 0L

    val isOpen get() = root != null

    fun open() {
        if (root == null) {
            val v = Face()
            a.findViewById<FrameLayout>(android.R.id.content).addView(v, FrameLayout.LayoutParams(-1, -1))
            root = v
            v.viewTreeObserver.addOnPreDrawListener(seen)
            v.postDelayed(tick, 1000)
        }
        a.findViewById<View>(R.id.panel).visibility = View.GONE
        d.act = 0
        d.typed = ""
        val i = placeIn(a.shown, a.onAir())
        url = a.shown.getOrNull(if (i < 0) 0 else i)?.url ?: ""
        d.sel = maxOf(i, 0)
        d.top = d.sel - EditLook.ROWS / 2
        root?.requestFocus()
        render()
    }

    fun close() {
        val v = root ?: return
        v.removeCallbacks(tick)
        v.removeCallbacks(typedDone)
        v.viewTreeObserver.removeOnPreDrawListener(seen)
        (v.parent as? ViewGroup)?.removeView(v)
        root = null
        grow()
    }

    private val tick = object : Runnable {
        override fun run() { val v = root ?: return; render(); v.postDelayed(this, 1000) }
    }

    fun render() {
        val v = root ?: return
        val l = a.shown
        d.list = l
        d.mode = when (ed.mode) { Editor.Mode.MOVE -> 1; Editor.Mode.MULTI -> 2; else -> 0 }
        d.ticked = a.selected.toSet()
        if (d.mode == 1 && url !in d.ticked) url = l.firstOrNull { it.url in d.ticked }?.url ?: url
        val at = l.indexOfFirst { it.url == url }
        d.sel = (if (at >= 0) at else d.sel).coerceIn(0, maxOf(0, l.size - 1))
        url = l.getOrNull(d.sel)?.url ?: ""
        d.top = d.top.coerceIn(maxOf(0, d.sel - EditLook.ROWS + 1), d.sel).coerceAtMost(maxOf(0, l.size - EditLook.ROWS))
        d.favs = Lists.favs(a)
        d.locked = Lock.chans(a)
        d.hidden = ed.hidden()
        d.colors = Setup.colorKeys(a)
        val c = a.onAir()
        d.name = c?.name ?: ""
        d.group = c?.group ?: ""
        d.facts = facts()
        d.s = Meters.signal(a)
        d.q = Meters.quality(a, d.s)
        v.invalidate()
    }

    @OptIn(UnstableApi::class)
    private fun facts(): String {
        val p = a.exo() ?: return ""
        val h = p.videoFormat?.height ?: 0
        val label = when { h <= 0 -> ""; h >= 2000 -> "4K"; h >= 1000 -> "FHD"; h >= 700 -> "HD"; else -> "SD" }
        return listOf(label, codecName(p.videoFormat?.sampleMimeType), audioName(p.audioFormat?.sampleMimeType, p.audioFormat?.channelCount ?: 0))
            .filter { it.isNotEmpty() }.joinToString(" · ")
    }

    private fun go(step: Int, round: Boolean) {
        val n = a.shown.size
        if (n == 0) return
        d.sel = if (round) Math.floorMod(d.sel + step, n) else (d.sel + step).coerceIn(0, n - 1)
        url = a.shown[d.sel].url
        render()
    }

    // The deed chosen, done to the channel chosen.
    private fun act() {
        val c = a.shown.getOrNull(d.sel) ?: return
        when (EditLook.acts[d.act]) {
            "move" -> ed.startMove(c)
            "fav" -> ed.one(c) { ed.fav() }
            "lock" -> ed.one(c) { ed.lock() }
            "hide" -> ed.one(c) { ed.hide() }
            "multi" -> ed.startMulti(c)
            "num" -> ed.toNumber(c)
            // All the moves go: only when OK is pressed twice.
            else -> if (System.currentTimeMillis() - resetAt < 4000) { resetAt = 0; ed.reset() } else {
                resetAt = System.currentTimeMillis()
                a.say(Lang.tr(a, "بۆ گەڕاندنەوەی ڕیزبەندی سەرەتا دووبارە OK دابگرە"))
            }
        }
        render()
    }

    // The number typed: that channel is chosen a moment after the last digit.
    private val typedDone = Runnable {
        val n = d.typed.toIntOrNull() ?: 0
        d.typed = ""
        val c = a.shown.getOrNull(n - 1)
        if (c != null) { url = c.url; d.top = n - 1 - EditLook.ROWS / 2 }
        render()
    }

    private fun digit(n: Int) {
        val v = root ?: return
        if (d.typed.isEmpty() && n == 0) return
        d.typed = (d.typed + n).take(4)
        v.removeCallbacks(typedDone)
        v.postDelayed(typedDone, 1300)
        render()
    }

    // The remote, from Editor.kt; carrying a channel is done there. Colours, BACK and the volume go on as ever.
    fun key(e: KeyEvent): Boolean {
        val pick = ed.mode == Editor.Mode.PICK
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> go(-1, e.repeatCount == 0)
            KeyEvent.KEYCODE_DPAD_DOWN -> go(1, e.repeatCount == 0)
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> go(-EditLook.ROWS, false)
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> go(EditLook.ROWS, false)
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> if (pick) {
                d.act = (d.act + if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1).coerceIn(0, EditLook.acts.size - 1)
                render()
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> if (e.repeatCount == 0) ok()
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> if (pick && d.colors) digit(e.keyCode - KeyEvent.KEYCODE_0)
            else -> return false
        }
        return true
    }

    private fun ok() {
        val v = root ?: return
        if (d.typed.isNotEmpty()) { v.removeCallbacks(typedDone); typedDone.run(); return }
        if (ed.mode == Editor.Mode.PICK) act() else a.shown.getOrNull(d.sel)?.let { ed.pick(it); render() }
    }

    // A finger, in a car: a row is chosen (ticked, or the place to go one step towards), a deed is done.
    private fun touch(x: Float, y: Float) {
        val n = EditLook.at(x, y, d)
        if (n < 0) return
        if (n >= 100) {
            when (d.mode) {
                0 -> { val same = d.act == n - 100; d.act = n - 100; if (same || EditLook.acts[d.act] != "reset") act() else render() }
                2 -> when (n) { 100 -> ed.red(); 101 -> ed.green(); 102 -> ed.toggle(); else -> ed.blue() }
            }
            return
        }
        val at = d.top + n
        val c = a.shown.getOrNull(at) ?: return
        when (d.mode) {
            1 -> if (at == d.sel) ed.pick(c) else ed.move(if (at < d.sel) -1 else 1)
            2 -> { url = c.url; ed.pick(c) }
            else -> url = c.url
        }
        render()
    }

    private inner class Face : View(a) {
        private val pen = Paint(Paint.ANTI_ALIAS_FLAG)

        init { isFocusable = true; isFocusableInTouchMode = true; isClickable = true }

        @Suppress("DEPRECATION")
        override fun onDraw(c: Canvas) {
            val f = IcFrame(width, height)
            val h = EditLook.hole
            c.save()
            // The picture is behind: its place is left open.
            c.clipRect(RectF(f.ox + h.left * f.s, f.oy + h.top * f.s, f.ox + h.right * f.s, f.oy + h.bottom * f.s), Region.Op.DIFFERENCE)
            EditLook.page(pen, width.toFloat(), height.toFloat())
            c.drawRect(0f, 0f, width.toFloat(), height.toFloat(), pen)
            c.translate(f.ox, f.oy)
            c.scale(f.s, f.s)
            EditLook.draw(Pen(c, this), d)
            c.restore()
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (e.action == MotionEvent.ACTION_UP) { val f = IcFrame(width, height); touch((e.x - f.ox) / f.s, (e.y - f.oy) / f.s) }
            return true
        }

        // Back from a window over it (the PIN, a number).
        override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); if (has && isOpen) { requestFocus(); render() } }
    }

    // ---- The picture in its small place, as the list of S5 does it (SkinList.kt): the channel on a surface made for the
    // place, or under Widevine the player's own made smaller; the rest of the picture's box is drawn smaller.
    private var glass: TextureView? = null
    private var fed: ExoPlayer? = null
    private var fedFor: Channel? = null
    private var small = false
    private val seen = ViewTreeObserver.OnPreDrawListener { shrink(); true }

    private fun shrink() {
        val v = root ?: return
        val vb = a.findViewById<ViewGroup>(R.id.videoBox) ?: return
        if (vb.width <= 0 || vb.height <= 0 || v.width <= 0 || v.height <= 0) return
        small = true
        val win = EditLook.hole
        val safe = "widevine" in (a.onAir()?.drm ?: "").lowercase()
        val f = IcFrame(v.width, v.height)
        val w = win.width() * f.s
        val h = win.height() * f.s
        val k = minOf(w / vb.width, h / vb.height)
        val x = f.ox + win.left * f.s + (w - vb.width * k) / 2
        val y = f.oy + win.top * f.s + (h - vb.height * k) / 2
        for (i in 0 until vb.childCount) {
            val c = vb.getChildAt(i)
            if (c.id == R.id.infoBar || c === glass || !safe && c.id == R.id.player) continue
            c.pivotX = 0f
            c.pivotY = 0f
            c.scaleX = k
            c.scaleY = k
            c.translationX = x + k * c.left - c.left
            c.translationY = y + k * c.top - c.top
        }
        if (safe) giveBack(vb) else show(vb, f.ox + win.left * f.s, f.oy + win.top * f.s, w, h)
    }

    @OptIn(UnstableApi::class)
    private fun show(vb: ViewGroup, x: Float, y: Float, w: Float, h: Float) {
        val p = a.exo() ?: return
        val pv = a.findViewById<PlayerView>(R.id.player) ?: return
        val t = glass ?: TextureView(a).also {
            it.isFocusable = false
            glass = it
            vb.addView(it, vb.indexOfChild(pv) + 1, FrameLayout.LayoutParams(w.toInt(), h.toInt(), Gravity.TOP or Gravity.LEFT))
        }
        val v = p.videoSize
        val shape = if (v.width > 0 && v.height > 0) v.width * v.pixelWidthHeightRatio / v.height else w / h
        val tw = minOf(w, h * shape).roundToInt()
        val th = minOf(h, w / shape).roundToInt()
        val l = (x + (w - tw) / 2).roundToInt()
        val top = (y + (h - th) / 2).roundToInt()
        t.scaleX = 1f; t.scaleY = 1f; t.translationX = 0f; t.translationY = 0f
        val at = t.layoutParams as FrameLayout.LayoutParams
        if (at.width != tw || at.height != th || at.leftMargin != l || at.topMargin != top) {
            at.width = tw; at.height = th; at.leftMargin = l; at.topMargin = top
            // Not while the screen is being drawn.
            t.post { t.layoutParams = at }
        }
        if (fed !== p || fedFor !== a.onAir()) {
            fed = p
            fedFor = a.onAir()
            p.setVideoTextureView(t)
            pv.visibility = View.INVISIBLE
        }
    }

    // The player's picture back in its own place.
    private fun giveBack(vb: ViewGroup) {
        val t = glass ?: return
        glass = null
        fed = null
        fedFor = null
        val p = a.exo()
        a.findViewById<PlayerView>(R.id.player)?.let { pv ->
            pv.visibility = View.VISIBLE
            if (p != null) {
                p.clearVideoTextureView(t)
                pv.player = null
                pv.player = p
                // A channel with a light and colour of its own has a surface for them.
                val own = pv.findViewById<ViewGroup?>(androidx.media3.ui.R.id.exo_content_frame)
                if (own != null) for (i in 0 until own.childCount) (own.getChildAt(i) as? TextureView)?.let { p.setVideoTextureView(it) }
            }
        }
        vb.removeView(t)
    }

    private fun grow() {
        if (!small) return
        small = false
        val vb = a.findViewById<ViewGroup>(R.id.videoBox) ?: return
        giveBack(vb)
        for (i in 0 until vb.childCount) vb.getChildAt(i).let { it.scaleX = 1f; it.scaleY = 1f; it.translationX = 0f; it.translationY = 0f }
        // The religious shoulder places the picture its own way again.
        if (Shoulder.shown) { Shoulder.close(); Shoulder.place(a, a.onAir(), true) }
    }
}
