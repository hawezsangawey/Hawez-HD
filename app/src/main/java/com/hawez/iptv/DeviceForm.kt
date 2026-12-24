package com.hawez.iptv

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout

// What the device is, for its look: a phone (PhoneLook.kt), a tablet (TabletLook.kt), a car's screen (CarLook.kt) or a
// television. On one that is not a television it is asked once, when the app is first opened; «جۆری ئامێر» in Settings →
// ڕووکار changes it on any screen that is touched (some car screens say of themselves that they are televisions).
// Kept in "kurdtv" as "form"; empty: a phone by its narrow screen, else the usual screen. Which devices may use the
// app is not decided here: that is the server's, by Access.kind.
object DeviceForm {
    val names = listOf("" to "خۆکار", "phone" to "مۆبایل", "tablet" to "تابلێت", "car" to "ئۆتۆمبێل")

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    fun picked(c: Context) = prefs(c).getString("form", "") ?: ""

    fun of(c: Context): String = picked(c).ifEmpty {
        if (Access.kind(c) == "mobile" && c.resources.configuration.smallestScreenWidthDp in 1..599) "phone" else "tv"
    }

    fun put(a: MainActivity, form: String) {
        val p = prefs(a)
        val old = of(a)
        val e = p.edit().putString("form", form).putBoolean("form_asked", true)
        // On the road the line comes and goes: more is kept ahead, unless something was chosen.
        if (form == "car" && !p.contains("buffer")) e.putString("buffer", "high")
        e.commit()
        if (of(a) != old) {
            a.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            a.recreate()
        }
    }

    // Once, on a phone, a tablet or a car's screen.
    fun ask(a: MainActivity) {
        if (Access.kind(a) != "mobile" || picked(a).isNotEmpty() || prefs(a).getBoolean("form_asked", false) || !Setup.done(a)) return
        val w = RxWin(a, "ئەم ئامێرە چییە؟", "Hawez HD", .8f, emptyList())
        val narrow = a.resources.displayMetrics.let { it.widthPixels < it.heightPixels }
        val row = LinearLayout(a)
        row.orientation = if (narrow) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        val says = mapOf("phone" to "شاشەی ستوونی", "tablet" to "لیست و ڤیدیۆ پێکەوە", "car" to "بۆ سەرنشین یان کاتی وەستان")
        for ((i, one) in names.drop(1).withIndex()) {
            val c = LinearLayout(a)
            c.orientation = LinearLayout.VERTICAL
            c.gravity = Gravity.CENTER
            c.setPadding(w.px(8f), w.px(12f), w.px(8f), w.px(12f))
            c.addView(Pic(a, one.first), LinearLayout.LayoutParams(w.px(70f), w.px(52f)))
            val n = w.word(one.second, 19f, Color.WHITE, true)
            val s = w.word(says.getValue(one.first), 12f, 0xFFB9C7EA.toInt())
            c.addView(n, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = w.px(8f) })
            c.addView(s, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = w.px(3f) })
            w.focusable(c, listOf(n, s), 14f)
            c.setOnClickListener { w.d.dismiss(); put(a, one.first) }
            row.addView(c, if (narrow) LinearLayout.LayoutParams(-1, -2).also { if (i > 0) it.topMargin = w.px(8f) }
                else LinearLayout.LayoutParams(0, -2, 1f).also { if (i > 0) it.marginStart = w.px(12f) })
        }
        w.body.addView(row)
        w.body.addView(w.word("دواتر لە ڕێکخستن ← ڕووکار دەگۆڕدرێت", 12f, 0xFF8FA3CF.toInt()).also { it.gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).also { it.topMargin = w.px(10f) })
        // Closed with no answer: as found, and not asked again.
        w.d.setOnDismissListener { prefs(a).edit().putBoolean("form_asked", true).apply() }
        w.show(row.getChildAt(0))
    }

    // A small drawing of each.
    private class Pic(c: Context, private val kind: String) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).also { it.strokeCap = Paint.Cap.ROUND; it.strokeJoin = Paint.Join.ROUND }
        override fun onDraw(c: android.graphics.Canvas) {
            val s = minOf(width / 70f, height / 52f)
            c.save(); c.scale(s, s)
            p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = RxWin.YELLOW
            when (kind) {
                "phone" -> { c.drawRoundRect(RectF(23f, 3f, 47f, 49f), 5f, 5f, p); c.drawLine(32f, 43f, 38f, 43f, p) }
                "tablet" -> { c.drawRoundRect(RectF(4f, 5f, 66f, 47f), 5f, 5f, p); c.drawLine(25f, 5f, 25f, 47f, p); c.drawLine(25f, 32f, 66f, 32f, p) }
                else -> {
                    c.drawPath(Path().also { it.moveTo(6f, 40f); it.lineTo(6f, 27f); it.lineTo(16f, 24f); it.lineTo(23f, 11f); it.lineTo(47f, 11f)
                        it.lineTo(54f, 24f); it.lineTo(64f, 27f); it.lineTo(64f, 40f); it.close() }, p)
                    c.drawLine(16f, 24f, 54f, 24f, p)
                    p.style = Paint.Style.FILL
                    c.drawCircle(18f, 41f, 6f, p); c.drawCircle(52f, 41f, 6f, p)
                }
            }
            c.restore()
        }
    }
}
