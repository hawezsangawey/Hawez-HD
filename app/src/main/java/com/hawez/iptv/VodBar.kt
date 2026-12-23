package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load
import java.util.Locale

// The bar of Hawez VOD's player (VodPlayActivity.kt), sample 1: a receiver window with a yellow line, the poster, the
// name and the episode, how far it has gone, and the four colour keys with what each does. The same for a film of
// YouTube and for one of its own link (mp4, m3u8, mpd). While it is shown the picture is made a little smaller and
// stands over it, so that nothing lies on the picture: YouTube allows nothing over its player, and a subtitle stays
// in view. With the bar gone the picture fills the screen. "stage" is where the picture is.
// Before the picture comes, the poster and the name on the app's blue (cover).
class VodKey(val color: Int, val name: String, val act: () -> Unit)

class VodBar(private val a: Activity, private val root: FrameLayout, private val stage: View, seek: (Float) -> Unit) {
    companion object {
        const val RED = 0xFFE5484D.toInt()
        const val GREEN = 0xFF2EB872.toInt()
        const val YELLOW = 0xFFF5C518.toInt()
        const val BLUE = 0xFF2F7BF5.toInt()
        // Not a colour: the key OK, for «Skip Intro».
        const val OK = 0
        private const val Y = 0xFFFFD400.toInt()

        fun clock(sec: Double): String {
            val s = sec.toLong().coerceAtLeast(0)
            return if (s >= 3600) String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60) else String.format(Locale.US, "%02d:%02d", s / 60, s % 60)
        }
    }

    private val d = a.resources.displayMetrics.density
    private fun dp(v: Float) = (v * d).toInt()
    private val back = GradientDrawable(GradientDrawable.Orientation.TR_BL, intArrayOf(0xFF173A9A.toInt(), 0xFF0E1E48.toInt(), 0xFF060E26.toInt()))
    private val view = LinearLayout(a)
    private val poster = ImageView(a)
    private val name = text(20f, Color.WHITE, true)
    private val part = text(12f, 0xFF0A1A44.toInt(), true)
    private val state = text(15f, Y, true)
    private val time = text(14f, Color.WHITE, true)
    private val keys = LinearLayout(a)
    private val line = VodLine(a, seek)
    // The yellow line over the window.
    private val edge = View(a)
    private val cover = LinearLayout(a)
    private val coverPic = ImageView(a)
    private val coverName = text(28f, Color.WHITE, true)
    private val coverPart = text(15f, 0xFFC9D3EE.toInt(), false)
    private var all = emptyList<VodKey>()
    val open get() = view.visibility == View.VISIBLE
    val covered get() = cover.visibility == View.VISIBLE

    private fun text(sp: Float, c: Int, bold: Boolean) = TextView(a).also { t ->
        t.setTextColor(c); t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); t.maxLines = 1; t.ellipsize = TextUtils.TruncateAt.END
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
    }
    private fun round(v: View, r: Float) {
        v.background = GradientDrawable().also { g -> g.setColor(0xFF0A1638.toInt()); g.cornerRadius = r * d }
        v.clipToOutline = true
    }

    init {
        root.setBackgroundColor(Color.BLACK)
        view.layoutDirection = View.LAYOUT_DIRECTION_RTL
        view.gravity = Gravity.CENTER_VERTICAL
        view.setPadding(dp(16f), dp(5f), dp(16f), dp(5f))
        view.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF20E1E48.toInt(), 0xF2060E26.toInt()))
            .also { g -> g.cornerRadius = 16 * d; g.setStroke(dp(1f), 0x5978AAFF) }
        poster.scaleType = ImageView.ScaleType.CENTER_CROP
        round(poster, 9f)
        view.addView(poster, LinearLayout.LayoutParams(dp(98f), dp(60f)).also { m -> m.marginEnd = dp(14f) })
        val mid = LinearLayout(a)
        mid.orientation = LinearLayout.VERTICAL
        val top = LinearLayout(a)
        top.gravity = Gravity.CENTER_VERTICAL
        top.addView(state, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginEnd = dp(8f) })
        top.addView(name, LinearLayout.LayoutParams(-2, -2))
        part.setPadding(dp(9f), dp(2f), dp(9f), dp(2f))
        part.background = GradientDrawable().also { g -> g.setColor(Y); g.cornerRadius = 8 * d }
        top.addView(part, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginStart = dp(10f) })
        mid.addView(top)
        mid.addView(line, LinearLayout.LayoutParams(-1, dp(22f)))
        val low = LinearLayout(a)
        low.gravity = Gravity.CENTER_VERTICAL
        low.addView(keys, LinearLayout.LayoutParams(0, -2, 1f))
        time.textDirection = View.TEXT_DIRECTION_LTR
        low.addView(time, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginStart = dp(12f) })
        mid.addView(low)
        view.addView(mid, LinearLayout.LayoutParams(0, -2, 1f))
        val h = ImageView(a)
        h.setImageResource(R.drawable.logo_h)
        view.addView(h, LinearLayout.LayoutParams(dp(30f), dp(28f)).also { m -> m.marginStart = dp(14f) })
        edge.setBackgroundColor(Y)
        view.visibility = View.GONE
        root.addView(view, FrameLayout.LayoutParams(-1, dp(BAR), Gravity.BOTTOM).also { m -> m.setMargins(dp(22f), 0, dp(22f), dp(12f)) })
        edge.visibility = View.GONE
        root.addView(edge, FrameLayout.LayoutParams(-1, dp(2f), Gravity.BOTTOM).also { m -> m.setMargins(dp(36f), 0, dp(36f), dp(12f + BAR - 2f)) })
        // The screen is turned, or its size is known only now.
        root.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob -> if (r - l != or - ol || b - t != ob - ot) root.post { fit() } }

        cover.orientation = LinearLayout.VERTICAL
        cover.gravity = Gravity.CENTER
        cover.background = GradientDrawable().also { g -> g.gradientType = GradientDrawable.RADIAL_GRADIENT; g.colors = intArrayOf(0xFF173A9A.toInt(), 0xFF060E26.toInt())
            g.gradientRadius = 520 * d; g.setGradientCenter(0.5f, 0.4f) }
        coverPic.adjustViewBounds = true
        coverPic.maxHeight = dp(150f)
        coverPic.maxWidth = dp(260f)
        round(coverPic, 14f)
        cover.addView(coverPic, LinearLayout.LayoutParams(-2, -2).also { m -> m.bottomMargin = dp(16f) })
        cover.addView(coverName, LinearLayout.LayoutParams(-2, -2))
        cover.addView(coverPart, LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = dp(4f) })
        cover.addView(VodWait(a), LinearLayout.LayoutParams(dp(280f), dp(4f)).also { m -> m.topMargin = dp(26f) })
        cover.addView(text(14f, 0xFFA9B8E0.toInt(), false).also { t -> t.text = "ئامادە دەکرێت…"; Fonts.fit(t) }, LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = dp(12f) })
        cover.visibility = View.GONE
        root.addView(cover, FrameLayout.LayoutParams(-1, -1))
    }

    // What plays: its name, its episode (or «ترەیلەر»; empty = none) and its poster.
    fun set(title: String, episode: String, picture: String) {
        name.text = title
        coverName.text = title
        part.text = episode
        coverPart.text = episode
        part.visibility = if (episode.isEmpty()) View.GONE else View.VISIBLE
        coverPart.visibility = part.visibility
        for (p in listOf(poster, coverPic)) if (picture.isEmpty()) p.visibility = View.GONE else { p.visibility = View.VISIBLE; p.load(picture) }
        listOf(name, coverName, part, coverPart).forEach { Fonts.fit(it) }
        cover.visibility = View.VISIBLE
        time(0.0, 0.0, true)
    }

    // The picture is here.
    fun ready() { cover.visibility = View.GONE }

    // The colour keys, only those that have something to do now.
    fun keys(l: List<VodKey>) {
        if (l.map { it.name } == all.map { it.name }) { all = l; return }
        all = l
        keys.removeAllViews()
        for (k in l) {
            // As in the app's info bar (InfoKeys.kt): the key's colour, and beside it what it does.
            val one = LinearLayout(a)
            one.gravity = Gravity.CENTER_VERTICAL
            val key = text(10f, 0xFF0A1A44.toInt(), true)
            key.gravity = Gravity.CENTER
            key.includeFontPadding = false
            if (k.color == OK) key.text = "OK"
            key.background = GradientDrawable().also { g -> g.setColor(if (k.color == OK) Y else k.color); g.cornerRadius = 4 * d }
            one.addView(key, LinearLayout.LayoutParams(dp(if (k.color == OK) 28f else 22f), dp(15f)))
            val t = text(14f, Color.WHITE, true)
            t.text = k.name
            Fonts.fit(t)
            one.addView(t, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginStart = dp(6f) })
            // A finger on a phone.
            one.setOnClickListener { press(k.color) }
            one.isFocusable = false
            keys.addView(one, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginEnd = dp(16f) })
        }
    }

    fun press(color: Int): Boolean { val k = all.firstOrNull { it.color == color } ?: return false; k.act(); return true }

    fun time(pos: Double, all: Double, playing: Boolean) {
        line.part = if (all > 0) (pos / all).toFloat().coerceIn(0f, 1f) else 0f
        time.text = clock(pos) + if (all > 0) " / " + clock(all) else ""
        state.text = if (playing) "▶" else "❚❚"
    }

    fun show() {
        if (open) return
        view.visibility = View.VISIBLE
        edge.visibility = View.VISIBLE
        root.background = back
        fit()
    }

    fun hide() {
        if (!open) return
        view.visibility = View.GONE
        edge.visibility = View.GONE
        root.setBackgroundColor(Color.BLACK)
        fit()
    }

    // The picture: the whole screen, or 16:9 over the bar.
    private fun fit() {
        val w = root.width
        val h = root.height
        val p = stage.layoutParams as FrameLayout.LayoutParams
        var pw = -1
        var ph = -1
        var top = 0
        if (open && w > 0 && h > 0) {
            val room = h - dp(BAR + 12f + 10f + 10f)
            pw = minOf(w, room * 16 / 9)
            ph = pw * 9 / 16
            top = dp(10f) + (room - ph) / 2
            // On a narrow screen (a phone held upright) the poster leaves its room to the keys.
            poster.visibility = if (w < 600 * d || coverPic.visibility == View.GONE) View.GONE else View.VISIBLE
        }
        if (p.width == pw && p.height == ph && p.topMargin == top) return
        p.width = pw
        p.height = ph
        p.topMargin = top
        p.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        stage.layoutParams = p
    }
}

