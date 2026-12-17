package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

// The receiver's channel list (Settings → ڕووکار → «لیستی کەناڵەکان»: pref list_style = "rx"; the first choice in
// the receiver-blue look): a navy window on the left of the picture with nine channels to a page, as on a
// satellite receiver. ▲ ▼ move (▼ on the ninth goes on to the next page), ◀ ▶ and CH± turn the page, OK plays
// the channel and OK again on it leaves the picture alone; BACK closes it. The category changes only with the
// red key. The usual list stays as it is for everyone who keeps the usual choice.
class RxList(
    private val a: Activity,
    private val list: () -> List<Channel>,
    private val playing: () -> Channel?,
    private val play: (Channel) -> Unit,
    private val groupName: () -> String
) {
    companion object {
        const val PER = 9

        fun on(c: Context): Boolean {
            if (PhoneLook.phone(c)) return false
            val s = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("list_style", null)
            return if (s == null) Looks.now(c).key == "blue" else s == "rx"
        }
    }

    private val dp = a.resources.displayMetrics.density
    private val yellow = Color.parseColor("#FFD400")
    private val ink = Color.parseColor("#0A1A44")
    private var root: FrameLayout? = null
    private lateinit var title: TextView
    private lateinit var pageNo: TextView
    private val rows = ArrayList<Row>()
    private var sel = 0
    // What was drawn last, so a new category or a new channel playing draws the list again.
    private var seen = ""
    private val tick = object : Runnable {
        override fun run() {
            val r = root ?: return
            val now = groupName() + "|" + list().size + "|" + (playing()?.url ?: "")
            if (now != seen) {
                if (!seen.startsWith(groupName() + "|")) sel = placeIn(list(), playing()).coerceAtLeast(0)
                render()
            }
            r.postDelayed(this, 1000)
        }
    }

    private fun px(v: Float) = (v * dp).toInt()

    private fun text(sp: Float, color: Int, bold: Boolean = false) = TextView(a).also {
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(color)
        it.isSingleLine = true
        it.ellipsize = TextUtils.TruncateAt.END
        it.includeFontPadding = false
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
    }

    // One channel: the number, the logo, the name with the programme on air under it, a mark when it plays.
    private inner class Row : LinearLayout(a) {
        val num = text(14f, yellow, true)
        val logo = LogoBox(a)
        val name = text(15f, Color.WHITE, true)
        val prog = text(11f, 0xFFB9C0DA.toInt())
        val live = text(10f, ink, true)
        var at = -1

        init {
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setPadding(px(10f), 0, px(10f), 0)
            num.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            num.minWidth = px(34f)
            addView(num)
            addView(logo, LayoutParams(px(38f), px(26f)).also { it.marginStart = px(4f) })
            val words = LinearLayout(a)
            words.orientation = VERTICAL
            words.addView(name)
            prog.textDirection = View.TEXT_DIRECTION_ANY_RTL
            words.addView(prog, LayoutParams(-1, -2).also { it.topMargin = px(2f) })
            addView(words, LayoutParams(0, -2, 1f).also { it.marginStart = px(10f) })
            live.text = "LIVE"
            live.setPadding(px(5f), px(2f), px(5f), px(2f))
            live.background = GradientDrawable().also { it.setColor(yellow); it.cornerRadius = 4 * dp }
            addView(live, LayoutParams(-2, -2).also { it.marginStart = px(8f) })
            isClickable = true
            setOnClickListener { if (at >= 0) { sel = at; ok() } }
        }

        fun set(c: Channel?, i: Int, chosen: Boolean, on: Boolean) {
            at = if (c == null) -1 else i
            visibility = if (c == null) View.INVISIBLE else View.VISIBLE
            if (c == null) return
            num.text = String.format(Locale.US, "%03d", i + 1)
            logo.set(c, dp, 10 * dp)
            name.text = payName(c)
            Fonts.fit(name)
            val p = if (a.getSharedPreferences("kurdtv", 0).getBoolean("epg_on", true)) Epg.of(c).first else null
            prog.text = p?.title ?: ""
            prog.visibility = if (p == null) View.GONE else View.VISIBLE
            Fonts.fit(prog)
            live.visibility = if (on) View.VISIBLE else View.GONE
            background = if (chosen) GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(yellow, Color.parseColor("#F5B800"))).also { it.cornerRadius = 8 * dp }
                else if (on) GradientDrawable().also { it.setColor(0x26FFD400); it.cornerRadius = 8 * dp; it.setStroke(px(1f), 0x80FFD400.toInt()) }
                else null
            num.setTextColor(if (chosen) ink else yellow)
            name.setTextColor(if (chosen) ink else Color.WHITE)
            prog.setTextColor(if (chosen) 0xFF33406A.toInt() else 0xFFB9C0DA.toInt())
            live.background = GradientDrawable().also { it.setColor(if (chosen) ink else yellow); it.cornerRadius = 4 * dp }
            live.setTextColor(if (chosen) yellow else ink)
        }
    }

    val isOpen get() = root != null

    // Opens the list on the channel playing; false when Settings keeps the usual list, or there is no channel.
    fun open(): Boolean {
        if (!on(a) || list().isEmpty()) return false
        sel = placeIn(list(), playing()).coerceAtLeast(0)
        if (root == null) build()
        render()
        return true
    }

    fun close() {
        val r = root ?: return
        r.removeCallbacks(tick)
        (r.parent as? ViewGroup)?.removeView(r)
        root = null
        rows.clear()
        seen = ""
    }

    private fun build() {
        val content = a.findViewById<FrameLayout>(android.R.id.content)
        val r = FrameLayout(a)
        val win = LinearLayout(a)
        win.orientation = LinearLayout.VERTICAL
        win.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF2122860.toInt(), 0xF5081230.toInt())).also {
            it.cornerRadius = 14 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        win.clipToOutline = true
        // The bar: ◀ the category ▶ and the page.
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.layoutDirection = View.LAYOUT_DIRECTION_LTR
        bar.setPadding(px(12f), 0, px(12f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        title = text(16f, Color.WHITE, true)
        title.textDirection = View.TEXT_DIRECTION_ANY_RTL
        bar.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        pageNo = text(13f, 0xE6FFFFFF.toInt(), true)
        pageNo.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        bar.addView(pageNo)
        win.addView(bar, LinearLayout.LayoutParams(-1, px(40f)))
        win.addView(View(a).also { it.setBackgroundColor(yellow) }, LinearLayout.LayoutParams(-1, px(2f)))
        val body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(px(6f), px(6f), px(6f), px(6f))
        repeat(PER) { i ->
            val row = Row()
            rows.add(row)
            body.addView(row, LinearLayout.LayoutParams(-1, px(40f)).also { if (i > 0) it.topMargin = px(2f) })
        }
        win.addView(body)
        // The keys, as on the receiver.
        val keys = LinearLayout(a)
        keys.gravity = Gravity.CENTER_VERTICAL
        keys.layoutDirection = View.LAYOUT_DIRECTION_RTL
        keys.setPadding(px(10f), px(7f), px(10f), px(7f))
        keys.setBackgroundColor(0x59000000)
        for ((col, word) in listOf("#E33333" to "پۆل", "#22BB22" to "دڵخواز", "#FFD400" to "دەنگ", "#2A6BF2" to "مێنیو")) {
            keys.addView(View(a).also { it.background = GradientDrawable().also { g -> g.setColor(Color.parseColor(col)); g.cornerRadius = 3 * dp } },
                LinearLayout.LayoutParams(px(10f), px(10f)).also { it.marginStart = px(8f) })
            keys.addView(text(12f, Color.WHITE).also { it.text = word; Fonts.fit(it) }, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(4f) })
        }
        keys.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        keys.addView(text(12f, 0xCCFFFFFF.toInt()).also { it.text = "◀ ▶ لاپەڕە"; Fonts.fit(it) })
        win.addView(keys)
        val m = a.resources.displayMetrics
        val w = minOf(px(430f), (m.widthPixels * .46f).toInt())
        r.addView(win, FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL)
            .also { it.marginStart = maxOf(px(20f), (m.widthPixels * .02f).toInt()) })
        content.addView(r, FrameLayout.LayoutParams(-1, -1))
        root = r
        win.alpha = 0f
        win.translationX = -px(40f).toFloat()
        win.animate().alpha(1f).translationX(0f).setDuration(220).start()
        r.postDelayed(tick, 1000)
    }

    private fun render() {
        val l = list()
        if (l.isEmpty() || root == null) return
        sel = ((sel % l.size) + l.size) % l.size
        val pages = (l.size + PER - 1) / PER
        val page = sel / PER
        title.text = "◀  ${groupName()}  ▶"
        Fonts.fit(title)
        pageNo.text = "${page + 1} / $pages"
        val on = playing()?.url
        for ((k, row) in rows.withIndex()) {
            val i = page * PER + k
            val c = l.getOrNull(i)
            row.set(c, i, i == sel, c != null && c.url == on)
        }
        seen = groupName() + "|" + l.size + "|" + (on ?: "")
    }

    // A page forward (1) or back (-1), keeping the place on the page; past the last page comes the first.
    private fun turn(d: Int) {
        val l = list()
        if (l.isEmpty()) return
        val pages = (l.size + PER - 1) / PER
        val page = ((sel / PER + d) % pages + pages) % pages
        sel = minOf(page * PER + sel % PER, l.size - 1)
        render()
    }

    private fun ok() {
        val c = list().getOrNull(sel) ?: return
        if (c.url == playing()?.url) close() else { play(c); render() }
    }

    // A key of the remote while the list is up; false for the keys it leaves to the screen.
    fun key(e: KeyEvent): Boolean {
        if (root == null) return false
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> { sel--; render() }
            KeyEvent.KEYCODE_DPAD_DOWN -> { sel++; render() }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_UP -> turn(-1)
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_DOWN -> turn(1)
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> if (e.repeatCount == 0) ok()
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE -> close()
            KeyEvent.KEYCODE_PROG_GREEN -> {
                val i = placeIn(list(), list().getOrNull(sel))
                if (i >= 0) (a as? MainActivity)?.fav(i)
                render()
            }
            // A number goes straight to its channel; the colour keys and the rest are the screen's.
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_LAST_CHANNEL -> { close(); return false }
            else -> return false
        }
        return true
    }
}
