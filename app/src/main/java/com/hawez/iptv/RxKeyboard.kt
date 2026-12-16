package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

// The receiver's own keyboard, for a TV in the blue look (Looks.kt): a grid of letters in the navy window,
// moved over with the arrows and typed with OK, as on a satellite receiver. Kurdish, English and numbers; the
// remote's number keys type numbers at once. Each letter goes into the input as it is typed, so a search
// finds channels while typing. A phone, or another look, keeps the device's own keyboard.
object RxKeyboard {
    private val kurdish = listOf(
        "ئ", "ا", "ب", "پ", "ت", "ج", "چ", "ح", "خ", "د",
        "ر", "ڕ", "ز", "ژ", "س", "ش", "ع", "غ", "ف", "ڤ",
        "ق", "ک", "گ", "ل", "ڵ", "م", "ن", "ھ", "ە", "و",
        "ۆ", "ی", "ێ", "ء", "ة", "ك", "ي", "ه", "-", ".")
    private val english = ("abcdefghijklmnopqrstuvwxyz").map { it.toString() } + listOf("-", ".", "+", "&", "'", "/", "(", ")", "_", ":")
    private val numbers = (1..9).map { it.toString() } + listOf("0", "-", ".", "+", "/", ":", "#", "@", "!", "?", "*")

