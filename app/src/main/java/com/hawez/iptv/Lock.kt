package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

// The parental lock: a code of four digits (the PIN) and the categories it closes. A channel of a closed
// category plays only after the PIN is given; once given, everything stays open until the app is closed.
object Lock {
    private var open = false

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)

    fun pin(c: Context): String = prefs(c).getString("pin", "") ?: ""

    fun closed(c: Context): Set<String> = prefs(c).getStringSet("locked", emptySet()) ?: emptySet()

    fun setClosed(c: Context, groups: Set<String>) = prefs(c).edit().putStringSet("locked", HashSet(groups)).apply()

    fun setPin(c: Context, pin: String) {
        prefs(c).edit().putString("pin", pin).apply()
        if (pin.isEmpty()) setClosed(c, emptySet())
    }

    // Channels closed one by one, from Edit mode (Editor.kt): their stream addresses.
    fun chans(c: Context): Set<String> = prefs(c).getStringSet("locked_ch", emptySet()) ?: emptySet()

    fun setChans(c: Context, urls: Set<String>) = prefs(c).edit().putStringSet("locked_ch", HashSet(urls)).apply()

    // Whether a channel of this category may play now.
    fun lets(c: Context, group: String): Boolean = open || pin(c).isEmpty() || group !in closed(c)

    // Whether this channel may play now: its category open, and the channel itself not closed.
    fun lets(c: Context, ch: Channel): Boolean = lets(c, ch.group) && (open || pin(c).isEmpty() || ch.url !in chans(c))

    // True when the channel may play now. Otherwise asks for the PIN, and plays it ("then") once it is given.
    fun pass(a: Activity, ch: Channel, then: () -> Unit): Boolean {
        if (lets(a, ch)) return true
        ask(a, if (lets(a, ch.group)) "ئەم کەناڵە داخراوە، PIN بنووسە" else "ئەم پۆلە داخراوە، PIN بنووسە") { typed ->
            val ok = typed == pin(a)
            if (ok) {
                open = true
                then()
            }
            ok
        }
        return false
    }

    // The PIN was given in Settings: the lock stays open too.
    fun opened() {
        open = true
    }

    // A small window asking for four digits. "check" says whether they are right; while they are not, the
    // window says so and stays.
    fun ask(a: Activity, title: String, check: (String) -> Boolean) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Int) = (v * dp).toInt()
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val card = LinearLayout(a)
        card.orientation = LinearLayout.VERTICAL
        card.gravity = Gravity.CENTER_HORIZONTAL
        card.setPadding(px(24), px(20), px(24), px(20))
        val bg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#963C96"), Color.parseColor("#1C3E96"), Color.parseColor("#0E64A0"))
        )
        bg.cornerRadius = 24 * dp
        bg.setStroke(px(2), Color.parseColor("#66FFFFFF"))
        card.background = bg

        val head = TextView(a)
        head.text = title
        head.setTextColor(Color.parseColor("#FFE066"))
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
        head.typeface = Typeface.DEFAULT_BOLD
        head.gravity = Gravity.CENTER
        Fonts.fit(head)
        card.addView(head)

        val field = EditText(a)
        field.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        field.filters = arrayOf(InputFilter.LengthFilter(4))
        field.setTextColor(Color.WHITE)
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
        field.letterSpacing = 0.6f
        field.gravity = Gravity.CENTER
        field.imeOptions = EditorInfo.IME_ACTION_DONE
        val box = GradientDrawable()
        box.setColor(Color.parseColor("#66030A20"))
        box.cornerRadius = 14 * dp
        box.setStroke(px(2), Color.parseColor("#FFD400"))
        field.background = box
        card.addView(field, LinearLayout.LayoutParams(px(220), px(64)).also { it.topMargin = px(14) })

        val note = TextView(a)
        note.setTextColor(Color.parseColor("#FF8FB8"))
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        note.visibility = View.GONE
        card.addView(note, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(8) })

        fun tryIt() {
            val typed = field.text.toString()
            if (typed.length != 4) return
            if (check(typed)) {
                d.dismiss()
            } else {
                field.setText("")
                note.text = "PINـەکە هەڵەیە"
                Fonts.fit(note)
                note.visibility = View.VISIBLE
            }
        }
        field.setOnEditorActionListener { _, _, _ -> tryIt(); true }
        field.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, n: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, n: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) { if (s?.length == 4) tryIt() }
        })

        d.setContentView(card)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.show()
        field.requestFocus()
        d.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
    }
}
