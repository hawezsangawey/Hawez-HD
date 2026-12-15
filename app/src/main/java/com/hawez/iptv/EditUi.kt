package com.hawez.iptv

import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.InputFilter
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

// What Edit mode shows, in the look of a satellite receiver (Editor.kt does the work): a small window beside
// the channel list telling the mode and its keys, the window of what can be done to one channel (OK on it),
// and the window asking for a number. The keys are drawn as the four colours, or as 1–4 for a remote
// without them (Setup.kt): 1 blue, 2 red, 3 green, 4 yellow.
class EditUi(private val a: MainActivity, private val ed: Editor) {
    private val dp = a.resources.displayMetrics.density
    private fun px(v: Float) = (v * dp).toInt()
    private val yellow = Color.parseColor("#FFD400")
    private val ink = Color.parseColor("#0A1A44")
    private var side: LinearLayout? = null
    private var body: LinearLayout? = null

    private fun text(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(col)
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(it)
    }

    private fun round(col: Int, r: Float, edge: Int = 0) = GradientDrawable().also {
        it.setColor(col); it.cornerRadius = r * dp; if (edge != 0) it.setStroke(px(1f), edge)
    }

    // A navy window with a blue title bar and a yellow line under it; "body" is filled by the caller.
    private fun window(title: String, small: String): Pair<LinearLayout, LinearLayout> {
        val w = LinearLayout(a)
        w.orientation = LinearLayout.VERTICAL
        w.layoutDirection = View.LAYOUT_DIRECTION_RTL
        w.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF70E1E48.toInt(), 0xFA060E26.toInt())).also {
            it.cornerRadius = 16 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        w.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(px(14f), 0, px(14f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(text(title, 16f))
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(text(small, 12f, 0xD9FFFFFF.toInt()).also { it.textDirection = View.TEXT_DIRECTION_LTR })
        w.addView(bar, LinearLayout.LayoutParams(-1, px(42f)))
        w.addView(View(a).also { it.setBackgroundColor(yellow) }, LinearLayout.LayoutParams(-1, px(2f)))
        val b = LinearLayout(a)
        b.orientation = LinearLayout.VERTICAL
        b.setPadding(px(14f), px(10f), px(14f), px(10f))
        w.addView(b, LinearLayout.LayoutParams(-1, -2))
        return w to b
    }

    // One key of the remote and what it does: the colour, or its number for a remote without colours.
    private fun key(col: String, what: String): LinearLayout {
        val r = LinearLayout(a)
        r.gravity = Gravity.CENTER_VERTICAL
        val n = mapOf("blue" to "1", "red" to "2", "green" to "3", "yellow" to "4")
        val c = mapOf("blue" to "#2A6FDB", "red" to "#E33333", "green" to "#22BB22", "yellow" to "#FFD400")
        if (Setup.colorKeys(a)) r.addView(View(a).also { it.background = round(Color.parseColor(c.getValue(col)), 3f) }, LinearLayout.LayoutParams(px(14f), px(14f)))
        else r.addView(text(n.getValue(col), 12f, Color.WHITE, true).also {
            it.gravity = Gravity.CENTER
            it.background = GradientDrawable().also { g -> g.shape = GradientDrawable.OVAL; g.setColor(Color.parseColor("#2B2F3A")); g.setStroke(px(1f), 0x66FFFFFF) }
        }, LinearLayout.LayoutParams(px(20f), px(20f)))
        r.addView(text(what, 14f), LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(8f) })
        return r
    }

    // The small window beside the list: the mode, how many are chosen, and the keys.
    fun banner() {
        if (!a.editMode) { side?.visibility = View.GONE; return }
        if (side == null) {
            val (w, b) = window("✏ دەستکاری کەناڵەکان", "Edit")
            val lp = FrameLayout.LayoutParams(px(250f), -2)
            lp.gravity = Gravity.LEFT or Gravity.TOP
            lp.topMargin = px(24f)
            a.findViewById<ViewGroup>(android.R.id.content).addView(w, lp)
            side = w
            body = b
        }
        val w = side ?: return
        val b = body ?: return
        w.visibility = View.VISIBLE
        b.removeAllViews()
        val (line, col) = when (ed.mode) {
            Editor.Mode.MOVE -> "⇅ MOVE MODE" to "#19D3FF"
            Editor.Mode.MULTI -> "☑ ${a.selected.size} کەناڵ هەڵبژێردراوە" to "#22BB22"
            else -> "OK لەسەر کەناڵێک = هەڵبژاردنەکان" to "#FFD400"
        }
        val head = text(line, 14f, Color.WHITE, true)
        head.setPadding(px(10f), px(6f), px(10f), px(6f))
        head.background = round(Color.parseColor(col) and 0x00FFFFFF or 0x26000000, 10f, Color.parseColor(col))
        b.addView(head, LinearLayout.LayoutParams(-1, -2))
        val keys = when (ed.mode) {
            Editor.Mode.MOVE -> listOf("" to "▲ ▼ جوڵاندن", "" to "OK دانان", "" to "BACK پاشگەزبوونەوە", "red" to "یەک هەنگاو سەرەوە", "green" to "یەک هەنگاو خوارەوە")
            Editor.Mode.MULTI -> listOf("" to "OK = ✓ / لابردنی ✓", "red" to "شاردنەوە", "green" to "دڵخواز", "yellow" to "جوڵاندن", "blue" to "قوفڵ", "" to "BACK گەڕانەوە")
            else -> listOf("yellow" to "تەواو (دەرچوون لە دەستکاری)", "" to "BACK دەرچوون")
        }
        for ((c, t) in keys) b.addView(if (c.isEmpty()) text(t, 14f) else key(c, t), LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(7f) })
        val list = a.findViewById<View>(R.id.panel)
        list.post {
            val at = IntArray(2)
            list.getLocationInWindow(at)
            val lp = w.layoutParams as FrameLayout.LayoutParams
            lp.leftMargin = at[0] + list.width + px(12f)
            w.layoutParams = lp
        }
    }

    // A full-screen see-through window holding one receiver window in the middle.
    private fun dialog(w: View, width: Float): Dialog {
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val outer = FrameLayout(a)
        outer.setBackgroundColor(0x66000008)
        outer.addView(w, FrameLayout.LayoutParams(px(width), -2, Gravity.CENTER))
        d.setContentView(outer)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        return d
    }

    private fun row(icon: String, name: String, en: String, go: () -> Unit): LinearLayout {
        val r = LinearLayout(a)
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(px(14f), 0, px(14f), 0)
        val n = text(name, 16f)
        val e = text(en, 11f, 0xBFFFFFFF.toInt())
        e.typeface = Typeface.SANS_SERIF
        r.addView(text(icon, 17f).also { it.gravity = Gravity.CENTER }, LinearLayout.LayoutParams(px(26f), -2))
        r.addView(n, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(10f) })
        r.addView(e)
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(yellow, Color.parseColor("#F5B800"))).also { it.cornerRadius = 12 * dp })
        s.addState(intArrayOf(), round(0x0DFFFFFF, 12f))
        r.background = s
        r.isFocusable = true
        r.isClickable = true
        r.setOnFocusChangeListener { _, has -> n.setTextColor(if (has) ink else Color.WHITE); e.setTextColor(if (has) ink else 0xBFFFFFFF.toInt()) }
        r.setOnClickListener { go() }
        return r
    }

    // OK on a channel: what can be done to it (sample 37).
    fun menu(c: Channel, num: Int) {
        val (w, b) = window("⚙ ${String.format(java.util.Locale.US, "%03d", num)} ${c.name}", "Edit")
        lateinit var d: Dialog
        fun act(f: () -> Unit): () -> Unit = { d.dismiss(); f() }
        val fav = c.url in Lists.favs(a)
        val opts = listOf(
            Triple("⇅", "جوڵاندن", "Move Mode") to act { ed.startMove(c) },
            Triple("⭐", if (fav) "لابردن لە دڵخوازەکان" else "زیادکردن بۆ دڵخوازەکان", "Favourites") to act { ed.one(c) { ed.fav() } },
            Triple("🔒", "قوفڵ بە PIN", "Parental Lock") to act { ed.one(c) { ed.lock() } },
            Triple("👁", if (c.url in ed.hidden()) "دەرخستنەوە" else "شاردنەوە", "Hide") to act { ed.one(c) { ed.hide() } },
            Triple("☑", "هەڵبژاردنی چەند کەناڵ", "Multi Select") to act { ed.startMulti(c) },
            Triple("#", "بردن بۆ ژمارە", "Move to Number") to act { ed.toNumber(c) },
            Triple("↺", "گەڕاندنەوەی ڕیزبەندی", "Reset Order") to act { ed.reset() })
        for ((t, go) in opts) b.addView(row(t.first, t.second, t.third, go), LinearLayout.LayoutParams(-1, px(40f)).also { it.topMargin = px(4f) })
        d = dialog(w, 400f)
        b.getChildAt(0)?.requestFocus()
    }

    // «بردن بۆ ژمارە»: the place to put the chosen channels at.
    fun number(max: Int, go: (Int) -> Unit) {
        val (w, b) = window("# بردن بۆ ژمارە", "1 – $max")
        b.gravity = Gravity.CENTER_HORIZONTAL
        b.addView(text("ژمارەی شوێنە نوێیەکە بنووسە", 15f).also { it.gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, -2))
        val f = EditText(a)
        f.inputType = InputType.TYPE_CLASS_NUMBER
        f.filters = arrayOf(InputFilter.LengthFilter(4))
        f.setTextColor(Color.WHITE)
        f.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
        f.gravity = Gravity.CENTER
        f.imeOptions = EditorInfo.IME_ACTION_DONE
        f.background = round(0x59000000, 12f, yellow)
        b.addView(f, LinearLayout.LayoutParams(px(180f), -2).also { it.topMargin = px(10f); it.gravity = Gravity.CENTER_HORIZONTAL })
        lateinit var d: Dialog
        fun ok() {
            val n = f.text.toString().toIntOrNull() ?: return
            if (n < 1) return
            d.dismiss()
            go(n - 1)
        }
        f.setOnEditorActionListener { _, _, _ -> ok(); true }
        b.addView(row("✓", "OK", "", { ok() }), LinearLayout.LayoutParams(px(180f), px(40f)).also { it.topMargin = px(10f); it.gravity = Gravity.CENTER_HORIZONTAL })
        d = dialog(w, 340f)
        f.requestFocus()
    }
}
