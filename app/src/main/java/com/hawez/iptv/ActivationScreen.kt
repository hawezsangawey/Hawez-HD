package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// The first screen: it asks for the activation code. It fills the screen with the colours of the
// channel list, and comes back with the server's words when a code is refused.
// "current" is the code in use (empty the first time), "error" is what went wrong the last time (or empty),
// and "canClose" tells whether there is a list to go back to: without one, Back leaves the app.
class ActivationScreen(
    private val a: Activity,
    private val current: String,
    private val error: String,
    private val canClose: Boolean,
    private val onCode: (String) -> Unit
) {
    private val dp = a.resources.displayMetrics.density
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val fill = ViewGroup.LayoutParams.MATCH_PARENT

    private fun px(v: Int) = (v * dp).toInt()

    private fun text(s: String, sp: Float, color: String, bold: Boolean = false): TextView {
        val t = TextView(a)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(Color.parseColor(color))
        t.gravity = Gravity.CENTER
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        // Kurdish writing takes the app's own font.
        Fonts.fit(t)
        return t
    }

    // A soft light of one colour behind the card, as on the channel list.
    private fun glow(color: String, strength: Float): ImageView {
        val g = ImageView(a)
        g.setImageResource(R.drawable.glow)
        g.scaleType = ImageView.ScaleType.FIT_XY
        g.setColorFilter(Color.parseColor(color))
        g.alpha = strength
        return g
    }

    // A filled button; a white line goes round it while the remote's focus is on it.
    private fun button(label: String, fill: String, ink: String): TextView {
        val b = text(label, 17f, ink, true)
        val shape = { focused: Boolean ->
            val d = GradientDrawable()
            d.setColor(Color.parseColor(fill))
            d.cornerRadius = 18 * dp
            d.setStroke(px(if (focused) 3 else 1), Color.parseColor(if (focused) "#FFFFFF" else "#40FFFFFF"))
            d
        }
        val back = StateListDrawable()
        back.addState(intArrayOf(android.R.attr.state_focused), shape(true))
        back.addState(intArrayOf(android.R.attr.state_pressed), shape(true))
        back.addState(intArrayOf(), shape(false))
        b.background = back
        b.isFocusable = true
        b.isClickable = true
        b.minimumHeight = px(46)
        return b
    }

    fun show() {
        val dialog = Dialog(a)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val root = FrameLayout(a)
        root.setBackgroundResource(R.drawable.bg_screen)
        val pink = FrameLayout.LayoutParams(px(520), px(520), Gravity.TOP or Gravity.LEFT)
        pink.setMargins(-px(160), -px(160), 0, 0)
        root.addView(glow("#FF2E93", 0.55f), pink)
        val blue = FrameLayout.LayoutParams(px(520), px(520), Gravity.BOTTOM or Gravity.RIGHT)
        blue.setMargins(0, 0, -px(140), -px(200))
        root.addView(glow("#19D3FF", 0.5f), blue)

        val card = LinearLayout(a)
        card.orientation = LinearLayout.VERTICAL
        card.layoutDirection = View.LAYOUT_DIRECTION_RTL
        card.setBackgroundResource(R.drawable.glass_panel)
        card.setPadding(px(24), px(18), px(24), px(16))

        val brand = text(a.getString(R.string.watermark_text), 30f, "#FFFFFF")
        brand.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        brand.letterSpacing = 0.14f
        card.addView(brand, LinearLayout.LayoutParams(fill, wrap))
        val titleAt = LinearLayout.LayoutParams(fill, wrap)
        titleAt.topMargin = px(2)
        card.addView(text(a.getString(R.string.enter_code), 17f, "#CCFFFFFF"), titleAt)

        // The code: large, even letters, in capitals as the codes are written.
        val input = EditText(a)
        input.setText(current)
        input.hint = "XXXX-XXXX"
        input.setHintTextColor(Color.parseColor("#66FFFFFF"))
        input.setTextColor(Color.WHITE)
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        input.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        input.letterSpacing = 0.1f
        input.gravity = Gravity.CENTER
        input.textDirection = View.TEXT_DIRECTION_LTR
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or
            InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        input.imeOptions = EditorInfo.IME_ACTION_DONE
        input.setSingleLine()
        input.setSelectAllOnFocus(true)
        input.setBackgroundResource(R.drawable.glass_row)
        input.setPadding(px(12), 0, px(12), 0)
        val inputAt = LinearLayout.LayoutParams(fill, px(56))
        inputAt.topMargin = px(14)
        card.addView(input, inputAt)

        // What is wrong with the code, in red. Hidden while there is nothing to say.
        val problem = text(error, 15f, "#FF8080")
        problem.visibility = if (error.isEmpty()) View.GONE else View.VISIBLE
        val problemAt = LinearLayout.LayoutParams(fill, wrap)
        problemAt.topMargin = px(8)
        card.addView(problem, problemAt)

        val send = {
            val code = input.text.toString().trim()
            if (code.isEmpty()) {
                problem.text = a.getString(R.string.enter_code)
                problem.visibility = View.VISIBLE
            } else {
                dialog.dismiss()
                onCode(code)
            }
        }
        input.setOnEditorActionListener { _, action, _ ->
            if (action == EditorInfo.IME_ACTION_DONE) { send(); true } else false
        }

        val buttons = LinearLayout(a)
        buttons.orientation = LinearLayout.HORIZONTAL
        val go = button(a.getString(R.string.act_button), "#FFD400", "#101418")
        go.setOnClickListener { send() }
        buttons.addView(go, LinearLayout.LayoutParams(0, wrap, 1f))
        if (canClose) {
            val no = button(a.getString(R.string.cancel), "#26FFFFFF", "#FFFFFF")
            no.setOnClickListener { dialog.cancel() }
            val noAt = LinearLayout.LayoutParams(0, wrap, 1f)
            noAt.marginStart = px(10)
            buttons.addView(no, noAt)
        }
        val buttonsAt = LinearLayout.LayoutParams(fill, wrap)
        buttonsAt.topMargin = px(14)
        card.addView(buttons, buttonsAt)

        // The device's letters are the ones the admin page shows for a code in use.
        val version = try { a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
        val aboutAt = LinearLayout.LayoutParams(fill, wrap)
        aboutAt.topMargin = px(12)
        card.addView(text(a.getString(R.string.set_about, Access.deviceTag(a), version), 12f, "#99FFFFFF"), aboutAt)

        // The card sits in the middle; on a low screen (or above a keyboard) it can be scrolled.
        val middle = FrameLayout(a)
        middle.setPadding(px(16), px(16), px(16), px(16))
        val width = minOf(a.resources.displayMetrics.widthPixels - px(32), px(440))
        middle.addView(card, FrameLayout.LayoutParams(width, wrap, Gravity.CENTER))
        val scroll = ScrollView(a)
        scroll.isFillViewport = true
        scroll.addView(middle, ViewGroup.LayoutParams(fill, wrap))
        root.addView(scroll, FrameLayout.LayoutParams(fill, fill))

        dialog.setContentView(root)
        dialog.setCanceledOnTouchOutside(false)
        // With no list behind it there is nothing to go back to: Back leaves the app.
        dialog.setOnCancelListener { if (!canClose) a.finish() }
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        dialog.show()
        dialog.window?.setLayout(fill, fill)
        input.requestFocus()
    }
}
