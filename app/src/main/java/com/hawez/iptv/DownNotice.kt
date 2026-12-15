package com.hawez.iptv

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

// What lies over the picture while a channel has none, as on a satellite receiver:
// «TUNING…» while a channel is being opened (black, the H in a turning pink-to-blue ring, its number and name),
// and «No Signal» (style A) when its link is down: a black screen, a box in the app's purple-blue with the
// H, the words for the viewer, the channel and the seconds until it is tried again. While «No Signal» is up
// the link is tried again every RETRY_MS by "again"; the screen hides all as soon as the channel plays.
class DownNotice(private val a: Activity, private val again: () -> Unit) {
    companion object {
        const val RETRY_MS = 20_000L
        // A channel still not playing after this long shows «No Signal», though its link is still tried.
        const val TUNE_MS = 12_000L
    }

    private val dp = a.resources.displayMetrics.density
    private val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480
    private fun px(v: Float) = (v * dp).toInt()

    // The channel list, which covers the left of the screen while it is open.
    private val panel: View? = a.findViewById(R.id.panel)
    private val holder = FrameLayout(a)
    private val retry = Runnable { again() }
    private var retryAt = 0L
    private var ch: Channel? = null
    private lateinit var why: TextView
    private lateinit var card: LinearLayout
    private lateinit var tune: LinearLayout
    private lateinit var tuneName: TextView
    private lateinit var pill: TextView
    private lateinit var spin: ObjectAnimator
    private val late = Runnable { look(false) }
    private val tick = object : Runnable {
        override fun run() {
            pill.text = line()
            Fonts.fit(pill)
            if (view.visibility == View.VISIBLE && card.visibility == View.VISIBLE) view.postDelayed(this, 1000)
        }
    }

    // Add this to the video box, above the picture.
    val view: View = build()

