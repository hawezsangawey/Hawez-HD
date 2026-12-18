package com.hawez.iptv

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.speech.RecognizerIntent
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

// «گەڕان» of Hawez VOD (VodActivity.kt), sample N9: a box to write in, with the receiver's keyboard on a TV of the
// blue look (RxKeyboard.kt), and «دەنگ», which asks the device's own speech window for the name. A film answers
// when its name or its words hold what was written, or sound near enough to what was said (voiceScore, Voice.kt).
object VodSearch {
    const val HEAR = 7411
    var last = ""

    fun find(all: List<VodItem>, heard: List<String>): List<VodItem> {
        val h = heard.map { it.trim() }.filter { it.isNotEmpty() }
        if (h.isEmpty()) return emptyList()
        return all.map { x ->
            x to h.maxOf { s -> if (x.title.contains(s, true) || (s.length > 2 && x.desc.contains(s, true))) 1.0 else voiceScore(x.title, s) }
        }.filter { it.second >= 0.55 }.sortedByDescending { it.second }.map { it.first }
    }

    private fun speech() = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-IQ")
        .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
        .putExtra(RecognizerIntent.EXTRA_PROMPT, "ناوی فیلم یان زنجیرەکە بڵێ")

    fun canHear(a: Activity) = try { a.packageManager.queryIntentActivities(speech(), 0).isNotEmpty() } catch (_: Exception) { false }

    // The answer comes to the activity's onActivityResult, with HEAR.
    @Suppress("DEPRECATION")
    fun listen(a: Activity) { try { a.startActivityForResult(speech(), HEAR) } catch (_: Exception) {} }

    fun heard(data: Intent?): List<String> = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS) ?: emptyList()

    // The row at the top: the box and «دەنگ». "write" is called with what the box says, each time it changes.
    fun bar(a: Activity, write: (String) -> Unit): Pair<View, EditText> {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        fun round(c: Int, sw: Int = 0, sc: Int = 0) = GradientDrawable().also { g -> g.setColor(c); g.cornerRadius = 14 * dp; if (sw > 0) g.setStroke(sw, sc) }
        val row = LinearLayout(a)
        row.gravity = Gravity.CENTER_VERTICAL
        row.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val box = EditText(a)
        box.setSingleLine()
        box.inputType = InputType.TYPE_CLASS_TEXT
        box.setText(last)
        box.hint = "ناوی فیلم یان زنجیرە…"
        box.setTextColor(Color.WHITE)
        box.setHintTextColor(0xFF6F82B8.toInt())
        box.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        box.setPadding(px(16f), px(10f), px(16f), px(10f))
        box.background = round(0x14FFFFFF, px(1f), 0x4D78AAFF)
        box.setOnFocusChangeListener { v, has -> v.background = if (has) round(0x22FFFFFF, px(2f), 0xFFFFD400.toInt()) else round(0x14FFFFFF, px(1f), 0x4D78AAFF) }
        Fonts.fit(box)
        box.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a1: Int, a2: Int, a3: Int) {}
            override fun onTextChanged(s: CharSequence?, a1: Int, a2: Int, a3: Int) {}
            override fun afterTextChanged(e: Editable?) { last = e?.toString() ?: ""; write(last) }
        })
        RxKeyboard.attach(a, box) { write(box.text.toString()) }
        row.addView(box, LinearLayout.LayoutParams(0, px(52f), 1f))
        if (canHear(a)) {
            val mic = TextView(a)
            mic.text = "دەنگ"
            mic.setTextColor(0xFF0A1A44.toInt())
            mic.typeface = Typeface.DEFAULT_BOLD
            mic.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            mic.gravity = Gravity.CENTER
            mic.isFocusable = true
            mic.setCompoundDrawablesRelativeWithIntrinsicBounds(GradientDrawable().also { g -> g.shape = GradientDrawable.OVAL; g.setColor(0xFFE5484D.toInt()); g.setSize(px(12f), px(12f)) }, null, null, null)
            mic.compoundDrawablePadding = px(8f)
            mic.setPadding(px(18f), 0, px(18f), 0)
            mic.background = round(0xFFFFD400.toInt())
            mic.setOnFocusChangeListener { v, has -> v.background = if (has) round(0xFFFFD400.toInt(), px(3f), Color.WHITE) else round(0xFFFFD400.toInt()) }
            mic.setOnClickListener { listen(a) }
            Fonts.fit(mic)
            row.addView(mic, LinearLayout.LayoutParams(-2, px(52f)).also { m -> m.marginStart = px(10f) })
        }
        return row to box
    }
}
