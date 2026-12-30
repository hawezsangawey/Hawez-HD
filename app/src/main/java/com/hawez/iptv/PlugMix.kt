package com.hawez.iptv

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

// «Skin Composer»: the channel list of one look with the info bar of another. Two columns to choose from, and beside them a
// small picture of each, drawn by the look itself with the viewer's own channels. infoFor (InfoLine.kt) asks here for the bar.
// It is kept with the list it was made for: when another look is put on in «ڕووکارەکان», the whole of that one is seen.
object PlugMix {
    // The app's own card, in place of a skin's.
    const val MAIN = "main"

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private fun list(c: Context) = prefs(c).getString("list_style", "") ?: ""
    private fun key(list: String, style: String) = "$list|$style"

    // The bar chosen: a skin's id, MAIN, or null when the bar is that of the list.
    fun bar(c: Context): String? {
        if (PhoneLook.phone(c)) return null
        val p = prefs(c)
        val b = p.getString("mix_bar", "") ?: ""
        if (b.isEmpty() || p.getString("mix_for", "") != key(list(c), Style2.of(c))) return null
        return if (b == MAIN || b in Skins.ids) b else null
    }

    private fun name(id: String) = Skins.names.getOrNull(Skins.ids.indexOf(id)) ?: "ستایلی بنەڕەت"
    fun short(c: Context) = bar(c)?.let { "کارت: " + name(it) } ?: "تێکەڵ نەکراوە"

