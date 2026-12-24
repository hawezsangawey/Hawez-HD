package com.hawez.iptv

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

// The card of the channel list around its rows (sample 5A of 24 Dec), laid out anew from what activity_main.xml has: the
// category between the one before and the one after it, with the place in it and how many there are; the four buttons and
// the search made slimmer, so that eight channels are seen; a line at the side that says where in the list one is; and at
// the foot S and Q beside the clock, the weather and the next prayer. The rows are ChannelAdapter's (Channels.kt).
class ListHead(private val a: MainActivity, private val turn: (Int) -> Unit) {
    private val d = a.resources.displayMetrics.density
    private fun px(v: Float) = (v * d + .5f).toInt()
    private val group = a.tvGroup
    private val card = a.tvInfo.parent as LinearLayout
    private val head = group.parent as LinearLayout
    private val before = word(14f, 0x99FFFFFF.toInt())
    private val after = word(14f, 0x99FFFFFF.toInt())
    private val count = word(12f, Color.WHITE, true)
    private val clock = word(19f, Color.WHITE, true)
    private val degrees = word(14f, Color.WHITE, true)
    private val sky = SkyIcon("cloud")
    private val skyView = ImageView(a)
    private val prayer = word(12.5f, 0xFFFFE066.toInt())
    private val prayerAt = word(13f, Color.WHITE, true)
    private val barS = a.findViewById<ProgressBar>(R.id.barS)
    private val barQ = a.findViewById<ProgressBar>(R.id.barQ)
    private val tvS = a.findViewById<TextView>(R.id.tvS)
    private val tvQ = a.findViewById<TextView>(R.id.tvQ)
    private var painted = listOf<Int>()
    private var waiting = false

    private fun word(sp: Float, col: Int, bold: Boolean = false) = TextView(a).also {
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(col)
        it.isSingleLine = true
        it.ellipsize = TextUtils.TruncateAt.END
        it.includeFontPadding = false
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
    }

    private fun round(col: Int, r: Float) = GradientDrawable().also { it.setColor(col); it.cornerRadius = r * d }

