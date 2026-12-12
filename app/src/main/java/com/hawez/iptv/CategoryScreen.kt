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
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

// The Category window (red button): a small card beside the channel list, level with the category's name,
// with a small pointer toward the list. Five categories are in sight; the one the remote stands on is big
// and yellow, the others fade the further they are from it. Each shows its count of channels. ◀ ▶ (and the
// channel keys) move a page; the red button closes it. The list and the picture stay in sight behind it.
// "mode" is the word shown beside the title (TV or radio).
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
    private val rows = ArrayList<LinearLayout>()
    private val rowH get() = px(40)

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

    private fun pill(c: Int, r: Float) = GradientDrawable().apply { setColor(c); cornerRadius = r * dp }

    fun show() {
        val dialog = Dialog(a)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val look = Looks.now(a)

        val card = LinearLayout(a)
        card.orientation = LinearLayout.VERTICAL
        card.layoutDirection = View.LAYOUT_DIRECTION_RTL
        card.setPadding(px(12), px(10), px(12), px(10))
        // In the colours of the look chosen in Settings (Looks.kt).
        val back = GradientDrawable(GradientDrawable.Orientation.TL_BR, look.screen)
        back.cornerRadius = 22 * dp
        back.setStroke(px(2), look.panelEdge)
        card.background = back

        // The title line: the red button's dot and name, TV or radio, and how many categories there are.
        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        head.addView(text("●", 12f, "#FF4D4D"))
        val title = text(a.getString(R.string.packages), 17f, "#FFFFFF", true)
        head.addView(title, LinearLayout.LayoutParams(0, wrap, 1f).also { it.marginStart = px(6) })
        val kind = text(mode, 12f, "#FFE066", true)
        kind.setBackgroundResource(R.drawable.badge)
        kind.setPadding(px(8), 0, px(8), 0)
        head.addView(kind)
        card.addView(head, LinearLayout.LayoutParams(fill, wrap))
        val line = View(a)
        line.setBackgroundColor(Color.parseColor("#33FFFFFF"))
        card.addView(line, LinearLayout.LayoutParams(fill, px(1)).also { it.topMargin = px(6); it.bottomMargin = px(4) })

        val list = LinearLayout(a)
        list.orientation = LinearLayout.VERTICAL
        val scroll = ScrollView(a)
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(list, ViewGroup.LayoutParams(fill, wrap))
        val foot = text("", 12f, "#B3FFFFFF")

        // The row the remote stands on: big and yellow; the others fade by their distance from it.
        fun paint(at: Int) {
            for ((i, r) in rows.withIndex()) {
                val on = i == at
                val d = kotlin.math.abs(i - at)
                r.background = if (on) pill(Color.parseColor("#FFE066"), 20f) else pill(Color.parseColor("#14FFFFFF"), 16f)
                r.alpha = when (d) { 0 -> 1f; 1 -> 0.8f; 2 -> 0.55f; else -> 0.4f }
                r.layoutParams = (r.layoutParams as LinearLayout.LayoutParams).also { it.height = if (on) px(48) else rowH }
                val name = r.getChildAt(1) as TextView
                name.setTextColor(if (on) Color.parseColor("#0A1A44") else if (i == current) look.accent else Color.WHITE)
                name.typeface = if (on || i == current) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                (r.getChildAt(0) as TextView).setTextColor(Color.parseColor(if (on) "#990A1A44" else "#99FFFFFF"))
            }
            foot.text = "▲▼        ${at + 1} / ${names.size}"
            val r = rows.getOrNull(at) ?: return
            scroll.post { scroll.smoothScrollTo(0, maxOf(0, r.top - (scroll.height - r.height) / 2)) }
        }

        for (i in names.indices) {
            val r = row(i)
            r.setOnClickListener { dialog.dismiss(); onPick(i) }
            r.setOnFocusChangeListener { _, has -> if (has) paint(i) }
            rows.add(r)
            list.addView(r, LinearLayout.LayoutParams(fill, rowH).also { it.topMargin = px(2); it.bottomMargin = px(2) })
        }
        // Five rows in sight; a longer list rolls inside the card.
        card.addView(scroll, LinearLayout.LayoutParams(fill, minOf(names.size, 5) * (rowH + px(4)) + px(8)))
        foot.gravity = Gravity.CENTER
        card.addView(foot, LinearLayout.LayoutParams(fill, wrap).also { it.topMargin = px(4) })

        // The small pointer toward the list, on the card's list side.
        val tip = text("◀", 18f, "#FFFFFF")
        tip.setTextColor(look.panelEdge)
        val frame = LinearLayout(a)
        frame.layoutDirection = View.LAYOUT_DIRECTION_LTR
        frame.gravity = Gravity.TOP
        frame.addView(tip, LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = px(14); it.marginEnd = -px(3) })
        frame.addView(card, LinearLayout.LayoutParams(px(290), wrap))
        dialog.setContentView(frame)

        dialog.setOnKeyListener { _, key, e ->
            if (e.action != KeyEvent.ACTION_DOWN) false
            else when (key) {
                KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_CHANNEL_DOWN -> { step(5); true }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_CHANNEL_UP -> { step(-5); true }
                KeyEvent.KEYCODE_PROG_RED -> { dialog.dismiss(); true }
                else -> false
            }
        }

        // Beside the channel list, level with the category's name; where there is no list, at the left.
        val w = dialog.window
        w?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        w?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        val panel = a.findViewById<View?>(R.id.panel)
        val at = IntArray(2)
        var x = px(24)
        var y = px(36)
        if (panel != null && panel.visibility == View.VISIBLE && panel.width > 0) {
            panel.getLocationOnScreen(at)
            x = at[0] + panel.width + px(4)
            y = at[1] + px(8)
        }
        w?.attributes = w?.attributes?.also { it.gravity = Gravity.TOP or Gravity.LEFT; it.x = x; it.y = y }
        dialog.show()
        w?.setLayout(wrap, wrap)

        // Opens on the category in use.
        val now = rows.getOrNull(current) ?: rows.firstOrNull()
        now?.requestFocus()
        paint(rows.indexOf(now).coerceAtLeast(0))
    }

    // A page up or down.
    private fun step(d: Int) {
        val at = rows.indexOfFirst { it.isFocused }
        if (at < 0) return
        rows.getOrNull((at + d).coerceIn(0, rows.size - 1))?.requestFocus()
    }

    // One category: its number, its name and its count of channels.
    private fun row(i: Int): LinearLayout {
        val r = LinearLayout(a)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.isFocusable = true
        r.isClickable = true
        r.setPadding(px(12), 0, px(12), 0)

        val num = text(String.format(Locale.US, "%d", i + 1), 12f, "#99FFFFFF")
        r.addView(num, LinearLayout.LayoutParams(px(24), wrap))
        val name = text(names[i], 15f, "#FFFFFF")
        name.maxLines = 1
        name.ellipsize = TextUtils.TruncateAt.END
        r.addView(name, LinearLayout.LayoutParams(0, wrap, 1f))
        val count = text(counts.getOrElse(i) { 0 }.toString(), 12f, "#FFFFFF", true)
        count.setBackgroundResource(R.drawable.badge)
        count.setPadding(px(8), 0, px(8), 0)
        r.addView(count, LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = px(6) })
        return r
    }
}
