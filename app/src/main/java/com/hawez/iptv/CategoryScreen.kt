package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

// The Category window (red button), in the manner of a satellite receiver's satellite list:
// numbered rows with the count of channels in each, the category in use marked and in view,
// and ◀ ▶ on the remote to move a page at a time. "mode" is the word shown beside the title (TV or radio).
class CategoryScreen(
    private val a: Activity,
    private val names: List<String>,
    private val counts: List<Int>,
    private val current: Int,
    private val mode: String,
    private val onPick: (Int) -> Unit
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
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        // Kurdish writing takes the app's own font.
        Fonts.fit(t)
        return t
    }

    fun show() {
        val width = minOf(a.resources.displayMetrics.widthPixels - px(32), px(480))
        val dialog = Dialog(a)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val card = LinearLayout(a)
        card.orientation = LinearLayout.VERTICAL
        card.layoutDirection = View.LAYOUT_DIRECTION_LTR
        card.setPadding(px(16), px(12), px(16), px(14))
        // In the colours of the look chosen in Settings (Looks.kt).
        val back = GradientDrawable(GradientDrawable.Orientation.TL_BR, Looks.now(a).screen)
        back.cornerRadius = 26 * dp
        back.setStroke(px(2), Looks.now(a).panelEdge)
        card.background = back

        // The title line: the red button's dot and name, then TV or radio, then how many categories there are.
        val head = LinearLayout(a)
        head.orientation = LinearLayout.HORIZONTAL
        head.setGravity(Gravity.CENTER_VERTICAL)
        head.setPadding(px(6), 0, px(6), 0)
        head.addView(text("●", 14f, "#FF4D4D"), LinearLayout.LayoutParams(wrap, wrap))
        val titleAt = LinearLayout.LayoutParams(0, wrap, 1f)
        titleAt.marginStart = px(8)
        head.addView(text(a.getString(R.string.packages), 20f, "#FFFFFF", true), titleAt)
        val kind = text(mode, 13f, "#FFE066", true)
        kind.setBackgroundResource(R.drawable.badge)
        kind.setPadding(px(10), px(1), px(10), px(1))
        head.addView(kind, LinearLayout.LayoutParams(wrap, wrap))
        val totalAt = LinearLayout.LayoutParams(wrap, wrap)
        totalAt.marginStart = px(10)
        head.addView(text(names.size.toString(), 15f, "#CCFFFFFF"), totalAt)
        card.addView(head, LinearLayout.LayoutParams(fill, wrap))

        val line = View(a)
        line.setBackgroundColor(Color.parseColor("#40FFFFFF"))
        val lineAt = LinearLayout.LayoutParams(fill, px(1))
        lineAt.topMargin = px(8)
        lineAt.bottomMargin = px(6)
        card.addView(line, lineAt)

        val list = LinearLayout(a)
        list.orientation = LinearLayout.VERTICAL
        var marked: View? = null
        for (i in names.indices) {
            val r = row(i) { dialog.dismiss(); onPick(i) }
            if (i == current) marked = r
            val at = LinearLayout.LayoutParams(fill, wrap)
            at.topMargin = px(2)
            at.bottomMargin = px(2)
            list.addView(r, at)
        }
        val scroll = ScrollView(a)
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(list, ViewGroup.LayoutParams(fill, wrap))
        // The list takes the height that is left, so a long list scrolls inside the window.
        card.addView(scroll, LinearLayout.LayoutParams(fill, 0, 1f))

        // A little room above and below, so the window does not touch the edges of a low screen.
        val frame = FrameLayout(a)
        frame.setPadding(0, px(10), 0, px(10))
        frame.addView(card, ViewGroup.LayoutParams(fill, wrap))
        dialog.setContentView(frame)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        // ◀ ▶ (and the channel keys) move a page; the red button closes the window it opened.
        dialog.setOnKeyListener { _, key, e ->
            if (e.action != KeyEvent.ACTION_DOWN) false
            else when (key) {
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_CHANNEL_DOWN -> { scroll.pageScroll(View.FOCUS_DOWN); true }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_CHANNEL_UP -> { scroll.pageScroll(View.FOCUS_UP); true }
                KeyEvent.KEYCODE_PROG_RED -> { dialog.dismiss(); true }
                else -> false
            }
        }

        dialog.show()
        dialog.window?.setLayout(width, wrap)
        // Opens on the category in use: in focus for the remote, and in the middle of the window.
        val now = marked
        if (now != null) {
            now.requestFocus()
            scroll.post { scroll.scrollTo(0, maxOf(0, now.top - (scroll.height - now.height) / 2)) }
        }
    }

    // One category: its number, a pointer when it is the one in use, its name and its count of channels.
    private fun row(i: Int, onClick: () -> Unit): LinearLayout {
        val inUse = i == current
        val r = LinearLayout(a)
        r.orientation = LinearLayout.HORIZONTAL
        r.setGravity(Gravity.CENTER_VERTICAL)
        r.background = Looks.row(a)
        r.isFocusable = true
        r.isClickable = true
        r.minimumHeight = px(42)
        r.setPadding(px(12), px(4), px(12), px(4))

        val num = text(String.format(Locale.US, "%02d", i + 1), 15f, "#99FFFFFF")
        num.typeface = Typeface.MONOSPACE
        r.addView(num, LinearLayout.LayoutParams(px(36), wrap))
        val pointer = text(if (inUse) "▶" else "", 12f, "#FFE066")
        pointer.setTextColor(Looks.now(a).accent)
        r.addView(pointer, LinearLayout.LayoutParams(px(18), wrap))
        val name = text(names[i], 17f, "#FFFFFF", inUse)
        if (inUse) name.setTextColor(Looks.now(a).accent)
        name.maxLines = 1
        name.ellipsize = TextUtils.TruncateAt.END
        r.addView(name, LinearLayout.LayoutParams(0, wrap, 1f))
        val count = text(counts.getOrElse(i) { 0 }.toString(), 13f, "#FFFFFF")
        count.setBackgroundResource(R.drawable.badge)
        count.setPadding(px(8), px(1), px(8), px(1))
        val countAt = LinearLayout.LayoutParams(wrap, wrap)
        countAt.marginStart = px(8)
        r.addView(count, countAt)

        r.setOnClickListener { onClick() }
        return r
    }
}
