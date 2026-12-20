package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// The sound's level in hundredths: "now" steps of "max" (0 when there are none).
fun volumePercent(now: Int, max: Int): Int = if (max <= 0) 0 else (now * 100 / max).coerceIn(0, 100)

// The sound of the device, changed with Left and Right of the remote while a channel fills the screen.
// Six looks, chosen in the receiver menu → ڕووکارەکان · Skins (pref vol_style, RxExtras.kt):
// «کەپسوول» (sample V2f, the first): a glass capsule on the left filling with yellow from below, the number in it;
// «شریت» (sample N3): a receiver bar at the bottom, a yellow speaker, rising pieces and a big number;
// V3 «ڕیسیڤەری کلاسیک», V4 «ئەڵقە», V5 «ستوونی لای ڕاست» and V6 «مینی لە سەرەوە» (samples of 20 Dec, VolLook).
// A device whose sound cannot be changed here always gets the bar, with a word to use the TV's own remote.
// It goes away by itself two seconds after the last press.
class VolumeBar(private val a: Activity) {
    private val dp = a.resources.displayMetrics.density
    private val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480
    private val audio = a.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val capsule = Capsule(dp)
    private val cap = View(a)
    private val bar = LinearLayout(a)
    private val barSpeaker = Speaker(Color.parseColor("#0A1A44"))
    private val pieces = Pieces()
    private val number = TextView(a)
    private val note = TextView(a)
    private val hint = TextView(a)
    private var cur: View = bar
    // The looks of 20 Dec, each a view drawn whole by VolLook.
    private val more = LinkedHashMap<String, View>()
    private val hide = Runnable { val v = cur; v.animate().alpha(0f).setDuration(250).withEndAction { v.visibility = View.GONE }.start() }

    private fun px(v: Float) = (v * dp).toInt()

