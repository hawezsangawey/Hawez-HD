package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// «دامەزراندنی یەکەمجار»: once for everyone, new and old. Language, city, colour keys, look. Kept on the TV only.
object Setup {
    private const val DONE = "setup_v1"

    // While open, MainActivity leaves the keys to the steps. Tied to its screen: one closed or turned frees the keys.
    private var host: java.lang.ref.WeakReference<Activity>? = null
    val open: Boolean get() = host?.get()?.let { !it.isFinishing && !it.isDestroyed } == true

    private var after: (() -> Unit)? = null

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)

    fun done(c: Context) = prefs(c).getBoolean(DONE, false)

    // The remote has red, green, yellow and blue (true unless the viewer said it has not).
    fun colorKeys(c: Context) = prefs(c).getBoolean("color_keys", true)

    // Runs "f" now when the steps are done, else when they are.
    fun after(a: Activity, f: () -> Unit) {
        if (done(a) || !open) f() else after = f
    }

    // A text in the language chosen: Kurdish, Arabic, English.
    private fun l(c: Context, ku: String, ar: String, en: String) = when (Lang.code(c)) { "ar" -> ar; "en" -> en; else -> ku }

    private val CITIES = listOf(
        Triple("هەولێر", "أربيل", "Erbil") to (36.19 to 44.01), Triple("سلێمانی", "السليمانية", "Sulaymaniyah") to (35.56 to 45.43),
        Triple("دهۆک", "دهوك", "Duhok") to (36.87 to 42.99), Triple("کەرکووک", "كركوك", "Kirkuk") to (35.47 to 44.39),
        Triple("هەڵەبجە", "حلبجة", "Halabja") to (35.18 to 45.99), Triple("زاخۆ", "زاخو", "Zakho") to (37.14 to 42.68),
        Triple("ڕانیە", "رانية", "Ranya") to (36.25 to 44.88))

    // Comes once the opening screen has gone (Splash.kt); the app loads behind meanwhile.
    fun show(a: Activity) {
        if (done(a) || open) return
        val root = a.findViewById<ViewGroup?>(android.R.id.content) ?: return
        host = java.lang.ref.WeakReference(a)
        root.postDelayed({ if (open) build(a, root) }, 1900)
    }

    private fun build(a: Activity, root: ViewGroup) {
        val startLang = Lang.code(a)
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        fun text(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
            it.text = s
            it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            it.setTextColor(col)
            it.gravity = Gravity.CENTER
            if (bold) it.typeface = Typeface.DEFAULT_BOLD
            Fonts.fit(it)
        }
        fun round(col: Int, r: Float, edge: Int = 0, w: Float = 1.5f) = GradientDrawable().also {
            it.setColor(col); it.cornerRadius = r * dp; if (edge != 0) it.setStroke(px(w), edge)
        }
        val yellow = Color.parseColor("#FFD400")
        val ink = Color.parseColor("#0A1A44")

        val cover = FrameLayout(a)
        cover.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#173A9A"), Color.parseColor("#0B1430"), Color.parseColor("#05070D")))
        cover.isClickable = true
        // 2% inside the screen on every side, so no TV cuts the edges.
        val dm = a.resources.displayMetrics
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding((dm.widthPixels * .04f).toInt(), (dm.heightPixels * .04f).toInt(), (dm.widthPixels * .04f).toInt(), (dm.heightPixels * .03f).toInt())
        cover.addView(box, FrameLayout.LayoutParams(-1, -1))
        root.addView(cover, FrameLayout.LayoutParams(-1, -1))

        var step = 0
        var keep: View? = null
        lateinit var draw: () -> Unit

        // A choice: yellow with dark words under the remote.
        fun choice(body: View, words: List<TextView>, on: Boolean, pick: () -> Unit): LinearLayout {
            val c = LinearLayout(a)
            c.orientation = LinearLayout.VERTICAL
            c.gravity = Gravity.CENTER
            c.setPadding(px(12f), px(10f), px(12f), px(10f))
            val s = StateListDrawable()
            s.addState(intArrayOf(android.R.attr.state_focused), round(yellow, 14f, Color.WHITE, 2f))
            s.addState(intArrayOf(), round(if (on) 0x33FFD400 else 0x14FFFFFF, 14f, if (on) yellow else 0x33FFFFFF))
            c.background = s
            c.isFocusable = true
            c.isClickable = true
            c.addView(body)
            c.setOnFocusChangeListener { _, has -> for (w in words) w.setTextColor(if (has) ink else Color.WHITE) }
            c.setOnClickListener { pick() }
            c.setOnKeyListener { _, k, e ->
                if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
                    if (e.action == KeyEvent.ACTION_UP && step > 0) { step--; draw() }
                    true
                } else false
            }
            if (on) keep = c
            return c
        }

        // A small picture of a look.
        fun preview(s: Skin): View {
            val f = FrameLayout(a)
            f.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, s.screen).also { it.cornerRadius = 10 * dp }
            val list = LinearLayout(a)
            list.orientation = LinearLayout.VERTICAL
            list.setPadding(px(6f), px(6f), px(6f), px(6f))
            list.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(s.panelTop, s.panelBottom)).also {
                it.cornerRadius = 10 * dp; it.setStroke(px(1f), s.panelEdge)
            }
            for (i in 0 until 4) {
                val r = View(a)
                val on = i == 2
                r.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    if (on) intArrayOf(s.onTop, s.onBottom) else intArrayOf(s.rowTop, s.rowBottom)).also {
                    it.cornerRadius = 5 * dp; it.setStroke(px(1f), if (on) s.onEdge else s.rowEdge)
                }
                list.addView(r, LinearLayout.LayoutParams(-1, px(16f)).also { it.topMargin = if (i == 0) 0 else px(4f) })
            }
            f.addView(list, FrameLayout.LayoutParams(px(96f), -2).also { it.leftMargin = px(8f); it.topMargin = px(8f) })
            val bar = View(a)
            bar.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, s.bar).also {
                it.cornerRadius = 8 * dp; it.setStroke(px(1f), s.barEdge)
            }
            f.addView(bar, FrameLayout.LayoutParams(-1, px(28f)).also {
                it.gravity = Gravity.BOTTOM; it.setMargins(px(8f), 0, px(8f), px(8f))
            })
            return f
        }

        fun finish() {
            prefs(a).edit().putBoolean(DONE, true).commit()
            host = null
            cover.animate().alpha(0f).setDuration(350).withEndAction {
                root.removeView(cover)
                if (Lang.code(a) != startLang) a.recreate()
                else {
                    Looks.paintList(a)
                    after?.invoke(); after = null
                }
            }.start()
        }

        fun next() { if (step < 3) { step++; draw() } else finish() }

        draw = {
            box.removeAllViews()
            keep = null
            val p = prefs(a)
            val top = LinearLayout(a)
            top.gravity = Gravity.CENTER_VERTICAL
            val mark = ImageView(a)
            mark.setImageResource(R.drawable.logo_h)
            mark.setPadding(px(6f), px(6f), px(6f), px(6f))
            mark.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.parseColor("#9B3FB5"), Color.parseColor("#3A3FB0"))).also { it.cornerRadius = 9 * dp }
            top.addView(mark, LinearLayout.LayoutParams(px(36f), px(36f)))
            top.addView(text(l(a, "دامەزراندنی یەکەمجار", "الإعداد الأول", "First setup"), 20f),
                LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(10f) })
            top.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
            top.addView(text("First Installation · ${step + 1} / 4", 13f, 0xB3FFFFFF.toInt()))
            box.addView(top)

            // The four steps, done ones green with a tick, this one yellow.
            val names = listOf(l(a, "زمان", "اللغة", "Language"), l(a, "شار", "المدينة", "City"),
                l(a, "ڕیمۆت", "الريموت", "Remote"), l(a, "ڕووکار", "المظهر", "Look"))
            val row = LinearLayout(a)
            row.gravity = Gravity.CENTER_VERTICAL
            for ((i, n) in names.withIndex()) {
                val dot = text(if (i < step) "✓" else "${i + 1}", 14f, if (i == step) ink else Color.WHITE, true)
                dot.background = GradientDrawable().also {
                    it.shape = GradientDrawable.OVAL
                    it.setColor(when { i < step -> Color.parseColor("#22BB22"); i == step -> yellow; else -> 0x26FFFFFF })
                }
                row.addView(dot, LinearLayout.LayoutParams(px(30f), px(30f)))
                row.addView(text(n, 14f, if (i <= step) Color.WHITE else 0x8CFFFFFF.toInt()),
                    LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(8f) })
                if (i < 3) row.addView(View(a).also { it.setBackgroundColor(0x33FFFFFF) },
                    LinearLayout.LayoutParams(0, px(2f), 1f).also { it.setMargins(px(10f), 0, px(10f), 0) })
            }
            box.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.setMargins(px(20f), px(16f), px(20f), 0) })

            val win = LinearLayout(a)
            win.orientation = LinearLayout.VERTICAL
            win.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xF50E1E48.toInt(), 0xF7060E26.toInt())).also { it.cornerRadius = 16 * dp; it.setStroke(px(1f), 0x5978AAFF) }
            win.clipToOutline = true
            val bar = LinearLayout(a)
            bar.gravity = Gravity.CENTER_VERTICAL
            bar.setPadding(px(18f), 0, px(18f), 0)
            bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A"))).also {
                it.cornerRadii = floatArrayOf(16 * dp, 16 * dp, 16 * dp, 16 * dp, 0f, 0f, 0f, 0f)
            }
            val titles = listOf(l(a, "🌐 زمانی ئەپ هەڵبژێرە", "🌐 اختر لغة التطبيق", "🌐 Choose the app's language"),
                l(a, "📍 شارەکەت هەڵبژێرە", "📍 اختر مدينتك", "📍 Choose your city"),
                l(a, "🎮 ڕیمۆتەکەت دوگمەی ڕەنگی هەیە؟", "🎮 هل في الريموت أزرار ملونة؟", "🎮 Does your remote have colour keys?"),
                l(a, "🎨 ڕووکارەکەت هەڵبژێرە", "🎨 اختر المظهر", "🎨 Choose your look"))
            bar.addView(text(titles[step], 18f))
            win.addView(bar, LinearLayout.LayoutParams(-1, px(46f)))
            win.addView(View(a).also { it.setBackgroundColor(yellow) }, LinearLayout.LayoutParams(-1, px(2f)))
            val body = LinearLayout(a)
            body.orientation = LinearLayout.VERTICAL
            body.setPadding(px(20f), px(16f), px(20f), px(12f))
            win.addView(body, LinearLayout.LayoutParams(-1, -2))

            fun line(items: List<View>, h: Int) = LinearLayout(a).also { r ->
                for ((i, v) in items.withIndex()) r.addView(v, LinearLayout.LayoutParams(0, h, 1f).also {
                    if (i > 0) it.marginStart = px(14f)
                })
            }

            when (step) {
                0 -> {
                    val keys = listOf("ku", "ar", "en")
                    val cur = Lang.code(a)
                    body.addView(line(listOf("کوردی", "العربية", "English").mapIndexed { i, n ->
                        val t = text(n, 24f, Color.WHITE, true)
                        choice(t, listOf(t), keys[i] == cur) {
                            p.edit().putString("lang_ui", keys[i]).commit()
                            next()
                        }
                    }, px(92f)))
                }
                1 -> {
                    val cur = p.getString("city", "") ?: ""
                    val all = CITIES.map { (n, ll) -> Triple(l(a, n.first, n.second, n.third), n.first, ll) } +
                        Triple(l(a, "📍 خۆکار (بەپێی ئینتەرنێت)", "📍 تلقائي (حسب الإنترنت)", "📍 Automatic (by internet)"), "", 0.0 to 0.0)
                    for (k in all.indices step 2) {
                        body.addView(line(all.subList(k, minOf(k + 2, all.size)).map { (shown, key, ll) ->
                            val t = text(shown, 17f)
                            choice(t, listOf(t), key == cur && (key.isNotEmpty() || p.contains("city"))) {
                                p.edit().putString("city", key).putFloat("city_lat", ll.first.toFloat())
                                    .putFloat("city_lon", ll.second.toFloat()).apply()
                                next()
                            }
                        }, px(42f)), LinearLayout.LayoutParams(-1, -2).also { it.topMargin = if (k == 0) 0 else px(8f) })
                    }
                }
                2 -> {
                    val cur = colorKeys(a)
                    fun yes(): View {
                        val w = text(l(a, "بەڵێ، هەیەتی", "نعم، فيه", "Yes, it has them"), 20f, Color.WHITE, true)
                        val sub = text(l(a, "دوگمە ڕەنگییەکان بەکاردێن", "تُستخدم الأزرار الملونة", "The colour keys are used"), 13f)
                        val v = LinearLayout(a); v.orientation = LinearLayout.VERTICAL; v.gravity = Gravity.CENTER_HORIZONTAL
                        val sq = LinearLayout(a)
                        for (c in listOf("#E33333", "#22BB22", "#FFD400", "#2A6FDB")) sq.addView(View(a).also {
                            it.background = round(Color.parseColor(c), 6f, 0x66000000)
                        }, LinearLayout.LayoutParams(px(34f), px(22f)).also { it.marginStart = px(4f); it.marginEnd = px(4f) })
                        v.addView(sq); v.addView(w, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(12f) }); v.addView(sub)
                        return choice(v, listOf(w, sub), cur) { p.edit().putBoolean("color_keys", true).apply(); next() }
                    }
                    fun no(): View {
                        val w = text(l(a, "نەخێر، نییەتی", "لا، ليس فيه", "No, it hasn't"), 20f, Color.WHITE, true)
                        val sub = text(l(a, "ژمارەکانی ١ تا ٤ لە جێی ڕەنگەکان", "الأرقام ١ إلى ٤ بدل الألوان", "Keys 1 to 4 instead of the colours"), 13f)
                        val v = LinearLayout(a); v.orientation = LinearLayout.VERTICAL; v.gravity = Gravity.CENTER_HORIZONTAL
                        val nums = LinearLayout(a)
                        nums.layoutDirection = View.LAYOUT_DIRECTION_LTR
                        for (n in 1..4) nums.addView(text("$n", 16f, Color.WHITE, true).also {
                            it.background = GradientDrawable().also { g -> g.shape = GradientDrawable.OVAL; g.setColor(Color.parseColor("#2B2F3A")); g.setStroke(px(1f), 0x66FFFFFF) }
                        }, LinearLayout.LayoutParams(px(32f), px(32f)).also { it.marginStart = px(4f); it.marginEnd = px(4f) })
                        v.addView(nums); v.addView(w, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(8f) }); v.addView(sub)
                        return choice(v, listOf(w, sub), !cur) { p.edit().putBoolean("color_keys", false).apply(); next() }
                    }
                    body.addView(line(listOf(yes(), no()), px(150f)))
                    body.addView(text(l(a, "ئەگەر «نەخێر»: 1 = شین · 2 = سوور · 3 = سەوز · 4 = زەرد",
                        "إذا «لا»: 1 = أزرق · 2 = أحمر · 3 = أخضر · 4 = أصفر",
                        "If «No»: 1 = blue · 2 = red · 3 = green · 4 = yellow"), 13f, 0xCCFFFFFF.toInt()),
                        LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(10f) })
                }
                else -> {
                    val cur = p.getString("look", "classic")
                    fun look(key: String, name: String): View {
                        val s = Looks.all.first { it.key == key }
                        val w = text(name, 19f, Color.WHITE, true)
                        val v = LinearLayout(a); v.orientation = LinearLayout.VERTICAL
                        v.addView(preview(s), LinearLayout.LayoutParams(-1, px(118f)))
                        v.addView(w, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(8f) })
                        return choice(v, listOf(w), cur == key || (key == "blue" && !p.contains("look"))) {
                            p.edit().putString("look", key).apply()
                            next()
                        }
                    }
                    body.addView(line(listOf(look("blue", l(a, "ڕووکاری نوێ", "المظهر الجديد", "New look")),
                        look("classic", l(a, "ڕووکاری کۆن", "المظهر القديم", "Old look"))), px(170f)))
                    body.addView(text(l(a, "دواتر لە ڕێکخستن دەگۆڕدرێت", "يمكن تغييره لاحقاً من الإعدادات", "You can change it later in Settings"),
                        13f, 0xCCFFFFFF.toInt()), LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(10f) })
                }
            }
            box.addView(win, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(18f) })
            box.addView(View(a), LinearLayout.LayoutParams(1, 0, 1f))

            // The keys at the bottom.
            val foot = LinearLayout(a)
            foot.addView(text(l(a, "OK هەڵبژاردن ◀", "OK اختيار ◀", "OK choose ◀"), 14f))
            foot.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
            if (step > 0) foot.addView(text(l(a, "▶ پێشتر (BACK)", "▶ السابق (BACK)", "▶ Back (BACK)"), 14f))
            box.addView(foot, LinearLayout.LayoutParams(-1, -2))

            val first = keep ?: body.getFocusables(View.FOCUS_DOWN).firstOrNull()
            first?.post { first.requestFocus() }
        }
        draw()

        // Nothing put on the screen meanwhile (a channel's card, a notice) may cover the steps.
        root.viewTreeObserver.addOnGlobalLayoutListener {
            if (open && cover.parent === root && root.getChildAt(root.childCount - 1) !== cover) cover.bringToFront()
        }
        // Nothing behind the steps may take the remote while they are open (the list loading, a channel starting).
        cover.viewTreeObserver.addOnGlobalFocusChangeListener { _, now ->
            if (!open || now == null) return@addOnGlobalFocusChangeListener
            var v: View? = now
            while (v != null && v !== cover) v = v.parent as? View
            if (v == null) (keep ?: box.getFocusables(View.FOCUS_DOWN).firstOrNull())?.requestFocus()
        }
    }
}
