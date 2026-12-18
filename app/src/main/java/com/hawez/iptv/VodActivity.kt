package com.hawez.iptv

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.widget.EditText
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import coil.load

// Hawez VOD, as sample V6: a slim menu on the right (the parts), and rows of posters; the poster the remote is on
// grows, with its name, year, a few words and «▶». OK on a film plays it (VodPlayActivity.kt); on a series it opens
// its episodes (VodEpisodes.kt); the yellow key plays its trailer. Rows: going on, «نوێ» (the last seven days),
// the collections of the panel, then the categories. Opened by OK held three seconds on a channel (OkHold.kt).
// N5: «پێشوەختە» and the week's top ten; N6: «کەناڵی ٩٠٠» (VodLiveActivity.kt).
class VodActivity : AppCompatActivity() {
    companion object {
        fun open(a: Activity) = a.startActivity(Intent(a, VodActivity::class.java))
        private const val Y = 0xFFFFD400.toInt()
        private const val INK = 0xFF0A1A44.toInt()
        private val GR = intArrayOf(0xFF7C2D12.toInt(), 0xFF1E3A8A.toInt(), 0xFF4C1D95.toInt(), 0xFF064E3B.toInt(), 0xFF7F1D1D.toInt(), 0xFF0C4A6E.toInt())
    }