    fun show(a: MainActivity) {
        val w = RxWin(a, "تێکەڵکردنی ڕووکار", "Skin Composer", .96f, listOf(RxWin.NONE to "OK هەڵبژاردن", RxWin.NONE to "◀ ▶ لیست / کارت", RxWin.GREEN to "دانان", RxWin.NONE to "BACK گەڕانەوە"))
        val was = list(a)
        // The first of the lists is the one on now, when it is not a skin (iCone, سادە, the styles).
        val lists = (if (was in Skins.ids) emptyList() else listOf("" to "ئەوەی ئێستا")) + Skins.ids.zip(Skins.names)
        val bars = listOf("" to "هی لیستەکە", MAIN to "ستایلی بنەڕەت") + Skins.ids.zip(Skins.names)
        var one = if (was in Skins.ids) was else ""
        var two = bar(a) ?: ""

        val row = LinearLayout(a)
        w.body.addView(row, LinearLayout.LayoutParams(-1, -2))
        val side = LinearLayout(a)
        side.orientation = LinearLayout.VERTICAL

        // A picture of the list or of the bar: a small screen, and words where there is nothing of a skin to draw.
        fun picture(title: String, whole: Boolean): (String) -> Unit {
            side.addView(w.word(title, 12f, RxWin.YELLOW, true), LinearLayout.LayoutParams(-1, -2).also { it.topMargin = w.px(if (whole) 0f else 7f) })
            val f = FrameLayout(a)
            f.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF3C5E8C.toInt(), 0xFF101C33.toInt())).also { it.setStroke(w.px(1f), 0x66FFFFFF) }
            side.addView(f, LinearLayout.LayoutParams(w.px(228f), w.px(128f)).also { it.topMargin = w.px(3f) })
            val v = SkinView(a, Skins.look(Skins.ids[0]), whole)
            f.addView(v, FrameLayout.LayoutParams(-1, -1))
            val t = w.word("", 13f)
            t.gravity = Gravity.CENTER
            f.addView(t, FrameLayout.LayoutParams(-1, -1))
            fill(a, v.data)
            return { id ->
                val drawn = id in Skins.ids
                v.visibility = if (drawn) View.VISIBLE else View.INVISIBLE
                t.text = if (drawn) "" else if (id == MAIN) "کارتی بنەڕەتی ئەپەکە" else "وەک ئێستا"
                Fonts.fit(t)
                if (drawn) { v.look = Skins.look(id); v.invalidate() }
            }
        }
        val seeList = picture("لیستی کەناڵەکان", true)
        val seeBar = picture("کارتی کەناڵ", false)
        fun barNow(b: String) = b.ifEmpty { one }

        fun put() {
            val p = prefs(a)
            val l = one.ifEmpty { was }
            val b = if (two == l) "" else two
            val same = l == was && b == (bar(a) ?: "")
            w.d.dismiss()
            if (same) return
            p.edit().putString("list_style", l).putString("mix_bar", b).putString("mix_for", key(l, Style2.of(a))).apply()
            a.say("ڕووکارەکە دانرا")
            // The page starts again in it, as after «ڕووکارەکان».
            a.window.decorView.postDelayed({ a.recreate() }, 350)
        }

        var first: View? = null
        fun column(title: String, all: List<Pair<String, String>>, start: String, choose: (String) -> Unit, see: (String) -> Unit) {
            val col = LinearLayout(a)
            col.orientation = LinearLayout.VERTICAL
            col.addView(w.word(title, 13f, RxWin.YELLOW, true))
            val marks = ArrayList<Pair<String, TextView>>()
            for ((id, n) in all) {
                val r = w.line()
                r.setPadding(w.px(10f), 0, w.px(10f), 0)
                val t = w.word(n, 13f)
                t.maxLines = 1
                val m = w.word(if (id == start) "✓" else "", 13f, RxWin.YELLOW, true)
                marks.add(id to m)
                r.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
                r.addView(m)
                w.focusable(r, listOf(t, m), 8f)
                val f = r.onFocusChangeListener
                r.setOnFocusChangeListener { v, has -> f?.onFocusChange(v, has); if (has) see(id) }
                r.setOnClickListener { choose(id); for ((k, x) in marks) x.text = if (k == id) "✓" else ""; see(id) }
                col.addView(r, LinearLayout.LayoutParams(-1, w.px(26f)).also { it.topMargin = w.px(3f) })
                if (first == null || first?.tag == null && id == start) { first = r; if (id == start) r.tag = true }
            }
            row.addView(col, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginEnd = w.px(12f) })
        }
        column("لیست لە", lists, one, { one = it }) { seeList(it); seeBar(barNow(two)) }
        column("کارت لە", bars, two, { two = it }) { seeList(one); seeBar(barNow(it)) }
        val go = w.word("دانان", 15f, Color.WHITE, true)
        go.gravity = Gravity.CENTER
        w.focusable(go, listOf(go), 9f)
        go.setOnClickListener { put() }
        side.addView(go, LinearLayout.LayoutParams(-1, w.px(34f)).also { it.topMargin = w.px(8f) })
        row.addView(side, LinearLayout.LayoutParams(w.px(228f), -2))
        seeList(one)
        seeBar(barNow(two))
        w.press = { put() }
        w.d.setOnKeyListener { _, k, e ->
            if (k == KeyEvent.KEYCODE_PROG_GREEN || k == KeyEvent.KEYCODE_3 && !Setup.colorKeys(a)) { if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) put(); true } else false
        }
        w.show(first)
    }

    // What the pictures show: the viewer's own channels, round the one on air.
    private fun fill(a: MainActivity, d: SkinData) {
        val l = a.shown.ifEmpty { a.all }
        if (l.isEmpty()) return
        d.list = l
        d.sel = placeIn(l, a.onAir).coerceAtLeast(0)
        d.ch = l[d.sel]
        d.num = d.sel + 1
        d.groups = a.groups
        d.gi = a.gi
        d.group = a.groups.getOrNull(a.gi) ?: ""
        d.favs = Lists.favs(a)
        d.label = "FHD"; d.coding = "H264"; d.audio = "AAC"; d.rate = "5.2 Mb/s"
        d.size = "1080p"; d.shape = "16:9"; d.fps = "50"
        d.s = 92; d.q = 86
        skinTime(a, d)
    }
}
