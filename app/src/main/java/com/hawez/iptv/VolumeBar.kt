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
// Two looks, chosen in Settings → ڕووکار (pref vol_style):
// «کەپسوول» (sample V2f, the first): a glass capsule on the left filling with yellow from below, the number in it;
// «شریت» (sample N3): a receiver bar at the bottom, a yellow speaker, rising pieces and a big number.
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
        val useBar = fixed || a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("vol_style", "capsule") == "bar"
        if (useBar) {
            pieces.part = p / 100f
            barSpeaker.off = p == 0
            number.text = p.toString()
            number.setTextColor(Color.parseColor(if (p == 0) "#FF6FAE" else "#FFD400"))
            note.visibility = if (fixed) View.VISIBLE else View.GONE
            hint.visibility = if (fixed) View.GONE else View.VISIBLE
        } else {
            capsule.part = p / 100f
            capsule.level = p
        }
        val v = if (useBar) bar else cap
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
        for (v in listOf(cap, bar)) {
            v.removeCallbacks(hide)
            v.animate().cancel()
            v.visibility = View.GONE
        }
    }

    // Sample V2f: a glass capsule, a pale track in it filling from below in yellow, the speaker at the top of the
    // track and the number at the top of the yellow (in pink with a crossed speaker when the sound is off).
    private class Capsule(val dp: Float) : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val speaker = Speaker(Color.WHITE)
        var part = 0f
            set(v) { field = v.coerceIn(0f, 1f); invalidateSelf() }
        var level = 0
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
            p.color = when { level == 0 -> Color.parseColor("#FF6FAE"); inYellow -> Color.parseColor("#0A1A44"); else -> Color.parseColor("#FFD400") }
            val y = if (inYellow) top + 10 * dp + p.textSize * .8f else top - 8 * dp
            c.drawText(level.toString(), t.centerX(), y, p)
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
    }

    // A speaker with sound waves; crossed out in pink when the sound is off.
    private class Speaker(val color: Int) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var off = false
            set(v) {
                field = v
                invalidateSelf()
            }

        override fun draw(canvas: Canvas) {
            val b = bounds
            val u = b.width() / 24f
            canvas.save()
            canvas.translate(b.left.toFloat(), b.top.toFloat())
            canvas.scale(u, u)
            paint.color = if (off) Color.parseColor("#FF6FAE") else color
            paint.style = Paint.Style.FILL
            val p = Path()
            p.moveTo(3f, 9f); p.lineTo(7f, 9f); p.lineTo(12f, 5f); p.lineTo(12f, 19f); p.lineTo(7f, 15f); p.lineTo(3f, 15f); p.close()
            canvas.drawPath(p, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.strokeCap = Paint.Cap.ROUND
            if (off) {
                canvas.drawLine(16f, 9f, 22f, 15f, paint)
                canvas.drawLine(22f, 9f, 16f, 15f, paint)
            } else {
                canvas.drawArc(RectF(10f, 8f, 18f, 16f), -50f, 100f, false, paint)
                canvas.drawArc(RectF(8f, 4f, 22f, 20f), -50f, 100f, false, paint)
            }
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
