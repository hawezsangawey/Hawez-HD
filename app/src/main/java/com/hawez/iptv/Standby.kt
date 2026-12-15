package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Calendar
import java.util.Locale

// «Standby», as a satellite receiver sleeps: a black screen with a big clock, the day and date, the city chosen
// in the first setup (Setup.kt), and the app's mark small at the bottom. The clock moves each minute and the
// whole slides a little now and then, so nothing burns into the screen. Any key wakes it ("wake").
object Standby {
    private val DAYS = listOf("یەکشەممە", "دووشەممە", "سێشەممە", "چوارشەممە", "پێنجشەممە", "هەینی", "شەممە")
    private val MONTHS = listOf("کانوونی دووەم", "شوبات", "ئازار", "نیسان", "ئایار", "حوزەیران", "تەمموز", "ئاب", "ئەیلوول",
        "تشرینی یەکەم", "تشرینی دووەم", "کانوونی یەکەم")

    fun show(a: Activity, wake: () -> Unit): Dialog {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        fun text(s: String, sp: Float, col: Int) = TextView(a).also {
            it.text = s
            it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            it.setTextColor(col)
            it.gravity = Gravity.CENTER
            Fonts.fit(it)
        }
        val d = Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = FrameLayout(a)
        root.setBackgroundColor(Color.BLACK)
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        val clock = text("", 120f, Color.WHITE)
        clock.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        clock.textDirection = View.TEXT_DIRECTION_LTR
        clock.setShadowLayer(30 * dp, 0f, 0f, 0x7319D3FF)
        box.addView(clock)
        val date = text("", 22f, 0xCCFFFFFF.toInt())
        box.addView(date)
        val city = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("city", "") ?: ""
        if (city.isNotEmpty()) box.addView(text("📍 $city", 15f, 0x8CFFFFFF.toInt()), LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(14f) })
        root.addView(box, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))

        val foot = LinearLayout(a)
        foot.gravity = Gravity.CENTER_VERTICAL
        foot.alpha = .5f
        val mark = FrameLayout(a)
        mark.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#9B3FB5"), Color.parseColor("#3A3FB0"))).also { it.cornerRadius = 7 * dp }
        mark.addView(ImageView(a).also { it.setImageResource(R.drawable.logo_h) }, FrameLayout.LayoutParams(px(16f), px(15f), Gravity.CENTER))
        foot.addView(mark, LinearLayout.LayoutParams(px(26f), px(26f)))
        foot.addView(text("Standby · هەر دوگمەیەک دابگرە", 13f, Color.WHITE), LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(10f) })
        root.addView(foot, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).also { it.bottomMargin = px(26f) })

        var turn = 0
        val tick = object : Runnable {
            override fun run() {
                val c = Calendar.getInstance()
                clock.text = String.format(Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
                date.text = DAYS[c.get(Calendar.DAY_OF_WEEK) - 1] + " · " + kurdishDigits(c.get(Calendar.DAY_OF_MONTH).toString()) +
                    "ی " + MONTHS[c.get(Calendar.MONTH)] + " · " + kurdishDigits(c.get(Calendar.YEAR).toString())
                Fonts.fit(date)
                // A small move every ten minutes, so the screen keeps no mark of the clock.
                if (turn++ % 10 == 0) {
                    box.translationX = ((turn / 10) % 5 - 2) * 18 * dp
                    box.translationY = ((turn / 10) % 3 - 1) * 14 * dp
                }
                root.postDelayed(this, 60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
        d.setContentView(root)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        d.setOnKeyListener { _, _, e ->
            if (e.action == KeyEvent.ACTION_UP) d.dismiss()
            true
        }
        root.setOnClickListener { d.dismiss() }
        d.setOnDismissListener { root.removeCallbacks(tick); wake() }
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        tick.run()
        return d
    }
}
