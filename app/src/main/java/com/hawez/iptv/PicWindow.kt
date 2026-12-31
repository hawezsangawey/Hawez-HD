package com.hawez.iptv

import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.appcompat.app.AppCompatActivity

// The picture of the channel in a small window of the screen, and back: for the list of S5 (SkinList.kt) and for Edit
// mode (EditScreen.kt). The player's own view is given the place and the size of the window, on the surface it already
// plays on: nothing is moved to another surface, which left the window black on some TVs and boxes. The rest of the
// picture's box (YouTube, the radio, the notice of a channel that is down) is drawn smaller.
// "put" is called before each drawing, since a new channel may bring a new part with it.
class PicWindow(private val a: AppCompatActivity, private val playing: () -> Channel?) {
    private var small = false
    private var last = ""

    // Into "win", a place on the drawing (IcFrame, Icone.kt) of "over", the view that lies over the picture and is open there.
    fun put(over: View, win: RectF) {
        val vb = a.findViewById<ViewGroup>(R.id.videoBox) ?: return
        // The religious shoulder makes the box smaller in its own way: not while the picture is in the window.
        if (Shoulder.shown) Shoulder.close()
        if (vb.width <= 0 || vb.height <= 0 || over.width <= 0 || over.height <= 0) return
        small = true
        val f = IcFrame(over.width, over.height)
        val w = win.width() * f.s
        val h = win.height() * f.s
        val left = f.ox + win.left * f.s - vb.left
        val top = f.oy + win.top * f.s - vb.top
        val pv = vb.findViewById<View>(R.id.player)
        val at = "${left.toInt()} ${top.toInt()} ${w.toInt()} ${h.toInt()}"
        if (pv != null && at != last) {
            last = at
            // Not while the screen is being drawn.
            pv.post {
                if (small) pv.layoutParams = FrameLayout.LayoutParams(w.toInt(), h.toInt(), Gravity.TOP or Gravity.LEFT).also {
                    it.leftMargin = left.toInt()
                    it.topMargin = top.toInt()
                }
            }
        }
        val k = minOf(w / vb.width, h / vb.height)
        val x = left + (w - vb.width * k) / 2
        val y = top + (h - vb.height * k) / 2
        for (i in 0 until vb.childCount) {
            val c = vb.getChildAt(i)
            if (c.id == R.id.infoBar || c === pv) continue
            c.pivotX = 0f
            c.pivotY = 0f
            c.scaleX = k
            c.scaleY = k
            c.translationX = x + k * c.left - c.left
            c.translationY = y + k * c.top - c.top
        }
    }

    // Over the whole screen again.
    fun back() {
        if (!small) return
        small = false
        last = ""
        val vb = a.findViewById<ViewGroup>(R.id.videoBox) ?: return
        vb.findViewById<View>(R.id.player)?.layoutParams = FrameLayout.LayoutParams(-1, -1)
        for (i in 0 until vb.childCount) vb.getChildAt(i).let { it.scaleX = 1f; it.scaleY = 1f; it.translationX = 0f; it.translationY = 0f }
        Shoulder.place(a, playing(), true)
    }
}
