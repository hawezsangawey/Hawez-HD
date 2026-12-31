package com.hawez.iptv

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// Two windows of the receiver's main menu (ReceiverMenu.kt):
//   «Skins»   every look of the channel list and the colours (Looks.offered); OK puts one on, and the screen is
//             drawn again in it (the app's page starts again, and the channel plays again); under the colours, the
//             look of the sound, of the Resolution words and of the update page;
//   «Hotkeys» what each key of the remote does, as a receiver's help page.
object RxExtras {
    private val yellow = Color.parseColor("#FFD400")
    private val ink = Color.parseColor("#0A1A44")

    private class Win(val d: Dialog, val body: LinearLayout)

    private fun word(a: MainActivity, s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(col)
        it.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(it)
    }

    // The navy window, its blue title bar over a yellow line, a body that scrolls, and the keys at the bottom.
    private fun window(a: MainActivity, title: String, small: String, foot: String, wide: Float): Win {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val win = LinearLayout(a)
        win.orientation = LinearLayout.VERTICAL
        win.layoutDirection = View.LAYOUT_DIRECTION_RTL
        win.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF70E1E48.toInt(), 0xFA060E26.toInt())).also {
            it.cornerRadius = 16 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        win.clipToOutline = true
        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(px(18f), 0, px(18f), 0)
        head.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        head.addView(word(a, title, 17f, bold = true))
        head.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        head.addView(word(a, small, 13f, 0xD9FFFFFF.toInt()).also { it.textDirection = View.TEXT_DIRECTION_LTR })
        win.addView(head, LinearLayout.LayoutParams(-1, px(44f)))
        win.addView(View(a).also { it.setBackgroundColor(yellow) }, LinearLayout.LayoutParams(-1, px(2f)))
        val body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(px(16f), px(10f), px(16f), px(10f))
        val scroll = ScrollView(a)
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(body)
        val maxH = (a.resources.displayMetrics.heightPixels * .66f).toInt()
        win.addView(scroll, LinearLayout.LayoutParams(-1, -2))
        scroll.viewTreeObserver.addOnGlobalLayoutListener {
            if (scroll.height > maxH) scroll.layoutParams = scroll.layoutParams.also { it.height = maxH }
        }
        val f = word(a, foot, 12f, Color.parseColor("#8FA3CF"))
        f.gravity = Gravity.CENTER
        f.setPadding(0, px(7f), 0, px(7f))
        f.setBackgroundColor(0x59000000)
        win.addView(f, LinearLayout.LayoutParams(-1, -2))
        val outer = FrameLayout(a)
        val w = minOf((a.resources.displayMetrics.widthPixels * wide).toInt(), px(760f))
        outer.addView(win, FrameLayout.LayoutParams(w, -2, Gravity.CENTER))
        d.setContentView(outer)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setDimAmount(0.45f)
        return Win(d, body)
    }

    private fun open(w: Win) {
        w.d.show()
        w.d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    // A row the remote stops on: yellow with dark words while on it.
    private fun focusable(a: MainActivity, v: LinearLayout, words: List<TextView>) {
        val dp = a.resources.displayMetrics.density
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(yellow, Color.parseColor("#F5B800"))).also { it.cornerRadius = 10 * dp; it.setStroke((2 * dp).toInt(), Color.WHITE) })
        s.addState(intArrayOf(), GradientDrawable().also { it.setColor(0x12FFFFFF); it.cornerRadius = 10 * dp; it.setStroke((1 * dp).toInt(), 0x4078AAFF) })
        v.background = s
        v.isFocusable = true
        v.isClickable = true
        val cols = words.map { it.currentTextColor }
        v.setOnFocusChangeListener { _, has -> words.forEachIndexed { i, t -> t.setTextColor(if (has) ink else cols[i]) } }
    }

    // «Skins»: every look of the channel list on the right (the styles, iCone, the receiver's list and the skins, with
    // a small picture of each; «$» for Premium, not shown to a code that has it), the colours on the left (for the styles without colours of their
    // own). The one on now has a ✓; OK puts one on, and the page starts again in it, the channel playing again.
    // Nothing of this is in Settings any more on a television (SettingsLook.kt).
    fun skins(a: MainActivity) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        // Each look: its key, its name, Premium or not, and what it keeps.
        class Look(val key: String, val name: String, val pay: Boolean, val keep: (android.content.SharedPreferences.Editor) -> Unit)
        val looks = Style2.styles.map { (k, n) -> Look("s:$k", if (k == "rich") "ڕەنگین" else n, false) { it.putString("style", k).putString("list_style", "") } } +
            listOf(Look("l:icone", "iCone", true) { it.putString("list_style", "icone") },
                Look("l:rx", "سادە", true) { it.putString("list_style", "rx") }) +
            Skins.ids.zip(Skins.names).map { (k, n) -> Look("l:$k", n, true) { it.putString("list_style", k) } }
        val ls = p.getString("list_style", "") ?: ""
        val nowLook = if (ls.isNotEmpty()) "l:$ls" else "s:" + Style2.of(a)
        val nowColour = Looks.now(a).key
        val plain = Style2.of(a).isEmpty()
        val w = window(a, "🎨 ڕووکارەکان", "Skins · ${looks.size} · ${Looks.offered.size}",
            "▲ ▼ هەڵبژاردن     ·     ◀ ▶ شێوە / ڕەنگ     ·     OK دانان     ·     BACK گەڕانەوە", .86f)
        val cols = LinearLayout(a)
        cols.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val right = LinearLayout(a)
        right.orientation = LinearLayout.VERTICAL
        val left = LinearLayout(a)
        left.orientation = LinearLayout.VERTICAL
        cols.addView(right, LinearLayout.LayoutParams(0, -2, 1.15f))
        cols.addView(left, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(16f) })
        w.body.addView(cols, LinearLayout.LayoutParams(-1, -2))
        right.addView(word(a, "شێوەی لیستی کەناڵەکان", 14f, yellow, true))
        left.addView(word(a, if (plain) "ڕەنگ" else "ڕەنگ (تەنها بۆ شێوە بنەڕەتییەکان)", 14f, yellow, true))
        fun again() { a.window.decorView.postDelayed({ a.recreate() }, 350) }
        var first: View? = null
        for (l in looks) {
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(px(10f), 0, px(14f), 0)
            val pic = View(a)
            pic.background = if (l.key.startsWith("s:")) StyleMini(l.key.drop(2), dp) else Thumb(l.key.drop(2), dp)
            r.addView(pic, LinearLayout.LayoutParams(px(50f), px(30f)))
            val n = word(a, l.name, 15f, Color.WHITE, l.key == nowLook)
            r.addView(n, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(12f) })
            val words = arrayListOf(n)
            if (l.pay && !Premium.on(a)) word(a, "$", 13f, yellow, true).also { words.add(it); r.addView(it, LinearLayout.LayoutParams(-2, -2).also { q -> q.marginStart = px(8f) }) }
            r.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
            val mark = word(a, if (l.key == nowLook) "✓" else "", 18f, yellow, true)
            r.addView(mark)
            words.add(mark)
            focusable(a, r, words)
            r.setOnClickListener {
                w.d.dismiss()
                if (l.key == nowLook) return@setOnClickListener
                p.edit().also { l.keep(it) }.apply()
                a.say("ڕووکار دانرا: ${l.name}")
                again()
            }
            if (first == null || l.key == nowLook) first = r
            right.addView(r, LinearLayout.LayoutParams(-1, px(44f)).also { it.topMargin = px(5f) })
        }
        for ((key, name, colours) in Looks.offered) {
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(px(14f), 0, px(14f), 0)
            val dot = View(a)
            dot.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor(colours.first), Color.parseColor(colours.second))).also {
                it.shape = GradientDrawable.OVAL; it.setStroke(px(1.5f), 0x99FFFFFF.toInt())
            }
            r.addView(dot, LinearLayout.LayoutParams(px(26f), px(26f)))
            val n = word(a, name, 15f, Color.WHITE, key == nowColour)
            r.addView(n, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(14f) })
            val mark = word(a, if (key == nowColour) "✓" else "", 18f, yellow, true)
            r.addView(mark)
            focusable(a, r, listOf(n, mark))
            if (!plain) r.alpha = 0.4f
            r.setOnClickListener {
                w.d.dismiss()
                if (key == nowColour) return@setOnClickListener
                p.edit().putString("look", key).apply()
                a.say("ڕەنگ دانرا: $name")
                again()
            }
            left.addView(r, LinearLayout.LayoutParams(-1, px(44f)).also { it.topMargin = px(5f) })
        }
        // The other looks, each kept as a word in "kurdtv"; OK puts one on here, with its ✓, and the window stays.
        fun looks(title: String, key: String, keys: List<String>, names: List<String>, start: String) {
            left.addView(word(a, title, 14f, yellow, true), LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(14f) })
            val marks = ArrayList<TextView>()
            val now = p.getString(key, start) ?: start
            for ((i, k) in keys.withIndex()) {
                val r = LinearLayout(a)
                r.gravity = Gravity.CENTER_VERTICAL
                r.setPadding(px(14f), 0, px(14f), 0)
                val n = word(a, names[i], 15f, Color.WHITE)
                r.addView(n, LinearLayout.LayoutParams(0, -2, 1f))
                val mark = word(a, if (k == now) "✓" else "", 18f, yellow, true)
                r.addView(mark)
                marks.add(mark)
                focusable(a, r, listOf(n, mark))
                r.setOnClickListener {
                    p.edit().putString(key, k).apply()
                    marks.forEachIndexed { j, m -> m.text = if (j == i) "✓" else "" }
                    a.say(title + ": " + names[i])
                }
                left.addView(r, LinearLayout.LayoutParams(-1, px(44f)).also { it.topMargin = px(5f) })
            }
        }
        looks("شێوەی دەنگ (Volume)", "vol_style", listOf("pill", "capsule", "bar", "v3", "v4", "v5", "v6"),
            listOf("سەرەکی", "کەپسوول", "شریت", "V3 ڕیسیڤەری کلاسیک", "V4 ئەڵقە", "V5 ستوونی لای ڕاست", "V6 مینی لە سەرەوە"), "pill")
        looks("شێوەی Resolution لەسەر کارتی کەناڵ", "res_style", listOf("p", "name"), listOf("1080p", "FHD 1080p"), "p")
        looks("پەڕەی نوێکردنەوەی ئەپ", "upd_look", listOf("steps", "card"), listOf("هەنگاوەکان", "کارتی شووشەیی"), "steps")
        open(w)
        first?.requestFocus()
    }

    // A small picture of a list that is not one of the styles: iCone, the receiver's list and each skin.
    private class Thumb(private val kind: String, private val dp: Float) : android.graphics.drawable.Drawable() {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private fun box(c: android.graphics.Canvas, l: Float, t: Float, r: Float, b: Float, col: Int, rad: Float = 0f) {
            paint.style = android.graphics.Paint.Style.FILL; paint.color = col
            c.drawRoundRect(android.graphics.RectF(l, t, r, b), rad, rad, paint)
        }
        override fun draw(c: android.graphics.Canvas) {
            val b = android.graphics.RectF(bounds)
            val w = b.width(); val h = b.height(); val x = b.left; val y = b.top
            val back = when (kind) { "r1" -> 0xFF3B0764.toInt(); "r2" -> 0xFF064E3B.toInt(); "rx" -> 0xFF0E1E48.toInt(); "b1" -> 0xFF041A5E.toInt()
                "w1" -> 0xFF2B1C70.toInt(); "v1" -> 0xFF0D0A1C.toInt(); "h1" -> 0xFF0B0A0D.toInt(); else -> 0xFF16285E.toInt() }
            box(c, x, y, x + w, y + h, back, 5 * dp)
            val line = when (kind) { "r1" -> 0x80FACC15.toInt(); "r2" -> 0x9934D399.toInt(); else -> 0x55FFFFFF }
            when (kind) {
                "icone" -> { box(c, x + w * .08f, y + h * .58f, x + w * .92f, y + h * .9f, 0xE60A1A44.toInt(), 3 * dp)
                    for ((i, col) in listOf(0xFFFFD400.toInt(), 0xFF2A5BD7.toInt(), 0xFF2A5BD7.toInt()).withIndex())
                        box(c, x + w * (.14f + i * .2f), y + h * .63f, x + w * (.28f + i * .2f), y + h * .85f, col, 9 * dp) }
                "u1" -> { box(c, x, y + h * .62f, x + w, y + h, 0xFF060E26.toInt()); box(c, x + w * .06f, y + h * .7f, x + w * .4f, y + h * .78f, 0xFFFFD400.toInt()) }
                "s4" -> { paint.style = android.graphics.Paint.Style.STROKE; paint.strokeWidth = 3 * dp; paint.color = 0xA6FFD400.toInt()
                    c.drawArc(android.graphics.RectF(x - w * .3f, y - h * .2f, x + w * .55f, y + h * 1.2f), -60f, 120f, false, paint) }
                "s5" -> { box(c, x + w * .1f, y + h * .14f, x + w * .6f, y + h * .86f, 0xFF60A5FA.toInt(), 2 * dp); box(c, x + w * .13f, y + h * .2f, x + w * .57f, y + h * .8f, 0xFF16285E.toInt(), 2 * dp) }
                "w1" -> { val r = h * .36f; val cx = x + w * .3f; val cy = y + h / 2
                    paint.style = android.graphics.Paint.Style.FILL; paint.color = 0xFFE0B95A.toInt(); c.drawCircle(cx, cy, r, paint)
                    paint.color = 0xFF2B1C70.toInt(); c.drawCircle(cx, cy, r * .78f, paint)
                    paint.color = 0xFFFFF0BD.toInt(); paint.strokeWidth = 1.5f * dp
                    c.drawLine(cx, cy, cx, cy - r * .6f, paint); c.drawLine(cx, cy, cx + r * .45f, cy + r * .2f, paint)
                    for (i in 0 until 3) box(c, x + w * .58f, y + h * (.26f + i * .2f), x + w * .92f, y + h * (.36f + i * .2f), if (i == 0) 0xFF9A6BFF.toInt() else line, 2 * dp) }
                else -> { if (kind == "rx" || kind == "b1") box(c, x, y, x + w, y + h * .2f, 0xFF2A5BD7.toInt()) else if (kind == "v1") box(c, x, y, x + w * .7f, y + h * .2f, 0xFF8F2BFF.toInt())
                    for (i in 0 until 4) box(c, x + w * .08f, y + h * (.3f + i * .16f), x + w * .62f, y + h * (.39f + i * .16f), if (i != 1) line else if (kind == "v1") 0xFF8F33FF.toInt() else if (kind == "h1") 0xFFF0E8E4.toInt() else 0xFFFFD400.toInt()) }
            }
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }

    // «Hotkeys»: the keys of the remote and what they do.
    fun keys(a: MainActivity) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val noColours = !Setup.colorKeys(a)
        val rows = listOf(
            "🔵" to "مێنیووی سەرەکی (لە دەستکاری: کاری شین)",
            "🔴" to "پۆلەکان · بە درێژی: ڕاپۆرتی کێشە",
            "🟢" to "TV / Radio",
            "🟡" to "دەستکاری کەناڵەکان (Edit Channel)",
            "0" to "کەناڵی پێشوو · بە درێژی: دوایین کەناڵەکان",
            "1-9" to "چوون بۆ کەناڵ بە ژمارە",
            "9 ⏳" to "بە درێژی: لیستی ٩ کەناڵ (یان دوگمەی TV)",
            "OK ⏳" to "بە درێژی: دوگمە ڕەنگییەکان لەسەر شاشە",
            "INFO" to "کارتی کەناڵ · دووجار: زانیاری درێژ",
            "🔊" to "دەنگ و ژێرنووس",
            "CH+ CH−" to "کەناڵی دواتر و پێشوو",
            "🎤" to "گەڕانی دەنگی",
            "⏯ ⏪ ⏩" to "Timeshift (ئەگەر چالاک بێت)",
            "BACK ×2" to "دەرچوون لە ئەپ")
        val extra = if (noColours) listOf("1 2 3 4" to "لە دەستکاری: شین، سوور، سەوز، زەرد") else emptyList()
        val w = window(a, "⌨ دوگمە خێراکان", "Hotkeys", "▲ ▼ هاتوچۆ     ·     BACK گەڕانەوە", .62f)
        var first: View? = null
        for ((k, t) in rows + extra) {
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(px(12f), 0, px(14f), 0)
            val key = word(a, k, 14f, yellow, true)
            key.gravity = Gravity.CENTER
            key.textDirection = View.TEXT_DIRECTION_LTR
            key.background = GradientDrawable().also { it.setColor(0x33000000); it.cornerRadius = 8 * dp; it.setStroke(px(1f), 0x66FFD400) }
            r.addView(key, LinearLayout.LayoutParams(px(92f), px(30f)))
            val what = word(a, t, 15f)
            r.addView(what, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(14f) })
            focusable(a, r, listOf(key, what))
            if (first == null) first = r
            w.body.addView(r, LinearLayout.LayoutParams(-1, px(42f)).also { it.topMargin = px(4f) })
        }
        open(w)
        first?.requestFocus()
    }
}
