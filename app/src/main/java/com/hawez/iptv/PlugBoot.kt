package com.hawez.iptv

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.LinearLayout

// «Boot Logo»: which opening the app has. "" is the app's own (Splash.kt, which asks here first); the others are drawn here on
// one canvas, as on a drawing 1600 × 900, on the ground of the look's colours: "beam" a light that passes and leaves the name
// behind it, "signal" rings of a satellite's signal with the receiver's S and Q filling, "drop" the letters falling in one
// after another, "quick" only the H, for less than half a second. Each is no longer than the app's own.
object PlugBoot {
    private val KINDS = listOf("" to "ستایلی بنەڕەت", "beam" to "تیشک", "signal" to "سیگناڵی سەتەلایت", "drop" to "پیتەکان", "quick" to "خێرا (تەنها H)")
    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private fun now(c: Context) = (prefs(c).getString("boot", "") ?: "").let { k -> if (KINDS.any { it.first == k }) k else "" }
    fun short(c: Context) = KINDS.first { it.first == now(c) }.second

    // As the app opens: false when the opening is the app's own.
    fun open(a: Activity): Boolean {
        val k = now(a)
        if (k.isEmpty()) return false
        play(a, k, true) {}
        return true
    }

    // "first": the app is opening, and the channel is not heard yet (Quiet.kt).
    private fun play(a: Activity, kind: String, first: Boolean, done: () -> Unit) {
        val root = a.findViewById<ViewGroup?>(android.R.id.content) ?: return done()
        if (first) Quiet.cover(a)
        val v = Scene(a, kind)
        v.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, Looks.now(a).screen)
        v.isClickable = true
        root.addView(v, ViewGroup.LayoutParams(-1, -1))
        val quick = kind == "quick"
        ValueAnimator.ofFloat(0f, 1f).also {
            it.duration = if (quick) 320 else 1150
            it.interpolator = LinearInterpolator()
            it.addUpdateListener { x -> v.t = x.animatedValue as Float; v.invalidate() }
        }.start()
        v.animate().alpha(0f).setStartDelay(if (quick) 340 else 1200).setDuration(if (quick) 120 else 260).withEndAction {
            root.removeView(v)
            if (first) Quiet.uncover()
            done()
        }.start()
    }

    private class Scene(a: Activity, private val kind: String) : View(a) {
        var t = 0f
        private val mark: Drawable? = a.getDrawable(R.drawable.logo_h)?.mutate()
        override fun onDraw(c: Canvas) {
            val s = minOf(width / 1600f, height / 900f)
            c.save()
            // On a phone held upright the drawing keeps to the width, larger.
            val k = if (height > width) s * 1.7f else s
            c.translate(width / 2f - 800 * k, height / 2f - 450 * k)
            c.scale(k, k)
            BootArt(c) { l, y, r, b, alpha -> mark?.let { it.setBounds(l.toInt(), y.toInt(), r.toInt(), b.toInt()); it.alpha = alpha; it.draw(c) } }.draw(kind, t)
            c.restore()
        }
    }

    fun show(a: MainActivity) {
        val w = RxWin(a, "ئەنیمەیشنی کردنەوە", "Boot Logo", .56f, listOf(RxWin.NONE to "OK هەڵبژاردن و بینین", RxWin.NONE to "BACK گەڕانەوە"))
        val k0 = now(a)
        var first: View? = null
        for ((k, n) in KINDS) {
            val r = w.line()
            r.setPadding(w.px(14f), 0, w.px(14f), 0)
            val t = w.word(n, 16f, Color.WHITE, k == k0)
            val m = w.word(if (k == k0) "✓" else "", 17f, RxWin.YELLOW, true)
            r.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(m)
            w.focusable(r, listOf(t, m), 10f, k == k0)
            r.setOnClickListener {
                prefs(a).edit().putString("boot", k).apply()
                w.d.dismiss()
                // Seen once, then the window again.
                if (k.isEmpty()) { a.say("ئەنیمەیشن: $n"); show(a) } else play(a, k, false) { if (!a.isFinishing && !a.isDestroyed) show(a) }
            }
            w.body.addView(r, LinearLayout.LayoutParams(-1, w.px(46f)).also { it.topMargin = w.px(5f) })
            if (first == null || k == k0) first = r
        }
        w.show(first)
    }
}

