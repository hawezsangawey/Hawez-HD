package com.hawez.iptv

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

// The two things of the car's screen (CarLook.kt): the speedometer (sample B) and the dhikr card over it.

// A round dial: how fast, in kilometres an hour, on an arc of 270° up to 180, blue to pink; "–" when it is not known.
// "light": without the soft movement between two speeds, for old screens.
class Gauge(c: Context, private val light: Boolean) : View(c) {
    private val d = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private var to = -1
    private var at = 0f
    private var shade: SweepGradient? = null

    fun set(kmh: Int) { if (kmh != to) { to = kmh; if (light) at = maxOf(0, kmh).toFloat(); invalidate() } }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { shade = null }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val r = w / 2
        p.shader = null
        p.style = Paint.Style.FILL
        p.color = 0xCC060E26.toInt()
        c.drawCircle(r, r, r - d, p)
        p.style = Paint.Style.STROKE
        p.strokeWidth = d
        p.color = 0x40FFFFFF
        c.drawCircle(r, r, r - d, p)
        val k = 9 * d
        box.set(k + 7 * d, k + 7 * d, w - k - 7 * d, w - k - 7 * d)
        p.strokeWidth = k
        p.strokeCap = Paint.Cap.ROUND
        p.color = 0x33FFFFFF
        c.drawArc(box, 135f, 270f, false, p)
        val goal = maxOf(0, to).toFloat()
        if (at != goal) {
            at += (goal - at) * 0.25f
            if (Math.abs(goal - at) < 0.5f) at = goal else postInvalidateDelayed(40)
        }
        if (at > 0) {
            val s = shade ?: SweepGradient(r, r, intArrayOf(0xFFFF2E93.toInt(), 0xFF19D3FF.toInt(), 0xFF19D3FF.toInt(), 0xFFFF2E93.toInt()), floatArrayOf(0f, 0.3f, 0.45f, 1f)).also { shade = it }
            p.shader = s
            c.drawArc(box, 135f, 270f * minOf(1f, at / 180f), false, p)
            p.shader = null
        }
        p.style = Paint.Style.FILL
        p.color = Color.WHITE
        p.textAlign = Paint.Align.CENTER
        p.typeface = Typeface.DEFAULT_BOLD
        p.textSize = w * 0.3f
        c.drawText(if (to < 0) "–" else to.toString(), r, r + w * 0.08f, p)
        p.typeface = Typeface.DEFAULT
        p.textSize = w * 0.1f
        p.color = 0xCCFFFFFF.toInt()
        c.drawText("km/h", r, r + w * 0.23f, p)
    }
}

// The dhikr, black and gold, another every twelve seconds, with small dots under it for which one it is.
class ZikrCard(c: Context, private val light: Boolean) : LinearLayout(c) {
    private val all = listOf("أَسْتَغْفِرُ اللهَ وَأَتُوبُ إِلَيْهِ", "سُبْحَانَ اللهِ وَبِحَمْدِهِ", "سُبْحَانَ اللهِ الْعَظِيمِ", "لَا إِلٰهَ إِلَّا اللهُ",
        "الْحَمْدُ لِلهِ رَبِّ الْعَالَمِينَ", "اللهُ أَكْبَرُ", "لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللهِ")
    private val d = resources.displayMetrics.density
    private val words = TextView(c)
    private val dots = TextView(c)
    private var i = 0
    private var n = 0

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
        background = ShoulderLook.round(0xE60B0A05.toInt(), 16 * d, ShoulderLook.GOLD_HI, (1.5f * d).toInt())
        val t = TextView(c)
        t.text = "زیکر"
        t.setTextColor(ShoulderLook.GOLD)
        t.textSize = 12f
        t.gravity = Gravity.CENTER
        Fonts.fit(t)
        addView(t)
        words.setTextColor(ShoulderLook.GOLD_HI)
        words.textSize = 17f
        words.gravity = Gravity.CENTER
        words.typeface = ShoulderLook.arabic(c)
        words.setLines(2)
        addView(words, LayoutParams(-1, -2))
        dots.textSize = 8f
        dots.gravity = Gravity.CENTER
        dots.setTextColor(ShoulderLook.GOLD_LO)
        addView(dots)
        put()
    }

    private fun put() {
        words.text = all[i]
        dots.text = all.indices.joinToString(" ") { if (it == i) "●" else "○" }
    }

    // Called every second.
    fun tick() {
        if (visibility != View.VISIBLE || ++n < 12) return
        n = 0
        i = (i + 1) % all.size
        if (light) { put(); return }
        words.animate().alpha(0f).setDuration(300).withEndAction { put(); words.animate().alpha(1f).setDuration(300).start() }.start()
    }
}