    // Whether the receiver keyboard is the one to use here.
    fun wanted(a: Activity) = Looks.now(a).key == "blue" &&
        !a.packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)

    // Puts the receiver keyboard on an input: OK on it opens the keyboard in place of the device's.
    // "done" is called when «OK / گەڕان» is pressed on the keyboard.
    fun attach(a: Activity, input: EditText, done: () -> Unit) {
        last = java.lang.ref.WeakReference(input)
        input.setOnKeyListener { _, code, e ->
            val ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
            val rx = wanted(a)
            input.showSoftInputOnFocus = !rx
            if (!ok || !rx) return@setOnKeyListener false
            if (e.action == KeyEvent.ACTION_UP) show(a, input, done)
            true
        }
        input.showSoftInputOnFocus = !wanted(a)
    }

    // The box written in last: words typed on the phone remote go into it (PhoneRemote.kt).
    var last: java.lang.ref.WeakReference<EditText>? = null

    fun show(a: Activity, input: EditText, done: () -> Unit) {
        last = java.lang.ref.WeakReference(input)
        input.showSoftInputOnFocus = false
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val yellow = Color.parseColor("#FFD400")
        val ink = Color.parseColor("#0A1A44")

        fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
            it.text = s
            it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            it.setTextColor(col)
            it.gravity = Gravity.CENTER
            if (bold) it.typeface = Typeface.DEFAULT_BOLD
            Fonts.fit(it)
        }

        fun round(col: Int, r: Float, edge: Int = 0) = GradientDrawable().also {
            it.setColor(col); it.cornerRadius = r * dp; if (edge != 0) it.setStroke(px(1f), edge)
        }

        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val win = LinearLayout(a)
        win.orientation = LinearLayout.VERTICAL
        win.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF70E1E48.toInt(), 0xFA060E26.toInt())).also {
            it.cornerRadius = 16 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        win.clipToOutline = true

        // The title bar, the yellow line, and the words typed so far.
        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        head.layoutDirection = View.LAYOUT_DIRECTION_RTL
        head.setPadding(px(18f), 0, px(18f), 0)
        head.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        head.addView(word("⌨ تەختەکلیل", 17f, bold = true))
        head.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        val mode = word("", 13f, 0xD9FFFFFF.toInt())
        head.addView(mode)
        win.addView(head, LinearLayout.LayoutParams(-1, px(42f)))
        win.addView(View(a).also { it.setBackgroundColor(yellow) }, LinearLayout.LayoutParams(-1, px(2f)))
        val shown = word("", 22f, Color.WHITE, true)
        shown.textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        shown.background = round(0x59000000, 10f, yellow)
        shown.setPadding(px(14f), px(6f), px(14f), px(6f))
        win.addView(shown, LinearLayout.LayoutParams(-1, px(48f)).also { it.setMargins(px(16f), px(12f), px(16f), px(6f)) })

        val grid = LinearLayout(a)
        grid.orientation = LinearLayout.VERTICAL
        grid.setPadding(px(16f), 0, px(16f), px(8f))
        win.addView(grid, LinearLayout.LayoutParams(-1, -2))

        fun refresh() {
            shown.text = input.text.toString().ifEmpty { " " }
            Fonts.fit(shown)
        }
        fun type(s: String) {
            input.text.append(s)
            input.setSelection(input.text.length)
            refresh()
        }
        fun back() {
            val t = input.text
            if (t.isNotEmpty()) t.delete(t.length - 1, t.length)
            refresh()
        }

        // A key: yellow with dark letters while the remote is on it.
        fun key(label: String, sp: Float, go: () -> Unit) = word(label, sp, Color.WHITE, true).also { k ->
            val s = StateListDrawable()
            s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(yellow, Color.parseColor("#F5B800"))).also { it.cornerRadius = 8 * dp; it.setStroke(px(2f), Color.WHITE) })
            s.addState(intArrayOf(), round(0x14FFFFFF, 8f, 0x4078AAFF))
            k.background = s
            k.isFocusable = true
            k.isClickable = true
            k.setOnFocusChangeListener { _, has -> k.setTextColor(if (has) ink else Color.WHITE) }
            k.setOnClickListener { go() }
        }

        var set = if (input.text.any { it in 'a'..'z' || it in 'A'..'Z' }) 1 else 0
        val sets = listOf(kurdish to "کوردی", english to "ABC", numbers to "123")
        val names = listOf("ABC", "123", "کوردی")

        fun build(focusAt: Int) {
            grid.removeAllViews()
            val (letters, name) = sets[set]
            mode.text = name
            grid.layoutDirection = if (set == 0) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            val keys = ArrayList<View>()
            for (r in letters.indices step 10) {
                val row = LinearLayout(a)
                for ((i, l) in letters.subList(r, minOf(r + 10, letters.size)).withIndex()) {
                    val k = key(l, 18f) { type(l) }
                    keys.add(k)
                    row.addView(k, LinearLayout.LayoutParams(0, px(40f), 1f).also { if (i > 0) it.marginStart = px(5f) })
                }
                grid.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(5f) })
            }
            // The last row: the next set of letters, space, delete, clear, and OK.
            val last = LinearLayout(a)
            last.layoutDirection = View.LAYOUT_DIRECTION_LTR
            val bottom = listOf(
                Triple(names[set], 1.3f) { set = (set + 1) % sets.size; build(0) },
                Triple("␣ بۆشایی", 2.4f) { type(" ") },
                Triple("⌫", 1.1f) { back() },
                Triple("✕ سڕینەوە", 1.5f) { input.setText(""); refresh() },
                Triple("✓ OK", 1.5f) { d.dismiss(); done() })
            for ((i, b) in bottom.withIndex()) {
                val k = key(b.first, 15f, b.third)
                if (i == bottom.size - 1) k.setTextColor(yellow)
                keys.add(k)
                last.addView(k, LinearLayout.LayoutParams(0, px(42f), b.second).also { if (i > 0) it.marginStart = px(5f) })
            }
            grid.addView(last, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(8f) })
            keys.getOrNull(focusAt)?.requestFocus()
        }
        build(0)

        val foot = word("🔴 ⌫     🟢 بۆشایی     🟡 زمان     0-9 ژمارە     BACK داخستن", 12f, Color.parseColor("#8FA3CF"))
        foot.setPadding(0, px(7f), 0, px(7f))
        foot.setBackgroundColor(0x59000000)
        win.addView(foot, LinearLayout.LayoutParams(-1, -2))

        // The colour keys and the number keys of the remote.
        d.setOnKeyListener { _, code, e ->
            if (e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (code) {
                KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_DEL -> { back(); true }
                KeyEvent.KEYCODE_PROG_GREEN -> { type(" "); true }
                KeyEvent.KEYCODE_PROG_YELLOW -> { set = (set + 1) % sets.size; build(0); true }
                in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> { type((code - KeyEvent.KEYCODE_0).toString()); true }
                else -> false
            }
        }

        refresh()
        d.setContentView(win)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        d.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN)
        d.show()
        val w = minOf((a.resources.displayMetrics.widthPixels * .62f).toInt(), px(720f))
        d.window?.setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT)
        d.window?.setGravity(Gravity.BOTTOM)
        d.window?.attributes = d.window?.attributes?.also { it.y = px(12f) }
    }
}
