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
//   «Skins»   the looks of the app (Looks.offered), each with its two colours; OK puts it on, and the screen is
//             drawn again in it (the app's page starts again, and the channel plays again);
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

    // «Skins»: the looks, each with its round sample; the one on now has a ✓.
    fun skins(a: MainActivity) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        val now = Looks.now(a).key
        val w = window(a, "🎨 ڕووکارەکان", "Skins · ${Looks.offered.size}", "▲ ▼ هەڵبژاردن     ·     OK دانان     ·     BACK گەڕانەوە", .5f)
        var first: View? = null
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
            val n = word(a, name, 16f, Color.WHITE, key == now)
            r.addView(n, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(14f) })
            val mark = word(a, if (key == now) "✓" else "", 18f, yellow, true)
            r.addView(mark)
            focusable(a, r, listOf(n, mark))
            r.setOnClickListener {
                w.d.dismiss()
                if (key == now) return@setOnClickListener
                p.edit().putString("look", key).apply()
                a.say("ڕووکار دانرا: $name")
                // The whole page is drawn again in the new look; the channel plays again after.
                a.window.decorView.postDelayed({ a.recreate() }, 350)
            }
            if (first == null || key == now) first = r
            w.body.addView(r, LinearLayout.LayoutParams(-1, px(48f)).also { it.topMargin = px(5f) })
        }
        // «Hawez Home»: the app as the TV's home screen (Home.kt). Put on, Android is asked to make it the home.
        val on = HomeActivity.on(a)
        val r = LinearLayout(a)
        r.gravity = Gravity.CENTER_VERTICAL
        r.setPadding(px(14f), 0, px(14f), 0)
        val n = word(a, "Hawez وەک شاشەی سەرەکی (Launcher)", 15f)
        val mark = word(a, if (on) "✓" else "✕", 18f, if (on) Color.parseColor("#2ED47A") else 0x99FFFFFF.toInt(), true)
        r.addView(n, LinearLayout.LayoutParams(0, -2, 1f))
        r.addView(mark)
        focusable(a, r, listOf(n, mark))
        r.setOnClickListener {
            w.d.dismiss()
            HomeActivity.set(a, !on)
            if (on) { a.say("لۆنچەرەکە لابرا"); return@setOnClickListener }
            a.say("ئێستا Hawez HD هەڵبژێرە و «هەمیشە» دابگرە")
            try { a.startActivity(android.content.Intent(android.provider.Settings.ACTION_HOME_SETTINGS)) }
            catch (_: Exception) {
                try { a.startActivity(android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)) } catch (_: Exception) {}
            }
        }
        w.body.addView(r, LinearLayout.LayoutParams(-1, px(48f)).also { it.topMargin = px(14f) })
        open(w)
        first?.requestFocus()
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