    init {
        val root = a.findViewById<FrameLayout>(android.R.id.content)
        // The capsule.
        cap.background = capsule
        cap.visibility = View.GONE
        root.addView(cap, FrameLayout.LayoutParams(px(if (big) 64f else 50f), px(if (big) 380f else 260f),
            Gravity.START or Gravity.CENTER_VERTICAL).also { it.marginStart = px(if (big) 30f else 14f) })

        // The bar.
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.layoutDirection = View.LAYOUT_DIRECTION_RTL
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF2122860.toInt(), 0xF5081230.toInt())).also {
            it.cornerRadius = 14 * dp; it.setStroke(px(1f), 0x6678AAFF)
        }
        bar.setPadding(px(18f), px(12f), px(18f), px(12f))
        val ring = FrameLayout(a)
        ring.background = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(Color.parseColor("#FFD400")) }
        ring.addView(ImageView(a).also { it.setImageDrawable(barSpeaker) }, FrameLayout.LayoutParams(px(26f), px(26f), Gravity.CENTER))
        bar.addView(ring, LinearLayout.LayoutParams(px(46f), px(46f)))
        val mid = LinearLayout(a)
        mid.orientation = LinearLayout.VERTICAL
        val labels = LinearLayout(a)
        val name = word("دەنگ · VOLUME", 12f, 0xCCFFFFFF.toInt())
        hint.text = "◀ کەم · زیاد ▶"
        style(hint, 12f, 0xCCFFFFFF.toInt())
        labels.addView(name)
        labels.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        labels.addView(hint)
        mid.addView(labels, LinearLayout.LayoutParams(-1, -2))
        val ps = View(a)
        ps.background = pieces
        mid.addView(ps, LinearLayout.LayoutParams(-1, px(36f)).also { it.topMargin = px(6f) })
        // For a device whose own sound cannot be changed (its sound goes to the television at full).
        note.text = "دەنگ بە ڕیمۆتی تیڤییەکە بگۆڕە"
        style(note, 15f, Color.parseColor("#FFE066"))
        note.visibility = View.GONE
        mid.addView(note, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(4f) })
        bar.addView(mid, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(14f) })
        number.setTextColor(Color.parseColor("#FFD400"))
        number.setTextSize(TypedValue.COMPLEX_UNIT_SP, 38f)
        number.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        number.gravity = Gravity.CENTER
        bar.addView(number, LinearLayout.LayoutParams(px(72f), -2).also { it.marginStart = px(10f) })
        bar.visibility = View.GONE
        val w = minOf(px(560f), (a.resources.displayMetrics.widthPixels * .92f).toInt())
        root.addView(bar, FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).also { it.bottomMargin = px(if (big) 44f else 24f) })

        val k = if (big) 1f else 0.7f
        val ku = Skins.kurdish(a)
        for ((id, lp) in listOf(
            "v3" to FrameLayout.LayoutParams(minOf(px(600f * k), (a.resources.displayMetrics.widthPixels * .92f).toInt()), px(74f * k),
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).also { it.bottomMargin = px(40f * k) },
            "v4" to FrameLayout.LayoutParams(px(200f * k), px(200f * k), Gravity.END or Gravity.CENTER_VERTICAL).also { it.marginEnd = px(46f * k) },
            "v5" to FrameLayout.LayoutParams(px(54f * k), px(380f * k), Gravity.END or Gravity.CENTER_VERTICAL).also { it.marginEnd = px(22f * k) },
            "v6" to FrameLayout.LayoutParams(px(360f * k), px(50f * k), Gravity.TOP or Gravity.CENTER_HORIZONTAL).also { it.topMargin = px(30f * k) })) {
            val v = View(a)
            v.background = VolLook(id, dp * k, ku)
            v.visibility = View.GONE
            root.addView(v, lp)
            more[id] = v
        }
    }

    private fun style(t: TextView, sp: Float, col: Int) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); t.setTextColor(col); t.maxLines = 1; Fonts.fit(t)
    }
    private fun word(s: String, sp: Float, col: Int) = TextView(a).also { it.text = s; style(it, sp, col) }

    // One step up (1) or down (-1), then the sound's level shows.
    fun step(d: Int) {
        val stream = AudioManager.STREAM_MUSIC
        val fixed = audio.isVolumeFixed
        if (!fixed) {
            try {
                audio.adjustStreamVolume(stream, if (d > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
            } catch (_: Exception) {}
        }
        val p = if (fixed) 100 else volumePercent(audio.getStreamVolume(stream), audio.getStreamMaxVolume(stream))
        show(p, fixed)
    }

    private fun show(p: Int, fixed: Boolean) {
        val style = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("vol_style", "capsule") ?: "capsule"
        val drawn = if (fixed) null else more[style]
        val useBar = fixed || style == "bar"
        if (drawn != null) (drawn.background as VolLook).part = p
        if (useBar) {
            pieces.part = p / 100f
            barSpeaker.off = p == 0
            number.text = p.toString()
            number.setTextColor(Color.parseColor(if (p == 0) "#FF6FAE" else "#FFD400"))
            note.visibility = if (fixed) View.VISIBLE else View.GONE
            hint.visibility = if (fixed) View.GONE else View.VISIBLE
        } else if (drawn == null) {
            capsule.part = p / 100f
            capsule.shown = p
        }
        val v = drawn ?: if (useBar) bar else cap
        if (cur !== v) { cur.removeCallbacks(hide); cur.visibility = View.GONE }
        cur = v
        v.removeCallbacks(hide)
        v.animate().cancel()
        if (v.visibility != View.VISIBLE) {
            v.alpha = 0f
            v.visibility = View.VISIBLE
        }
        v.bringToFront()
        v.animate().alpha(1f).setDuration(150).start()
        v.postDelayed(hide, 2000)
    }

    fun hideNow() {
        for (v in listOf(cap, bar) + more.values) {
            v.removeCallbacks(hide)
            v.animate().cancel()
            v.visibility = View.GONE
        }
    }

    // The looks of 20 Dec, each drawn whole on its view ("dp" already made smaller on a phone):
    // v3 a dark band framed in yellow at the bottom (as the C1 skin), v4 a ring on the right, v5 a column of twenty
    // pieces on the right, v6 a small capsule of ten dots at the top. "part" is the sound in hundredths.
    private class VolLook(private val kind: String, private val dp: Float, private val ku: Typeface?) : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val yellow = Color.parseColor("#FFD400")
        private val pink = Color.parseColor("#FF6FAE")
        var part = 0
            set(v) { field = v.coerceIn(0, 100); invalidateSelf() }

        private fun speaker(c: Canvas, cx: Float, cy: Float, size: Float, col: Int) {
            val s = Speaker(col)
            s.off = part == 0
            s.setBounds((cx - size / 2).toInt(), (cy - size / 2).toInt(), (cx + size / 2).toInt(), (cy + size / 2).toInt())
            s.draw(c)
        }

        private fun words(c: Canvas, t: String, x: Float, y: Float, sp: Float, col: Int, bold: Boolean, align: Paint.Align) {
            p.shader = null
            p.style = Paint.Style.FILL
            p.textSize = sp * dp
            p.color = col
            p.textAlign = align
            p.typeface = if (Fonts.isKurdish(t) && ku != null) ku else Typeface.create(Typeface.SANS_SERIF, if (bold) Typeface.BOLD else Typeface.NORMAL)
            c.drawText(t, x, y + p.textSize * .35f, p)
        }

        private fun round(c: Canvas, r: RectF, rad: Float, col: Int) { p.shader = null; p.style = Paint.Style.FILL; p.color = col; c.drawRoundRect(r, rad, rad, p) }

        override fun draw(c: Canvas) {
            val b = RectF(bounds)
            val num = if (part == 0) pink else yellow
            when (kind) {
                "v3" -> {
                    round(c, b, 8 * dp, 0xEB0A0C10.toInt())
                    p.style = Paint.Style.STROKE; p.strokeWidth = 2 * dp; p.color = Color.parseColor("#E9C33A")
                    c.drawRoundRect(RectF(b.left + dp, b.top + dp, b.right - dp, b.bottom - dp), 8 * dp, 8 * dp, p)
                    speaker(c, b.left + 35 * dp, b.centerY(), 30 * dp, Color.parseColor("#F2C21C"))
                    val x0 = b.left + 66 * dp; val x1 = b.right - 90 * dp
                    words(c, "VOLUME", x0, b.centerY() - 12 * dp, 12f, 0xFFDDDDDD.toInt(), false, Paint.Align.LEFT)
                    words(c, "دەنگ", x1, b.centerY() - 12 * dp, 12f, 0xFFDDDDDD.toInt(), false, Paint.Align.RIGHT)
                    val t = RectF(x0, b.centerY() + 6 * dp, x1, b.centerY() + 14 * dp)
                    round(c, t, 4 * dp, 0xFF333C4A.toInt())
                    if (part > 0) {
                        val f = RectF(t.left, t.top, t.left + t.width() * part / 100f, t.bottom)
                        p.shader = LinearGradient(f.left, 0f, f.right, 0f, Color.parseColor("#27D0F0"), Color.parseColor("#3E6CF0"), Shader.TileMode.CLAMP)
                        c.drawRoundRect(f, 4 * dp, 4 * dp, p)
                        p.shader = null
                    }
                    words(c, part.toString(), b.right - 20 * dp, b.centerY(), 30f, num, true, Paint.Align.RIGHT)
                }
                "v4" -> {
                    p.style = Paint.Style.FILL
                    p.shader = android.graphics.RadialGradient(b.centerX(), b.centerY(), b.width() / 2, 0xF2122860.toInt(), 0xF5081230.toInt(), Shader.TileMode.CLAMP)
                    c.drawOval(b, p)
                    p.shader = null
                    p.style = Paint.Style.STROKE; p.strokeWidth = dp; p.color = 0x6678AAFF
                    c.drawOval(RectF(b.left + dp / 2, b.top + dp / 2, b.right - dp / 2, b.bottom - dp / 2), p)
                    val r = b.width() * .35f
                    val arc = RectF(b.centerX() - r, b.centerY() - r, b.centerX() + r, b.centerY() + r)
                    p.strokeWidth = 12 * dp; p.strokeCap = Paint.Cap.ROUND
                    p.color = 0x1FFFFFFF
                    c.drawArc(arc, 135f, 270f, false, p)
                    if (part > 0) { p.color = yellow; c.drawArc(arc, 135f, 270f * part / 100f, false, p) }
                    p.strokeCap = Paint.Cap.BUTT
                    speaker(c, b.centerX(), b.top + b.height() * .37f, 24 * dp, Color.WHITE)
                    words(c, part.toString(), b.centerX(), b.top + b.height() * .56f, 40f, num, true, Paint.Align.CENTER)
                    words(c, "دەنگ", b.centerX(), b.top + b.height() * .75f, 12f, 0xBFFFFFFF.toInt(), false, Paint.Align.CENTER)
                }
                "v5" -> {
                    p.style = Paint.Style.FILL
                    p.shader = LinearGradient(b.left, 0f, b.right, 0f, 0xE62A5BD7.toInt(), 0xE6173A9A.toInt(), Shader.TileMode.CLAMP)
                    c.drawRoundRect(b, 12 * dp, 12 * dp, p)
                    p.shader = null
                    round(c, RectF(b.left, b.top + 6 * dp, b.left + 3 * dp, b.bottom - 6 * dp), 1.5f * dp, yellow)
                    words(c, part.toString(), b.centerX(), b.top + 22 * dp, 18f, num, true, Paint.Align.CENTER)
                    val top = b.top + 42 * dp; val bottom = b.bottom - 44 * dp
                    val n = 20; val step = (bottom - top) / n; val lit = Math.round(part * n / 100f)
                    for (i in 0 until n) {
                        val y = bottom - (i + 1) * step
                        round(c, RectF(b.left + 12 * dp, y + 2 * dp, b.right - 12 * dp, y + step - 2 * dp), 3 * dp, if (i < lit) yellow else 0x26FFFFFF)
                    }
                    speaker(c, b.centerX(), b.bottom - 22 * dp, 22 * dp, Color.WHITE)
                }
                else -> {
                    round(c, b, b.height() / 2, 0xEB0A1A44.toInt())
                    p.style = Paint.Style.STROKE; p.strokeWidth = dp; p.color = 0x7378AAFF
                    c.drawRoundRect(RectF(b.left + dp / 2, b.top + dp / 2, b.right - dp / 2, b.bottom - dp / 2), b.height() / 2, b.height() / 2, p)
                    p.style = Paint.Style.FILL; p.color = yellow
                    val cx = b.left + 8 * dp + 18 * dp
                    c.drawCircle(cx, b.centerY(), 18 * dp, p)
                    speaker(c, cx, b.centerY(), 20 * dp, Color.parseColor("#0A1A44"))
                    val lit = Math.round(part * 10 / 100f)
                    for (i in 0 until 10) {
                        p.color = if (i < lit) yellow else 0x2EFFFFFF
                        c.drawCircle(b.left + 64 * dp + i * 24 * dp, b.centerY(), 7 * dp, p)
                    }
                    words(c, part.toString(), b.right - 18 * dp, b.centerY(), 20f, if (part == 0) pink else Color.WHITE, true, Paint.Align.RIGHT)
                }
            }
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    // Sample V2f: a glass capsule, a pale track in it filling from below in yellow, the speaker at the top of the
    // track and the number at the top of the yellow (in pink with a crossed speaker when the sound is off).
    private class Capsule(val dp: Float) : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val speaker = Speaker(Color.WHITE)
        var part = 0f
            set(v) { field = v.coerceIn(0f, 1f); invalidateSelf() }
        var shown = 0
            set(v) { field = v; speaker.off = v == 0; invalidateSelf() }

        override fun draw(c: Canvas) {
            val b = RectF(bounds)
            val r = b.width() / 2
            p.shader = LinearGradient(0f, b.top, 0f, b.bottom, 0x8C1E3C8C.toInt(), 0xBF081230.toInt(), Shader.TileMode.CLAMP)
            p.style = Paint.Style.FILL
            c.drawRoundRect(b, r, r, p)
            p.shader = null
            p.style = Paint.Style.STROKE
            p.strokeWidth = dp
            p.color = 0x2EFFFFFF
            c.drawRoundRect(RectF(b.left + dp / 2, b.top + dp / 2, b.right - dp / 2, b.bottom - dp / 2), r, r, p)
            p.style = Paint.Style.FILL
            val g = 8 * dp
            val t = RectF(b.left + g, b.top + g, b.right - g, b.bottom - g)
            val tr = t.width() / 2
            p.color = 0x14FFFFFF
            c.drawRoundRect(t, tr, tr, p)
            // The yellow, at least a round end high.
            val top = maxOf(t.top, t.bottom - maxOf(t.width(), t.height() * part))
            if (part > 0f) {
                val f = RectF(t.left, top, t.right, t.bottom)
                p.setShadowLayer(9 * dp, 0f, 0f, 0x80FFD400.toInt())
                p.shader = LinearGradient(0f, f.bottom, 0f, f.top, intArrayOf(Color.parseColor("#F5A800"), Color.parseColor("#FFD400"), Color.parseColor("#FFE97A")),
                    floatArrayOf(0f, .7f, 1f), Shader.TileMode.CLAMP)
                c.drawRoundRect(f, tr, tr, p)
                p.shader = null
                p.clearShadowLayer()
            }
            // The number, in the yellow when there is room, above it when not.
            p.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            p.textSize = 20 * dp * (t.width() / (48 * dp)).coerceIn(.75f, 1f)
            p.textAlign = Paint.Align.CENTER
            val inYellow = t.bottom - top > p.textSize * 2
            p.color = when { shown == 0 -> Color.parseColor("#FF6FAE"); inYellow -> Color.parseColor("#0A1A44"); else -> Color.parseColor("#FFD400") }
            val y = if (inYellow) top + 10 * dp + p.textSize * .8f else top - 8 * dp
            c.drawText(shown.toString(), t.centerX(), y, p)
            // The speaker at the top of the track.
            val s = (t.width() * .42f).toInt()
            val sx = t.centerX().toInt() - s / 2
            val sy = (t.top + 10 * dp).toInt()
            speaker.setBounds(sx, sy, sx + s, sy + s)
            speaker.draw(c)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    // Sample N3: twenty-four pieces rising from left to right, the lit ones yellow.
    private class Pieces : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        var part = 0f
            set(v) { field = v.coerceIn(0f, 1f); invalidateSelf() }

        override fun draw(c: Canvas) {
            val b = bounds
            val n = 24
            val gap = b.width() / (n * 7f)
            val w = (b.width() - gap * (n - 1)) / n
            val lit = Math.round(part * n)
            for (i in 0 until n) {
                val h = b.height() * (.28f + .72f * i / (n - 1))
                val x = b.left + i * (w + gap)
                p.color = if (i < lit) Color.parseColor("#FFD400") else 0x26FFFFFF
                c.drawRoundRect(RectF(x, b.bottom - h, x + w, b.bottom.toFloat()), w * .2f, w * .2f, p)
            }
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
  
