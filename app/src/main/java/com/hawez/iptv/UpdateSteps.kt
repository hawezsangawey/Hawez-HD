package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

// The notice of a newer version as «هەنگاوەکان» (Settings → Look → «پەڕەی نوێکردنەوەی ئەپ», "upd_look"; the
// other choice, "card", is the older glass card of UpdateNotice). Over the whole screen in deep blue: the Hawez
// mark, «نوێکردنەوەی Hawez HD» and the new version, then three steps in a row — download, install, done —
// joined by lines. The step being done is yellow, one done is green with a tick, one that went wrong is red.
// Under them, the line of how far the download is, the words under it, and the buttons. UpdateNotice makes
// those three and says which step it is at (at). In the blue look it all stands in a receiver's window.
class UpdateSteps(private val a: Activity, private val big: Boolean, private val version: Int) {
    companion object {
        fun chosen(c: Context) =
            c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("upd_look", "steps") == "steps"
    }

    private val dp = a.resources.displayMetrics.density
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val names = listOf("داگرتن", "دامەزراندن", "تەواو")
    private val pills = ArrayList<TextView>()
    private val lines = ArrayList<View>()

    private fun px(v: Int) = (v * dp).toInt()

    private fun text(s: String, sp: Float, color: String, bold: Boolean = false): TextView {
        val t = TextView(a)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(Color.parseColor(color))
        t.gravity = Gravity.CENTER
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(t)
        return t
    }

    private fun pill(fill: String, edge: String?): GradientDrawable {
        val d = GradientDrawable()
        d.setColor(Color.parseColor(fill))
        d.cornerRadius = 99 * dp
        if (edge != null) d.setStroke(px(1), Color.parseColor(edge))
        return d
    }

    private fun under(gap: Int, width: Int = wrap): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(width, wrap)
        p.topMargin = px(gap)
        p.gravity = Gravity.CENTER_HORIZONTAL
        return p
    }

    fun build(words: String, state: TextView, bar: ProgressBar, buttons: LinearLayout): View {
        val root = FrameLayout(a)
        root.setBackgroundColor(Color.parseColor("#0E1530"))
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_HORIZONTAL
        col.layoutDirection = View.LAYOUT_DIRECTION_RTL

        val logo = ImageView(a)
        logo.setImageResource(R.drawable.logo_h)
        val high = if (big) 52 else 38
        col.addView(logo, LinearLayout.LayoutParams(px(high * 256 / 238), px(high)))
        col.addView(text("نوێکردنەوەی Hawez HD", if (big) 28f else 21f, "#FFFFFF", true), under(12))
        col.addView(text("وەشانی 1.$version", if (big) 18f else 15f, "#FFD400", true), under(4))
        col.addView(text(words, if (big) 17f else 14f, "#AEB7D6"), under(6))

        // The three steps, from the right: each a capsule, with a line to the next.
        val row = LinearLayout(a)
        row.gravity = Gravity.CENTER_VERTICAL
        row.layoutDirection = View.LAYOUT_DIRECTION_RTL
        for (i in names.indices) {
            if (i > 0) {
                val l = View(a)
                lines.add(l)
                row.addView(l, LinearLayout.LayoutParams(px(if (big) 34 else 20), px(3)))
            }
            val p = text(names[i], if (big) 17f else 14f, "#8A96C0", true)
            p.setPadding(px(if (big) 18 else 12), px(6), px(if (big) 18 else 12), px(6))
            pills.add(p)
            row.addView(p, LinearLayout.LayoutParams(wrap, wrap))
        }
        col.addView(row, under(18))

        val wide = minOf(a.resources.displayMetrics.widthPixels - px(40), px(if (big) 520 else 320))
        col.addView(bar, under(18, wide))
        col.addView(state, under(8))
        col.addView(buttons, under(16, minOf(wide, px(if (big) 460 else 320))))
        at(-1)
        if (Looks.now(a).key == "blue") root.addView(receiver(root, col))
        else root.addView(col, FrameLayout.LayoutParams(wrap, wrap, Gravity.CENTER))
        return root
    }

    // The blue look (Looks.kt): the same steps inside a receiver's «Software Update» window: navy, a blue
    // title bar over a yellow line, and the keys at the bottom, over a darker screen.
    private fun receiver(root: FrameLayout, col: LinearLayout): View {
        root.setBackgroundColor(Color.parseColor("#F2040A1C"))
        val win = LinearLayout(a)
        win.orientation = LinearLayout.VERTICAL
        win.layoutDirection = View.LAYOUT_DIRECTION_RTL
        win.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#0E1E48"), Color.parseColor("#060E26"))).also {
            it.cornerRadius = 16 * dp; it.setStroke(px(1), Color.parseColor("#5978AAFF"))
        }
        win.clipToOutline = true
        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(px(18), 0, px(18), 0)
        head.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        head.addView(text("⬆ نوێکردنەوەی سیستەم", if (big) 18f else 16f, "#FFFFFF", true))
        head.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        head.addView(text("Software Update", 13f, "#D9FFFFFF").also { it.textDirection = View.TEXT_DIRECTION_LTR })
        win.addView(head, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(46)))
        win.addView(View(a).also { it.setBackgroundColor(Color.parseColor("#FFD400")) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(2)))
        col.setPadding(px(28), px(18), px(28), px(20))
        win.addView(col, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap))
        val foot = text("◀ ▶ هەڵبژاردن     ·     OK کردن     ·     BACK دواتر", 12f, "#8FA3CF")
        foot.setPadding(0, px(7), 0, px(7))
        foot.setBackgroundColor(Color.parseColor("#59000000"))
        win.addView(foot, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap))
        val w = minOf(a.resources.displayMetrics.widthPixels - px(40), px(if (big) 640 else 380))
        win.layoutParams = FrameLayout.LayoutParams(w, wrap, Gravity.CENTER)
        return win
    }

    // Which step is being done: -1 none yet, 0 the download, 1 the installing, 2 all done. With "wrong" that
    // step went wrong and is red.
    fun at(step: Int, wrong: Boolean = false) {
        for ((i, p) in pills.withIndex()) {
            when {
                i < step -> { p.text = "✓ " + names[i]; p.background = pill("#22C55E", null); p.setTextColor(Color.parseColor("#062B14")) }
                i == step && wrong -> { p.text = "✕ " + names[i]; p.background = pill("#EF4444", null); p.setTextColor(Color.WHITE) }
                i == step -> { p.text = "● " + names[i]; p.background = pill("#FFD400", null); p.setTextColor(Color.parseColor("#2B2200")) }
                else -> { p.text = names[i]; p.background = pill("#00000000", "#2E3A66"); p.setTextColor(Color.parseColor("#8A96C0")) }
            }
            Fonts.fit(p)
        }
        for ((i, l) in lines.withIndex()) l.setBackgroundColor(Color.parseColor(if (i < step) "#22C55E" else "#2E3A66"))
    }
}
