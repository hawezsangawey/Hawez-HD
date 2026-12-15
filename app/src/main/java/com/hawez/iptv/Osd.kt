package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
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
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

// «OSD Position», as on a receiver: where the channel card stands (at the bottom or the top of the screen),
// how high above the bottom, and how clear it is. The card itself is not changed, only its place and its
// clearness. Kept in "kurdtv": osd_pos (bottom / top), osd_up (dp above the usual place), osd_alpha (percent).
object Osd {
    private val places = listOf("bottom" to "خوارەوە", "top" to "سەرەوە")
    private val ups = listOf(0, 40, 80)
    private val alphas = listOf(100, 85, 70)

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)

    // How clear the card is when it comes (1 = not at all).
    fun alpha(c: Context) = prefs(c).getInt("osd_alpha", 100).coerceIn(50, 100) / 100f

    // Puts the card where it was chosen. Only a card at the bottom, as wide as it needs, is moved:
    // the kinds that take the whole screen keep their place.
    fun place(c: Context, box: View) {
        val lp = box.layoutParams as? FrameLayout.LayoutParams ?: return
        val dp = c.resources.displayMetrics.density
        val v = lp.gravity and Gravity.VERTICAL_GRAVITY_MASK
        if (lp.height != ViewGroup.LayoutParams.WRAP_CONTENT || (v != Gravity.BOTTOM && v != Gravity.TOP)) return
        val p = prefs(c)
        val up = (p.getInt("osd_up", 0) * dp).toInt()
        // The card's own gap from the edge (none for the thin line), kept the first time it is seen.
        val edge = (box.getTag(R.id.infoBar) as? Int) ?: maxOf(lp.topMargin, lp.bottomMargin).also { box.setTag(R.id.infoBar, it) }
        if (p.getString("osd_pos", "bottom") == "top") {
            lp.gravity = (lp.gravity and Gravity.HORIZONTAL_GRAVITY_MASK) or Gravity.TOP
            lp.topMargin = edge + up
            lp.bottomMargin = 0
        } else {
            lp.gravity = (lp.gravity and Gravity.HORIZONTAL_GRAVITY_MASK) or Gravity.BOTTOM
            lp.topMargin = 0
            lp.bottomMargin = edge + up
        }
        box.layoutParams = lp
    }

    // A new card was built: its own gap from the edge is read again.
    fun forget(box: View) = box.setTag(R.id.infoBar, null)

    // The window: three rows, each changed with ◀ ▶ or OK; the card stays on screen meanwhile to be seen.
    fun show(a: Activity) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val yellow = Color.parseColor("#FFD400")
        val ink = Color.parseColor("#0A1A44")
        val p = prefs(a)
        val bar = a.findViewById<View>(R.id.infoBar)

        fun preview() {
            bar ?: return
            place(a, bar)
            bar.animate().cancel()
            bar.visibility = View.VISIBLE
            bar.alpha = alpha(a)
        }

        fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
            it.text = s
            it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            it.setTextColor(col)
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
        head.addView(word("🖥 شوێنی کارتی کەناڵ", 18f, bold = true))
        head.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        head.addView(word("OSD Position", 13f, 0xD9FFFFFF.toInt()).also { it.textDirection = View.TEXT_DIRECTION_LTR })
        win.addView(head, LinearLayout.LayoutParams(-1, px(46f)))
        win.addView(View(a).also { it.setBackgroundColor(yellow) }, LinearLayout.LayoutParams(-1, px(2f)))
        val body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(px(18f), px(12f), px(18f), px(8f))
        win.addView(body, LinearLayout.LayoutParams(-1, -2))

        // One row: its name, and its value between ◀ ▶. "step" moves the value by one, either way.
        var first: View? = null
        fun row(name: String, value: () -> String, step: (Int) -> Unit) {
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(px(14f), 0, px(14f), 0)
            val n = word(name, 16f)
            val l = word("◀", 15f)
            val v = word(value(), 16f, yellow, true)
            val rt = word("▶", 15f)
            v.gravity = Gravity.CENTER
            r.addView(n, LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(rt)
            r.addView(v, LinearLayout.LayoutParams(px(110f), -2))
            r.addView(l)
            val s = StateListDrawable()
            s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(yellow, Color.parseColor("#F5B800"))).also { it.cornerRadius = 10 * dp; it.setStroke(px(2f), Color.WHITE) })
            s.addState(intArrayOf(), GradientDrawable().also { it.setColor(0x12FFFFFF); it.cornerRadius = 10 * dp; it.setStroke(px(1f), 0x4078AAFF) })
            r.background = s
            r.isFocusable = true
            r.isClickable = true
            fun paint(on: Boolean) {
                for (t in listOf(n, l, rt)) t.setTextColor(if (on) ink else Color.WHITE)
                v.setTextColor(if (on) ink else yellow)
            }
            fun go(by: Int) { step(by); v.text = value(); preview() }
            r.setOnFocusChangeListener { _, has -> paint(has) }
            r.setOnClickListener { go(1) }
            r.setOnKeyListener { _, code, e ->
                if (e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                // The window reads right to left: ◀ (left) goes forward, ▶ (right) back.
                when (code) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { go(1); true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { go(-1); true }
                    else -> false
                }
            }
            if (first == null) first = r
            body.addView(r, LinearLayout.LayoutParams(-1, px(50f)).also { it.topMargin = px(6f) })
        }

        fun <T> turn(list: List<T>, now: T, by: Int): T {
            val i = list.indexOf(now).coerceAtLeast(0)
            return list[((i + by) % list.size + list.size) % list.size]
        }
        row("شوێن", { places.first { it.first == p.getString("osd_pos", "bottom") }.second }) { by ->
            p.edit().putString("osd_pos", turn(places.map { it.first }, p.getString("osd_pos", "bottom") ?: "bottom", by)).apply()
        }
        row("بەرزی", { "+" + p.getInt("osd_up", 0) }) { by ->
            p.edit().putInt("osd_up", turn(ups, p.getInt("osd_up", 0), by)).apply()
        }
        row("ڕوونی", { p.getInt("osd_alpha", 100).toString() + "%" }) { by ->
            p.edit().putInt("osd_alpha", turn(alphas, p.getInt("osd_alpha", 100), by)).apply()
        }
        row("↺ بنەڕەت", { "" }) { _ ->
            p.edit().remove("osd_pos").remove("osd_up").remove("osd_alpha").apply()
        }

        val foot = word("◀ ▶ گۆڕین     ·     BACK  پاشەکەوت و گەڕانەوە", 13f, Color.parseColor("#8FA3CF"))
        foot.gravity = Gravity.CENTER
        foot.setPadding(0, px(8f), 0, px(8f))
        foot.setBackgroundColor(0x59000000)
        win.addView(foot, LinearLayout.LayoutParams(-1, -2))

        d.setContentView(win)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        // No shade behind: the card is seen as it will stand.
        d.window?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        d.setOnDismissListener { bar?.visibility = View.GONE }
        d.show()
        d.window?.setLayout(minOf((a.resources.displayMetrics.widthPixels * .5f).toInt(), px(560f)), ViewGroup.LayoutParams.WRAP_CONTENT)
        d.window?.setGravity(Gravity.CENTER)
        preview()
        first?.requestFocus()
    }
}
