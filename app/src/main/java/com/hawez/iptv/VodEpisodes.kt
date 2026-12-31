package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// The episodes of a series of Hawez VOD (VodActivity.kt), in the look «تاجی زێڕین»: they turn as the posters do (VodFlow.kt),
// each with its own picture; its seasons are at the top, and under it the numbers of the season, twelve at a time, those
// watched with a yellow ring: OK on one brings it. The page opens on the episode to go on with. On a phone held upright
// they are a list. OK on an episode plays it ("play"); "open" opens another film, from its actors.
object VodEpisodes {
    private const val PAGE = 12

    fun show(a: Activity, it: VodItem, open: (VodItem) -> Unit = {}, play: (Int) -> Unit) {
        val g = VodGold(a)
        val seasons = it.eps.map { e -> e.s }.distinct().sorted()
        val start = VodData.nextEp(a, it)
        var season = it.eps.getOrNull(start)?.s ?: seasons.firstOrNull() ?: 1
        val done = VodData.done(a)
        // The episodes of the season, as their places among all.
        fun own() = it.eps.indices.filter { i -> it.eps[i].s == season }
        fun word(i: Int, n: Int) = it.eps[i].t.ifEmpty { "ئەڵقەی " + kurdishDigits((n + 1).toString()) }
        fun state(i: Int): String {
            val left = VodData.left(a, it.key(i))
            return if (VodData.part(a, it.key(i)) > 0f && left > 0) kurdishDigits(left.toString()) + " خولەک ماوە" else if (it.key(i) in done) "✓ بینراوە" else ""
        }

        val d = Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = FrameLayout(a)
        val back = g.Back(root)
        back.paint(it.poster.ifEmpty { VodData.wide(it, start) })
        val scroll = ScrollView(a)
        scroll.isFillViewport = true
        scroll.isVerticalScrollBarEnabled = false
        root.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        val page = LinearLayout(a)
        page.orientation = LinearLayout.VERTICAL
        page.layoutDirection = View.LAYOUT_DIRECTION_RTL
        page.gravity = Gravity.CENTER_HORIZONTAL
        page.clipChildren = false
        page.setPadding(0, g.dp(18f), 0, g.dp(18f))
        scroll.addView(page)
        val pad = g.dp(if (g.tall) 18f else 36f)

        // The name, and beside it (under it, upright) the seasons and what else there is.
        val head = LinearLayout(a)
        head.orientation = if (g.tall) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(pad, 0, pad, 0)
        val name = g.text(it.title, if (g.tall) 26f else 28f, bold = true)
        name.maxLines = 1
        name.ellipsize = TextUtils.TruncateAt.END
        head.addView(name, if (g.tall) LinearLayout.LayoutParams(-1, -2) else LinearLayout.LayoutParams(0, -2, 1f))
        val tools = LinearLayout(a)
        tools.gravity = Gravity.CENTER_VERTICAL
        head.addView(g.side(tools), LinearLayout.LayoutParams(-2, -2).also { m -> if (g.tall) m.topMargin = g.dp(8f) else m.marginStart = g.dp(16f) })
        page.addView(head, LinearLayout.LayoutParams(-1, -2))
        fun tool(v: View) = tools.addView(v, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginEnd = g.dp(8f) })

        // What is under the head: the turning episodes, or the list.
        val flow = VodFlow(g, 380f, 214f, 262f, 190f, false)
        val title = g.text("", 27f, bold = true)
        val said = g.text("", 14f, VodGold.Y)
        val dots = LinearLayout(a)
        val list = LinearLayout(a)
        list.orientation = LinearLayout.VERTICAL
        list.setPadding(pad, g.dp(10f), pad, 0)
        val nums = ArrayList<Pair<Int, TextView>>()
        var from = -1

