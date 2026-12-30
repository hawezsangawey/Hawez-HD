package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.view.KeyEvent
import android.view.View
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView

// «پلاگینەکان»: everything extra the app can do, in one list (sample "plugins-1-menu"), opened from the receiver's menu.
// ◀ on a tile: it opens; a switch: OK turns it on or off. The viewer keeps only those wanted: red takes one away, and it
// waits in the Store, from where OK brings it back. Yellow moves a tile, blue says what it is. The switches are the same as
// before (Features.kt), so what was chosen stays. Each plugin is in a file of its own: PlugDate, PlugQuake, PlugSignal, PlugAudio,
// PlugMix, PlugBoot, PlugWeb; those the owner writes in the panel come after them (PlugHtml.kt).
object Plug {
    // "tv": not on a phone or tablet. "sign": the drawing and its colour (SettingsIcons.kt). Either "open" or "feature" (a switch).
    class One(val key: String, val sign: String, val name: String, val about: String, val new: Boolean = false,
        val feature: Features.One? = null, val tv: Boolean = false, val sub: (Context) -> String = { "" }, val open: ((MainActivity) -> Unit)? = null)

    val SIGNAL = Features.One("plug_signal", "Quick Signal", false)

    private val all = listOf(
        One("audio", "sound o", "IP Audio", "دەنگی ڕادیۆیەک لەسەر وێنەی کەناڵ: Quran Kurdish، Quran English، شرۆڤە یان هەر ڕادیۆیەکی لیستەکە. لە پەنجەرەی دەنگ و ژێرنووسیشەوە دەکرێتەوە.",
            true, sub = { PlugAudio.now?.name ?: "کوژاوە" }) { PlugAudio.show(it) },
        One("date", "clock y", "ڕۆژمێری کوردی", "بەرواری کوردی، زایینی و کۆچی، بۆنەکان، و چەند ڕۆژ ماوە بۆ نەورۆز. ئینتەرنێتی ناوێت.",
            true, sub = { PlugDate.short() }) { PlugDate.show(it) },
        One("quake", "gauge r", "بوومەلەرزە", "دوایین بوومەلەرزەکانی ناوچەکە و ئاگادارکردنەوە لە گۆشەی شاشە. زانیارییەکە چەند خولەکێک دوای ڕوودان دێت: بۆ زانیارییە، نەک ئاگاداری پێشوەختە.",
            true, sub = { PlugQuake.short(it) }) { PlugQuake.show(it) },
        One("signal", "wifi c", "Quick Signal", "پەنجەرەیەکی بچووک لەسەر کەناڵ: خێرایی ئینتەرنێت بە هێڵ، قەبارەی وێنە، FPS، کۆدێک و Buffer.", true, SIGNAL),
        One("web", "globe g", "Web Control", "ڕیزکردن، دڵخواز، شاردنەوە و لێدانی کەناڵەکان لە وێبگەڕی مۆبایل یان کۆمپیوتەر، لەناو ماڵەکەت. گۆڕینەکان تەنها بۆ ئەم تیڤییەن.",
            true, sub = { if (PhoneRemote.running()) "کار دەکات" else "کوژاوە" }) { PlugWeb.show(it) },
        One("mix", "list y", "Skin Composer", "لیستی کەناڵەکان لە ڕووکارێک و کارتی کەناڵ لە ڕووکارێکی تر.", true, tv = true, sub = { PlugMix.short(it) }) { PlugMix.show(it) },
        One("boot", "play o", "Boot Logo", "ئەنیمەیشنی کردنەوەی ئەپەکە هەڵبژێرە.", true, sub = { PlugBoot.short(it) }) { PlugBoot.show(it) },
        One("weather", "sun b", "کەشوهەوا", "کەشوهەوای شارەکەت، ئێستا و ٥ ڕۆژ.", sub = { City.now(it) }) { Plugins.weather(it) },
        One("multi", "grid p", "Multi-View", "چەند کەناڵ پێکەوە لەسەر یەک شاشە، لە دوگمەی سوور.", feature = Features.MULTI),
        One("shift", "back c", "Timeshift", "وەستاندنی کەناڵی ڕاستەوخۆ و گەڕانەوە بۆ دواوە، بە ⏯ ⏪ ⏩ یان لە MENU.", feature = Features.SHIFT),
        One("alerts", "bell r", "ئاگاداری یاری", "١٠ خولەک پێش یارییەکی خشتەکە ئاگادارت دەکاتەوە.", feature = Features.ALERTS),
        One("scores", "list g", "هێڵی ئەنجامەکان", "ئەنجامی یارییەکان لە هێڵێکی ڕۆیشتوودا لە سەرەوەی شاشە.", feature = Features.SCORES),
        One("fast", "gauge c", "گۆڕینی خێرا", "کەناڵی پێشوو و دواتر ئامادە دەکات، تا زووتر دەست پێ بکەن.", feature = Features.FAST),
        One("preview", "play b", "پێشبینین لە لیست", "ڤیدیۆیەکی بچووکی ئەو کەناڵەی لە لیستدا لەسەری دەوەستیت. ئینتەرنێتی زیاتر بەکاردەهێنێت.", feature = Features.PREVIEW),
        One("still", "moon p", "هێشتا سەیر دەکەیت؟", "دوای ٤ کاتژمێر بێ دوگمە دەپرسێت، پاشان پەخش دەوەستێنێت.", feature = Features.STILL),
        One("home", "menu k", "ڕیز لە شاشەی تیڤی", "کەناڵە دڵخوازەکان لە شاشەی سەرەکی Android TV.", feature = Features.HOME),
        One("profiles", "user y", "پرۆفایلی خێزان", "هەر ئەندامێک دڵخواز و دوایین کەناڵەکانی خۆی. کە چالاکت کرد، شین دابگرە بۆ زیادکردن و گۆڕینی پرۆفایل.", feature = Features.PROFILES))

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private fun set(c: Context, k: String, start: Set<String>) = prefs(c).getStringSet(k, null)?.toSet() ?: start

