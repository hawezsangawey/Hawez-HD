package com.hawez.iptv

import android.app.AlertDialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

// What Hawez Web keeps on the TV: the favourite sites (yellow key), the sites seen last, and the tiles of the
// start page (the favourites, then a few usual sites until they are taken away).
object WebStore {
    class Site(val title: String, val url: String)

    val DEFAULTS = listOf(Site("Google", "https://www.google.com"), Site("YouTube", "https://www.youtube.com"),
        Site("Rudaw", "https://www.rudaw.net"), Site("Kurdistan24", "https://www.kurdistan24.net"),
        Site("Wikipedia", "https://www.wikipedia.org"), Site("کەشوهەوا", "https://www.google.com/search?q=weather"))
    private val COLORS = listOf("#4285F4", "#EF4444", "#0EA5E9", "#F59E0B", "#64748B", "#22C55E", "#A855F7", "#2563EB", "#EC4899", "#14B8A6")

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)

    private fun read(c: Context, key: String): MutableList<Site> {
        val out = ArrayList<Site>()
        try {
            val a = JSONArray(prefs(c).getString(key, "[]"))
            for (i in 0 until a.length()) a.getJSONObject(i).let { out.add(Site(it.optString("t"), it.optString("u"))) }
        } catch (_: Exception) {}
        return out
    }

    private fun write(c: Context, key: String, list: List<Site>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("t", it.title).put("u", it.url)) }
        prefs(c).edit().putString(key, a.toString()).apply()
    }

    fun marks(c: Context) = read(c, "web_marks")
    fun marked(c: Context, url: String) = marks(c).any { it.url == url }

    // A favourite or not; returns whether it is one now.
    fun mark(c: Context, title: String, url: String): Boolean {
        val m = marks(c)
        val had = m.removeAll { it.url == url }
        if (!had) m.add(0, Site(title.ifBlank { host(url) }, url))
        write(c, "web_marks", m)
        return !had
    }

    fun history(c: Context) = read(c, "web_hist")

    fun visit(c: Context, title: String?, url: String?) {
        if (url.isNullOrBlank() || !url.startsWith("http")) return
        val h = history(c)
        h.removeAll { it.url == url }
        h.add(0, Site(title.orEmpty().ifBlank { host(url) }, url))
        write(c, "web_hist", h.take(150))
    }

    fun forget(c: Context, url: String) = write(c, "web_hist", history(c).filter { it.url != url })
    fun clearHistory(c: Context) = write(c, "web_hist", emptyList())

    // The tiles of the start page.
    fun dials(c: Context): List<Site> {
        val off = prefs(c).getStringSet("web_dials_off", emptySet()) ?: emptySet()
        return (marks(c) + DEFAULTS.filter { it.url !in off }).distinctBy { it.url }.take(14)
    }

    fun removeDial(c: Context, url: String) {
        write(c, "web_marks", marks(c).filter { it.url != url })
        val off = (prefs(c).getStringSet("web_dials_off", emptySet()) ?: emptySet()).toMutableSet()
        off.add(url)
        prefs(c).edit().putStringSet("web_dials_off", off).apply()
    }

    fun host(url: String) = try { Uri.parse(url).host?.removePrefix("www.") ?: url } catch (_: Exception) { url }
    fun color(url: String) = Color.parseColor(COLORS[Math.abs(host(url).hashCode()) % COLORS.size])
    fun letter(s: Site) = (s.title.firstOrNull { it.isLetterOrDigit() } ?: '•').uppercaseChar().toString()
}

// The start page of Hawez Web (sample B1): the name, a search box, and the tiles of the favourite sites.
// OK opens a tile; OK held takes it away.
object WebStart {
    fun make(a: WebActivity): ScrollView {
        val sc = ScrollView(a)
        sc.isVerticalScrollBarEnabled = false
        sc.isFillViewport = true
        return sc
    }

