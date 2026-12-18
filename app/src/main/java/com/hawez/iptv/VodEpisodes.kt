package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// The episodes of a series of Hawez VOD (VodActivity.kt), in a window in the receiver's blue: a row of its seasons
// at the top when it has more than one, and the episodes of the season chosen. OK on an episode plays it ("play");
// the one left halfway is marked, and the window opens on it.
object VodEpisodes {
    private const val Y = 0xFFFFD400.toInt()
    private const val INK = 0xFF0A1A44.toInt()

    fun show(a: Activity, it: VodItem, play: (Int) -> Unit) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        fun round(c: Int, r: Float, sw: Int = 0, sc: Int = 0) = GradientDrawable().also { g -> g.setColor(c); g.cornerRadius = r * dp; if (sw > 0) g.setStroke(sw, sc) }
        fun text(s: String, sp: Float, bold: Boolean = false) = TextView(a).also { t ->
            t.text = s; t.setTextColor(Color.WHITE); t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); if (bold) t.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(t)
        }
        val seasons = it.eps.map { e -> e.s }.distinct().sorted()
        val left = it.eps.indices.firstOrNull { i -> VodData.part(a, it.key(i)) > 0f } ?: 0
        var season = it.eps.getOrNull(left)?.s ?: seasons.firstOrNull() ?: 1

        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.layoutDirection = View.LAYOUT_DIRECTION_RTL
        box.background = round(0xF20E1E48.toInt(), 18f, px(1f), 0x4D78AAFF)
        val head = text(it.title, 18f, true)
        head.setPadding(px(16f), px(12f), px(16f), px(12f))
        head.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF2A5BD7.toInt(), 0xFF173A9A.toInt()))
            .also { g -> g.cornerRadii = FloatArray(8) { j -> if (j < 4) 18 * dp else 0f } }
        box.addView(head)
        val line = View(a)
        line.setBackgroundColor(Y)
        box.addView(line, LinearLayout.LayoutParams(-1, px(2f)))
        val tabs = LinearLayout(a)
        tabs.setPadding(px(10f), px(8f), px(10f), 0)
        val list = LinearLayout(a)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(px(10f), px(8f), px(10f), px(10f))

        fun fill(focusAt: Int, take: Boolean = true) {
            list.removeAllViews()
            var at: View? = null
            it.eps.forEachIndexed { i, e ->
                if (e.s != season) return@forEachIndexed
                val n = it.eps.subList(0, i + 1).count { x -> x.s == season }
                val r = text(kurdishDigits(n.toString()) + "   " + e.t + (if (Premium.locked(e.src)) "   $" else ""), 15f)
                r.isFocusable = true
                r.setPadding(px(14f), px(11f), px(14f), px(11f))
                val seen = VodData.part(a, it.key(i))
                val idle = if (seen > 0f) round(0x22FFD400, 10f) else null
                r.background = idle
                r.setOnFocusChangeListener { v, has ->
                    (v as TextView).setTextColor(if (has) INK else Color.WHITE)
                    v.background = if (has) round(Y, 10f) else idle
                }
                r.setOnClickListener { _ -> d.dismiss(); play(i) }
                list.addView(r, LinearLayout.LayoutParams(-1, -2).also { m -> m.topMargin = px(3f) })
                if (at == null || i == focusAt) at = r
            }
            if (take) at?.post { at?.requestFocus() }
        }

        // The seasons, when there is more than one: ◀ ▶ on them changes the list.
        if (seasons.size > 1) {
            val chips = ArrayList<TextView>()
            fun paint() = chips.forEachIndexed { i, c ->
                val on = seasons[i] == season
                c.setTextColor(if (on) INK else Color.WHITE)
                c.background = if (on) round(Y, 99f) else if (c.hasFocus()) round(0x33FFFFFF, 99f, px(2f), Color.WHITE) else round(0x14FFFFFF, 99f)
            }
            seasons.forEach { s ->
                val c = text("وەرزی " + kurdishDigits(s.toString()), 14f, true)
                c.isFocusable = true
                c.gravity = Gravity.CENTER
                c.setPadding(px(14f), px(7f), px(14f), px(7f))
                c.setOnFocusChangeListener { _, has -> if (has && season != s) { season = s; fill(-1, false) }; paint() }
                tabs.addView(c, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginEnd = px(6f) })
                chips.add(c)
            }
            paint()
            box.addView(tabs)
        }
        val sc = ScrollView(a)
        sc.addView(list)
        box.addView(sc, LinearLayout.LayoutParams(-1, -2))
        d.setContentView(box)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setLayout(px(480f), ViewGroup.LayoutParams.WRAP_CONTENT)
        d.show()
        fill(left)
    }
}