// The openings, drawn at "t" (0–1) of their time. "mark" draws the Hawez H in a box, as clear as told (0–255).
class BootArt(private val c: Canvas, private val mark: (Float, Float, Float, Float, Int) -> Unit) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val yellow = 0xFFFFD400.toInt()
    private val ink = 0xFF0A1A44.toInt()

    // How far a part from "a" to "b" of the time has gone, softly.
    private fun part(t: Float, a: Float, b: Float): Float { val x = ((t - a) / (b - a)).coerceIn(0f, 1f); return 1 - (1 - x) * (1 - x) * (1 - x) }
    private fun clear(col: Int, k: Float) = (col and 0xFFFFFF) or (((col ushr 24) * k.coerceIn(0f, 1f)).toInt() shl 24)
    private fun h(cx: Float, cy: Float, tall: Float, k: Float) { val w = tall * 1.075f; mark(cx - w / 2, cy - tall / 2, cx + w / 2, cy + tall / 2, (255 * k.coerceIn(0f, 1f)).toInt()) }

    private fun word(s: String, x: Float, y: Float, size: Float, col: Int): Float {
        p.shader = null; p.style = Paint.Style.FILL; p.typeface = Typeface.DEFAULT_BOLD; p.textSize = size; p.textAlign = Paint.Align.LEFT; p.color = col
        if (s.isNotBlank() && col ushr 24 > 0) c.drawText(s, x, y + size * .35f, p)
        return p.measureText(s)
    }
    private fun wide(s: String, size: Float): Float { p.typeface = Typeface.DEFAULT_BOLD; p.textSize = size; return p.measureText(s) }
    private fun glow(x: Float, y: Float, r: Float, col: Int) {
        p.style = Paint.Style.FILL; p.color = 0xFFFFFFFF.toInt()
        p.shader = RadialGradient(x, y, r, intArrayOf(col, col and 0xFFFFFF), floatArrayOf(0f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, p)
        p.shader = null
    }

    // "Hawez" and HD in its yellow capsule, in the middle at y; each letter as clear and as far down as "at" says.
    private fun name(y: Float, size: Float, at: (Int) -> Pair<Float, Float>) {
        val gap = size * .32f; val pad = size * .3f
        val hd = wide("HD", size * .84f)
        val all = "Hawez".map { wide(it.toString(), size) }
        var x = 800 - (all.sum() + gap + hd + 2 * pad) / 2
        for ((i, ch) in "Hawez".withIndex()) { val (k, dy) = at(i); word(ch.toString(), x, y + dy, size, clear(-1, k)); x += all[i] }
        val (k, dy) = at(5)
        x += gap
        p.style = Paint.Style.FILL; p.color = clear(yellow, k)
        c.drawRoundRect(RectF(x, y + dy - size * .56f, x + hd + 2 * pad, y + dy + size * .56f), size * .56f, size * .56f, p)
        word("HD", x + pad, y + dy, size * .84f, clear(ink, k))
    }

    fun draw(kind: String, t: Float) = when (kind) {
        "beam" -> beam(t)
        "signal" -> signal(t)
        "drop" -> drop(t)
        else -> h(800f, 450f, 220f + 30 * part(t, 0f, 1f), part(t, 0f, .6f))
    }

    private fun beam(t: Float) {
        // The light goes from the left to beyond the right; each thing comes as it passes.
        val x = 380 + 960 * part(t, .02f, .85f)
        val seen = { at: Float -> ((x - at) / 90f).coerceIn(0f, 1f) }
        h(800f, 340f, 200f, seen(760f))
        name(540f, 96f) { i -> seen(540f + i * 85f) to 0f }
        val k = 1 - part(t, .75f, 1f)
        if (k > 0) {
            glow(x, 440f, 330f, clear(0x66FFF3B0, k))
            p.style = Paint.Style.FILL; p.color = -1
            p.shader = LinearGradient(x - 26, 0f, x, 0f, 0x00FFFFFF, clear(0xD9FFFFFF.toInt(), k), Shader.TileMode.CLAMP)
            c.drawRoundRect(RectF(x - 26, 170f, x, 710f), 13f, 13f, p)
            p.shader = null
        }
        // A thin line left under the name.
        val w = 240 * part(t, .45f, 1f)
        p.color = clear(yellow, part(t, .45f, .7f)); c.drawRoundRect(RectF(800 - w, 628f, 800 + w, 633f), 3f, 3f, p)
    }

    private fun signal(t: Float) {
        for (i in 0 until 4) {
            val k = ((t * 1.5f - i * .22f)).coerceIn(0f, 1f)
            if (k <= 0f || k >= 1f) continue
            p.style = Paint.Style.STROKE; p.strokeWidth = 7f - 4 * k; p.color = clear(0xFF19D3FF.toInt(), (1 - k) * .8f)
            c.drawCircle(800f, 330f, 110 + 420 * k, p)
        }
        p.style = Paint.Style.FILL
        glow(800f, 330f, 260f, clear(0x5919D3FF, part(t, 0f, .5f)))
        val k = part(t, 0f, .35f)
        h(800f, 330f, 120 + 80 * k, k)
        name(530f, 84f) { part(t, .2f, .5f) to 24 * (1 - part(t, .2f, .5f)) }
        for ((i, s) in listOf("S", "Q").withIndex()) {
            val y = 640f + i * 44
            val a = part(t, .25f, .45f)
            val lit = part(t, .3f + i * .08f, .92f) * (if (i == 0) .96f else .9f)
            word(s, 560f, y, 30f, clear(-1, a))
            for (n in 0 until 24) {
                p.color = clear(if (n < lit * 24) (if (i == 0) yellow else 0xFF2EE59D.toInt()) else 0x33FFFFFF, a)
                c.drawRoundRect(RectF(604f + n * 16, y - 10, 616f + n * 16, y + 10), 3f, 3f, p)
            }
            word("${(lit * 100).toInt()}%", 1004f, y, 26f, clear(-1, a))
        }
    }

    private fun drop(t: Float) {
        name(440f, 150f) { i ->
            val s = i * .1f
            val x = ((t - s) / .38f).coerceIn(0f, 1f)
            // Falls, goes a little too far, and comes back.
            val over = 1 + 2.7f * (x - 1) * (x - 1) * (x - 1) + 1.7f * (x - 1) * (x - 1)
            (x * 3).coerceAtMost(1f) to -360 * (1 - over)
        }
        val k = part(t, .72f, 1f)
        val w = 300 * k
        p.shader = LinearGradient(800 - w - 1, 0f, 800 + w, 0f, 0xFFFF2E93.toInt(), 0xFF19D3FF.toInt(), Shader.TileMode.CLAMP)
        p.style = Paint.Style.FILL; p.color = -1
        if (w > 1) c.drawRoundRect(RectF(800 - w, 570f, 800 + w, 578f), 4f, 4f, p)
        p.shader = null
    }
}
