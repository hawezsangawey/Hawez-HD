package com.hawez.iptv

import android.app.DownloadManager
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// The windows of Hawez Web (Web.kt), in the receiver's blue: the menu (B4), the tabs (B5), the favourites and the
// sites seen, and the address with what was seen before (B3).
object WebMenu {
    // A receiver window: a blue bar with its name and English name, a yellow line, and its body.
    private fun window(a: WebActivity, title: String, en: String, w: Int, h: Int, gravity: Int): Pair<Dialog, LinearLayout> {
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val v = LinearLayout(a)
        v.orientation = LinearLayout.VERTICAL
        v.layoutDirection = View.LAYOUT_DIRECTION_RTL
        v.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFA122860.toInt(), 0xFC081230.toInt())).also {
            it.cornerRadius = 14 * a.dp; it.setStroke(a.px(1f), 0x5978AAFF)
        }
        v.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(a.px(14f), 0, a.px(14f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(a.word(title, 15f))
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(a.word(en, 11f, 0xCCFFFFFF.toInt()))
        v.addView(bar, LinearLayout.LayoutParams(-1, a.px(36f)))
        v.addView(View(a).also { it.setBackgroundColor(a.y) }, LinearLayout.LayoutParams(-1, a.px(2f)))
        val body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(a.px(8f), a.px(6f), a.px(8f), a.px(8f))
        val sc = ScrollView(a)
        sc.isVerticalScrollBarEnabled = false
        sc.addView(body)
        v.addView(sc)
        d.setContentView(v)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setDimAmount(0.55f)
        d.window?.setGravity(gravity)
        d.setOnShowListener { d.window?.setLayout(w, h) }
        return d to body
    }

    // A row: an icon, a name and a value; ◀ ▶ for a value that steps.
    private fun row(a: WebActivity, body: LinearLayout, icon: String, name: String, value: String = "", side: ((Int) -> String)? = null, ok: () -> Unit): TextView {
        val r = LinearLayout(a)
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(a.px(14f), 0, a.px(14f), 0)
        val ic = HomeIcon(icon, Color.WHITE)
        r.addView(ImageView(a).also { it.setImageDrawable(ic) }, LinearLayout.LayoutParams(a.px(18f), a.px(18f)))
        val n = a.word(name, 14f)
        r.addView(n, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = a.px(12f) })
        val v = a.word(value, 13f, 0xCCFFFFFF.toInt())
        r.addView(v)
        r.background = ColorDrawable(Color.TRANSPARENT)
        a.focusable(r, 9f, listOf(n, v), listOf(ic), go = ok)
        if (side != null) r.setOnKeyListener { _, k, e ->
            if (e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (k) { KeyEvent.KEYCODE_DPAD_LEFT -> { v.text = side(1); true }; KeyEvent.KEYCODE_DPAD_RIGHT -> { v.text = side(-1); true }; else -> false }
        }
        body.addView(r, LinearLayout.LayoutParams(-1, a.px(38f)).also { it.topMargin = a.px(3f) })
        return v
    }

    private fun yes(b: Boolean) = if (b) "✓" else "✕"

    fun show(a: WebActivity) {
        val (d, b) = window(a, "مێنیو", "MENU", a.px(330f), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.START or Gravity.TOP)
        val w = a.web
        row(a, b, "plus", "تابی نوێ") { d.dismiss(); a.newTab(null) }
        row(a, b, "tabs", "تابەکان", a.tabs.size.toString()) { d.dismiss(); tabs(a) }
        row(a, b, "mark", "دڵخوازەکان", WebStore.marks(a).size.toString()) { d.dismiss(); list(a, "دڵخوازەکان", "FAVOURITES", true) }
        row(a, b, "reload", "مێژوو") { d.dismiss(); list(a, "مێژوو", "HISTORY", false) }
        row(a, b, "down", "داونلۆدەکان") {
            d.dismiss()
            try { a.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) { Toastish.say(a, "ئەم تی‌ڤییە پەڕەی داونلۆدی نییە") }
        }
        val p = a.getSharedPreferences("kurdtv", 0)
        row(a, b, "search", "قەبارەی پەڕە", "◀ ${WebActivity.zoom(a)}% ▶", side = { by ->
            val z = (WebActivity.zoom(a) + by * 10).coerceIn(50, 200)
            p.edit().putInt("web_zoom", z).apply()
            a.tabs.forEach { it.settings.textZoom = z }
            "◀ $z% ▶"
        }) {}
        lateinit var m: TextView
        m = row(a, b, "mouse", "دۆخی ماوس / دوگمە", if (a.mouse) "ماوس" else "دوگمە") { a.mouseMode(!a.mouse); m.text = if (a.mouse) "ماوس" else "دوگمە" }
        lateinit var dk: TextView
        dk = row(a, b, "tv", "وەشانی کۆمپیوتەر", yes(w != null && w in a.desktop)) {
            val x = a.web ?: return@row
            if (x in a.desktop) a.desktop.remove(x) else a.desktop.add(x)
            x.settings.userAgentString = if (x in a.desktop) WebActivity.DESKTOP else null
            x.reload()
            dk.text = yes(x in a.desktop)
        }
        lateinit var bl: TextView
        fun blockText() = yes(WebBlock.on(a)) + if (WebBlock.on(a)) " · ${WebBlock.count}" else ""
        bl = row(a, b, "star", "ڕێگری ڕیکلام", blockText()) { WebBlock.set(a, !WebBlock.on(a)); bl.text = blockText(); a.web?.reload() }
        lateinit var up: TextView
        up = row(a, b, "reload", "نوێکردنەوەی لیستی ڕیکلام", "${WebBlock.size}") {
            up.text = "…"
            WebBlock.update(a) { n -> a.runOnUiThread { up.text = if (n < 0) "نەکرا" else "$n" } }
        }
        row(a, b, "gear", "پاککردنەوەی مێژوو و Cookie") {
            WebStore.clearHistory(a)
            CookieManager.getInstance().removeAllCookies(null)
            a.tabs.forEach { it.clearCache(true) }
            Toastish.say(a, "پاککرایەوە")
        }
        d.show()
    }

    // The tabs: a card for each; OK goes to it, red closes it, yellow opens a new one, blue closes them all.
    fun tabs(a: WebActivity) {
        val (d, b) = window(a, "تابەکان", "TABS · ${a.tabs.size}", ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        val hs = HorizontalScrollView(a)
        hs.isHorizontalScrollBarEnabled = false
        val row = LinearLayout(a)
        row.setPadding(a.px(6f), a.px(8f), a.px(6f), a.px(8f))
        hs.addView(row)
        b.addView(hs)
        var first: View? = null
        for ((i, w) in a.tabs.withIndex()) {
            val url = w.url?.takeIf { it.startsWith("http") }
            val title = if (url == null) "پەڕەی سەرەتا" else (w.title ?: WebStore.host(url))
            val c = LinearLayout(a)
            c.orientation = LinearLayout.VERTICAL
            val n = a.word(title, 14f, Color.WHITE, true)
            n.setPadding(a.px(10f), a.px(8f), a.px(10f), a.px(8f))
            c.addView(n, LinearLayout.LayoutParams(-1, -2))
            val pic = FrameLayout(a)
            pic.setBackgroundColor(if (url == null) Color.parseColor("#0B1430") else WebStore.color(url))
            pic.addView(a.word(if (url == null) "H" else WebStore.letter(WebStore.Site(title, url)), 40f, Color.WHITE, true), FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
            c.addView(pic, LinearLayout.LayoutParams(-1, a.px(110f)))
            val h = a.word(url?.let { WebStore.host(it) } ?: "Hawez Web", 11f, 0xB3FFFFFF.toInt())
            h.setPadding(a.px(10f), a.px(6f), a.px(10f), a.px(6f))
            c.addView(h)
            c.clipToOutline = true
            c.background = GradientDrawable().also { it.cornerRadius = 12 * a.dp; it.setColor(0xFF0B1430.toInt()); it.setStroke(a.px(1f), if (i == a.cur) a.y else 0x4D78AAFF) }
            a.focusable(c, 12f, listOf(n, h), go = { d.dismiss(); a.show(i) })
            c.setOnKeyListener { _, k, e ->
                if (e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                when (k) {
                    KeyEvent.KEYCODE_PROG_RED -> { d.dismiss(); a.closeTab(i); tabs(a); true }
                    KeyEvent.KEYCODE_PROG_YELLOW -> { d.dismiss(); a.newTab(null); true }
                    KeyEvent.KEYCODE_PROG_BLUE -> { d.dismiss(); a.closeAll(); true }
                    else -> false
                }
            }
            row.addView(c, LinearLayout.LayoutParams(a.px(200f), -2).also { it.marginEnd = a.px(12f) })
            if (i == a.cur) first = c
        }
        val add = LinearLayout(a)
        add.gravity = Gravity.CENTER
        add.orientation = LinearLayout.VERTICAL
        val plus = HomeIcon("plus", a.y)
        add.addView(ImageView(a).also { it.setImageDrawable(plus) }, LinearLayout.LayoutParams(a.px(32f), a.px(32f)))
        val an = a.word("تابی نوێ", 14f)
        add.addView(an)
        add.background = GradientDrawable().also { it.cornerRadius = 12 * a.dp; it.setStroke(a.px(2f), 0x6678AAFF, a.px(8f).toFloat(), a.px(5f).toFloat()) }
        a.focusable(add, 12f, listOf(an), listOf(plus)) { d.dismiss(); a.newTab(null) }
        row.addView(add, LinearLayout.LayoutParams(a.px(160f), a.px(178f)))
        b.addView(a.word("OK کردنەوە · 🔴 داخستن · 🟡 تابی نوێ · 🔵 داخستنی هەموو", 12f, 0xB3FFFFFF.toInt()).also { it.gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, -2))
        d.setOnShowListener { d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT); first?.requestFocus() }
        d.show()
    }

    // The favourites or the sites seen: OK opens, red takes away.
    fun list(a: WebActivity, title: String, en: String, marks: Boolean) {
        val (d, b) = window(a, title, en, a.px(560f), a.px(440f), Gravity.CENTER)
        val sites = if (marks) WebStore.marks(a) else WebStore.history(a)
        if (sites.isEmpty()) b.addView(a.word("هێشتا هیچ نییە", 14f, 0xAAFFFFFF.toInt()).also { it.gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-1, a.px(80f)))
        for (s in sites) {
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(a.px(12f), 0, a.px(12f), 0)
            val dot = a.word(WebStore.letter(s), 14f, Color.WHITE, true)
            dot.gravity = Gravity.CENTER
            dot.background = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(WebStore.color(s.url)) }
            r.addView(dot, LinearLayout.LayoutParams(a.px(28f), a.px(28f)))
            val n = a.word(s.title, 14f)
            r.addView(n, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = a.px(12f) })
            val h = a.word(WebStore.host(s.url), 12f, 0xB3FFFFFF.toInt())
            r.addView(h)
            r.background = ColorDrawable(Color.TRANSPARENT)
            a.focusable(r, 9f, listOf(n, h)) { d.dismiss(); a.go(s.url) }
            r.setOnKeyListener { _, k, e ->
                if (k != KeyEvent.KEYCODE_PROG_RED || e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                if (marks) WebStore.mark(a, s.title, s.url) else WebStore.forget(a, s.url)
                d.dismiss(); list(a, title, en, marks); true
            }
            b.addView(r, LinearLayout.LayoutParams(-1, a.px(42f)).also { it.topMargin = a.px(3f) })
        }
        d.show()
    }

    // The address (B3): what is written, and under it the sites seen and the favourites that fit, then a search.
    fun address(a: WebActivity, now: String) {
        val (d, b) = window(a, "ناونیشان یان گەڕان", "ADDRESS", a.px(620f), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        val input = EditText(a)
        input.setText(now)
        input.setSelection(input.text.length)
        input.setSingleLine()
        input.textDirection = View.TEXT_DIRECTION_LTR
        input.setTextColor(a.ink)
        input.textSize = 17f
        input.imeOptions = EditorInfo.IME_ACTION_GO
        input.setPadding(a.px(14f), 0, a.px(14f), 0)
        input.background = GradientDrawable().also { it.cornerRadius = 10 * a.dp; it.setColor(Color.WHITE); it.setStroke(a.px(3f), a.y) }
        Fonts.fit(input)
        b.addView(input, LinearLayout.LayoutParams(-1, a.px(46f)).also { it.setMargins(a.px(4f), a.px(4f), a.px(4f), a.px(6f)) })
        val list = LinearLayout(a)
        list.orientation = LinearLayout.VERTICAL
        b.addView(list)
        fun go(t: String) { d.dismiss(); a.go(t) }
        fun fill() {
            list.removeAllViews()
            val t = input.text.toString().trim()
            val all = (WebStore.marks(a).map { it to "دڵخواز" } + WebStore.history(a).map { it to "مێژوو" }).distinctBy { it.first.url }
            val fit = if (t.isEmpty()) all.take(5) else all.filter { (s, _) -> s.url.contains(t, true) || s.title.contains(t, true) }.take(5)
            for ((s, kind) in fit) row(a, list, if (kind == "دڵخواز") "mark" else "reload", s.title, kind) { go(s.url) }
            if (t.isNotEmpty()) row(a, list, "search", "گەڕان: $t", "Google") { go(t) }
        }
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = fill()
        })
        input.setOnEditorActionListener { _, _, _ -> go(input.text.toString()); true }
        // No touch screen: the receiver keyboard, as in the rest of the app (RxKeyboard.kt).
        val rx = !a.packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
        input.showSoftInputOnFocus = !rx
        if (rx) input.setOnKeyListener { _, k, e ->
            val ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER
            if (ok && e.action == KeyEvent.ACTION_UP) RxKeyboard.show(a, input) { go(input.text.toString()) }
            ok
        }
        fill()
        d.setOnShowListener {
            d.window?.setLayout(a.px(620f), ViewGroup.LayoutParams.WRAP_CONTENT)
            input.requestFocus()
            if (rx) RxKeyboard.show(a, input) { go(input.text.toString()) }
        }
        d.show()
    }
}
