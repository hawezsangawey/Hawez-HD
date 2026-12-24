package com.hawez.iptv

import android.content.Context
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.KeyEvent
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import org.json.JSONArray
import org.json.JSONObject
import java.lang.ref.WeakReference

// «ڕێکخستنی وێنە» (sample 8): the light, the contrast and the colour of the picture, for one channel or for all. Kept in
// "kurdtv" as "pic": { link: [light, contrast, colour] }, "*" for all; 50 is the usual. A channel with nothing
// chosen plays exactly as before. One with a choice is drawn on a surface that takes a colour filter (TextureView),
// put over the usual one inside the player's view, and taken away again with the next channel.
@OptIn(UnstableApi::class)
object Picture {
    private const val TAG = "hz-pic"
    private var on: WeakReference<ExoPlayer>? = null

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private fun all(c: Context) = try { JSONObject(prefs(c).getString("pic", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
    private fun usual(v: IntArray) = v.all { it == 50 }

    private fun of(c: Context, url: String): IntArray {
        val o = all(c)
        val j = o.optJSONArray(url) ?: o.optJSONArray("*")
        return IntArray(3) { j?.optInt(it, 50) ?: 50 }
    }

    private fun keep(c: Context, url: String, v: IntArray) {
        val o = all(c)
        // The usual is kept for a channel only where "all" says something else.
        if (usual(v) && (url == "*" || !o.has("*"))) o.remove(url) else o.put(url, JSONArray().also { j -> v.forEach { j.put(it) } })
        prefs(c).edit().putString("pic", o.toString()).apply()
    }

    private fun filter(v: IntArray): ColorMatrixColorFilter {
        val m = ColorMatrix()
        m.setSaturation(v[2] / 50f)
        val k = 0.5f + v[1] / 100f
        // Contrast turns round the middle grey; the light moves everything up or down.
        val t = 128f * (1 - k) + (v[0] - 50) * 1.6f
        m.postConcat(ColorMatrix(floatArrayOf(k, 0f, 0f, 0f, t, 0f, k, 0f, 0f, t, 0f, 0f, k, 0f, t, 0f, 0f, 0f, 1f, 0f)))
        return ColorMatrixColorFilter(m)
    }

    // Puts the channel's picture on (or the usual one back). Called before a link is given to the player, and on
    // each change in the window.
    fun put(view: PlayerView, p: ExoPlayer?, ch: Channel?) {
        val v = if (ch == null) IntArray(3) { 50 } else of(view.context, ch.url)
        draw(view, p, v)
    }

    private fun draw(view: PlayerView, p: ExoPlayer?, v: IntArray) {
        if (p == null) return
        val frame = view.findViewById<ViewGroup?>(androidx.media3.ui.R.id.exo_content_frame) ?: return
        var t: TextureView? = frame.findViewWithTag(TAG)
        val own = view.videoSurfaceView
        if (usual(v)) {
            if (t == null) return
            own?.visibility = View.VISIBLE
            (own as? SurfaceView)?.let { p.setVideoSurfaceView(it) }
            frame.removeView(t)
            on = null
            return
        }
        if (t == null) {
            t = TextureView(view.context)
            t.tag = TAG
            frame.addView(t, minOf(1, frame.childCount), FrameLayout.LayoutParams(-1, -1))
            on = null
        }
        if (on?.get() !== p) {
            p.setVideoTextureView(t)
            own?.visibility = View.GONE
            on = WeakReference(p)
        }
        t.setLayerType(View.LAYER_TYPE_HARDWARE, Paint().also { it.colorFilter = filter(v) })
    }

    // The window at the side, the picture seen behind it: three rows moved with ◀ ▶, four ready ones, and red for the
    // usual, green for every channel.
    fun show(a: PlayerScreen) {
        val c = a.onAir()
        val view = a.findViewById<PlayerView?>(R.id.player)
        if (c == null || view == null || isRadio(c) || YouTube.of(c.url)) { Toastish.say(a, "ڕێکخستنی وێنە بۆ ئەم کەناڵە نییە"); return }
        // A picture under Widevine may only be drawn on the usual surface.
        if ("widevine" in c.drm.lowercase()) { Toastish.say(a, "ئەم کەناڵە پارێزراوە، وێنەکەی ناگۆڕدرێت"); return }
        val v = of(a, c.url)
        val w = RxWin(a, "🎨 ڕێکخستنی وێنە", "Picture", .4f, listOf(RxWin.RED to "ڕێکخستنی بنەڕەت", RxWin.GREEN to "بۆ هەموو کەناڵ"), side = true)
        val head = w.word("بۆ کەناڵی: " + c.name, 14f, 0xFFB9C7EA.toInt())
        head.maxLines = 1
        w.body.addView(head)
        val nums = ArrayList<TextView>()
        val bars = ArrayList<Slide>()
        val ready = listOf("ستاندارد" to intArrayOf(50, 50, 50), "وەرزش" to intArrayOf(53, 58, 64), "سینەما" to intArrayOf(46, 55, 46), "زیندوو" to intArrayOf(52, 61, 76))
        fun paint() {
            for (i in 0..2) { nums[i].text = v[i].toString(); bars[i].part = v[i] / 100f }
            draw(view, a.exo(), v)
        }
        fun set(n: IntArray) { n.copyInto(v); keep(a, c.url, v); paint() }
        fun step(i: Int, by: Int) = set(v.copyOf().also { it[i] = (it[i] + by).coerceIn(0, 100) })
        var first: View? = null
        for ((i, n) in listOf("☀  ڕووناکی", "◐  کۆنتراست", "🎨  ڕەنگ").withIndex()) {
            val r = LinearLayout(a)
            r.orientation = LinearLayout.VERTICAL
            r.setPadding(w.px(12f), w.px(7f), w.px(12f), w.px(9f))
            val top = w.line()
            val name = w.word(n, 15f)
            val num = w.word("", 15f, bold = true)
            top.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
            top.addView(num)
            nums.add(num)
            r.addView(top)
            val s = Slide(a) { x -> set(v.copyOf().also { it[i] = (x * 100).toInt() }) }
            bars.add(s)
            r.addView(s, LinearLayout.LayoutParams(-1, w.px(20f)).also { it.topMargin = w.px(3f) })
            w.focusable(r, listOf(name, num))
            r.setOnKeyListener { _, k, e ->
                if (e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                when (k) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { step(i, -2); true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { step(i, 2); true }
                    else -> false
                }
            }
            if (first == null) first = r
            w.body.addView(r, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = w.px(7f) })
        }
        val row = w.line()
        for ((i, one) in ready.withIndex()) {
            val t = w.word(one.first, 13f)
            t.gravity = android.view.Gravity.CENTER
            w.focusable(t, listOf(t))
            t.setOnClickListener { set(one.second) }
            row.addView(t, LinearLayout.LayoutParams(0, w.px(38f), 1f).also { if (i > 0) it.marginStart = w.px(6f) })
        }
        w.body.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = w.px(10f) })
        fun everywhere() {
            // The channels chosen one by one follow it too.
            prefs(a).edit().putString("pic", "{}").apply()
            keep(a, "*", v)
            Toastish.say(a, "بۆ هەموو کەناڵەکان دانرا")
        }
        val t = w.word("بۆ هەموو کەناڵەکان", 14f)
        t.gravity = android.view.Gravity.CENTER
        w.focusable(t, listOf(t))
        t.setOnClickListener { everywhere() }
        w.body.addView(t, LinearLayout.LayoutParams(-1, w.px(38f)).also { it.topMargin = w.px(8f) })
        w.press = { if (it == RxWin.RED) set(intArrayOf(50, 50, 50)) else everywhere() }
        w.d.setOnKeyListener { _, k, e ->
            val col = when (k) { KeyEvent.KEYCODE_PROG_RED -> RxWin.RED; KeyEvent.KEYCODE_PROG_GREEN -> RxWin.GREEN; else -> return@setOnKeyListener false }
            if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) w.press(col)
            true
        }
        paint()
        w.show(first)
    }