        fun paint(n: Int) = nums.forEach { (i, t) ->
            val on = i == n
            val seen = it.key(own()[i]) in done
            t.setTextColor(if (on || t.hasFocus()) VodGold.INK else if (seen) VodGold.Y else VodGold.SOFT)
            t.background = if (t.hasFocus()) g.round(VodGold.Y, 99f, 2.5f, Color.WHITE) else if (on) g.round(VodGold.Y, 99f) else g.round(0x1AFFFFFF, 99f, if (seen) 1.5f else 0f, VodGold.Y)
        }
        // The twelve numbers that hold "n", and a way to the twelve before and after.
        fun numbers(n: Int) {
            val l = own()
            val f = n / PAGE * PAGE
            if (f != from) {
                // The remote was on one of the numbers taken away.
                val had = dots.hasFocus()
                from = f
                dots.removeAllViews()
                nums.clear()
                fun jump(s: String, to: Int) { val b = g.chip(s) { flow.to(to) }; dots.addView(b, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginEnd = g.dp(8f) }) }
                fun range(x: Int) = kurdishDigits((x + 1).toString()) + " – " + kurdishDigits(minOf(x + PAGE, l.size).toString())
                if (f > 0) jump(range(f - PAGE), f - 1)
                for (i in f until minOf(f + PAGE, l.size)) {
                    val t = g.text(kurdishDigits((i + 1).toString()), 14f, bold = true)
                    t.gravity = Gravity.CENTER
                    t.isFocusable = true
                    t.setOnFocusChangeListener { _, _ -> paint(flow.chosen) }
                    t.setOnClickListener { if (flow.chosen == i) { d.dismiss(); play(l[i]) } else flow.to(i) }
                    dots.addView(t, LinearLayout.LayoutParams(g.dp(34f), g.dp(34f)).also { m -> m.marginEnd = g.dp(8f) })
                    nums.add(i to t)
                }
                if (f + PAGE < l.size) jump(range(f + PAGE), f + PAGE)
                if (had) nums.firstOrNull { x -> x.first == n }?.second?.requestFocus()
            }
            paint(n)
        }
        flow.onAt = { n ->
            val i = own().getOrNull(n)
            if (i != null) { g.put(title, word(i, n)); g.put(said, state(i)); if (own().size > 1) numbers(n) }
        }
        flow.onOpen = { n -> own().getOrNull(n)?.let { i -> d.dismiss(); play(i) } }

        fun fill(at: Int, take: Boolean) {
            val l = own()
            val n = l.indexOf(at).coerceAtLeast(0)
            from = -1
            if (!g.tall) {
                dots.removeAllViews()
                nums.clear()
                flow.set(l.size, n) { x -> val i = l[x]; g.card(VodData.wide(it, i), word(i, x), x, VodData.part(a, it.key(i)), it.key(i) in done && VodData.part(a, it.key(i)) <= 0f) }
                if (take) flow.post { flow.requestFocus() }
                return
            }
            list.removeAllViews()
            l.forEachIndexed { x, i ->
                val r = LinearLayout(a)
                r.gravity = Gravity.CENTER_VERTICAL
                r.isFocusable = true
                r.setPadding(g.dp(8f), g.dp(8f), g.dp(8f), g.dp(8f))
                val idle = if (i == start) g.round(0xB3173A9A.toInt(), 14f, 2f, VodGold.Y) else g.round(0x8C0E1E48.toInt(), 14f)
                r.background = idle
                r.setOnFocusChangeListener { _, has -> r.background = if (has) g.round(0xCC173A9A.toInt(), 14f, 2.5f, VodGold.Y) else idle }
                val c = g.card(VodData.wide(it, i), "", x, VodData.part(a, it.key(i)))
                r.addView(c, LinearLayout.LayoutParams(g.dp(128f), g.dp(72f)).also { m -> m.marginEnd = g.dp(12f) })
                val t = LinearLayout(a)
                t.orientation = LinearLayout.VERTICAL
                t.addView(g.text(word(i, x), 16f, bold = true).also { v -> v.maxLines = 2; v.ellipsize = TextUtils.TruncateAt.END })
                val s = state(i)
                if (s.isNotEmpty()) t.addView(g.text(s, 12f, VodGold.Y))
                r.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
                r.setOnClickListener { _ -> d.dismiss(); play(i) }
                list.addView(r, LinearLayout.LayoutParams(-1, -2).also { m -> m.bottomMargin = g.dp(8f) })
                if (x == n && take) r.post { r.requestFocus(); scroll.scrollTo(0, (r.top + head.height - g.dp(60f)).coerceAtLeast(0)) }
            }
        }

        val chips = ArrayList<TextView>()
        if (seasons.size > 1) seasons.forEach { s ->
            val c = g.chip("وەرزی " + kurdishDigits(s.toString())) {
                season = s
                seasons.forEachIndexed { i, x -> g.paint(chips[i], x == s) }
                fill(-1, false)
            }
            g.paint(c, s == season)
            chips.add(c)
            tool(c)
        }
        tool(g.chip(VodInfo.mineWord(a, it.id)) {}.also { t -> t.setOnClickListener { _ -> VodData.mine(a, it.id); g.put(t, VodInfo.mineWord(a, it.id)) } })
        if (it.trailer.isNotEmpty()) tool(g.chip("ترەیلەر") { VodPlayActivity.start(a, it.id, 0, true) })
        if (it.cast.isNotEmpty()) tool(g.chip("ئەکتەرەکان") { VodCast.show(a, it) { x -> d.dismiss(); open(x) } })

        if (g.tall) page.addView(list, LinearLayout.LayoutParams(-1, -2)) else {
            page.addView(flow, LinearLayout.LayoutParams(-1, g.dp((g.h / g.k - 215f).coerceIn(284f, 360f))).also { m -> m.topMargin = g.dp(6f) })
            page.addView(title)
            page.addView(said)
            page.addView(g.side(dots), LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = g.dp(14f); m.leftMargin = pad; m.rightMargin = pad })
        }
        d.setContentView(root)
        d.setOnKeyListener { _, c, e -> if ((c == KeyEvent.KEYCODE_PROG_YELLOW || c == KeyEvent.KEYCODE_3) && e.action == KeyEvent.ACTION_DOWN && it.trailer.isNotEmpty()) { VodPlayActivity.start(a, it.id, 0, true); true } else false }
        d.show()
        fill(start, true)
    }
}