    private fun text(s: String, sp: Float, col: Int, bold: Boolean = false) = TextView(a).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (big) sp else sp * .78f)
        it.setTextColor(col)
        it.gravity = Gravity.CENTER
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(it)
    }

    // The H on its purple-blue square, as the app's own icon.
    private fun mark(size: Float): View {
        val f = FrameLayout(a)
        f.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#9B3FB5"), Color.parseColor("#3A3FB0"))).also { it.cornerRadius = size * .24f * dp }
        val h = ImageView(a)
        h.setImageResource(R.drawable.logo_h)
        f.addView(h, FrameLayout.LayoutParams(px(size * .62f), px(size * .58f), Gravity.CENTER))
        return f
    }

    // A ring turning from pink to blue.
    private class Ring(c: Context, private val w: Float) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).also { it.style = Paint.Style.STROKE; it.strokeWidth = w; it.strokeCap = Paint.Cap.ROUND }
        private val back = Paint(Paint.ANTI_ALIAS_FLAG).also { it.style = Paint.Style.STROKE; it.strokeWidth = w; it.color = 0x1FFFFFFF }
        override fun onDraw(cv: Canvas) {
            val r = RectF(w, w, width - w, height - w)
            if (p.shader == null) p.shader = SweepGradient(width / 2f, height / 2f,
                intArrayOf(0x00FF2E93, Color.parseColor("#FF2E93"), Color.parseColor("#19D3FF")), floatArrayOf(0f, .4f, .75f))
            cv.drawOval(r, back)
            cv.drawArc(r, 0f, 270f, false, p)
        }
    }

    private fun build(): View {
        val root = FrameLayout(a)
        root.setBackgroundColor(Color.BLACK)
        root.isClickable = false

        // «No Signal»: the box in the middle, a soft pink light around it.
        card = LinearLayout(a)
        card.orientation = LinearLayout.VERTICAL
        card.gravity = Gravity.CENTER_HORIZONTAL
        card.layoutDirection = View.LAYOUT_DIRECTION_RTL
        card.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#8E3A98"), Color.parseColor("#3A3FA8"), Color.parseColor("#1B4596"), Color.parseColor("#0E64A0"))).also {
            it.cornerRadius = 24 * dp
        }
        card.elevation = 24 * dp
        card.outlineSpotShadowColorCompat()
        card.setPadding(px(30f), px(22f), px(30f), px(22f))
        card.addView(mark(if (big) 76f else 56f), LinearLayout.LayoutParams(px(if (big) 76f else 56f), px(if (big) 76f else 56f)))
        val ns = text("No Signal", 42f, Color.WHITE, true)
        ns.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        ns.letterSpacing = .06f
        card.addView(ns, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(8f) })
        card.addView(text(a.getString(R.string.down_title) + " " + a.getString(R.string.down_text), 16f, 0xE6FFFFFF.toInt()).also {
            it.maxWidth = px(if (big) 560f else 360f)
        }, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(6f) })
        pill = text("", 15f, Color.WHITE, true)
        pill.setPadding(px(16f), px(7f), px(16f), px(7f))
        pill.background = GradientDrawable().also { it.setColor(0x66000818); it.cornerRadius = 14 * dp }
        card.addView(pill, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(14f) })
        why = text("", 11f, 0x99FFFFFF.toInt())
        why.textDirection = View.TEXT_DIRECTION_LTR
        why.visibility = View.GONE
        card.addView(why, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(8f) })
        holder.addView(card, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))

        // «TUNING…»: the H in the turning ring, the channel, the word.
        tune = LinearLayout(a)
        tune.orientation = LinearLayout.VERTICAL
        tune.gravity = Gravity.CENTER_HORIZONTAL
        val ringBox = FrameLayout(a)
        val size = if (big) 120f else 90f
        val ring = Ring(a, 7 * dp)
        ringBox.addView(ring, FrameLayout.LayoutParams(-1, -1))
        ringBox.addView(mark(size * .5f), FrameLayout.LayoutParams(px(size * .5f), px(size * .5f), Gravity.CENTER))
        tune.addView(ringBox, LinearLayout.LayoutParams(px(size), px(size)))
        tuneName = text("", 24f, Color.WHITE)
        tuneName.textDirection = View.TEXT_DIRECTION_LTR
        tune.addView(tuneName, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(16f) })
        val word = text("TUNING…", 15f, 0xCCFFFFFF.toInt())
        word.letterSpacing = .2f
        tune.addView(word, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(4f) })
        holder.addView(tune, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        spin = ObjectAnimator.ofFloat(ring, View.ROTATION, 0f, 360f).also {
            it.duration = 1100
            it.repeatCount = ValueAnimator.INFINITE
            it.interpolator = LinearInterpolator()
        }

        // The app's H, small in the corner, as receivers keep their mark on the screen.
        val corner = mark(30f)
        corner.alpha = .7f
        root.addView(holder, FrameLayout.LayoutParams(-1, -1))
        root.addView(corner, FrameLayout.LayoutParams(px(30f), px(30f), Gravity.TOP or Gravity.END).also {
            it.setMargins(0, px(18f), px(22f), 0)
        })
        root.visibility = View.GONE
        // The list opens and closes while this is up: what is shown moves with it.
        root.viewTreeObserver.addOnGlobalLayoutListener { place() }
        return root
    }

    // A pink light under the box, where the system allows its colour.
    private fun View.outlineSpotShadowColorCompat() {
        if (android.os.Build.VERSION.SDK_INT >= 28) { outlineSpotShadowColor = Color.parseColor("#FF2E93"); outlineAmbientShadowColor = Color.parseColor("#FF2E93") }
    }

    // Keeps the middle in the part of the picture that the channel list leaves free.
    private fun place() {
        val left = if (panel != null && panel.visibility == View.VISIBLE) panel.width else 0
        if (holder.paddingLeft != left) holder.setPadding(left, 0, 0, 0)
    }

    // The number and name of the channel, as the list shows them.
    private fun label(): String {
        val c = ch ?: return ""
        val n = (a as? MainActivity)?.shown?.indexOfFirst { it.url == c.url } ?: -1
        return (if (n >= 0) String.format(Locale.US, "%03d  ", n + 1) else "") + c.name
    }

    private fun line(): String {
        val left = ((retryAt - System.currentTimeMillis()) / 1000).coerceAtLeast(0)
        return label() + (if (retryAt > 0) "  ·  ⟳ هەوڵدانەوە لە $left چرکە" else "")
    }

    // «TUNING…» or «No Signal» on the screen.
    private fun look(tuning: Boolean) {
        place()
        view.visibility = View.VISIBLE
        tune.visibility = if (tuning) View.VISIBLE else View.GONE
        card.visibility = if (tuning) View.GONE else View.VISIBLE
        if (tuning) spin.start() else spin.cancel()
        view.removeCallbacks(tick)
        if (!tuning) tick.run()
    }

    // A channel is being opened.
    fun tune(c: Channel) {
        ch = c
        retryAt = 0L
        view.removeCallbacks(retry)
        view.removeCallbacks(late)
        tuneName.text = label()
        Fonts.fit(tuneName)
        look(true)
        view.postDelayed(late, TUNE_MS)
    }

    // The link is down: «No Signal», and the link tried again in a while. "detail" is why, if known.
    fun show(detail: String = "") {
        why.text = detail
        why.visibility = if (detail.isEmpty()) View.GONE else View.VISIBLE
        view.removeCallbacks(late)
        view.removeCallbacks(retry)
        retryAt = System.currentTimeMillis() + RETRY_MS
        look(false)
        view.postDelayed(retry, RETRY_MS)
    }

    // The channel plays, or another one was chosen.
    fun hide() {
        view.removeCallbacks(retry)
        view.removeCallbacks(late)
        view.removeCallbacks(tick)
        spin.cancel()
        retryAt = 0L
        view.visibility = View.GONE
    }

    // The screen is going away: nothing is tried until it is back.
    fun pause() {
        view.removeCallbacks(retry)
        view.removeCallbacks(late)
        view.removeCallbacks(tick)
        spin.cancel()
    }
}
