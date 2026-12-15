package com.hawez.iptv

import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load
import java.util.Locale

// «لیستی ٩ کەناڵ», as on a satellite receiver: nine channels of the list on screen at once, three by three,
// each with its number, logo, name and the programme on now. The page with the channel on air comes first;
// CH+ / CH− (or going past the last row or above the first) turn the page; OK plays the channel. It is an
// extra window only: the channel list itself is not changed. 9 held, or the TV key, opens it (Remote.kt).
object Grid9 {
    private const val N = 9
    private val yellow = Color.parseColor("#FFD400")
    private val ink = Color.parseColor("#0A1A44")

    fun show(a: MainActivity) {
        val list = a.shown
        if (list.isEmpty()) return
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val pages = (list.size + N - 1) / N
        val on = a.onAir()
        var page = maxOf(0, list.indexOfFirst { it.url == on?.url }) / N

        fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
            it.text = s
            it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            it.setTextColor(col)
            it.maxLines = 1
            it.ellipsize = TextUtils.TruncateAt.END
            it.gravity = Gravity.CENTER
            if (bold) it.typeface = Typeface.DEFAULT_BOLD
            Fonts.fit(it)
        }

        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val win = LinearLayout(a)
        win.orientation = LinearLayout.VERTICAL
        win.layoutDirection = View.LAYOUT_DIRECTION_RTL
        win.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF70E1E48.toInt(), 0xFA060E26.toInt())).also {
            it.cornerRadius = 16 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        win.clipToOutline = true
        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(px(18f), 0, px(18f), 0)
        head.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        head.addView(word("📺 لیستی ٩ کەناڵ", 17f, bold = true))
        head.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        val where = word("", 13f, 0xD9FFFFFF.toInt())
        where.textDirection = View.TEXT_DIRECTION_LTR
        head.addView(where)
        win.addView(head, LinearLayout.LayoutParams(-1, px(42f)))
        win.addView(View(a).also { it.setBackgroundColor(yellow) }, LinearLayout.LayoutParams(-1, px(2f)))
        val grid = LinearLayout(a)
        grid.orientation = LinearLayout.VERTICAL
        grid.setPadding(px(14f), px(8f), px(14f), px(12f))
        win.addView(grid, LinearLayout.LayoutParams(-1, -2))
        val foot = word("◀ ▶ ▲ ▼ هەڵبژاردن     ·     CH+ / CH− لاپەڕە     ·     OK سەیرکردن     ·     BACK داخستن", 12f, Color.parseColor("#8FA3CF"))
        foot.setPadding(0, px(7f), 0, px(7f))
        foot.setBackgroundColor(0x59000000)
        win.addView(foot, LinearLayout.LayoutParams(-1, -2))

        val tiles = ArrayList<View>()

        // One tile: number and logo above, the name and the programme on now below.
        fun tile(c: Channel, at: Int): LinearLayout {
            val t = LinearLayout(a)
            t.orientation = LinearLayout.VERTICAL
            t.gravity = Gravity.CENTER
            t.setPadding(px(8f), px(6f), px(8f), px(6f))
            val top = LinearLayout(a)
            top.gravity = Gravity.CENTER_VERTICAL
            val num = word(String.format(Locale.US, "%03d", at + 1), 14f, yellow, true)
            num.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            top.addView(num)
            val logo = ImageView(a)
            logo.scaleType = ImageView.ScaleType.FIT_CENTER
            if (c.logo.isNotEmpty()) logo.load(c.logo)
            top.addView(logo, LinearLayout.LayoutParams(0, px(38f), 1f).also { it.marginStart = px(6f) })
            if (c.url == on?.url) top.addView(word("▶", 13f, Color.parseColor("#2ED47A"), true))
            t.addView(top, LinearLayout.LayoutParams(-1, -2))
            val name = word(c.name, 15f, Color.WHITE, true)
            t.addView(name, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(4f) })
            val now = Epg.of(c).first?.title ?: c.group
            val sub = word(now, 11f, 0xB3FFFFFF.toInt())
            t.addView(sub, LinearLayout.LayoutParams(-1, -2))
            val s = StateListDrawable()
            s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(yellow, Color.parseColor("#F5B800"))).also { it.cornerRadius = 12 * dp; it.setStroke(px(2f), Color.WHITE) })
            s.addState(intArrayOf(), GradientDrawable().also { it.setColor(0x14FFFFFF); it.cornerRadius = 12 * dp; it.setStroke(px(1f), 0x4078AAFF) })
            t.background = s
            t.isFocusable = true
            t.isClickable = true
            t.setOnFocusChangeListener { _, has ->
                num.setTextColor(if (has) ink else yellow)
                name.setTextColor(if (has) ink else Color.WHITE)
                sub.setTextColor(if (has) ink else 0xB3FFFFFF.toInt())
            }
            t.setOnClickListener { d.dismiss(); a.playFound(c) }
            return t
        }

        // Draws a page; "focus" is the tile to stand on (-1: the last one).
        fun draw(focus: Int) {
            grid.removeAllViews()
            tiles.clear()
            where.text = "${page + 1} / $pages"
            val from = page * N
            for (r in 0 until 3) {
                val row = LinearLayout(a)
                for (k in 0 until 3) {
                    val i = from + r * 3 + k
                    val lp = LinearLayout.LayoutParams(0, px(106f), 1f).also { if (k > 0) it.marginStart = px(10f) }
                    if (i < list.size) {
                        val t = tile(list[i], i)
                        tiles.add(t)
                        row.addView(t, lp)
                    } else row.addView(View(a), lp)
                }
                grid.addView(row, LinearLayout.LayoutParams(-1, -2).also { if (r > 0) it.topMargin = px(10f) })
            }
            val i = if (focus < 0) tiles.size - 1 else focus.coerceIn(0, tiles.size - 1)
            val onAt = list.indexOfFirst { it.url == on?.url } - from
            (tiles.getOrNull(if (focus == -2 && onAt in tiles.indices) onAt else i))?.requestFocus()
        }

        fun turn(by: Int, focus: Int) {
            if (pages < 2) return
            page = ((page + by) % pages + pages) % pages
            draw(focus)
        }

        // CH+ / CH− turn the page; going below the last row or above the first does too.
        d.setOnKeyListener { _, code, e ->
            if (e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            val at = tiles.indexOfFirst { it.hasFocus() || it.isFocused }
            when (code) {
                KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_DOWN -> { turn(1, 0); true }
                KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_UP -> { turn(-1, 0); true }
                KeyEvent.KEYCODE_DPAD_DOWN -> if (at >= 0 && at + 3 >= tiles.size) { turn(1, at % 3); true } else false
                KeyEvent.KEYCODE_DPAD_UP -> if (at in 0..2) { turn(-1, 6 + at); true } else false
                else -> false
            }
        }

        draw(-2)
        val outer = FrameLayout(a)
        val w = minOf((a.resources.displayMetrics.widthPixels * .7f).toInt(), px(820f))
        outer.addView(win, FrameLayout.LayoutParams(w, -2, Gravity.CENTER))
        d.setContentView(outer)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setDimAmount(0.35f)
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }
}