    init {
        card.setPadding(px(12f), px(9f), px(12f), px(9f))
        top()
        chips()
        search()
        foot()
        a.recycler.layoutManager = Rows()
        a.recycler.setPadding(0, 0, px(8f), 0)
        a.recycler.addItemDecoration(SideLine())
        // The list's size does not change with what is in it; rows gone by are kept ready for the way back.
        a.recycler.setHasFixedSize(true)
        a.recycler.setItemViewCacheSize(12)
        a.recycler.recycledViewPool.setMaxRecycledViews(0, 24)
        (a.recycler.layoutParams as LinearLayout.LayoutParams).topMargin = px(7f)
        // The line under the list is kept for what Edit mode says (Editor.kt).
        a.tvInfo.visibility = View.GONE
        a.tvInfo.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, n: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, n: Int) {}
            override fun afterTextChanged(s: Editable?) { a.tvInfo.visibility = if (a.editMode && !s.isNullOrEmpty()) View.VISIBLE else View.GONE }
        })
    }

    private fun top() {
        head.removeAllViews()
        head.layoutDirection = View.LAYOUT_DIRECTION_LTR
        fun arrow(kind: String, by: Int) = ImageView(a).also {
            it.setImageDrawable(AvIcon(kind))
            it.setOnClickListener { turn(by) }
            it.isFocusable = false
        }
        fun gap() = head.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        for (t in listOf(before, after)) { t.maxWidth = px(66f); t.isFocusable = false }
        before.setOnClickListener { turn(-1) }
        after.setOnClickListener { turn(1) }
        head.addView(arrow("left", -1), LinearLayout.LayoutParams(px(20f), px(28f)))
        head.addView(before, LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = px(4f) })
        gap()
        group.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
        group.includeFontPadding = false
        group.isSingleLine = true
        group.ellipsize = TextUtils.TruncateAt.MARQUEE
        group.marqueeRepeatLimit = -1
        group.isSelected = true
        head.addView(group, LinearLayout.LayoutParams(-2, -2))
        count.background = round(0x29FFFFFF, 9f)
        count.setPadding(px(8f), px(3f), px(8f), px(3f))
        count.gravity = Gravity.CENTER
        head.addView(count, LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = px(8f) })
        gap()
        head.addView(after, LinearLayout.LayoutParams(-2, -2).also { it.rightMargin = px(4f) })
        head.addView(arrow("right", 1), LinearLayout.LayoutParams(px(20f), px(28f)))
    }

    private fun chips() {
        val cols = listOf(0xFFFF4D4D, 0xFF2ED47A, 0xFFFFD400, 0xFF3DA5FF)
        for ((i, id) in listOf(R.id.chipRed, R.id.chipGreen, R.id.chipYellow, R.id.chipBlue).withIndex()) {
            val c = a.findViewById<LinearLayout>(id)
            c.setPadding(px(3f), 0, px(3f), 0)
            c.layoutParams = c.layoutParams.also { it.height = px(29f); (it as ViewGroup.MarginLayoutParams).setMargins(px(2f), 0, px(2f), 0) }
            val dot = c.getChildAt(0) as TextView
            dot.text = ""
            dot.background = round(cols[i].toInt(), 4f)
            dot.layoutParams = LinearLayout.LayoutParams(px(15f), px(10f))
            (c.getChildAt(1) as TextView).typeface = Typeface.DEFAULT_BOLD
            if (i == 0) ((c.parent as View).layoutParams as LinearLayout.LayoutParams).topMargin = px(6f)
        }
    }

    // The four buttons in the colours of the look (Looks.kt), again when another was chosen.
    private fun paint() {
        val l = Looks.now(a)
        val c = listOf(l.rowTop, l.rowBottom, l.rowEdge, l.accent)
        if (c == painted) return
        painted = c
        for (id in listOf(R.id.chipRed, R.id.chipGreen, R.id.chipYellow, R.id.chipBlue)) a.findViewById<View?>(id)?.background = Looks.row(a, 12f)
    }

    // The search stands over the list (SearchBar.kt): slimmer, its microphone drawn.
    private fun search() {
        val r = card.getChildAt(card.indexOfChild(a.recycler) - 1) as? LinearLayout ?: return
        r.layoutParams = (r.layoutParams as LinearLayout.LayoutParams).also { it.height = px(30f); it.topMargin = px(6f) }
        val mic = r.getChildAt(r.childCount - 1) as? TextView ?: return
        if (mic.text.toString() != "🎤") return
        mic.text = ""
        mic.contentDescription = "🎤"
        mic.setCompoundDrawables(Mic().also { it.setBounds(0, 0, px(17f), px(17f)) }, null, null, null)
    }

    private fun foot() {
        val rows = listOf(barS.parent as LinearLayout, barQ.parent as LinearLayout)
        val all = LinearLayout(a)
        all.gravity = Gravity.CENTER_VERTICAL
        all.layoutDirection = View.LAYOUT_DIRECTION_LTR
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        for ((i, r) in rows.withIndex()) {
            card.removeView(r)
            for (k in 0 until r.childCount) (r.getChildAt(k) as? TextView)?.let { it.includeFontPadding = false; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f) }
            r.getChildAt(0).layoutParams = r.getChildAt(0).layoutParams.also { it.width = px(20f) }
            col.addView(r, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = if (i == 0) 0 else px(4f) })
        }
        for (t in listOf(tvS, tvQ)) t.layoutParams = t.layoutParams.also { it.width = px(46f) }
        all.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
        all.addView(View(a).also { it.setBackgroundColor(0x40FFFFFF) }, LinearLayout.LayoutParams(maxOf(1, px(1f)), px(34f)).also { it.leftMargin = px(12f); it.rightMargin = px(12f) })
        val end = LinearLayout(a)
        end.orientation = LinearLayout.VERTICAL
        end.gravity = Gravity.CENTER_HORIZONTAL
        val up = LinearLayout(a)
        up.gravity = Gravity.CENTER_VERTICAL
        up.addView(clock)
        skyView.setImageDrawable(sky)
        up.addView(skyView, LinearLayout.LayoutParams(px(18f), px(18f)).also { it.leftMargin = px(8f) })
        up.addView(degrees, LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = px(4f) })
        val low = LinearLayout(a)
        low.gravity = Gravity.CENTER_VERTICAL
        low.layoutDirection = View.LAYOUT_DIRECTION_RTL
        low.addView(ImageView(a).also { it.setImageDrawable(SkyIcon("moon")) }, LinearLayout.LayoutParams(px(13f), px(13f)))
        low.addView(prayer, LinearLayout.LayoutParams(-2, -2).also { it.rightMargin = px(5f) })
        low.addView(prayerAt, LinearLayout.LayoutParams(-2, -2).also { it.rightMargin = px(6f) })
        end.addView(up)
        end.addView(low, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(4f) })
        all.addView(end)
        card.addView(all, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(6f) })
        tick()
    }

    // The categories on each side of the one open, and the room its own name has.
    fun name() {
        val g = a.groups
        val n = g.size
        before.text = if (n < 3) "" else g[(a.gi - 1 + n) % n]
        after.text = if (n < 2) "" else g[(a.gi + 1) % n]
        if (a.shown.isEmpty()) count.text = "0"
        // As wide as its longest: then a step of the remote writes in it and nothing has to be laid out anew.
        val most = count.paint.measureText("${a.shown.size} / ${a.shown.size}".replace(Regex("\\d"), "8")).toInt() + count.paddingLeft + count.paddingRight + px(2f)
        if (count.layoutParams.width != most) count.layoutParams = count.layoutParams.also { it.width = most }
        fit()
    }

    // The remote is on the channel at "pos".
    fun at(pos: Int) {
        count.text = "${pos + 1} / ${a.shown.size}"
    }

    private fun fit() {
        if (head.width == 0) {
            if (!waiting) { waiting = true; head.post { waiting = false; if (head.width > 0) fit() } }
            return
        }
        fun w(t: TextView) = minOf(t.paint.measureText(t.text.toString()).toInt() + t.paddingLeft + t.paddingRight, t.maxWidth)
        val m = maxOf(px(90f), head.width - w(before) - w(after) - maxOf(0, count.layoutParams.width) - px(64f))
        if (group.maxWidth != m) group.maxWidth = m
    }

    fun meters(s: Int, q: Int) {
        // Not while a channel fills the screen.
        if (!card.isShown) return
        barS.progress = s
        barQ.progress = q
        tvS.text = "$s%"
        tvQ.text = "$q%"
        tick()
    }

    private fun write(t: TextView, s: String) { if (t.text.toString() != s) { t.text = s; Fonts.fit(t) } }

    private fun tick() {
        paint()
        write(clock, SkyNow.clock(a, System.currentTimeMillis()))
        val (n, at) = SkyNow.prayer(a)
        if (prayer.tag != n) { prayer.tag = n; prayer.text = n; Fonts.fit(prayer) }
        write(prayerAt, at)
        val w = SkyNow.now(a)
        skyView.visibility = if (w == null) View.GONE else View.VISIBLE
        degrees.visibility = skyView.visibility
        if (w != null) { write(degrees, "${w.first}°"); sky.kind = w.second }
    }

    // Eight rows fill the list exactly, so the row after the last one seen begins just outside it. When the remote went to it
    // and the card was laid out again before the list had moved, that row was thrown away, and the remote with it jumped up
    // to the four buttons. So the list moves at once, and always keeps two rows ready above and below what is seen.
    private inner class Rows : LinearLayoutManager(a) {
        override fun calculateExtraLayoutSpace(state: RecyclerView.State, extraLayoutSpace: IntArray) {
            extraLayoutSpace[0] = px(100f)
            extraLayoutSpace[1] = px(100f)
        }

        override fun requestChildRectangleOnScreen(parent: RecyclerView, child: View, rect: Rect, immediate: Boolean, focusedChildVisible: Boolean) =
            super.requestChildRectangleOnScreen(parent, child, rect, true, focusedChildVisible)
    }

    // Where in the list one is: a thin gold line on a pale one, at the right.
    private inner class SideLine : RecyclerView.ItemDecoration() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDrawOver(c: Canvas, parent: RecyclerView, state: RecyclerView.State) {
            val all = parent.computeVerticalScrollRange()
            val seen = parent.computeVerticalScrollExtent()
            if (all <= seen || seen <= 0) return
            val r = parent.width.toFloat(); val l = r - 3.5f * d
            val h = parent.height - 6 * d
            p.color = 0x24FFFFFF
            c.drawRoundRect(RectF(l, 3 * d, r, 3 * d + h), 2 * d, 2 * d, p)
            val len = maxOf(24 * d, h * seen / all)
            val y = 3 * d + (h - len) * parent.computeVerticalScrollOffset() / (all - seen)
            p.color = 0xFFE7C15A.toInt()
            c.drawRoundRect(RectF(l, y, r, y + len), 2 * d, 2 * d, p)
        }
    }

    private class Mic : Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun draw(c: Canvas) {
            val k = bounds.width() / 24f
            c.save()
            c.translate(bounds.left.toFloat(), bounds.top.toFloat())
            c.scale(k, k)
            p.color = Color.WHITE
            p.style = Paint.Style.FILL
            c.drawRoundRect(RectF(8.5f, 2.5f, 15.5f, 14.5f), 3.5f, 3.5f, p)
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.2f
            p.strokeCap = Paint.Cap.ROUND
            c.drawArc(RectF(5.5f, 5f, 18.5f, 18f), 0f, 180f, false, p)
            c.drawLine(12f, 18f, 12f, 21.5f, p)
            c.restore()
        }

        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
