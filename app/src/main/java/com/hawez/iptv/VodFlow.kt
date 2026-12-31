package com.hawez.iptv

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import kotlin.math.abs
import kotlin.math.roundToInt

// The turning posters of «تاجی زێڕین» (VodActivity.kt), and the turning episodes of a series (VodEpisodes.kt): the one
// chosen stands in the middle, in a golden frame under a crown, and the others go back on both sides. ◀ brings the next
// one and ▶ the one before, as the rows go; a finger turns them too. With seven or more they go round ("loop").
// Only the seven in view are kept as views. "cw" and "ch": the size of the one in the middle (dp); "first" how far its
// neighbour stands from it, "step" each after that.
@SuppressLint("ViewConstructor")
class VodFlow(private val g: VodGold, private val cw: Float, private val ch: Float, private val first: Float, private val step: Float, private val loop: Boolean) : FrameLayout(g.a) {
    // Told the number of the one in the middle when it has come there, and when it is opened.
    var onAt: (Int) -> Unit = {}
    var onOpen: (Int) -> Unit = {}
    private var n = 0
    private var make: (Int) -> FrameLayout = { FrameLayout(context) }
    private val shown = HashMap<Int, FrameLayout>()
    private var at = 0
    private var pos = 0f
    private var run: ValueAnimator? = null
    private val frame = View(context)
    private val glow = View(context)
    private val crown = g.crown()
    val chosen get() = if (n == 0) -1 else idx(at)
    private val round get() = loop && n >= 7
    private fun idx(i: Int) = ((i % n) + n) % n

    init {
        isFocusable = true
        clipChildren = false
        clipToPadding = false
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        glow.background = GradientDrawable().also { d -> d.gradientType = GradientDrawable.RADIAL_GRADIENT; d.colors = intArrayOf(0x66FFD400, 0x00FFD400); d.gradientRadius = g.dp(maxOf(cw, ch) * .82f).toFloat() }
        addView(glow, LayoutParams(g.dp(maxOf(cw, ch) * 1.64f), g.dp(maxOf(cw, ch) * 1.64f), Gravity.CENTER))
        frame.background = g.gold(13f)
        frame.translationZ = g.dp(17f).toFloat()
        addView(frame, LayoutParams(g.dp(cw + 7f), g.dp(ch + 7f), Gravity.CENTER))
        crown.translationZ = g.dp(30f).toFloat()
        crown.translationY = -g.dp(ch / 2f + 19f).toFloat()
        addView(crown, LayoutParams(g.dp(36f), g.dp(26f), Gravity.CENTER))
        setOnFocusChangeListener { _, _ -> lit() }
        setOnClickListener { if (n > 0) onOpen(idx(at)) }
        lit()
    }

    // With the remote elsewhere the frame is fainter.
    private fun lit() { val on = isFocused || isInTouchMode; glow.alpha = if (on) 1f else .35f; if (run?.isRunning != true) frame.alpha = if (on) 1f else .6f }

    fun set(count: Int, start: Int, card: (Int) -> FrameLayout) {
        run?.cancel()
        shown.values.forEach { removeView(it) }
        shown.clear()
        n = count
        make = card
        at = start.coerceIn(0, maxOf(0, count - 1))
        pos = at.toFloat()
        frame.visibility = if (n == 0) View.INVISIBLE else View.VISIBLE
        glow.visibility = frame.visibility
        crown.visibility = frame.visibility
        lay()
        if (n > 0) onAt(idx(at))
    }

    // To the one of this number, the short way.
    fun to(i: Int) {
        if (n == 0) return
        var t = at + i - idx(at)
        if (round) { if (t - at > n / 2) t -= n else if (at - t > n / 2) t += n }
        // From far away it does not turn past all that lie between.
        if (abs(t - pos) > 5) pos = t - 5f * (if (t > pos) 1 else -1)
        go(t)
    }

    private fun go(t: Int) {
        at = if (round) t else t.coerceIn(0, n - 1)
        run?.cancel()
        val from = pos
        run = ValueAnimator.ofFloat(0f, 1f).also { v ->
            v.duration = 240
            v.interpolator = DecelerateInterpolator(1.6f)
            v.addUpdateListener { x -> pos = from + (at - from) * (x.animatedValue as Float); lay() }
            v.start()
        }
        onAt(idx(at))
    }

    // Every card in its place for "pos".
    private fun lay() {
        if (n == 0) return
        val mid = pos.roundToInt()
        val want = (mid - 3..mid + 3).filter { round || it in 0 until n }
        shown.keys.filter { it !in want }.forEach { k -> removeView(shown.remove(k)) }
        for (i in want) if (shown[i] == null) {
            val c = make(idx(i))
            c.isFocusable = false
            c.cameraDistance = 9000 * resources.displayMetrics.density
            c.addView(View(context).also { v -> v.setBackgroundColor(0xFF000000.toInt()) }, LayoutParams(-1, -1))
            shown[i] = c
            addView(c, LayoutParams(g.dp(cw), g.dp(ch), Gravity.CENTER))
        }
        val still = abs(pos - mid)
        frame.alpha = (if (isFocused || isInTouchMode) 1f else .6f) * (1f - (still * 2.4f).coerceAtMost(1f))
        for ((i, c) in shown) {
            val o = i - pos
            val a = abs(o)
            // The next ones stand on the left.
            val side = if (o > 0) -1f else 1f
            c.translationX = side * g.dp(if (a < 1f) first * a else first + (a - 1f) * step)
            val s = if (a < 1f) 1f - .14f * a else .86f - .07f * (a - 1f)
            c.scaleX = s
            c.scaleY = s
            c.rotationY = if (g.weak) 0f else -side * 32f * a.coerceAtMost(1f)
            c.translationZ = g.dp(20f - a * 5f).toFloat()
            c.alpha = (3.4f - a).coerceIn(0f, 1f)
            c.getChildAt(c.childCount - 1).alpha = if (a < 1f) .22f * a else (.22f + .16f * (a - 1f)).coerceAtMost(.6f)
            // The name of the one in the middle is written under it.
            (c.tag as? View)?.alpha = a.coerceAtMost(1f)
        }
    }

    override fun onKeyDown(k: Int, e: KeyEvent): Boolean {
        if (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT) {
            if (n > 1 && (e.repeatCount == 0 || e.repeatCount % 2 == 0)) go(at + if (k == KeyEvent.KEYCODE_DPAD_LEFT) 1 else -1)
            return true
        }
        return super.onKeyDown(k, e)
    }

    // ---- a finger: it turns them; a touch on one at the side brings it, on the one in the middle opens it
    private var x0 = 0f
    private var y0 = 0f
    private var p0 = 0f
    private var drag = false
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (n == 0) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { x0 = e.x; y0 = e.y; p0 = pos; drag = false }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.x - x0
                if (!drag && abs(dx) > slop && abs(dx) > abs(e.y - y0)) { drag = true; run?.cancel(); parent?.requestDisallowInterceptTouchEvent(true) }
                if (drag) { pos = p0 + dx / g.dp(first); if (!round) pos = pos.coerceIn(-.3f, n - .7f); lay() }
            }
            MotionEvent.ACTION_UP -> if (drag) {
                val d = pos - p0
                go(if (abs(d) in .15f..1f) p0.roundToInt() + (if (d > 0) 1 else -1) else pos.roundToInt())
            } else {
                val o = e.x - width / 2f
                if (abs(o) <= g.dp(cw / 2f)) performClick() else go(at + if (o < 0) 1 else -1)
            }
            MotionEvent.ACTION_CANCEL -> if (drag) go(pos.roundToInt())
        }
        return true
    }
}
