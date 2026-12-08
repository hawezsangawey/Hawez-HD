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
// It shows as a slim line at the top of the picture (style V4): a speaker, the line and the number.
// It goes away by itself two seconds after the last press.
class VolumeBar(private val a: Activity) {
    private val dp = a.resources.displayMetrics.density
    private val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480
    private val audio = a.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val box = LinearLayout(a)
    private val speaker = Speaker()
    private val line = Line()
    private val number = TextView(a)
    private val note = TextView(a)
    private val hide = Runnable { box.animate().alpha(0f).setDuration(250).withEndAction { box.visibility = View.GONE }.start() }

    private fun px(v: Float) = (v * dp).toInt()

    init {
        box.orientation = LinearLayout.HORIZONTAL
        box.gravity = Gravity.CENTER_VERTICAL
        box.layoutDirection = View.LAYOUT_DIRECTION_LTR
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#CC060E26"))
        bg.cornerRadius = 99 * dp
        bg.setStroke(px(1f), Color.parseColor("#40FFFFFF"))
        box.background = bg
        box.setPadding(px(18f), px(10f), px(18f), px(10f))
        val icon = ImageView(a)
        icon.setImageDrawable(speaker)
        box.addView(icon, LinearLayout.LayoutParams(px(22f), px(22f)))
        val bar = View(a)
        bar.background = line
        box.addView(bar, LinearLayout.LayoutParams(px(if (big) 320f else 180f), px(8f)).also { it.marginStart = px(14f) })
        number.setTextColor(Color.WHITE)
        number.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        number.typeface = Typeface.DEFAULT_BOLD
        number.gravity = Gravity.END
        box.addView(number, LinearLayout.LayoutParams(px(40f), ViewGroup.LayoutParams.WRAP_CONTENT).also { it.marginStart = px(12f) })
        // For a device whose own sound cannot be changed (its sound goes to the television at full).
        note.setTextColor(Color.parseColor("#FFE066"))
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        note.text = "دەنگ بە ڕیمۆتی تیڤییەکە بگۆڕە"
        Fonts.fit(note)
        note.visibility = View.GONE
        box.addView(note, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.marginStart = px(12f) })
        box.visibility = View.GONE
        val root = a.findViewById<FrameLayout>(android.R.id.content)
        root.addView(box, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.CENTER_HORIZONTAL).also { it.topMargin = px(if (big) 26f else 16f) })
    }

    // One step up (1) or down (-1), then the line shows where the sound is.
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
        line.part = p / 100f
        speaker.off = p == 0
        number.text = p.toString()
        number.setTextColor(Color.parseColor(if (p == 0) "#FF6FAE" else "#FFFFFF"))
        note.visibility = if (fixed) View.VISIBLE else View.GONE
        box.removeCallbacks(hide)
        box.animate().cancel()
        if (box.visibility != View.VISIBLE) {
            box.alpha = 0f
            box.visibility = View.VISIBLE
        }
        box.bringToFront()
        box.animate().alpha(1f).setDuration(150).start()
        box.postDelayed(hide, 2000)
    }

    fun hideNow() {
        box.removeCallbacks(hide)
        box.animate().cancel()
        box.visibility = View.GONE
    }

    // The line: a pale track, filled from the left in cyan turning yellow.
    private class Line : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        var part = 0f
            set(v) {
                field = v.coerceIn(0f, 1f)
                invalidateSelf()
            }

        override fun draw(canvas: Canvas) {
            val b = bounds
            val r = b.height() / 2f
            paint.shader = null
            paint.color = Color.parseColor("#33FFFFFF")
            canvas.drawRoundRect(RectF(b), r, r, paint)
            if (part <= 0f) return
            val end = b.left + b.width() * part
            paint.shader = LinearGradient(b.left.toFloat(), 0f, b.right.toFloat(), 0f,
                Color.parseColor("#19D3FF"), Color.parseColor("#FFD400"), Shader.TileMode.CLAMP)
            canvas.drawRoundRect(RectF(b.left.toFloat(), b.top.toFloat(), maxOf(end, b.left + 2 * r), b.bottom.toFloat()), r, r, paint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    // A speaker with sound waves; crossed out in pink when the sound is off.
    private class Speaker : Drawable() {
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
            paint.color = Color.parseColor(if (off) "#FF6FAE" else "#FFFFFF")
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
