package com.hawez.iptv

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextClock
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

// Hawez VOD, in the look «تاجی زێڕین» (VodGold.kt). At the top its parts: the first page, the films, the series, the
// children's, «لیستی من», the search, «کەناڵی ٩٠٠» (VodLiveActivity.kt) and the week (VodWeek.kt); on a phone held upright they
// are at the foot. Under them the posters turn (VodFlow.kt), with the name of the one in the middle, what it is and three
// buttons; then the categories, one of which is chosen; and, going down, the rows: going on, the ten best of the week,
// the collections, and every category. OK on a film shows all about it (VodInfo.kt), on a series its episodes
// (VodEpisodes.kt); the yellow key plays its trailer, the blue one (or 4) shows its actors (VodCast.kt).
// Opened by OK held three seconds on a channel (OkHold.kt).
class VodActivity : AppCompatActivity() {
    companion object {
        fun open(a: Activity) = a.startActivity(Intent(a, VodActivity::class.java))
        private const val FILMS = "/films"
        private const val SERIES = "/series"
        private const val MINE = "/mine"
        private const val NEW = ""
    }

    private lateinit var g: VodGold
    private lateinit var back: VodGold.Back
    private lateinit var scroll: ScrollView
    private lateinit var body: LinearLayout
    private lateinit var note: TextView
    private val tabs = ArrayList<Pair<String, TextView>>()
    // The part open, the category chosen in it, and the film the remote is on.
    private var part = VodRail.HOME
    private var cat = NEW
    private var onIt: VodItem? = null
    private var box: EditText? = null
    private var flow: VodFlow? = null
    // «بەردەوامبوون», made again when a film is left.
    private var going: LinearLayout? = null
    private var mineKey: TextView? = null
    private val later = Runnable { onIt?.let { back.paint(it.poster.ifEmpty { VodData.wide(it, 0) }) } }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        build()
        load(false)
    }

    private fun build() {
        g = VodGold(this)
        val root = FrameLayout(this)
        back = g.Back(root)
        scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        scroll.clipToPadding = false
        body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        body.layoutDirection = View.LAYOUT_DIRECTION_RTL
        body.clipChildren = false
        body.setPadding(0, 0, 0, g.dp(24f))
        scroll.addView(body)
        val bar = g.dp(54f)
        root.addView(scroll, FrameLayout.LayoutParams(-1, -1).also { if (g.tall) it.bottomMargin = bar else it.topMargin = bar })
        note = g.text("…", 18f, VodGold.SOFT)
        note.gravity = Gravity.CENTER
        root.addView(note, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER))
        root.addView(top(), FrameLayout.LayoutParams(-1, bar, if (g.tall) Gravity.BOTTOM else Gravity.TOP))
        setContentView(root)
    }

    // The name of VOD, its parts, and the clock.
    private fun top(): View {
        tabs.clear()
        val r = LinearLayout(this)
        r.gravity = Gravity.CENTER_VERTICAL
        r.layoutDirection = View.LAYOUT_DIRECTION_RTL
        r.setPadding(g.dp(if (g.tall) 6f else 34f), 0, g.dp(if (g.tall) 6f else 34f), 0)
        if (g.tall) r.setBackgroundColor(0xEB040A1C.toInt()) else {
            val name = LinearLayout(this)
            name.layoutDirection = View.LAYOUT_DIRECTION_LTR
            name.addView(g.text("Hawez ", 20f, bold = true))
            name.addView(g.text("VOD", 20f, VodGold.Y, true))
            r.addView(name, LinearLayout.LayoutParams(-2, -2).also { it.marginEnd = g.dp(18f) })
        }
        val l = LinearLayout(this)
        l.gravity = Gravity.CENTER_VERTICAL
        for ((k, n) in listOf(VodRail.HOME to "سەرەتا", FILMS to "فیلم", SERIES to "زنجیرە", "kids" to "منداڵان", MINE to "لیستی من", VodRail.FIND to "گەڕان", VodRail.LIVE to "کەناڵی ٩٠٠", VodRail.WEEK to "خشتە")) {
            val t = g.text(n, 14f)
            t.gravity = Gravity.CENTER
            t.isFocusable = true
            t.maxLines = 1
            t.setPadding(g.dp(12f), g.dp(6f), g.dp(12f), g.dp(6f))
            t.setOnFocusChangeListener { _, _ -> colours() }
            t.setOnClickListener { if (k == VodRail.LIVE) VodLiveActivity.start(this) else if (k == VodRail.WEEK) VodWeek.show(this) else { cat = NEW; show(k) } }
            l.addView(t, LinearLayout.LayoutParams(-2, -2).also { it.marginEnd = g.dp(4f) })
            tabs.add(k to t)
        }
        val s = g.side(l)
        r.addView(s, LinearLayout.LayoutParams(0, -2, 1f))
        s.post { s.scrollTo(l.width, 0) }
        if (!g.tall) {
            val c = TextClock(this)
            c.format12Hour = "HH:mm"
            c.format24Hour = "HH:mm"
            c.setTextColor(Color.WHITE)
            c.typeface = Typeface.DEFAULT_BOLD
            c.setTextSize(TypedValue.COMPLEX_UNIT_PX, g.dp(16f).toFloat())
            r.addView(c, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = g.dp(12f) })
        }
        colours()
        return r
    }

    private fun colours() = tabs.forEach { (k, t) ->
        val on = k == part
        t.setTextColor(if (t.hasFocus()) VodGold.INK else if (on) VodGold.Y else VodGold.SOFT)
        t.background = if (t.hasFocus()) g.round(VodGold.Y, 10f, 2f, Color.WHITE) else if (on) g.round(0x1FFFD400, 10f) else null
    }

    // The screen is turned: the page is made again for it.
    override fun onConfigurationChanged(c: android.content.res.Configuration) {
        super.onConfigurationChanged(c)
        val m = resources.displayMetrics
        if ((m.heightPixels > m.widthPixels) == g.tall) return
        build()
        if (VodData.items.isEmpty()) load(false) else show(part)
    }

    override fun onResume() {
        super.onResume()
        // Back from a film: its place in «بەردەوامبوون» has changed.
        val l = going ?: return
        val had = l.hasFocus()
        fillGoing(l)
        if (had) (first(l) ?: flow)?.requestFocus()
        words()
    }

    // The list comes twice, the kept one first: the page is not made again when the server's is the same.
    private var made = ""
    private fun load(again: Boolean) {
        VodData.load(this, again, { l ->
            val now = l.joinToString { it.id + it.title + it.eps.size + it.poster + it.cat } + VodData.top
            if (l.isEmpty()) say("هێشتا هیچ فیلم و زنجیرەیەک نییە") else if (now != made || body.childCount == 0) { made = now; if (!isDestroyed) show(part) }
        }, { why -> say(why) })
    }

    private fun say(s: String) { g.put(note, s); note.visibility = if (s.isEmpty()) View.GONE else View.VISIBLE }

    private fun first(v: View): View? {
        if (v.isFocusable && v !is HorizontalScrollView) return v
        if (v is android.view.ViewGroup) for (i in 0 until v.childCount) first(v.getChildAt(i))?.let { return it }
        return null
    }

    // The films of a part, before a category is chosen.
    private fun base(p: String): List<VodItem> {
        val all = VodData.shown(this)
        return when (p) {
            FILMS -> all.filter { !it.series }
            SERIES -> all.filter { it.series }
            MINE -> VodData.myList(this)
            VodRail.HOME -> all
            else -> all.filter { it.cat == p }
        }
    }

    private fun show(p: String) {
        part = p
        colours()
        body.removeAllViews()
        flow = null
        going = null
        mineKey = null
        box = null
        say("")
        scroll.scrollTo(0, 0)
        if (p == VodRail.FIND) return find()
        val all = base(p)
        if (all.isEmpty()) {
            say(if (p == MINE) "هێشتا هیچت لە «لیستی من» دانەناوە" else "لەم بەشەدا هێشتا هیچ نییە")
            tabs.firstOrNull { it.first == p }?.second?.let { t -> t.post { t.requestFocus() } }
            return
        }
        stage(all)
        rows(all)
    }

    // ---- the turning posters, the words under them, and the categories
    private var name: TextView? = null
    private var facts: FrameLayout? = null
    private var play: TextView? = null
    // The films that turn now.
    private var turned: List<VodItem> = emptyList()

    private fun stage(all: List<VodItem>) {
        val f = if (g.tall) VodFlow(g, 196f, 294f, 148f, 56f, true) else VodFlow(g, 168f, 252f, 138f, 108f, true)
        flow = f
        body.addView(f, LinearLayout.LayoutParams(-1, g.dp(if (g.tall) 384f else 314f)).also { it.topMargin = g.dp(if (g.tall) 14f else 0f) })
        val n = g.text("", if (g.tall) 28f else 30f, bold = true)
        n.gravity = Gravity.CENTER
        n.maxLines = 1
        n.ellipsize = android.text.TextUtils.TruncateAt.END
        n.setPadding(g.dp(20f), 0, g.dp(20f), 0)
        name = n
        body.addView(n, LinearLayout.LayoutParams(-1, -2))
        val w = FrameLayout(this)
        facts = w
        body.addView(w, LinearLayout.LayoutParams(-1, g.dp(24f)))
        val keys = LinearLayout(this)
        keys.gravity = Gravity.CENTER
        val go = g.button("▶  سەیرکردن", true) { flowItem()?.let { x -> play(x, VodData.nextEp(this, x)) } }
        go.id = View.generateViewId()
        play = go
        keys.addView(go)
        fun more(v: View) = keys.addView(v, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = g.dp(10f) })
        val mine = g.button("＋ لیستی من") { flowItem()?.let { x -> VodData.mine(this, x.id); words() } }
        mineKey = mine
        more(mine)
        more(g.button("زانیاری") { flowItem()?.let { x -> about(x) } })
        body.addView(keys, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = g.dp(10f) })
        f.nextFocusDownId = go.id

        // The categories that have something in this part.
        val cats = VodData.catsOf(this).filter { c -> all.any { it.cat == c.id } }
        if (cats.none { it.id == cat }) cat = NEW
        if (cats.size > 1 && part != MINE) {
            val l = LinearLayout(this)
            val chips = ArrayList<Pair<String, TextView>>()
            fun one(k: String, s: String) {
                val c = g.chip(s) {
                    cat = k
                    chips.forEach { (i, x) -> g.paint(x, i == k) }
                    turn(f, all)
                }
                g.paint(c, k == cat)
                chips.add(k to c)
                l.addView(c, LinearLayout.LayoutParams(-2, -2).also { it.marginEnd = g.dp(8f) })
            }
            one(NEW, "نوێترین")
            cats.forEach { one(it.id, it.short) }
            val s = g.side(l)
            body.addView(s, LinearLayout.LayoutParams(-2, -2).also { it.gravity = Gravity.CENTER_HORIZONTAL; it.topMargin = g.dp(12f); it.leftMargin = g.dp(16f); it.rightMargin = g.dp(16f) })
        }
        turn(f, all)
        f.post { f.requestFocus() }
    }

    private fun turn(f: VodFlow, all: List<VodItem>) {
        // The newest thirty, or a whole category.
        val l = if (cat == NEW) all.take(if (part == MINE) 200 else 30) else all.filter { it.cat == cat }
        turned = l
        f.onAt = { i -> l.getOrNull(i)?.let { on(it); words() } }
        f.onOpen = { i -> l.getOrNull(i)?.let { open(it) } }
        val done = VodData.done(this)
        f.set(l.size, 0) { i -> card(l[i], i, done) }
    }

    private fun card(x: VodItem, i: Int, done: Set<String>) =
        g.card(x.poster.ifEmpty { VodData.wide(x, 0) }, x.title, i, VodData.part(this, x.key(0)).takeIf { !x.series } ?: 0f, !x.series && x.id in done, x.fresh)

    private fun on(x: VodItem) {
        onIt = x
        // The ground follows when the posters have stood still for a moment.
        body.removeCallbacks(later)
        body.postDelayed(later, 260)
    }

    // The words under the posters, for the one in the middle.
    private fun words() {
        val x = flowItem() ?: return
        name?.let { g.put(it, x.title) }
        facts?.let { it.removeAllViews(); it.addView(VodInfo.facts(g, x, true), FrameLayout.LayoutParams(-1, -1)) }
        val e = VodData.nextEp(this, x)
        play?.let { g.put(it, "▶  " + if (x.series) (if (e > 0) "بەردەوام بە · ئەڵقەی " + kurdishDigits((x.eps.take(e + 1).count { p -> p.s == x.eps[e].s }).toString()) else "سەیرکردن") else if (VodData.part(this, x.id) > 0f) "بەردەوام بە" else "سەیرکردن") }
        mineKey?.let { g.put(it, VodInfo.mineWord(this, x.id)) }
    }
    private fun flowItem(): VodItem? = flow?.let { turned.getOrNull(it.chosen) }

    // ---- the rows under them
    private fun rows(all: List<VodItem>) {
        val done = VodData.done(this)
        val home = part == VodRail.HOME
        if (home) {
            val b = LinearLayout(this)
            b.orientation = LinearLayout.VERTICAL
            going = b
            body.addView(b, LinearLayout.LayoutParams(-1, -2))
            fillGoing(b)
            val best = VodData.top.mapNotNull { id -> all.firstOrNull { it.id == id } }.take(10)
            g.row(body, "TOP 10 ـی هەفتە", best.mapIndexed { i, x -> poster(x, i, done, i + 1) }, true)
            all.flatMap { it.coll }.distinct().forEach { c -> g.row(body, c, all.filter { c in it.coll }.mapIndexed { i, x -> poster(x, i, done) }) }
            VodData.catsOf(this).forEach { c -> g.row(body, c.name, all.filter { it.cat == c.id }.take(30).mapIndexed { i, x -> poster(x, i, done) }) }
        } else grid(all, "هەمووی")
    }

    // All of them, in lines as wide as the screen.
    private fun grid(l: List<VodItem>, head: String) {
        val done = VodData.done(this)
        val n = if (g.tall) 3 else ((g.w / g.k - 64f) / 131f).toInt().coerceAtLeast(3)
        l.take(240).chunked(n).forEachIndexed { i, r -> g.row(body, if (i == 0) head + " · " + kurdishDigits(l.size.toString()) else "", r.mapIndexed { j, x -> poster(x, i * n + j, done) }) }
    }

    private fun poster(x: VodItem, i: Int, done: Set<String>, place: Int = 0): View =
        g.rowCard(card(x, i, done), if (g.tall) 104f else 116f, if (g.tall) 156f else 174f, place, { on(x) }) { open(x) }

    private fun fillGoing(b: LinearLayout) {
        b.removeAllViews()
        g.row(b, "بەردەوام بە لە سەیرکردن", VodData.going(this).take(20).mapIndexed { i, (x, e) ->
            val left = VodData.left(this, x.key(e))
            val s = (if (x.series) "ئەڵقەی " + kurdishDigits((x.eps.take(e + 1).count { p -> p.s == x.eps.getOrNull(e)?.s }).toString()) + " · " else "") + kurdishDigits(left.toString()) + " خولەک ماوە"
            g.rowCard(g.card(VodData.wide(x, e), x.title, i, VodData.part(this, x.key(e)), small = s), 202f, 116f, 0, { on(x) }) { play(x, e) }
        }, true)
    }

    // ---- «گەڕان»
    private fun find() {
        val side = g.dp(if (g.tall) 14f else 34f)
        val (bar, b) = VodSearch.bar(this) { q -> results(listOf(q)) }
        body.addView(bar, LinearLayout.LayoutParams(-1, -2).also { it.setMargins(side, g.dp(20f), side, 0) })
        box = b
        results(listOf(VodSearch.last))
        b.post { b.requestFocus() }
    }

    private fun results(heard: List<String>) {
        while (body.childCount > 1) body.removeViewAt(1)
        val l = VodSearch.find(VodData.shown(this), heard)
        val q = heard.firstOrNull { it.isNotBlank() }?.trim()
        say(if (q != null && l.isEmpty()) "هیچ شتێک نەدۆزرایەوە" else "")
        if (l.isNotEmpty()) grid(l, "ئەنجام")
        // N4: nothing found, so it may be asked for; the panel shows what was asked, and by how many.
        if (q == null || l.isNotEmpty()) return
        val b = g.button("داوای «$q» بکە", true) { t -> g.put(t, if (VodData.ask(this, q)) "داواکارییەکەت گەیشت، سوپاس" else "پێشتر داوات کردووە") }
        body.addView(b, LinearLayout.LayoutParams(-2, -2).also { it.gravity = Gravity.CENTER_HORIZONTAL; it.topMargin = g.dp(16f) })
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        if (req != VodSearch.HEAR) return
        val h = VodSearch.heard(data)
        if (h.isEmpty()) return
        box?.setText(h[0])
        results(h)
    }

    // ---- opening one
    private fun open(x: VodItem) = about(x)
    private fun about(x: VodItem) {
        if (x.series) VodEpisodes.show(this, x, { y -> about(y) }) { i -> play(x, i) } else VodInfo.show(this, x, { play(x, 0) }) { y -> about(y) }
    }

    private fun play(x: VodItem, ep: Int) {
        if (x.locked(ep)) return vodPremium(this, x)
        VodPlayActivity.start(this, x.id, ep)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // MENU: the list asked for again.
        if (keyCode == KeyEvent.KEYCODE_MENU) { load(true); return true }
        val x = if (currentFocus === flow) flowItem() else onIt
        if (x != null && currentFocus is FrameLayout) {
            // The yellow key (or 3): the trailer of the poster the remote is on; the blue one (or 4): its actors.
            if ((keyCode == KeyEvent.KEYCODE_PROG_YELLOW || keyCode == KeyEvent.KEYCODE_3) && x.trailer.isNotEmpty()) { VodPlayActivity.start(this, x.id, 0, true); return true }
            if (keyCode == KeyEvent.KEYCODE_PROG_BLUE || keyCode == KeyEvent.KEYCODE_4) { VodCast.show(this, x) { y -> about(y) }; return true }
        }
        return super.onKeyDown(keyCode, event)
    }
}
