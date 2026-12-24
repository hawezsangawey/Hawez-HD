package com.hawez.iptv

import android.content.Context
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.util.WeakHashMap

// «دوگمە تایبەتەکان» (Hotkeys, sample 19): what each colour key does while a channel fills the screen, chosen by the
// viewer in the receiver's menu. Kept in "kurdtv" as hot_0 (red) to hot_3 (blue); empty: as it always was. In the
// channel list, in Edit mode and in every window the keys do what that screen says. The receiver's menu always stays on
// one key: blue may do something else only while another key opens the menu.
object Hotkeys {
    class Act(val key: String, val name: String, val run: (MainActivity) -> Unit)

    private val acts = listOf(
        Act("groups", "پۆلەکان") { it.showPackages() },
        Act("radio", "TV / Radio") { it.toggleRadio() },
        Act("fav", "دڵخواز") { a -> val i = placeIn(a.shown, a.onAir()); if (i >= 0) a.fav(i) },
        Act("edit", "دەستکاری") { it.ed.toggle() },
        Act("menu", "مێنیو") { it.showSettings() },
        Act("multi", "Multi-View") { a -> MultiView.show(a, a.shown) { a.playChannel(it) } },
        Act("epg", "خشتەی بەرنامەکان") { a -> Guide.show(a, a.master) { a.playChannel(it) } },
        Act("recall", "دوایین کەناڵەکان") { Recall.show(it) },
        Act("tracks", "دەنگ و ژێرنووس") { TrackMenu.show(it, it.exo()) },
        Act("zoom", "قەبارەی وێنە") { it.nextZoom() },
        Act("pic", "ڕێکخستنی وێنە") { Picture.show(it) },
        Act("vod", "Hawez VOD") { VodActivity.open(it) })

    private val codes = listOf(KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_PROG_GREEN, KeyEvent.KEYCODE_PROG_YELLOW, KeyEvent.KEYCODE_PROG_BLUE)
    private val names = listOf("دوگمەی سوور", "دوگمەی سەوز", "دوگمەی زەرد", "دوگمەی شین")
    private val colours = listOf(RxWin.RED, RxWin.GREEN, 0xFFF5C518.toInt(), RxWin.BLUE)
    // What a key does when nothing else is chosen, as the channel's card names it.
    private val usual = listOf("پۆلەکان", "دڵخواز", "Multi-View", "مێنیو")

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private fun of(c: Context, i: Int): Act? { val k = prefs(c).getString("hot_$i", "") ?: ""; return if (k.isEmpty()) null else acts.firstOrNull { it.key == k } }

    // A colour key while a channel fills the screen: true when the viewer gave it something to do. The window of
    // MENU held (OkHold.kt) sends the keys with no source: there they stay as that window names them.
    fun press(a: MainActivity, e: KeyEvent): Boolean {
        val i = codes.indexOf(e.keyCode)
        if (i < 0 || e.source == 0) return false
        val act = of(a, i) ?: return false
        if (e.repeatCount == 0) act.run(a)
        return true
    }

    // The names of the keys on the channel's card: a key with something else to do is named by it.
    private val which = WeakHashMap<TextView, Pair<Int, String>>()
    private val shown = listOf(listOf("پۆلەکان"), listOf("دڵخواز", "♥︎ دڵخواز"), listOf("Multi-View", "دەنگ و زمان"), listOf("ڕێکخستن"))

    fun relabel(v: View) {
        if (v is ViewGroup) { for (i in 0 until v.childCount) relabel(v.getChildAt(i)); return }
        val t = v as? TextView ?: return
        val now = t.text.toString()
        var one = which[t]
        if (one == null || shown[one.first].any { now == it || now == Words.of(it) }) {
            val i = shown.indexOfFirst { l -> l.any { now == it || now == Words.of(it) } }
            if (i < 0) return
            one = Pair(i, now)
            which[t] = one
        }
        val want = of(t.context, one.first)?.name ?: one.second
        if (now != want) { t.text = want; Fonts.fit(t) }
    }

