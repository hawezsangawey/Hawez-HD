package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.text.style.UnderlineSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// The words typed in the search input.
private fun words(typed: String) = typed.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

// A channel's name with every place where a word typed stands in it drawn yellow, bold and underlined.
fun marked(name: String, typed: String): CharSequence {
    val ws = words(typed)
    if (ws.isEmpty()) return name
    val s = SpannableString(name)
    for (w in ws) {
        var i = name.indexOf(w, ignoreCase = true)
        while (i >= 0) {
            val e = i + w.length
            s.setSpan(ForegroundColorSpan(Color.parseColor("#FFD400")), i, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(StyleSpan(android.graphics.Typeface.BOLD), i, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(UnderlineSpan(), i, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            i = name.indexOf(w, e, ignoreCase = true)
        }
    }
    return s
}

// Whether a channel is found by what was typed: its name holds the words typed, in any order and with any
// capital letters. "sport hd" finds "Sport 1 HD".
fun found(name: String, typed: String): Boolean = words(typed).all { name.contains(it, ignoreCase = true) }

// The slim search input of the channel list, between the four buttons and the list. "changed" is told what
// is typed, at each letter; "done" is called when the keyboard's search key is pressed; "voice", when given, is
// called from the 🎤 at its end (Voice.kt).
class SearchBar(private val a: Activity, before: View, private val changed: (String) -> Unit, private val done: () -> Unit, voice: (() -> Unit)? = null) {
    private val dp = a.resources.displayMetrics.density
    private val input = EditText(a)
    private val count = TextView(a)
    private val clear = TextView(a)
    private var quiet = false
    private val frame = GradientDrawable()

    // What is typed now, without spaces at its ends.
    val text: String get() = input.text.toString().trim()

    private fun px(v: Float) = (v * dp).toInt()

    init {
        val row = LinearLayout(a)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.layoutDirection = View.LAYOUT_DIRECTION_LTR
        frame.setColor(Color.parseColor("#99030A20"))
        frame.cornerRadius = 99 * dp
        lit(false)
        row.background = frame
        row.setPadding(px(12f), 0, px(10f), 0)

        val glass = ImageView(a)
        glass.setImageDrawable(Glass())
        row.addView(glass, LinearLayout.LayoutParams(px(16f), px(16f)))

        input.hint = a.getString(R.string.search_hint)
        input.setHintTextColor(Color.parseColor("#99FFFFFF"))
        input.setTextColor(Color.WHITE)
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        input.background = null
        input.setPadding(px(8f), 0, px(8f), 0)
        input.isSingleLine = true
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        input.imeOptions = EditorInfo.IME_ACTION_SEARCH or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        input.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        input.textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        Fonts.fit(input)
        row.addView(input, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))

        count.setTextColor(Color.parseColor("#FFE066"))
        count.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        count.visibility = View.GONE
        row.addView(count)

        clear.text = "✕"
        clear.setTextColor(Color.parseColor("#CCFFFFFF"))
        clear.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        clear.setPadding(px(10f), px(4f), px(4f), px(4f))
        clear.isFocusable = true
        clear.isClickable = true
        clear.visibility = View.GONE
        clear.setOnClickListener { clear(true); input.requestFocus() }
        row.addView(clear)

        if (voice != null) {
            val mic = TextView(a)
            mic.text = "🎤"
            mic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            mic.setPadding(px(10f), px(4f), px(4f), px(4f))
            mic.isFocusable = true
            mic.isClickable = true
            mic.setOnFocusChangeListener { v, has -> v.alpha = if (has) 1f else 0.75f; lit(has) }
            mic.alpha = 0.75f
            mic.setOnClickListener { voice() }
            row.addView(mic)
        }

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, n: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, n: Int) {}
            override fun afterTextChanged(s: Editable?) {
                Fonts.fit(input)
                clear.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
                if (!quiet) changed(text)
            }
        })
        input.setOnFocusChangeListener { _, has -> lit(has) }
        input.setOnEditorActionListener { _, _, _ ->
            hideKeyboard()
            done()
            true
        }
        // On a TV in the blue look, OK opens the receiver's keyboard (RxKeyboard.kt).
        RxKeyboard.attach(a, input) { done() }

        // In the list's card, right above the list.
        val card = before.parent as ViewGroup
        val at = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(34f))
        at.topMargin = px(8f)
        card.addView(row, card.indexOfChild(before), at)
    }

    // The frame shines while the input has the focus.
    private fun lit(on: Boolean) {
        frame.setStroke(px(1.5f), Color.parseColor(if (on) "#FFD400" else "#B3FFD400"))
    }

    // How many channels were found ("5 ئەنجام"); nothing while nothing is typed.
    fun count(n: Int) {
        count.text = if (n < 0) "" else a.getString(R.string.search_count, n)
        count.visibility = if (n < 0) View.GONE else View.VISIBLE
        Fonts.fit(count)
    }

    // Empties the input. "tell": whether the list is told, as when a letter is typed.
    fun clear(tell: Boolean) {
        quiet = !tell
        input.setText("")
        quiet = false
        count(-1)
    }

    fun hideKeyboard() {
        (a.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(input.windowToken, 0)
    }

    // The magnifying glass, in yellow.
    private inner class Glass : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun draw(canvas: Canvas) {
            val b = bounds
            val u = b.width() / 24f
            paint.color = Color.parseColor("#FFD400")
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.6f * u
            paint.strokeCap = Paint.Cap.ROUND
            canvas.drawCircle(b.left + 10.5f * u, b.top + 10.5f * u, 6.5f * u, paint)
            canvas.drawLine(b.left + 15.5f * u, b.top + 15.5f * u, b.left + 20.5f * u, b.top + 20.5f * u, paint)
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