// How high the bar is.
private const val BAR = 94f

// The line of how far it has gone, with its knob; a finger on it goes there ("seek", 0 to 1).
private class VodLine(c: Context, private val seek: (Float) -> Unit) : View(c) {
    private val d = c.resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    var part = 0f
        set(v) { if (field != v) { field = v; invalidate() } }

    override fun onDraw(c: Canvas) {
        val k = 7 * d
        val y = height / 2f
        val x = k + (width - 2 * k) * part
        p.color = 0x33FFFFFF
        r.set(k, y - 3 * d, width - k, y + 3 * d)
        c.drawRoundRect(r, 3 * d, 3 * d, p)
        p.color = 0xFFFFD400.toInt()
        r.right = x
        c.drawRoundRect(r, 3 * d, 3 * d, p)
        c.drawCircle(x, y, k, p)
        p.color = Color.WHITE
        c.drawCircle(x, y, k - 3 * d, p)
    }

    @Suppress("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP && width > 0) seek((e.x / width).coerceIn(0f, 1f))
        return true
    }
}

// The line that moves while the picture is on its way.
private class VodWait(c: Context) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val r = RectF()
    override fun onDraw(c: Canvas) {
        val h = height.toFloat()
        p.color = 0x33FFFFFF
        r.set(0f, 0f, width.toFloat(), h)
        c.drawRoundRect(r, h / 2, h / 2, p)
        val at = (SystemClock.uptimeMillis() % 1400) / 1400f
        val w = width * 0.35f
        val x = (width + w) * at - w
        p.color = 0xFFFFD400.toInt()
        r.set(maxOf(0f, x), 0f, minOf(width.toFloat(), x + w), h)
        c.drawRoundRect(r, h / 2, h / 2, p)
        postInvalidateDelayed(40)
    }
}