    private var part = 0 // 0 home, then the categories in VodData.cats
    private lateinit var rail: LinearLayout
    private lateinit var body: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var title: TextView
    private lateinit var sub: TextView
    private lateinit var note: TextView
    private val tabs = ArrayList<TextView>()
    private var onIt: VodItem? = null
    private val find get() = VodData.cats.size + 1
    private var box: EditText? = null

    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()
    private fun text(s: String, sp: Float, c: Int = Color.WHITE, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.text = s
        t.setTextColor(c)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(t)
        return t
    }
    private fun round(c: Int, r: Float, stroke: Int = 0, sc: Int = 0) =
        GradientDrawable().also { it.setColor(c); it.cornerRadius = r * resources.displayMetrics.density; if (stroke > 0) it.setStroke(stroke, sc) }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val root = FrameLayout(this)
        root.background = GradientDrawable(GradientDrawable.Orientation.TR_BL, intArrayOf(0xFF0E1E48.toInt(), 0xFF060E26.toInt(), 0xFF040A1C.toInt()))
        // The menu on the right.
        rail = LinearLayout(this)
        rail.orientation = LinearLayout.VERTICAL
        rail.gravity = Gravity.CENTER_HORIZONTAL
        rail.setPadding(dp(10f), dp(22f), dp(10f), dp(22f))
        rail.background = round(0xCC08122E.toInt(), 0f)
        val logo = ImageView(this)
        logo.setImageResource(R.drawable.logo_h)
        rail.addView(logo, LinearLayout.LayoutParams(dp(46f), dp(46f)).also { it.bottomMargin = dp(20f) })
        val names = listOf("سەرەکی") + VodData.cats.map { it.second.removePrefix("فیلمی ") } + "گەڕان" + "کەناڵی ٩٠٠"
        names.forEachIndexed { i, n ->
            val t = text(n, 14f)
            t.gravity = Gravity.CENTER
            t.isFocusable = true
            t.setPadding(dp(6f), dp(8f), dp(6f), dp(8f))
            t.setOnClickListener { if (i > find) VodLiveActivity.start(this) else show(i) }
            t.setOnFocusChangeListener { _, _ -> paintTabs() }
            rail.addView(t, LinearLayout.LayoutParams(dp(104f), -2).also { it.bottomMargin = dp(6f) })
            tabs.add(t)
        }
        root.addView(rail, FrameLayout.LayoutParams(dp(124f), -1, Gravity.RIGHT))
        // The rows.
        scroll = ScrollView(this)
        scroll.isFillViewport = true
        scroll.isVerticalScrollBarEnabled = false
        body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        body.layoutDirection = View.LAYOUT_DIRECTION_RTL
        body.setPadding(dp(20f), dp(22f), dp(28f), dp(28f))
        title = text("Hawez VOD", 30f, bold = true)
        sub = text("", 14f, 0xFFA9B8E0.toInt())
        body.addView(title)
        body.addView(sub)
        note = text("…", 18f, 0xFFC9D3EE.toInt())
        note.gravity = Gravity.CENTER
        scroll.addView(body)
        root.addView(scroll, FrameLayout.LayoutParams(-1, -1).also { it.rightMargin = dp(124f) })
        root.addView(note, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).also { it.rightMargin = dp(124f) })
        setContentView(root)
        load(false)
    }

    override fun onResume() {
        super.onResume()
        // Back from a film: its place in «بەردەوامبوون» has changed.
        if (VodData.items.isNotEmpty() && body.childCount > 2) show(part, keep = true)
    }

    private fun load(again: Boolean) {
        VodData.load(this, again, { l ->
            if (l.isEmpty()) { note.text = "هێشتا هیچ فیلم و زنجیرەیەک نییە"; note.visibility = View.VISIBLE; Fonts.fit(note) }
            else show(part)
        }, { why -> note.text = why; note.visibility = View.VISIBLE; Fonts.fit(note) })
    }

    private fun paintTabs() {
        tabs.forEachIndexed { i, t ->
            val on = i == part
            t.setTextColor(if (on) INK else if (t.hasFocus()) Color.WHITE else 0xFF8EA2D6.toInt())
            t.typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            t.background = if (on) round(Y, 14f) else if (t.hasFocus()) round(0x33FFFFFF, 14f, dp(2f), Color.WHITE) else null
            Fonts.fit(t)
        }
    }

    // One part: the home (going on, the newest, then each category), or one category in rows of six.
    private fun show(p: Int, keep: Boolean = false) {
        val all = VodData.shown(this)
        part = p
        paintTabs()
        while (body.childCount > 2) body.removeViewAt(2)
        note.visibility = View.GONE
        var first: View? = null
        fun add(name: String, l: List<Pair<VodItem, Int>>) {
            if (l.isEmpty()) return
            val v = row(name, l)
            if (first == null) first = v
        }
        if (p == find) {
            title.text = "گەڕان"
            sub.text = "بنووسە یان «دەنگ» داگرە"
            val (bar, b) = VodSearch.bar(this) { q -> results(listOf(q)) }
            body.addView(bar, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(14f) })
            box = b
            first = b
            results(listOf(VodSearch.last))
        } else if (p == 0) {
            title.text = "Hawez VOD"
            sub.text = kurdishDigits(all.count { !it.series }.toString()) + " فیلم · " + kurdishDigits(all.count { it.series }.toString()) + " زنجیرە"
            add("بەردەوامبوون لە سەیرکردن", VodData.going(this))
            add("Premium · پێشوەختە", all.filter { it.soon }.map { it to 0 })
            val best = VodData.top.mapNotNull { id -> all.firstOrNull { it.id == id } }
            if (best.isNotEmpty()) row("باشترینەکانی ئەم هەفتەیە", best.map { it to 0 }, true).let { if (first == null) first = it }
            val fresh = all.filter { it.fresh }
            if (fresh.isNotEmpty()) add("نوێ", fresh.map { it to 0 }) else add("نوێترین", all.take(20).map { it to 0 })
            all.flatMap { it.coll }.distinct().forEach { c -> add(c, all.filter { c in it.coll }.map { it to 0 }) }
            VodData.cats.forEach { c -> add(c.second, all.filter { it.cat == c.first }.map { it to 0 }) }
        } else {
            val c = VodData.cats[p - 1]
            val l = all.filter { it.cat == c.first }
            title.text = c.second
            sub.text = kurdishDigits(l.size.toString()) + " دانە"
            l.chunked(6).forEachIndexed { i, g -> add(if (i == 0) "هەمووی" else "", g.map { it to 0 }) }
            if (l.isEmpty()) { note.text = "لەم بەشەدا هێشتا هیچ نییە"; note.visibility = View.VISIBLE }
        }
        Fonts.fit(title); Fonts.fit(sub); Fonts.fit(note)
        if (!keep) { scroll.scrollTo(0, 0); (first ?: tabs[p]).post { (first ?: tabs[p]).requestFocus() } }
    }

    // «گەڕان»: the films that answer, in rows of six under the box.
    private fun results(heard: List<String>) {
        while (body.childCount > 3) body.removeViewAt(3)
        val l = VodSearch.find(VodData.shown(this), heard)
        val asked = heard.any { it.isNotBlank() }
        note.text = "هیچ شتێک نەدۆزرایەوە"
        note.visibility = if (asked && l.isEmpty()) View.VISIBLE else View.GONE
        Fonts.fit(note)
        l.chunked(6).forEachIndexed { i, g -> row(if (i == 0) kurdishDigits(l.size.toString()) + " ئەنجام" else "", g.map { it to 0 }) }
        // N4: nothing found, so it may be asked for; the panel shows what was asked, and by how many.
        val q = heard.firstOrNull { it.isNotBlank() }?.trim() ?: return
        if (l.isNotEmpty()) return
        val b = text("داوای «$q» بکە", 16f, INK, true)
        b.isFocusable = true
        b.setPadding(dp(18f), dp(10f), dp(18f), dp(10f))
        b.background = round(Y, 12f)
        b.setOnFocusChangeListener { v, has -> v.background = if (has) round(Y, 12f, dp(3f), Color.WHITE) else round(Y, 12f) }
        b.setOnClickListener { b.text = if (VodData.ask(this, q)) "داواکارییەکەت گەیشت، سوپاس" else "پێشتر داوات کردووە"; Fonts.fit(b) }
        body.addView(b, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = dp(16f) })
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

    // A row: its name with the yellow mark, and its posters from right to left. Gives back its first poster.
    private fun row(name: String, l: List<Pair<VodItem, Int>>, ranked: Boolean = false): View? {
        if (name.isNotEmpty()) {
            val h = LinearLayout(this)
            h.gravity = Gravity.CENTER_VERTICAL
            val bar = View(this)
            bar.background = round(Y, 2f)
            h.addView(bar, LinearLayout.LayoutParams(dp(4f), dp(20f)).also { it.marginEnd = dp(8f) })
            h.addView(text(name, 17f))
            body.addView(h, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(18f); it.bottomMargin = dp(8f) })
        }
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        hs.clipToPadding = false
        hs.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val line = LinearLayout(this)
        line.layoutDirection = View.LAYOUT_DIRECTION_RTL
        line.setPadding(dp(4f), dp(6f), dp(4f), dp(6f))
        var first: View? = null
        l.forEachIndexed { i, (it, ep) ->
            val c = card(it, ep, i)
            if (first == null) first = c
            if (!ranked) { line.addView(c); return@forEachIndexed }
            // N5: its place, a big outlined number.
            val n = TextView(this)
            n.text = (i + 1).toString()
            n.setTextColor(Y)
            n.setTextSize(TypedValue.COMPLEX_UNIT_SP, 92f)
            n.typeface = Typeface.DEFAULT_BOLD
            n.includeFontPadding = false
            n.paint.style = Paint.Style.STROKE
            n.paint.strokeWidth = dp(3f).toFloat()
            val w = LinearLayout(this)
            w.gravity = Gravity.BOTTOM
            w.addView(n, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginEnd = -dp(16f) })
            w.addView(c)
            line.addView(w, LinearLayout.LayoutParams(-2, -1).also { m -> m.marginStart = dp(10f) })
        }
        hs.addView(line)
        body.addView(hs, LinearLayout.LayoutParams(-1, dp(248f)).also { if (name.isEmpty()) it.topMargin = dp(10f) })
        return first
    }

    // A poster. On the remote it grows and tells what it is.
    private fun card(it: VodItem, ep: Int, i: Int): View {
        val w = dp(150f)
        val big = dp(400f)
        val c = FrameLayout(this)
        c.isFocusable = true
        c.background = round(GR[i % GR.size], 12f)
        if (android.os.Build.VERSION.SDK_INT >= 21) c.clipToOutline = true
        val img = ImageView(this)
        img.scaleType = ImageView.ScaleType.CENTER_CROP
        if (it.poster.isNotEmpty()) img.load(it.poster) { crossfade(true) }
        c.addView(img, FrameLayout.LayoutParams(-1, -1))
        val shade = View(this)
        shade.background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xE6000000.toInt(), 0x00000000))
        c.addView(shade, FrameLayout.LayoutParams(-1, dp(90f), Gravity.BOTTOM))
        val name = text(it.title, 14f, bold = true)
        name.maxLines = 2
        name.ellipsize = TextUtils.TruncateAt.END
        name.setPadding(dp(10f), 0, dp(10f), dp(12f))
        c.addView(name, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        if (it.pay) {
            val p = text("$", 14f, INK, true)
            p.gravity = Gravity.CENTER
            p.background = round(Y, 99f)
            c.addView(p, FrameLayout.LayoutParams(dp(26f), dp(26f), Gravity.TOP or Gravity.LEFT).also { m -> m.setMargins(dp(8f), dp(8f), 0, 0) })
        }
        if (it.soon || it.fresh) {
            val n = text(if (it.soon) "$ زووتر" else "نوێ", 12f, INK, true)
            n.background = round(Y, 6f)
            n.setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
            c.addView(n, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.RIGHT).also { m -> m.setMargins(0, dp(8f), dp(8f), 0) })
        }
        val done = VodData.part(this, it.key(ep))
        if (done > 0f) {
            val track = FrameLayout(this)
            track.background = ColorDrawable(0x55FFFFFF)
            val f = View(this)
            f.background = ColorDrawable(Y)
            track.addView(f, FrameLayout.LayoutParams(0, -1, Gravity.RIGHT))
            track.post { f.layoutParams = FrameLayout.LayoutParams((track.width * done).toInt(), -1, Gravity.RIGHT) }
            c.addView(track, FrameLayout.LayoutParams(-1, dp(4f), Gravity.BOTTOM))
        }
        // What is told when the remote is on it.
        val info = LinearLayout(this)
        info.orientation = LinearLayout.VERTICAL
        info.layoutDirection = View.LAYOUT_DIRECTION_RTL
        info.gravity = Gravity.BOTTOM
        info.setPadding(dp(18f), dp(16f), dp(18f), dp(16f))
        info.background = GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT, intArrayOf(0xF0060E26.toInt(), 0xB0060E26.toInt(), 0x00060E26))
        info.visibility = View.GONE
        info.addView(text(it.title, 22f, bold = true))
        val meta = (if (it.year > 0) kurdishDigits(it.year.toString()) + " · " else "") + VodData.catName(it.cat) +
            (if (it.series) " · " + kurdishDigits(it.eps.size.toString()) + " ئەڵقە" else "") + (if (it.series && ep > 0) " · ئەڵقەی " + kurdishDigits((ep + 1).toString()) else "")
        info.addView(text(meta, 13f, 0xFFC9D3EE.toInt()), LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = dp(4f) })
        if (it.desc.isNotEmpty()) {
            val d = text(it.desc, 13f, 0xFFE2E8F5.toInt())
            d.maxLines = 3
            d.ellipsize = TextUtils.TruncateAt.END
            info.addView(d, LinearLayout.LayoutParams(dp(300f), -2).also { m -> m.topMargin = dp(8f) })
        }
        val go = text("▶  " + (if (done > 0f) "بەردەوامبوون" else if (it.series) "ئەڵقەکان" else "سەیرکردن"), 15f, INK, true)
        go.background = round(Y, 10f)
        go.setPadding(dp(16f), dp(8f), dp(16f), dp(8f))
        val keys = LinearLayout(this)
        keys.gravity = Gravity.CENTER_VERTICAL
        keys.addView(go)
        if (it.trailer.isNotEmpty()) {
            val tr = text("ترەیلەر", 13f, Color.WHITE, true)
            tr.setCompoundDrawablesRelativeWithIntrinsicBounds(round(Y, 3f).also { d -> d.setSize(dp(12f), dp(12f)) }, null, null, null)
            tr.compoundDrawablePadding = dp(6f)
            keys.addView(tr, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginStart = dp(14f) })
        }
        info.addView(keys, LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = dp(12f) })
        c.addView(info, FrameLayout.LayoutParams(-1, -1))
        c.setOnFocusChangeListener { v, has ->
            val lp = v.layoutParams
            ValueAnimator.ofInt(lp.width, if (has) big else w).apply {
                duration = 180
                addUpdateListener { a -> lp.width = a.animatedValue as Int; v.layoutParams = lp }
                start()
            }
            info.visibility = if (has) View.VISIBLE else View.GONE
            name.visibility = if (has) View.GONE else View.VISIBLE
            (v as FrameLayout).foreground = if (has) round(0, 12f, dp(3f), Y) else null
            if (has) onIt = it
        }
        c.setOnClickListener { _ -> open(it, ep) }
        c.layoutParams = LinearLayout.LayoutParams(w, -1).also { m -> m.marginStart = dp(7f); m.marginEnd = dp(7f) }
        return c
    }

    private fun open(it: VodItem, ep: Int) {
        if (!it.series) return play(it, 0)
        // A series left halfway goes on at its episode; else its episodes are shown.
        if (VodData.part(this, it.key(ep)) > 0f) return play(it, ep)
        VodEpisodes.show(this, it) { i -> play(it, i) }
    }

    private fun play(it: VodItem, ep: Int) {
        if (it.locked(ep)) return premium(it)
        VodPlayActivity.start(this, it.id, ep)
    }

    private fun premium(it: VodItem) {
        val head = LinearLayout(this)
        head.gravity = Gravity.CENTER_VERTICAL
        head.layoutDirection = View.LAYOUT_DIRECTION_RTL
        head.addView(Trial.coin(this, 64f, 34f))
        head.addView(Trial.text(this, it.title, 22f, Color.WHITE, true), LinearLayout.LayoutParams(-2, -2).also { m -> m.marginStart = Trial.dp(this, 14f) })
        val why = if (it.soon && it.early.length == 10) "بۆ Premium ئێستا · بۆ هەمووان " + kurdishDigits(it.early.substring(8).trimStart('0')) + "ی " +
            kurdishDigits(it.early.substring(5, 7).trimStart('0')) else "ئەمە تەنها بۆ بەشداربووانی 💎 Premiumـە"
        Trial.window(this, "فیلمی Premium", "PREMIUM", head, why, "بۆ کڕینی Premium پەیوەندیمان پێوە بکە", null, "گەڕانەوە")
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // MENU: the list asked for again.
        if (keyCode == KeyEvent.KEYCODE_MENU) { load(true); return true }
        // The yellow key (or 3): the trailer of the poster the remote is on.
        if (keyCode == KeyEvent.KEYCODE_PROG_YELLOW || keyCode == KeyEvent.KEYCODE_3) {
            val t = onIt
            if (t != null && t.trailer.isNotEmpty() && currentFocus is FrameLayout) { VodPlayActivity.start(this, t.id, 0, true); return true }
        }
        return super.onKeyDown(keyCode, event)
    }
})
        // The rows.
        scroll = ScrollView(this)
        scroll.isFillViewport = true
        scroll.isVerticalScrollBarEnabled = false
        body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        body.layoutDirection = View.LAYOUT_DIRECTION_RTL
        body.setPadding(dp(20f), dp(22f), dp(28f), dp(28f))
        title = text("Hawez VOD", 30f, bold = true)
        sub = text("", 14f, 0xFFA9B8E0.toInt())
        body.addView(title)
        body.addView(sub)
        note = text("…", 18f, 0xFFC9D3EE.toInt())
        note.gravity = Gravity.CENTER
        scroll.addView(body)
        root.addView(scroll, FrameLayout.LayoutParams(-1, -1).also { it.rightMargin = dp(124f) })
        root.addView(note, FrameLayout.LayoutParams(-1, -2, Gravity.CENTER).also { it.rightMargin = dp(124f) })
        setContentView(root)
        load(false)
    }

    override fun onResume() {
        super.onResume()
        // Back from a film: its place in «بەردەوامبوون» has changed.
        if (VodData.items.isNotEmpty() && body.childCount > 2) show(part, keep = true)
    }

    private fun load(again: Boolean) {
        VodData.load(this, again, { l ->
            if (l.isEmpty()) { note.text = "هێشتا هیچ فیلم و زنجیرەیەک نییە"; note.visibility = View.VISIBLE; Fonts.fit(note) }
            else show(part)
        }, { why -> note.text = why; note.visibility = View.VISIBLE; Fonts.fit(note) })
    }

    private fun paintTabs() {
        tabs.forEachIndexed { i, t ->
            val on = i == part
            t.setTextColor(if (on) INK else if (t.hasFocus()) Color.WHITE else 0xFF8EA2D6.toInt())
            t.typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            t.background = if (on) round(Y, 14f) else if (t.hasFocus()) round(0x33FFFFFF, 14f, dp(2f), Color.WHITE) else null
            Fonts.fit(t)
        }
    }

    // One part: the home (going on, the newest, then each category), or one category in rows of six.
    private fun show(p: Int, keep: Boolean = false) {
        val all = VodData.shown(this)
        part = p
        paintTabs()
        while (body.childCount > 2) body.removeViewAt(2)
        note.visibility = View.GONE
        var first: View? = null
        fun add(name: String, l: List<Pair<VodItem, Int>>) {
            if (l.isEmpty()) return
            val v = row(name, l)
            if (first == null) first = v
        }
        if (p == find) {
            title.text = "گەڕان"
            sub.text = "بنووسە یان «دەنگ» داگرە"
            val (bar, b) = VodSearch.bar(this) { q -> results(listOf(q)) }
            body.addView(bar, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(14f) })
            box = b
            first = b
            results(listOf(VodSearch.last))
        } else if (p == 0) {
            title.text = "Hawez VOD"
            sub.text = kurdishDigits(all.count { !it.series }.toString()) + " فیلم · " + kurdishDigits(all.count { it.series }.toString()) + " زنجیرە"
            add("بەردەوامبوون لە سەیرکردن", VodData.going(this))
            val fresh = all.filter { it.fresh }
            if (fresh.isNotEmpty()) add("نوێ", fresh.map { it to 0 }) else add("نوێترین", all.take(20).map { it to 0 })
            all.flatMap { it.coll }.distinct().forEach { c -> add(c, all.filter { c in it.coll }.map { it to 0 }) }
            VodData.cats.forEach { c -> add(c.second, all.filter { it.cat == c.first }.map { it to 0 }) }
        } else {
            val c = VodData.cats[p - 1]
            val l = all.filter { it.cat == c.first }
            title.text = c.second
            sub.text = kurdishDigits(l.size.toString()) + " دانە"
            l.chunked(6).forEachIndexed { i, g -> add(if (i == 0) "هەمووی" else "", g.map { it to 0 }) }
            if (l.isEmpty()) { note.text = "لەم بەشەدا هێشتا هیچ نییە"; note.visibility = View.VISIBLE }
        }
        Fonts.fit(title); Fonts.fit(sub); Fonts.fit(note)
        if (!keep) { scroll.scrollTo(0, 0); (first ?: tabs[p]).post { (first ?: tabs[p]).requestFocus() } }
    }

    // «گەڕان»: the films that answer, in rows of six under the box.
    private fun results(heard: List<String>) {
        while (body.childCount > 3) body.removeViewAt(3)
        val l = VodSearch.find(VodData.shown(this), heard)
        val asked = heard.any { it.isNotBlank() }
        note.text = "هیچ شتێک نەدۆزرایەوە"
        note.visibility = if (asked && l.isEmpty()) View.VISIBLE else View.GONE
        Fonts.fit(note)
        l.chunked(6).forEachIndexed { i, g -> row(if (i == 0) kurdishDigits(l.size.toString()) + " ئەنجام" else "", g.map { it to 0 }) }
        // N4: nothing found, so it may be asked for; the panel shows what was asked, and by how many.
        val q = heard.firstOrNull { it.isNotBlank() }?.trim() ?: return
        if (l.isNotEmpty()) return
        val b = text("داوای «$q» بکە", 16f, INK, true)
        b.isFocusable = true
        b.setPadding(dp(18f), dp(10f), dp(18f), dp(10f))
        b.background = round(Y, 12f)
        b.setOnFocusChangeListener { v, has -> v.background = if (has) round(Y, 12f, dp(3f), Color.WHITE) else round(Y, 12f) }
        b.setOnClickListener { b.text = if (VodData.ask(this, q)) "داواکارییەکەت گەیشت، سوپاس" else "پێشتر داوات کردووە"; Fonts.fit(b) }
        body.addView(b, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = dp(16f) })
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

    // A row: its name with the yellow mark, and its posters from right to left. Gives back its first poster.
    private fun row(name: String, l: List<Pair<VodItem, Int>>): View? {
        if (name.isNotEmpty()) {
            val h = LinearLayout(this)
            h.gravity = Gravity.CENTER_VERTICAL
            val bar = View(this)
            bar.background = round(Y, 2f)
            h.addView(bar, LinearLayout.LayoutParams(dp(4f), dp(20f)).also { it.marginEnd = dp(8f) })
            h.addView(text(name, 17f))
            body.addView(h, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(18f); it.bottomMargin = dp(8f) })
        }
        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        hs.clipToPadding = false
        hs.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val line = LinearLayout(this)
        line.layoutDirection = View.LAYOUT_DIRECTION_RTL
        line.setPadding(dp(4f), dp(6f), dp(4f), dp(6f))
        var first: View? = null
        l.forEachIndexed { i, (it, ep) -> val c = card(it, ep, i); line.addView(c); if (first == null) first = c }
        hs.addView(line)
        body.addView(hs, LinearLayout.LayoutParams(-1, dp(248f)).also { if (name.isEmpty()) it.topMargin = dp(10f) })
        return first
    }

    // A poster. On the remote it grows and tells what it is.
    private fun card(it: VodItem, ep: Int, i: Int): View {
        val w = dp(150f)
        val big = dp(400f)
        val c = FrameLayout(this)
        c.isFocusable = true
        c.background = round(GR[i % GR.size], 12f)
        if (android.os.Build.VERSION.SDK_INT >= 21) c.clipToOutline = true
        val img = ImageView(this)
        img.scaleType = ImageView.ScaleType.CENTER_CROP
        if (it.poster.isNotEmpty()) img.load(it.poster) { crossfade(true) }
        c.addView(img, FrameLayout.LayoutParams(-1, -1))
        val shade = View(this)
        shade.background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xE6000000.toInt(), 0x00000000))
        c.addView(shade, FrameLayout.LayoutParams(-1, dp(90f), Gravity.BOTTOM))
        val name = text(it.title, 14f, bold = true)
        name.maxLines = 2
        name.ellipsize = TextUtils.TruncateAt.END
        name.setPadding(dp(10f), 0, dp(10f), dp(12f))
        c.addView(name, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        if (it.pay) {
            val p = text("$", 14f, INK, true)
            p.gravity = Gravity.CENTER
            p.background = round(Y, 99f)
            c.addView(p, FrameLayout.LayoutParams(dp(26f), dp(26f), Gravity.TOP or Gravity.LEFT).also { m -> m.setMargins(dp(8f), dp(8f), 0, 0) })
        }
        if (it.fresh) {
            val n = text("نوێ", 12f, INK, true)
            n.background = round(Y, 6f)
            n.setPadding(dp(8f), dp(2f), dp(8f), dp(2f))
            c.addView(n, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.RIGHT).also { m -> m.setMargins(0, dp(8f), dp(8f), 0) })
        }
        val done = VodData.part(this, it.key(ep))
        if (done > 0f) {
            val track = FrameLayout(this)
            track.background = ColorDrawable(0x55FFFFFF)
            val f = View(this)
            f.background = ColorDrawable(Y)
            track.addView(f, FrameLayout.LayoutParams(0, -1, Gravity.RIGHT))
            track.post { f.layoutParams = FrameLayout.LayoutParams((track.width * done).toInt(), -1, Gravity.RIGHT) }
            c.addView(track, FrameLayout.LayoutParams(-1, dp(4f), Gravity.BOTTOM))
        }
        // What is told when the remote is on it.
        val info = LinearLayout(this)
        info.orientation = LinearLayout.VERTICAL
        info.layoutDirection = View.LAYOUT_DIRECTION_RTL
        info.gravity = Gravity.BOTTOM
        info.setPadding(dp(18f), dp(16f), dp(18f), dp(16f))
        info.background = GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT, intArrayOf(0xF0060E26.toInt(), 0xB0060E26.toInt(), 0x00060E26))
        info.visibility = View.GONE
        info.addView(text(it.title, 22f, bold = true))
        val meta = (if (it.year > 0) kurdishDigits(it.year.toString()) + " · " else "") + VodData.catName(it.cat) +
            (if (it.series) " · " + kurdishDigits(it.eps.size.toString()) + " ئەڵقە" else "") + (if (it.series && ep > 0) " · ئەڵقەی " + kurdishDigits((ep + 1).toString()) else "")
        info.addView(text(meta, 13f, 0xFFC9D3EE.toInt()), LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = dp(4f) })
        if (it.desc.isNotEmpty()) {
            val d = text(it.desc, 13f, 0xFFE2E8F5.toInt())
            d.maxLines = 3
            d.ellipsize = TextUtils.TruncateAt.END
            info.addView(d, LinearLayout.LayoutParams(dp(300f), -2).also { m -> m.topMargin = dp(8f) })
        }
        val go = text("▶  " + (if (done > 0f) "بەردەوامبوون" else if (it.series) "ئەڵقەکان" else "سەیرکردن"), 15f, INK, true)
        go.background = round(Y, 10f)
        go.setPadding(dp(16f), dp(8f), dp(16f), dp(8f))
        val keys = LinearLayout(this)
        keys.gravity = Gravity.CENTER_VERTICAL
        keys.addView(go)
        if (it.trailer.isNotEmpty()) {
            val tr = text("ترەیلەر", 13f, Color.WHITE, true)
            tr.setCompoundDrawablesRelativeWithIntrinsicBounds(round(Y, 3f).also { d -> d.setSize(dp(12f), dp(12f)) }, null, null, null)
            tr.compoundDrawablePadding = dp(6f)
            keys.addView(tr, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginStart = dp(14f) })
        }
        info.addView(keys, LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = dp(12f) })
        c.addView(info, FrameLayout.LayoutParams(-1, -1))
        c.setOnFocusChangeListener { v, has ->
            val lp = v.layoutParams
            ValueAnimator.ofInt(lp.width, if (has) big else w).apply {
                duration = 180
                addUpdateListener { a -> lp.width = a.animatedValue as Int; v.layoutParams = lp }
                start()
            }
            info.visibility = if (has) View.VISIBLE else View.GONE
            name.visibility = if (has) View.GONE else View.VISIBLE
            (v as FrameLayout).foreground = if (has) round(0, 12f, dp(3f), Y) else null
            if (has) onIt = it
        }
        c.setOnClickListener { _ -> open(it, ep) }
        c.layoutParams = LinearLayout.LayoutParams(w, -1).also { m -> m.marginStart = dp(7f); m.marginEnd = dp(7f) }
        return c
    }

    private fun open(it: VodItem, ep: Int) {
        if (!it.series) return play(it, 0)
        // A series left halfway goes on at its episode; else its episodes are shown.
        if (VodData.part(this, it.key(ep)) > 0f) return play(it, ep)
        VodEpisodes.show(this, it) { i -> play(it, i) }
    }

    private fun play(it: VodItem, ep: Int) {
        if (it.locked(ep)) return premium(it)
        VodPlayActivity.start(this, it.id, ep)
    }

    private fun premium(it: VodItem) {
        val head = LinearLayout(this)
        head.gravity = Gravity.CENTER_VERTICAL
        head.layoutDirection = View.LAYOUT_DIRECTION_RTL
        head.addView(Trial.coin(this, 64f, 34f))
        head.addView(Trial.text(this, it.title, 22f, Color.WHITE, true), LinearLayout.LayoutParams(-2, -2).also { m -> m.marginStart = Trial.dp(this, 14f) })
        Trial.window(this, "فیلمی Premium", "PREMIUM", head, "ئەمە تەنها بۆ بەشداربووانی 💎 Premiumـە", "بۆ کڕینی Premium پەیوەندیمان پێوە بکە", null, "گەڕانەوە")
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        // MENU: the list asked for again.
        if (keyCode == KeyEvent.KEYCODE_MENU) { load(true); return true }
        // The yellow key (or 3): the trailer of the poster the remote is on.
        if (keyCode == KeyEvent.KEYCODE_PROG_YELLOW || keyCode == KeyEvent.KEYCODE_3) {
            val t = onIt
            if (t != null && t.trailer.isNotEmpty() && currentFocus?.parent?.parent is HorizontalScrollView) { VodPlayActivity.start(this, t.id, 0, true); return true }
        }
        return super.onKeyDown(keyCode, event)
    }
}