    // How much of each, from the left, with its knob.
    private class Slide(c: Context, private val to: (Float) -> Unit) : View(c) {
        private val d = resources.displayMetrics.density
        private val back = GradientDrawable().also { it.setColor(0x40FFFFFF); it.cornerRadius = 4 * d }
        private val fill = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFF173A9A.toInt(), 0xFF5AA2FF.toInt())).also { it.cornerRadius = 4 * d }
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        var part = 0f
            set(x) { field = x; invalidate() }

        override fun onDraw(c: android.graphics.Canvas) {
            val k = 7 * d
            val y = height / 2
            val h = (3 * d).toInt()
            val x = k + (width - 2 * k) * part
            back.setBounds(k.toInt(), y - h, (width - k).toInt(), y + h)
            back.draw(c)
            fill.setBounds(k.toInt(), y - h, x.toInt(), y + h)
            fill.draw(c)
            p.color = Color.WHITE
            c.drawCircle(x, y.toFloat(), k, p)
            p.color = RxWin.YELLOW
            c.drawCircle(x, y.toFloat(), k - 1.5f * d, p)
        }

        @Suppress("ClickableViewAccessibility")
        override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
            parent?.requestDisallowInterceptTouchEvent(true)
            if (width > 0) to((e.x / width).coerceIn(0f, 1f))
            return true
        }
    }
}