    // Those taken away. The earthquakes start in the Store: only a TV whose viewer wants them asks for them.
    private fun out(c: Context) = set(c, "plug_out", setOf("quake"))
    fun has(c: Context, key: String) = key !in out(c)

    private fun fit(c: Context) = (if (PhoneLook.phone(c)) all.filter { !it.tv } else all) + PlugHtml.items(c)

    // In the viewer's own order; a plugin that came later stands where the app puts it.
    private fun mine(c: Context): List<One> {
        val order = (prefs(c).getString("plug_order", "") ?: "").split(",")
        return fit(c).filter { has(c, it.key) }.withIndex().sortedBy { (i, p) -> order.indexOf(p.key).let { if (it < 0) i * 1.0 - 0.5 else it * 1.0 } }.map { it.value }
    }

    // A screen of the app came to the front, or left it (Trial.kt).
    fun watch(a: Activity) { PlugQuake.watch(a); PlugSignal.watch(a) }
    fun leave(a: Activity) { PlugQuake.leave(); PlugSignal.leave(); PlugHtml.leave() }

    // "settings" opens the page of the profiles (Features.kt).
    fun show(a: MainActivity, settings: () -> Unit) {
        val w = RxWin(a, "پلاگینەکان", "Plugins", .94f, listOf(RxWin.NONE to "OK کردنەوە", RxWin.RED to "لابردن", RxWin.GREEN to "Store",
            RxWin.YELLOW to "جوڵاندن", RxWin.BLUE to "دەربارە", RxWin.NONE to "BACK گەڕانەوە"))
        val wide = a.resources.displayMetrics.let { it.widthPixels / it.density } >= 600
        val cols = if (wide) 4 else 2
        var store = false
        var moving = false
        var at: One? = null
        lateinit var draw: (String?) -> Unit

        fun take(p: One, away: Boolean) {
            val o = out(a).toMutableSet()
            if (away) o.add(p.key) else o.remove(p.key)
            prefs(a).edit().putStringSet("plug_out", HashSet(o)).apply()
            // What is taken away does not go on working.
            if (away) {
                p.feature?.let { prefs(a).edit().putBoolean(it.key, false).apply() }
                if (p.key == "audio") PlugAudio.stop()
                if (p.key == "web") PhoneRemote.stop()
                if (p.key == "boot") prefs(a).edit().remove("boot").apply()
                if (p.key == "mix") prefs(a).edit().remove("mix_bar").apply()
            }
            leave(a); watch(a)
            a.say(p.name + if (away) " لابرا · لە Store دەمێنێتەوە" else " دامەزرا")
        }

        fun press(p: One) {
            if (store) { take(p, false); store = false; draw(p.key); return }
            if (moving) { moving = false; draw(p.key); return }
            val seen = set(a, "plug_seen", emptySet())
            if (p.key !in seen) prefs(a).edit().putStringSet("plug_seen", HashSet(seen + p.key)).apply()
            val f = p.feature
            if (f != null) {
                prefs(a).edit().putBoolean(f.key, !Features.on(a, f)).apply()
                leave(a); watch(a)
                if (f === Features.PROFILES) a.load()
                a.regroup()
                draw(p.key)
            } else { w.d.dismiss(); p.open?.invoke(a) }
        }

        fun about(p: One) {
            val i = RxWin(a, p.name, "Plugin", .6f, listOf(RxWin.NONE to "BACK گەڕانەوە"))
            i.body.addView(i.word(p.about, 16f), LinearLayout.LayoutParams(-1, -2).also { it.bottomMargin = i.px(12f) })
            val go = i.word(if (p.key == "profiles" && Features.on(a, Features.PROFILES)) "بەڕێوەبردنی پرۆفایلەکان" else "باشە", 16f, Color.WHITE, true)
            go.setPadding(i.px(16f), i.px(9f), i.px(16f), i.px(9f))
            i.focusable(go, listOf(go))
            go.setOnClickListener { i.d.dismiss(); if (p.key == "profiles" && Features.on(a, Features.PROFILES)) { w.d.dismiss(); settings() } }
            i.body.addView(go)
            i.show(go)
        }

        fun shift(p: One, d: Int) {
            val l = mine(a).toMutableList()
            val i = l.indexOfFirst { it.key == p.key }
            val to = (i + d).coerceIn(0, l.size - 1)
            if (i < 0 || to == i) return
            l.add(to, l.removeAt(i))
            prefs(a).edit().putString("plug_order", l.joinToString(",") { it.key }).apply()
            draw(p.key)
        }

        draw = { want ->
            w.body.removeAllViews()
            val list = if (store) fit(a).filter { !has(a, it.key) } else mine(a)
            val seen = set(a, "plug_seen", emptySet())
            val top = w.line()
            top.addView(w.word(if (store) "Store · ئەوانەی دانەمەزراون" else if (moving) "بە ◀ ▶ ▲ ▼ بیجوڵێنە، پاشان OK" else "پلاگینەکانی من · ${list.size}", 14f, RxWin.YELLOW, true))
            w.body.addView(top, LinearLayout.LayoutParams(-1, -2).also { it.bottomMargin = w.px(8f) })
            if (list.isEmpty()) w.body.addView(w.word("هەموو پلاگینەکان دامەزراون. سەوز دابگرە بۆ گەڕانەوە.", 16f), LinearLayout.LayoutParams(-1, w.px(80f)))
            val grid = GridLayout(a)
            grid.columnCount = cols
            var first: View? = null
            for (p in list) {
                val t = LinearLayout(a)
                t.orientation = LinearLayout.VERTICAL
                t.setPadding(w.px(11f), w.px(9f), w.px(11f), w.px(9f))
                val up = w.line()
                up.addView(View(a).also { v -> p.sign.split(" ").let { v.background = SetIcon(it[0], it[1][0]) } }, LinearLayout.LayoutParams(w.px(32f), w.px(32f)))
                if (p.new && p.key !in seen) up.addView(w.word("NEW", 9f, RxWin.INK, true).also { it.background = w.box(RxWin.YELLOW, 5f); it.setPadding(w.px(5f), 0, w.px(5f), 0) },
                    LinearLayout.LayoutParams(-2, -2).also { it.marginStart = w.px(7f) })
                up.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
                val on = p.feature != null && Features.on(a, p.feature)
                val words = ArrayList<TextView>()
                if (store) up.addView(w.word("Install", 12f, RxWin.YELLOW, true).also { words.add(it) })
                else if (p.feature != null) up.addView(Knob(a).also { it.set(on) }, LinearLayout.LayoutParams(w.px(34f), w.px(18f)))
                else up.addView(w.word("◀", 14f, 0xBFFFFFFF.toInt()).also { words.add(it) })
                t.addView(up)
                val name = w.word(p.name, 14.5f, Color.WHITE, true)
                val sub = w.word(if (store) "" else if (p.feature != null) (if (on) "چالاکە" else "ناچالاکە") else p.sub(a), 11f, 0xFFB9C0DA.toInt())
                for (x in listOf(name, sub)) { x.maxLines = 1; x.ellipsize = android.text.TextUtils.TruncateAt.END; words.add(x) }
                t.addView(name, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = w.px(6f) })
                t.addView(sub, LinearLayout.LayoutParams(-1, -2))
                w.focusable(t, words, 12f, moving && p.key == want)
                val color = t.onFocusChangeListener
                t.setOnFocusChangeListener { v, has -> color?.onFocusChange(v, has); if (has) at = p }
                t.setOnClickListener { at = p; press(p) }
                t.setOnLongClickListener { at = p; about(p); true }
                grid.addView(t, GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)).also {
                    it.width = 0; it.height = w.px(86f); it.setMargins(w.px(4f), w.px(4f), w.px(4f), w.px(4f)) })
                if (first == null || p.key == want) first = t
            }
            // Empty places keep the tiles of a short row to their size.
            repeat((cols - list.size % cols) % cols) {
                grid.addView(View(a), GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f)).also { it.width = 0; it.height = 1 })
            }
            w.body.addView(grid, LinearLayout.LayoutParams(-1, -2))
            at = list.firstOrNull { it.key == want } ?: list.firstOrNull()
            first?.post { first.requestFocus() }
        }

        fun key(c: Int) {
            val p = at
            when (c) {
                RxWin.GREEN -> { store = !store; moving = false; draw(null) }
                RxWin.RED -> if (p != null && !store) { moving = false; take(p, true); draw(null) }
                RxWin.YELLOW -> if (p != null && !store) { moving = !moving; draw(p.key) }
                RxWin.BLUE -> if (p != null) about(p)
            }
        }
        w.press = { key(it) }
        w.d.setOnKeyListener { _, k, e ->
            // Without colour keys on the remote: 1 blue, 2 red, 3 green, 4 yellow, as in the editing of the channels.
            val plain = !Setup.colorKeys(a)
            val c = when {
                k == KeyEvent.KEYCODE_PROG_RED || plain && k == KeyEvent.KEYCODE_2 -> RxWin.RED
                k == KeyEvent.KEYCODE_PROG_GREEN || plain && k == KeyEvent.KEYCODE_3 -> RxWin.GREEN
                k == KeyEvent.KEYCODE_PROG_YELLOW || plain && k == KeyEvent.KEYCODE_4 -> RxWin.YELLOW
                k == KeyEvent.KEYCODE_PROG_BLUE || plain && k == KeyEvent.KEYCODE_1 -> RxWin.BLUE
                else -> 0
            }
            val p = at
            if (c != 0) { if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) key(c); true }
            else if (moving && p != null && k in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_RIGHT) {
                // The list is read from the right: left is further on.
                if (e.action == KeyEvent.ACTION_DOWN) shift(p, when (k) { KeyEvent.KEYCODE_DPAD_UP -> -cols; KeyEvent.KEYCODE_DPAD_DOWN -> cols; KeyEvent.KEYCODE_DPAD_LEFT -> 1; else -> -1 })
                true
            } else if (moving && k == KeyEvent.KEYCODE_BACK) { if (e.action == KeyEvent.ACTION_UP) { moving = false; draw(p?.key) }; true }
            else false
        }
        draw(null)
        w.show()
    }
}