    fun show(a: MainActivity) {
        val p = prefs(a)
        val w = RxWin(a, "⌨ دوگمە تایبەتەکان", "Hotkeys", .6f, listOf(RxWin.RED to "ڕێکخستنی بنەڕەت", RxWin.NONE to "◀ ▶ گۆڕین   ·   BACK گەڕانەوە"))
        w.body.addView(w.word("لە کاتی سەیرکردندا هەر دوگمەیەک چی بکات؟", 14f, 0xFFB9C7EA.toInt()))
        val says = ArrayList<TextView>()
        fun value(i: Int) = of(a, i)?.name ?: (usual[i] + " (بنەڕەت)")
        fun paint() = says.forEachIndexed { i, t -> t.text = "▶  " + value(i) + "  ◀"; Fonts.fit(t) }
        // The next choice of key "i"; the menu must stay on one of the keys.
        fun step(i: Int, by: Int) {
            val all = listOf("") + acts.map { it.key }
            val at = all.indexOf(p.getString("hot_$i", "") ?: "").coerceAtLeast(0)
            val k = all[Math.floorMod(at + by, all.size)]
            val was = p.getString("hot_$i", "") ?: ""
            p.edit().putString("hot_$i", k).apply()
            val blue = p.getString("hot_3", "") ?: ""
            if (blue.isNotEmpty() && (0..3).none { p.getString("hot_$it", "") == "menu" }) {
                if (i == 3) { p.edit().putString("hot_3", was).apply(); a.say("سەرەتا «مێنیو» بخە سەر دوگمەیەکی تر") }
                else { p.edit().putString("hot_3", "").apply(); a.say("«مێنیو» گەڕایەوە بۆ دوگمەی شین") }
            }
            paint()
        }
        var first: View? = null
        for (i in 0..3) {
            val r = w.line()
            r.setPadding(w.px(14f), 0, w.px(14f), 0)
            r.addView(View(a).also { it.background = w.box(colours[i], 6f) }, LinearLayout.LayoutParams(w.px(32f), w.px(20f)))
            val n = w.word(names[i], 16f, bold = true)
            r.addView(n, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = w.px(14f) })
            val v = w.word("", 16f)
            says.add(v)
            r.addView(v)
            w.focusable(r, listOf(n, v), 12f)
            r.setOnClickListener { step(i, 1) }
            r.setOnKeyListener { _, k, e ->
                if (e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                when (k) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { step(i, 1); true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { step(i, -1); true }
                    else -> false
                }
            }
            if (first == null) first = r
            w.body.addView(r, LinearLayout.LayoutParams(-1, w.px(52f)).also { it.topMargin = w.px(8f) })
        }
        fun usualAgain() { p.edit().also { e -> for (i in 0..3) e.remove("hot_$i") }.apply(); paint(); a.say("دوگمەکان وەک خۆیان لێ هاتەوە") }
        // For a remote with no colour keys, and the page of every key (RxExtras.kt).
        for ((s, go) in listOf<Pair<String, () -> Unit>>("↺  ڕێکخستنی بنەڕەت" to { usualAgain() }, "ℹ  هەموو دوگمەکانی ڕیمۆت" to { RxExtras.keys(a) })) {
            val t = w.word(s, 14f)
            t.setPadding(w.px(14f), 0, w.px(14f), 0)
            w.focusable(t, listOf(t))
            t.setOnClickListener { go() }
            w.body.addView(t, LinearLayout.LayoutParams(-1, w.px(38f)).also { it.topMargin = w.px(8f) })
        }
        w.press = { if (it == RxWin.RED) usualAgain() }
        w.d.setOnKeyListener { _, k, e -> if (k == KeyEvent.KEYCODE_PROG_RED) { if (e.action == KeyEvent.ACTION_DOWN) usualAgain(); true } else false }
        paint()
        w.show(first)
    }
}
