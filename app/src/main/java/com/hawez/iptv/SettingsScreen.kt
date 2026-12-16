package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

// Days from today to the day a code ends (a date like 2027-12-05), counted in UTC as the server does.
// 0 = it ends today, below 0 = it has ended. Null when the text is not such a date.
fun daysLeft(expires: String, nowMs: Long): Int? {
    if (expires.length != 10) return null
    val f = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    f.timeZone = TimeZone.getTimeZone("UTC")
    f.isLenient = false
    val end = try { f.parse(expires) } catch (_: Exception) { null }
    if (end == null) return null
    val today = nowMs - nowMs % 86_400_000L
    return ((end.time - today) / 86_400_000L).toInt()
}

// Settings, over the whole screen in deep blue: «ڕێکخستن» and the clock on top, the sections as tabs between
// them (the one open white), the page under them, and what the remote's keys do at the bottom. Moving to a tab
// with the remote opens it. The sections for the lock, the network and the contacts are in SettingsPages.kt;
// the look (styles and colours) in SettingsLook.kt.
// "onLook" is told each time something changes that the screen behind shows (the card, the picture).
class SettingsScreen(
    internal val a: Activity,
    internal val prefs: SharedPreferences,
    private val onRefresh: () -> Unit,
    private val onCode: () -> Unit,
    private val onResetOrder: () -> Unit,
    internal val onLook: () -> Unit,
    internal val groups: () -> List<String>
) {
    internal val dp = a.resources.displayMetrics.density
    internal val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    internal val fill = ViewGroup.LayoutParams.MATCH_PARENT
    // A television, or a screen wide enough to set things side by side.
    internal val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480
    internal val dialog = Dialog(a)
    private val page = LinearLayout(a)
    private val items = ArrayList<TextView>()
    private val pages = SettingsPages(this)
    private var at = -1
    // Draws the screen again in the look chosen (Looks.kt); set by show().
    internal var paint: () -> Unit = {}
    // The section opened first: the receiver's menu opens Settings at the part chosen there (ReceiverMenu.kt).
    var start = 0

    private val sections = listOf(
        Pair(2, "ڕووکار"), Pair(1, "لێدەر و دەنگ"), Pair(10, "تایبەتمەندی"), Pair(3, "منداڵان"), Pair(0, "ئەژمێر"),
        Pair(4, "تۆڕ"), Pair(5, "نوێکردنەوە"), Pair(6, "پەیوەندی"), Pair(7, "دەربارە")
    )

    internal fun px(v: Float) = (v * dp).toInt()

    internal fun text(s: String, sp: Float, color: String = "#FFFFFF", bold: Boolean = false): TextView {
        val t = TextView(a)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (big) sp else sp - 2)
        t.setTextColor(Color.parseColor(color))
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(t)
        return t
    }

    internal fun shape(fill: String, r: Float, stroke: String? = null, w: Float = 1f): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(Color.parseColor(fill))
        g.cornerRadius = r * dp
        if (stroke != null) g.setStroke(px(w), Color.parseColor(stroke))
        return g
    }

    // A look for the remote's focus: a white frame over the usual look.
    internal fun focusable(v: View, normal: Drawable, focused: Drawable) {
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), focused)
        s.addState(intArrayOf(), normal)
        v.background = s
        v.isFocusable = true
        v.isClickable = true
    }

    internal fun card(): LinearLayout {
        val c = LinearLayout(a)
        c.orientation = LinearLayout.VERTICAL
        c.background = shape("#12FFFFFF", 18f, "#29FFFFFF")
        c.setPadding(px(14f), px(12f), px(14f), px(12f))
        return c
    }

    internal fun lp(w: Int = fill, h: Int = wrap, top: Float = 0f, weight: Float = 0f): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(w, h, weight)
        p.topMargin = px(top)
        return p
    }

    // A button: yellow ("y"), plain ("p") or red ("r").
    internal fun button(label: String, kind: Char = 'p', onClick: () -> Unit): TextView {
        val t = text(label, 16f, if (kind == 'y') "#0A1A44" else "#FFFFFF", kind == 'y')
        t.gravity = Gravity.CENTER
        t.setPadding(px(14f), px(10f), px(14f), px(10f))
        val fillC = when (kind) { 'y' -> "#FFD400"; 'r' -> "#73C81E63"; else -> "#1AFFFFFF" }
        val edge = when (kind) { 'y' -> "#FFD400"; 'r' -> "#E0457F"; else -> "#33FFFFFF" }
        focusable(t, shape(fillC, 14f, edge), shape(fillC, 14f, "#FFFFFF", 2.5f))
        t.setOnClickListener { onClick() }
        return t
    }

    // A line with a name and its choices; the chosen one is yellow. "pick" is told the place chosen.
    internal fun option(label: String, choices: List<String>, now: Int, pick: (Int) -> Unit): LinearLayout {
        val r = LinearLayout(a)
        r.orientation = if (big) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        r.gravity = Gravity.CENTER_VERTICAL
        r.background = shape("#0FFFFFFF", 14f, "#1FFFFFFF")
        r.setPadding(px(14f), px(6f), px(8f), px(6f))
        r.addView(text(label, 16f), if (big) lp(0, wrap, 0f, 1f) else lp())
        val seg = LinearLayout(a)
        seg.background = shape("#4D000000", 99f)
        seg.setPadding(px(3f), px(3f), px(3f), px(3f))
        val chips = ArrayList<TextView>()
        fun paint(sel: Int) {
            for ((i, c) in chips.withIndex()) {
                val on = i == sel
                c.setTextColor(Color.parseColor(if (on) "#0A1A44" else "#CFD8EE"))
                c.typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                Fonts.fit(c)
                focusable(c, shape(if (on) "#FFD400" else "#00000000", 99f), shape(if (on) "#FFD400" else "#33FFFFFF", 99f, "#FFFFFF", 2f))
            }
        }
        for ((i, s) in choices.withIndex()) {
            val c = text(s, 14f)
            c.setPadding(px(12f), px(5f), px(12f), px(5f))
            c.setOnClickListener { paint(i); pick(i) }
            chips.add(c)
            seg.addView(c)
        }
        paint(now)
        r.addView(seg, LinearLayout.LayoutParams(wrap, wrap).also { if (!big) it.topMargin = px(6f) })
        return r
    }

    internal fun title(s: String) = page.addView(text(s, 24f, "#FFE066", true), lp())
    internal fun add(v: View, top: Float = 10f) = page.addView(v, lp(top = top))
    internal fun note(s: String) = add(text(s, 13f, "#AAB6D3"))

    // Two parts side by side on a television, one under the other on a phone.
    internal fun pair(first: View, second: View, firstWeight: Float = 1.2f): LinearLayout {
        val r = LinearLayout(a)
        r.orientation = if (big) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        if (big) {
            r.addView(first, LinearLayout.LayoutParams(0, wrap, firstWeight))
            r.addView(second, LinearLayout.LayoutParams(0, wrap, 1f).also { it.marginStart = px(14f) })
        } else {
            r.addView(first, lp())
            r.addView(second, lp(top = 10f))
        }
        return r
    }

    fun show() {
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(a)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#0D2C80"), Color.parseColor("#0A2268"), Color.parseColor("#061640")))
        root.setPadding(px(if (big) 28f else 12f), px(if (big) 16f else 10f), px(if (big) 28f else 12f), px(8f))

        // On top, from the right: the name, the tabs, the clock.
        val top = LinearLayout(a)
        top.gravity = Gravity.CENTER_VERTICAL
        top.addView(text("ڕێکخستن", 26f, "#FFFFFF", true))
        val tabs = LinearLayout(a)
        tabs.gravity = Gravity.CENTER_VERTICAL
        tabs.background = shape("#24FFFFFF", 99f)
        tabs.setPadding(px(5f), px(5f), px(5f), px(5f))
        for ((i, p) in sections.withIndex()) {
            val tab = text(p.second, 15f)
            tab.maxLines = 1
            tab.setPadding(px(if (big) 16f else 10f), px(7f), px(if (big) 16f else 10f), px(7f))
            tab.setOnFocusChangeListener { _, has -> if (has) open(i) }
            tab.setOnClickListener { open(i) }
            items.add(tab)
            tabs.addView(tab, LinearLayout.LayoutParams(wrap, wrap).also { if (i > 0) it.marginStart = px(2f) })
        }
        val middle = LinearLayout(a)
        middle.gravity = Gravity.CENTER
        middle.addView(tabs)
        val roll = HorizontalScrollView(a)
        roll.isHorizontalScrollBarEnabled = false
        roll.isFillViewport = true
        roll.addView(middle, ViewGroup.LayoutParams(fill, wrap))
        top.addView(roll, LinearLayout.LayoutParams(0, wrap, 1f).also { it.marginStart = px(16f); it.marginEnd = px(16f) })
        val clock = text(SimpleDateFormat(if (prefs.getBoolean("clock12", false)) "h:mm" else "HH:mm", Locale.US).format(java.util.Date()), 24f, "#FFFFFF", true)
        top.addView(clock)
        root.addView(top, lp())

        // The page of the tab open.
        page.orientation = LinearLayout.VERTICAL
        page.setPadding(px(8f), px(10f), px(8f), px(10f))
        val scroll = ScrollView(a)
        scroll.addView(page, ViewGroup.LayoutParams(fill, wrap))
        root.addView(scroll, lp(h = 0, top = 12f, weight = 1f))
        val version = try { a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
        val keys = text("◀ ▶ بەشەکان   ·   ▲ ▼ جووڵە   ·   OK هەڵبژاردن   ·   BACK گەڕانەوە   ·   Hawez HD $version", 13f, "#9FB0D8")
        keys.gravity = Gravity.CENTER
        root.addView(keys, lp(top = 6f))

        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setOnDismissListener { pages.stop() }
        dialog.show()
        dialog.window?.setLayout(fill, fill)
        val first = start.coerceIn(0, items.size - 1)
        open(first)
        items[first].requestFocus()
    }

    // Opens a section: its tab turns white and its page is drawn.
    private fun open(i: Int) {
        if (i == at) return
        at = i
        for ((k, tab) in items.withIndex()) {
            val on = k == i
            focusable(tab, shape(if (on) "#FFFFFF" else "#00000000", 99f), shape(if (on) "#FFFFFF" else "#33FFFFFF", 99f, "#FFE066", 2.5f))
            tab.setTextColor(Color.parseColor(if (on) "#0A1A44" else "#D5DEF5"))
            tab.typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            Fonts.fit(tab)
        }
        pages.stop()
        page.removeAllViews()
        when (sections[i].first) {
            0 -> { title("ئەژمێر و بەشداری"); account() }
            1 -> { title("لێدەر و دەنگ"); player() }
            2 -> lookGallery()
            3 -> { title("قفڵی منداڵان"); pages.lock() }
            4 -> { title("تۆڕ و تاقیکردنەوەی خێرایی"); pages.network() }
            5 -> { title("نوێکردنەوەی ئەپ"); pages.update() }
            6 -> { title("پەیوەندی"); pages.contact() }
            10 -> features()
            else -> { title("دەربارە"); pages.about() }
        }
    }

    internal fun again() {
        val i = at
        at = -1
        open(i)
    }

    private fun account() {
        val code = prefs.getString("code", "") ?: ""
        val expires = (if (code.isEmpty()) null else prefs.getString("expires", null)) ?: ""
        val days = daysLeft(expires, System.currentTimeMillis())
        val color = when {
            expires == "none" -> "#2EE59D"
            days == null -> "#CFD8EE"
            days <= 7 -> "#FF4D6D"
            days <= 30 -> "#FFD400"
            else -> "#2EE59D"
        }
        val left = card()
        left.orientation = LinearLayout.HORIZONTAL
        left.gravity = Gravity.CENTER_VERTICAL
        val ring = FrameLayout(a)
        val rd = Ring(dp, color)
        rd.part = if (expires == "none") 1f else ((days ?: 0) / 365f)
        ring.background = rd
        val inner = LinearLayout(a)
        inner.orientation = LinearLayout.VERTICAL
        inner.gravity = Gravity.CENTER
        val big1 = when {
            expires == "none" -> "∞"
            days == null -> "—"
            days < 0 -> "٠"
            else -> kurdishDigits(days.toString())
        }
        inner.addView(text(big1, 32f, color, true))
        inner.addView(text(if (days != null && days < 0) "بەسەرچووە" else "ڕۆژ ماوە", 13f, "#CFD8EE"))
        ring.addView(inner, FrameLayout.LayoutParams(wrap, wrap, Gravity.CENTER))
        left.addView(ring, LinearLayout.LayoutParams(px(130f), px(130f)))
        val kv = LinearLayout(a)
        kv.orientation = LinearLayout.VERTICAL
        fun pairKv(k: String, v: String, mono: Boolean) {
            kv.addView(text(k, 13f, "#AAB6D3"), lp(top = 6f))
            val t = text(v, if (mono) 19f else 17f, if (mono) "#FFD400" else "#FFFFFF", true)
            if (mono) t.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            t.textDirection = View.TEXT_DIRECTION_LTR
            kv.addView(t)
        }
        pairKv("کۆد", code.ifEmpty { "—" }, true)
        val until = if (expires.length == 10) expires.substring(8, 10) + "/" + expires.substring(5, 7) + "/" + expires.substring(0, 4)
        else if (expires == "none") "بێ بەسەرچوون" else "—"
        pairKv("بەسەرچوون", until, false)
        left.addView(kv, LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = px(18f) })

        val right = LinearLayout(a)
        right.orientation = LinearLayout.VERTICAL
        val dev = card()
        dev.addView(text("ئەم ئامێرە", 13f, "#AAB6D3"))
        val tag = text(Access.deviceTag(a), 17f, "#FFD400", true)
        tag.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        dev.addView(tag)
        dev.addView(text(Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE, 13f, "#CFD8EE"))
        right.addView(dev, lp())
        right.addView(button("نوێکردنەوەی لیستی کەناڵەکان", 'y') { dialog.dismiss(); onRefresh() }, lp(top = 8f))
        right.addView(button("گۆڕینی کۆدی چالاککردن") { dialog.dismiss(); onCode() }, lp(top = 8f))
        right.addView(button("گەڕاندنەوەی ڕیزبەندی کەناڵەکان") { dialog.dismiss(); onResetOrder() }, lp(top = 8f))
        add(pair(left, right), 12f)
    }

    // A choice kept as a word in Settings: "keys" are the words kept, "names" what is shown.
    private fun choice(label: String, key: String, keys: List<String>, names: List<String>, start: String) =
        add(option(label, names, keys.indexOf(prefs.getString(key, start) ?: start).coerceAtLeast(0)) {
            prefs.edit().putString(key, keys[it]).apply()
            onLook()
        }, 8f)

    private fun yesNo(label: String, key: String, start: Boolean, then: (Boolean) -> Unit = {}) =
        add(option(label, listOf("نەخێر", "بەڵێ"), if (prefs.getBoolean(key, start)) 1 else 0) {
            prefs.edit().putBoolean(key, it == 1).apply()
            onLook()
            then(it == 1)
        }, 8f)

    private fun player() {
        choice("قەبارەی وێنە", "zoom", listOf("fit", "fill", "zoom"), listOf("Fit", "Fill", "Zoom"), "fit")
        choice("Buffer (بۆ ئینتەرنێتی لاواز گەورەتری بکە)", "buffer", listOf("low", "normal", "high"), listOf("کەم", "ئاسایی", "زۆر"), "normal")
        yesNo("کردنەوەی دوایین کەناڵ لە کاتی کردنەوەی ئەپ", "resume", true)
        yesNo("ژێرنووس (Subtitles) خۆی دەربکەوێت", "subs_auto", false)
        choice("دەنگی بنەڕەت (بۆ کەناڵی چەند دەنگ)", "lang", listOf("", "ku", "ar", "en"), listOf("خۆکار", "کوردی", "عەرەبی", "ئینگلیزی"), "")
        note("گۆڕینی Buffer دوای داخستن و کردنەوەی ئەپەکە کار دەکات.")
    }

    // The rest of the look page, under the styles and the colours (SettingsLook.kt).
    internal fun lookRest() {
        choice("شێوەی Resolution لەسەر کارتی کەناڵ", "res_style", listOf("p", "name"), listOf("1080p", "FHD 1080p"), "p")
        choice("ماوەی دەرکەوتنی کارتی کەناڵ", "info_s", listOf("3", "5", "8"), listOf("٣ چرکە", "٥ چرکە", "٨ چرکە"), "5")
        choice("پەڕەی نوێکردنەوەی ئەپ", "upd_look", listOf("steps", "card"), listOf("هەنگاوەکان", "کارتی شووشەیی"), "steps")
        // The city of the weather and the prayer times (City.kt).
        add(button("📍 شار: ${City.now(a)} · گۆڕین (کەشوهەوا و کاتی بانگ)") { City.show(a) { again() } }, 8f)
        yesNo("کاتژمێری ١٢ کاتژمێری", "clock12", false)
        yesNo("بەرنامەکان (EPG) لەسەر کارتی کەناڵ", "epg_on", true)
        yesNo("کردنەوەی خۆکار لە کاتی هەڵکردنی تەلەفیزیۆن", "autostart", true) { if (it) AutoStart.offer(a, true) }
        yesNo("دوو جار Back بۆ دەرچوون لە ئەپ", "dback", true)
        yesNo("یارییەکانی ئەمڕۆ لە کاتی کردنەوەی ئەپ", "games_start", false)
        yesNo("بیرخستنەوەی بەرنامەکان (لە خشتەی بەرنامەکان)", "remind_on", true)
        note("دڵخواز: لەسەر کەناڵێک OK دابگرە و بەری مەدە. ژمارەی کەناڵ بە دوگمەی ژمارەکان، 0 بۆ کەناڵی پێشوو.")
    }

    companion object {
        // How long the channel card stays, as chosen in Settings (milliseconds).
        fun infoMs(c: Context): Long = (c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("info_s", "5")?.toLongOrNull() ?: 5L) * 1000
    }
}
