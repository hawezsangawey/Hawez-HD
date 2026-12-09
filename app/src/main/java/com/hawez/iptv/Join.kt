package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import java.io.IOException

// The first screen of a new app: "please wait, your code is being made". The app asks the server for a code of
// this device's own (Access.join); with it, the channels come straight away. "done" is told the code, or null
// with the words to show on the code screen when the server gives none or the user would rather type one.
class Join(private val a: Activity, private val done: (String?, String) -> Unit) {
    private val dp = a.resources.displayMetrics.density
    private val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480
    private val dialog = Dialog(a)
    private lateinit var title: TextView
    private lateinit var words: TextView
    private lateinit var wheel: ProgressBar
    private lateinit var buttons: LinearLayout
    private var over = false

    private fun px(v: Int) = (v * dp).toInt()

    private fun text(s: String, sp: Float, color: String, bold: Boolean = false): TextView {
        val t = TextView(a)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (big) sp else sp - 3)
        t.setTextColor(Color.parseColor(color))
        t.gravity = Gravity.CENTER
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(t)
        return t
    }

    private fun button(label: String, yellow: Boolean, onClick: () -> Unit): TextView {
        val b = text(label, 18f, if (yellow) "#0A1A44" else "#FFFFFF", true)
        fun shape(focused: Boolean): GradientDrawable {
            val d = GradientDrawable()
            d.setColor(Color.parseColor(if (yellow) "#FFD400" else "#26FFFFFF"))
            d.cornerRadius = 18 * dp
            d.setStroke(px(if (focused) 3 else 1), Color.parseColor(if (focused) "#FFFFFF" else "#40FFFFFF"))
            return d
        }
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), shape(true))
        s.addState(intArrayOf(), shape(false))
        b.background = s
        b.isFocusable = true
        b.isClickable = true
        b.minimumHeight = px(48)
        b.setOnClickListener { onClick() }
        return b
    }

    fun show() {
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = FrameLayout(a)
        root.setBackgroundResource(R.drawable.bg_screen)
        for ((color, g) in listOf(Pair("#FF2E93", Gravity.TOP or Gravity.LEFT), Pair("#19D3FF", Gravity.BOTTOM or Gravity.RIGHT))) {
            val glow = ImageView(a)
            glow.setImageResource(R.drawable.glow)
            glow.scaleType = ImageView.ScaleType.FIT_XY
            glow.setColorFilter(Color.parseColor(color))
            glow.alpha = 0.5f
            root.addView(glow, FrameLayout.LayoutParams(px(520), px(520), g).also { it.setMargins(-px(160), -px(160), -px(160), -px(180)) })
        }
        val card = LinearLayout(a)
        card.orientation = LinearLayout.VERTICAL
        card.gravity = Gravity.CENTER_HORIZONTAL
        card.layoutDirection = View.LAYOUT_DIRECTION_RTL
        card.setBackgroundResource(R.drawable.glass_panel)
        card.setPadding(px(28), px(24), px(28), px(22))
        val logo = ImageView(a)
        logo.setImageResource(R.drawable.logo_h)
        val high = if (big) 64 else 46
        card.addView(logo, LinearLayout.LayoutParams(px(high * 256 / 238), px(high)))
        title = text("بەخێربێیت بۆ Hawez HD", 26f, "#FFE066", true)
        card.addView(title, below(14))
        words = text("تکایە کەمێک چاوەڕێ بکە، کۆدەکەت دروست دەکرێت…", 19f, "#FFFFFF")
        card.addView(words, below(8))
        wheel = ProgressBar(a)
        wheel.isIndeterminate = true
        wheel.indeterminateTintList = ColorStateList.valueOf(Color.parseColor("#FFD400"))
        card.addView(wheel, LinearLayout.LayoutParams(px(44), px(44)).also { it.topMargin = px(16) })
        buttons = LinearLayout(a)
        buttons.visibility = View.GONE
        buttons.addView(button("دووبارە هەوڵ بدەوە", true) { ask() }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        buttons.addView(button("کۆدم هەیە", false) { finish(null, "") },
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also { it.marginStart = px(10) })
        card.addView(buttons, below(16))
        val width = minOf(a.resources.displayMetrics.widthPixels - px(32), px(if (big) 560 else 420))
        root.addView(card, FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        dialog.setContentView(root)
        dialog.setCancelable(false)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        ask()
    }

    private fun below(gap: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = px(gap) }

    private fun say(s: String) {
        words.text = s
        Fonts.fit(words)
    }

    // Asks the server. Without internet the screen says so and offers to try again, or to type a code.
    private fun ask() {
        buttons.visibility = View.GONE
        wheel.visibility = View.VISIBLE
        say("تکایە کەمێک چاوەڕێ بکە، کۆدەکەت دروست دەکرێت…")
        Thread {
            var code: String? = null
            var refused: String? = null
            try { code = Access.join(a) } catch (e: CodeException) { refused = e.message ?: "" } catch (e: IOException) {
                // A VPN or a capture app is there: its own notice says so (Guard.kt); the code screen stays.
                if (e.message == "guard") refused = ""
            } catch (_: Exception) {}
            a.runOnUiThread {
                if (over || a.isFinishing || a.isDestroyed) return@runOnUiThread
                when {
                    code != null -> {
                        wheel.visibility = View.GONE
                        title.text = "کۆدەکەت ئامادەیە ✓"
                        Fonts.fit(title)
                        say(code)
                        words.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                        words.setTextColor(Color.parseColor("#FFD400"))
                        words.postDelayed({ finish(code, "") }, 1500)
                    }
                    refused != null -> finish(null, refused)
                    else -> {
                        wheel.visibility = View.GONE
                        say("پەیوەندی بە ئینتەرنێتەوە نییە. ئینتەرنێت بپشکنە و دووبارە هەوڵ بدەوە.")
                        buttons.visibility = View.VISIBLE
                        buttons.getChildAt(0).requestFocus()
                    }
                }
            }
        }.start()
    }

    private fun finish(code: String?, words: String) {
        if (over) return
        over = true
        try { dialog.dismiss() } catch (_: Exception) {}
        done(code, words)
        // A new code made now: the welcome page, over the channels as they come (Gift.kt).
        val g = Access.gift
        if (code != null && g != null) { Access.gift = null; Gift(a, g.first, g.second).show() }
    }
}
