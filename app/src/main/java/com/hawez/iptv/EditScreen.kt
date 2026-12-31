package com.hawez.iptv

import android.annotation.SuppressLint
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Region
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import androidx.media3.common.util.UnstableApi

// Edit mode over the whole screen on a TV and in a car (a phone and a tablet keep EditUi.kt): the list, the picture small
// beside it, and what can be done to the channel along the foot (EditLook.kt draws it, Editor.kt does it).
// ▲ ▼ the channel, CH+ CH− seven at once, ◀ ▶ the deed, OK does it; a number typed goes to that channel.
class EditScreen(private val a: MainActivity, private val ed: Editor) {
    private val d = EditData()
    private var root: Face? = null
    // The channel chosen, by its address: it is found again wherever it goes.
    private var url = ""
    private var resetAt = 0L
    // The picture in its small place, seen to before each drawing.
    private val pic = PicWindow(a) { a.onAir() }
    private val seen = ViewTreeObserver.OnPreDrawListener { root?.let { pic.put(it, EditLook.hole) }; true }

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
        pic.back()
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
}