    fun fill(a: WebActivity, sc: ScrollView) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val y = Color.parseColor("#FFD400")
        val ink = Color.parseColor("#0A1A44")
        fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
            it.text = s; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); it.setTextColor(col); it.maxLines = 1
            it.gravity = Gravity.CENTER; if (bold) it.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(it)
        }
        sc.removeAllViews()
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_HORIZONTAL
        col.setPadding(px(50f), px(24f), px(50f), px(24f))
        val name = LinearLayout(a)
        name.gravity = Gravity.CENTER
        name.layoutDirection = View.LAYOUT_DIRECTION_LTR
        name.addView(word("Hawez ", 30f, Color.WHITE, true))
        name.addView(word("Web", 30f, y, true))
        name.addView(ImageView(a).also { it.setImageResource(R.drawable.logo_h) }, LinearLayout.LayoutParams(px(40f), px(37f)).also { it.leftMargin = px(14f) })
        col.addView(name)

        // The search box: OK opens the address window.
        val box = LinearLayout(a)
        box.gravity = Gravity.CENTER_VERTICAL
        box.layoutDirection = View.LAYOUT_DIRECTION_RTL
        box.setPadding(px(18f), 0, px(18f), 0)
        val icon = HomeIcon("search", y)
        box.addView(ImageView(a).also { it.setImageDrawable(icon) }, LinearLayout.LayoutParams(px(20f), px(20f)))
        val hint = word("چی دەگەڕێیت؟ یان ناونیشانی ماڵپەڕ", 15f, 0xB3FFFFFF.toInt())
        box.addView(hint, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(10f) })
        a.focusable(box, 23f, listOf(hint), listOf(icon), 0x14FFFFFF) { a.askAddress() }
        col.addView(box, LinearLayout.LayoutParams(px(520f), px(46f)).also { it.topMargin = px(16f) })

        val label = word("▍ ماڵپەڕە دڵخوازەکان", 15f)
        label.gravity = Gravity.START
        col.addView(label, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(26f); it.bottomMargin = px(8f) })

        val grid = GridLayout(a)
        grid.columnCount = 5
        grid.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val w = (a.resources.displayMetrics.widthPixels - px(100f)) / 5 - px(12f)
        fun cell(v: View) = grid.addView(v, GridLayout.LayoutParams().also { it.width = w; it.height = px(96f); it.setMargins(px(6f), px(6f), px(6f), px(6f)) })
        for (s in WebStore.dials(a)) {
            val t = LinearLayout(a)
            t.orientation = LinearLayout.VERTICAL
            t.gravity = Gravity.CENTER
            val c = WebStore.color(s.url)
            val dot = word(WebStore.letter(s), 20f, Color.WHITE, true)
            val round = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(c) }
            dot.background = round
            t.addView(dot, LinearLayout.LayoutParams(px(44f), px(44f)))
            val n = word(s.title, 13f, Color.WHITE, true)
            t.addView(n, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(8f) })
            a.focusable(t, 14f, listOf(n), emptyList(), 0x10FFFFFF) { a.go(s.url) }
            t.setOnFocusChangeListener { _, has ->
                n.setTextColor(if (has) ink else Color.WHITE)
                round.setColor(if (has) ink else c); dot.setTextColor(if (has) y else Color.WHITE)
            }
            t.setOnLongClickListener {
                AlertDialog.Builder(a).setTitle(s.title).setMessage("لە پەڕەی سەرەتا لاببرێت؟")
                    .setPositiveButton("لابردن") { _, _ -> WebStore.removeDial(a, s.url); fill(a, sc) }
                    .setNegativeButton("نەخێر", null).show()
                true
            }
            cell(t)
        }
        val add = LinearLayout(a)
        add.orientation = LinearLayout.VERTICAL
        add.gravity = Gravity.CENTER
        val plus = HomeIcon("plus", y)
        add.addView(ImageView(a).also { it.setImageDrawable(plus) }, LinearLayout.LayoutParams(px(30f), px(30f)))
        val an = word("زیادکردن", 13f)
        add.addView(an, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(8f) })
        add.background = GradientDrawable().also { it.cornerRadius = 14 * dp; it.setStroke(px(2f), 0x6678AAFF, px(8f).toFloat(), px(5f).toFloat()) }
        a.focusable(add, 14f, listOf(an), listOf(plus)) { Toastish.say(a, "لە هەر ماڵپەڕێک دوگمەی زەرد لێبدە، دەچێتە ئێرە") }
        cell(add)
        col.addView(grid)
        sc.addView(col)
        sc.post { box.requestFocus() }
    }
}

// The yellow pointer drawn over the page of Hawez Web (Web.kt); the arrows move it.
class WebPointer(c: Context) : View(c) {
    private val d = c.resources.displayMetrics.density
    var cx = -1f
    var cy = -1f
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).also { it.style = Paint.Style.STROKE; it.strokeWidth = 2 * d; it.color = 0xCCFFD400.toInt() }
    private val glow = Paint(Paint.ANTI_ALIAS_FLAG).also { it.color = 0x26FFD400 }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).also { it.color = Color.parseColor("#FFD400") }
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).also { it.style = Paint.Style.STROKE; it.strokeWidth = 1.4f; it.color = Color.parseColor("#0A1A44"); it.strokeJoin = Paint.Join.ROUND }
    private val arrow = Path().also { it.moveTo(0f, 0f); it.lineTo(17f, 9f); it.lineTo(9.5f, 11.3f); it.lineTo(6.5f, 19f); it.close() }

    override fun onDraw(c: Canvas) {
        if (cx < 0) { cx = width / 2f; cy = height / 2f }
        c.drawCircle(cx, cy, 16 * d, glow)
        c.drawCircle(cx, cy, 16 * d, ring)
        c.save()
        c.translate(cx, cy)
        c.scale(d * 1.2f, d * 1.2f)
        c.drawPath(arrow, fill)
        c.drawPath(arrow, edge)
        c.restore()
    }
}
