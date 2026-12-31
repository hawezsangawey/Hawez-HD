package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextClock
import android.widget.TextView
import coil.load
import java.util.Locale

// The bar of Hawez VOD's player (VodPlayActivity.kt), the royal look: on a shade at the foot of the picture stand the
// poster in a golden frame, the name, the season and episode with what is left, a golden line of how far it has gone,
// and the four colour keys with what each does; the clock is at the top. The same for a film of YouTube and for one of
// its own link (mp4, m3u8, mpd). The picture always fills the screen ("stage", where it is, is never made smaller);
// "onOpen" is told when the bar comes and goes, so that a subtitle can stand over it.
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
    private val view = FrameLayout(a)
    private val frame = FrameLayout(a)
    private val poster = ImageView(a)
    private val name = text(30f, Color.WHITE, true)
    private val part = text(15f, Y, true)
    private val left = text(14f, 0xFFE2E8F5.toInt(), false)
    private val tag = text(12f, Color.WHITE, true)
    private val at = text(14f, Color.WHITE, true)
    private val end = text(14f, Color.WHITE, true)
    private val keys = LinearLayout(a)
    private val low = HorizontalScrollView(a)
    private val line = VodLine(a, seek)
    private val cover = LinearLayout(a)
    private val coverPic = ImageView(a)
    private val coverName = text(28f, Color.WHITE, true)
    private val coverPart = text(15f, 0xFFC9D3EE.toInt(), false)
    private var all = emptyList<VodKey>()
    var onOpen: (Boolean) -> Unit = {}
    var open = false
        private set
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
        view.addView(View(a).also { v -> v.background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xF004091A.toInt(), 0xB004091A.toInt(), 0x0004091A)) },
            FrameLayout.LayoutParams(-1, dp(280f), Gravity.BOTTOM))
        view.addView(View(a).also { v -> v.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x8004091A.toInt(), 0x0004091A)) },
            FrameLayout.LayoutParams(-1, dp(80f), Gravity.TOP))
        val clock = TextClock(a)
        clock.format12Hour = "HH:mm"
        clock.format24Hour = "HH:mm"
        clock.setTextColor(Color.WHITE)
        clock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        clock.typeface = Typeface.DEFAULT_BOLD
        view.addView(clock, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.LEFT).also { m -> m.setMargins(dp(32f), dp(22f), 0, 0) })

        val row = LinearLayout(a)
        row.gravity = Gravity.BOTTOM
        poster.scaleType = ImageView.ScaleType.CENTER_CROP
        round(poster, 10f)
        frame.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFFFFF1A6.toInt(), 0xFFD9A100.toInt(), 0xFFFFE36B.toInt(), 0xFFA87400.toInt())).also { g -> g.cornerRadius = 13 * d }
        frame.addView(poster, FrameLayout.LayoutParams(-1, -1).also { m -> m.setMargins(dp(3f), dp(3f), dp(3f), dp(3f)) })
        row.addView(frame, LinearLayout.LayoutParams(dp(100f), dp(146f)).also { m -> m.marginEnd = dp(20f) })
        val mid = LinearLayout(a)
        mid.orientation = LinearLayout.VERTICAL
        mid.addView(name, LinearLayout.LayoutParams(-2, -2))
        val facts = LinearLayout(a)
        facts.gravity = Gravity.CENTER_VERTICAL
        facts.addView(part, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginEnd = dp(12f) })
        facts.addView(left, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginEnd = dp(12f) })
        tag.setPadding(dp(7f), dp(1f), dp(7f), dp(1f))
        tag.background = GradientDrawable().also { g -> g.setColor(0); g.setStroke(dp(1f), 0x99FFFFFF.toInt()); g.cornerRadius = 5 * d }
        tag.visibility = View.GONE
        facts.addView(tag, LinearLayout.LayoutParams(-2, -2))
        mid.addView(facts, LinearLayout.LayoutParams(-1, -2).also { m -> m.topMargin = dp(2f) })
        // The line goes the way the keys do: ▶ is on, to the right.
        val go = LinearLayout(a)
        go.layoutDirection = View.LAYOUT_DIRECTION_LTR
        go.gravity = Gravity.CENTER_VERTICAL
        go.addView(at, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginEnd = dp(8f) })
        go.addView(line, LinearLayout.LayoutParams(0, dp(28f), 1f))
        go.addView(end, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginStart = dp(8f) })
        mid.addView(go, LinearLayout.LayoutParams(-1, -2).also { m -> m.topMargin = dp(4f) })
        // On a narrow screen (a phone held upright) the keys are moved with a finger.
        low.isHorizontalScrollBarEnabled = false
        low.isFocusable = false
        low.addView(keys)
        mid.addView(low, LinearLayout.LayoutParams(-1, -2).also { m -> m.topMargin = dp(6f) })
        row.addView(mid, LinearLayout.LayoutParams(0, -2, 1f))
        view.addView(row, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).also { m -> m.setMargins(dp(32f), 0, dp(32f), dp(22f)) })
        view.visibility = View.GONE
        root.addView(view, FrameLayout.LayoutParams(-1, -1))
        // The screen is turned, or its size is known only now.
        root.addOnLayoutChangeListener { _, l, _, r, _, ol, _, or, _ -> if (r - l != or - ol) root.post { fit() } }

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
        tag("")
        for (p in listOf(poster, coverPic)) if (picture.isEmpty()) p.visibility = View.GONE else { p.visibility = View.VISIBLE; p.load(picture) }
        listOf(name, coverName, part, coverPart).forEach { Fonts.fit(it) }
        cover.visibility = View.VISIBLE
        fit()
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

    // A small word beside the time: how sharp the picture is, or where it is from; empty = none.
    fun tag(s: String) {
        if (tag.text.toString() == s) return
        tag.text = s
        tag.visibility = if (s.isEmpty()) View.GONE else View.VISIBLE
    }

    fun time(pos: Double, all: Double, playing: Boolean) {
        line.part = if (all > 0) (pos / all).toFloat().coerceIn(0f, 1f) else 0f
        at.text = clock(pos)
        end.text = if (all > 0) clock(all) else ""
        val m = ((all - pos) / 60).toInt()
        val s = if (!playing) "❚❚ وەستاوە" else if (all <= 0) "" else if (m < 1) "کەمتر لە خولەکێک ماوە" else "$m خولەک ماوە"
        if (left.text.toString() != s) { left.text = s; Fonts.fit(left) }
    }

    fun show() {
        if (open) return
        open = true
        view.animate().cancel()
        view.alpha = 0f
        view.visibility = View.VISIBLE
        view.animate().alpha(1f).setDuration(180).withEndAction(null).start()
        low.post { low.scrollTo(keys.width, 0) }
        onOpen(true)
    }

    fun hide() {
        if (!open) return
        open = false
        view.animate().cancel()
        view.animate().alpha(0f).setDuration(220).withEndAction { if (!open) view.visibility = View.GONE }.start()
        onOpen(false)
    }

    // A phone held upright: no poster, and a smaller name.
    private fun fit() {
        val thin = root.width > 0 && root.width < 600 * d
        frame.visibility = if (thin || poster.visibility == View.GONE) View.GONE else View.VISIBLE
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (thin) 21f else 30f)
    }
}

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
        p.color = Color.WHITE
        p.shader = LinearGradient(k, 0f, maxOf(x, k + 1), 0f, intArrayOf(0xFFA87400.toInt(), 0xFFFFD400.toInt(), 0xFFFFF1A6.toInt()), floatArrayOf(0f, 0.7f, 1f), Shader.TileMode.CLAMP)
        r.right = x
        c.drawRoundRect(r, 3 * d, 3 * d, p)
        p.shader = null
        p.color = 0xFFFFD400.toInt()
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
