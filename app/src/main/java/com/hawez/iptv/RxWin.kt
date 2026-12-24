package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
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
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// A window of the receiver's menu (as in ReceiverMenu.kt and RxExtras.kt), for the parts that came later: navy, a blue
// title bar over a yellow line, a body that scrolls, and at the bottom the colour keys with what each does.
// "side": it stands at the right of the screen and the picture behind it is not darkened.
class RxWin(val a: Activity, title: String, small: String, wide: Float, foot: List<Pair<Int, String>>, side: Boolean = false) {
    companion object {
        const val YELLOW = 0xFFFFD400.toInt()
        const val INK = 0xFF0A1A44.toInt()
        const val RED = 0xFFE5484D.toInt()
        const val GREEN = 0xFF2EB872.toInt()
        const val BLUE = 0xFF2F7BF5.toInt()
        // Not a colour: only words.
        const val NONE = 0
    }

    private val dp = a.resources.displayMetrics.density
    val d = Dialog(a)
    val body = LinearLayout(a)
    // The colour keys at the bottom, for a finger too.
    var press: (Int) -> Unit = {}

    fun px(v: Float) = (v * dp + 0.5f).toInt()

    fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(col)
        it.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(it)
    }

    fun box(col: Int, r: Float, edge: Int = 0) = GradientDrawable().also {
        it.setColor(col); it.cornerRadius = r * dp; if (edge != 0) it.setStroke(px(1f), edge)
    }

    // A line of the body: words side by side.
    fun line() = LinearLayout(a).also { it.gravity = Gravity.CENTER_VERTICAL }

    // Makes "v" something the remote stops on: yellow with dark words while on it.
    fun focusable(v: View, words: List<TextView>, r: Float = 10f, on: Boolean = false) {
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(YELLOW, 0xFFF5B800.toInt())).also { it.cornerRadius = r * dp; it.setStroke(px(2f), Color.WHITE) })
        s.addState(intArrayOf(), if (on) box(0x33FFD400, r, YELLOW) else box(0x12FFFFFF, r, 0x4078AAFF))
        v.background = s
        v.isFocusable = true
        v.isClickable = true
        val cols = words.map { it.currentTextColor }
        v.setOnFocusChangeListener { _, has -> words.forEachIndexed { i, t -> t.setTextColor(if (has) INK else cols[i]) } }
    }

    init {
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val win = LinearLayout(a)
        win.orientation = LinearLayout.VERTICAL
        win.layoutDirection = View.LAYOUT_DIRECTION_RTL
        win.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF70E1E48.toInt(), 0xFA060E26.toInt())).also {
            it.cornerRadius = 16 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        win.clipToOutline = true
        val head = line()
        head.setPadding(px(18f), 0, px(18f), 0)
        head.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF2A5BD7.toInt(), 0xFF173A9A.toInt()))
        head.addView(word(title, 17f, bold = true), LinearLayout.LayoutParams(0, -2, 1f))
        head.addView(word(small, 13f, 0xD9FFFFFF.toInt()).also { it.textDirection = View.TEXT_DIRECTION_LTR })
        win.addView(head, LinearLayout.LayoutParams(-1, px(44f)))
        win.addView(View(a).also { it.setBackgroundColor(YELLOW) }, LinearLayout.LayoutParams(-1, px(2f)))
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(px(16f), px(12f), px(16f), px(12f))
        val scroll = ScrollView(a)
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(body)
        val dm = a.resources.displayMetrics
        val most = dm.heightPixels - px(132f)
        win.addView(scroll, LinearLayout.LayoutParams(-1, -2))
        scroll.viewTreeObserver.addOnGlobalLayoutListener {
            if (scroll.height > most) scroll.layoutParams = scroll.layoutParams.also { it.height = most }
        }
        if (foot.isNotEmpty()) {
            val f = line()
            f.setPadding(px(16f), 0, px(16f), 0)
            f.setBackgroundColor(0x59000000)
            for ((c, s) in foot) {
                val k = line()
                if (c != NONE) k.addView(View(a).also { it.background = box(c, 4f) }, LinearLayout.LayoutParams(px(20f), px(13f)))
                k.addView(word(s, 13f, if (c == NONE) 0xFF8FA3CF.toInt() else Color.WHITE), LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(6f) })
                if (c != NONE) k.setOnClickListener { press(c) }
                k.isFocusable = false
                f.addView(k, LinearLayout.LayoutParams(-2, -1).also { it.marginEnd = px(16f) })
            }
            win.addView(f, LinearLayout.LayoutParams(-1, px(36f)))
        }
        val outer = FrameLayout(a)
        val w = minOf((dm.widthPixels * (if (dm.widthPixels < dm.heightPixels) .94f else wide)).toInt(), px(780f))
        outer.addView(win, FrameLayout.LayoutParams(w, -2, if (side) Gravity.RIGHT or Gravity.CENTER_VERTICAL else Gravity.CENTER)
            .also { if (side) it.rightMargin = px(26f) })
        // A finger beside the window closes it.
        outer.setOnClickListener { d.dismiss() }
        win.isClickable = true
        d.setContentView(outer)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setDimAmount(if (side) 0f else 0.45f)
    }

    fun show(first: View? = null) {
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        first?.post { first.requestFocus() }
    }
}
