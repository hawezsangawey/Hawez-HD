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
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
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

// Settings in the receiver's blue (sample N1): the sections in a window on the right (a strip on top on a
// phone), the one open in a window on the left. Every choice is a row: ◀ ▶ or OK change it; BACK goes back to
// the sections. Pages: SettingsPages.kt, SettingsAccount.kt, SettingsLook.kt, Features.kt.
// "onLook" is told each time something changes that the screen behind shows (the card, the picture).
class SettingsScreen(
    internal val a: Activity,
    internal val prefs: SharedPreferences,
    internal val onRefresh: () -> Unit,
    internal val onCode: () -> Unit,
    internal val onResetOrder: () -> Unit,
    internal val onLook: () -> Unit,
    internal val groups: () -> List<String>
) {
    internal val dp = a.resources.displayMetrics.density
    internal val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    internal val fill = ViewGroup.LayoutParams.MATCH_PARENT
    internal val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480
    internal val dialog = Dialog(a)
    private val page = LinearLayout(a)
    private val items = ArrayList<View>()
    private val pages = SettingsPages(this)
    private var at = -1
    private lateinit var barTitle: TextView
    private lateinit var barEn: TextView
    // Draws the screen again in the look chosen (Looks.kt).
    internal var paint: () -> Unit = {}
    // The section opened first: the receiver's menu opens Settings at the part chosen there (ReceiverMenu.kt).
    var start = 0

    private val yellow = Color.parseColor("#FFD400")
    private val ink = Color.parseColor("#0A1A44")

    // Its page, name, English name and icon (HomeIcon in HomeApps.kt).
    private class Part(val id: Int, val name: String, val en: String, val icon: String)
    private val sections = listOf(
        Part(2, "ڕووکار", "APPEARANCE", "sun"), Part(1, "لێدەر و دەنگ", "PLAYER", "tv"), Part(10, "پلاگینەکان", "PLUGINS", "star"),
        Part(3, "منداڵان", "PARENTAL", "kid"), Part(0, "ئەژمێر", "ACCOUNT", "lock"), Part(4, "تۆڕ", "NETWORK", "wifi"),
        Part(5, "نوێکردنەوە", "UPDATE", "down"), Part(6, "پەیوەندی", "CONTACT", "menu"), Part(7, "دەربارە", "ABOUT", "gear"),
        Part(8, "کاتی بانگ", "PRAYER", "moon"))
    // On a television the receiver menu has its own tiles for plugins, parental, network and update: each opens here
    // alone (ReceiverMenu.kt), and Settings lists the rest. A phone, with no such menu, lists every part.
    private val menuOnly = setOf(10, 3, 4, 5)
    private val shown: List<Int> by lazy {
        when {
            PhoneLook.phone(a) -> sections.indices.toList()
            sections.getOrNull(start)?.id in menuOnly -> listOf(start)
            else -> listOf(2, 1, 8, 0, 6, 7).map { id -> sections.indexOfFirst { it.id == id } }.filter { it >= 0 }
        }
    }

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

    // The yellow of the row the remote is on.
    private fun lit(r: Float) = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(yellow, Color.parseColor("#F5B800"))).also {
        it.cornerRadius = r * dp; it.setStroke(px(2f), Color.WHITE)
    }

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
        c.background = shape("#0FFFFFFF", 12f, "#3378AAFF")
        c.setPadding(px(14f), px(12f), px(14f), px(12f))
        return c
    }

    internal fun lp(w: Int = fill, h: Int = wrap, top: Float = 0f, weight: Float = 0f): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(w, h, weight)
        p.topMargin = px(top)
        return p
    }

    // A button: yellow ("y"), plain ("p") or red ("r"); yellow with dark words while the remote is on it.
    internal fun button(label: String, kind: Char = 'p', onClick: () -> Unit): TextView {
        val color = if (kind == 'y') "#0A1A44" else "#FFFFFF"
        val t = text(label, 16f, color, kind == 'y')
        t.gravity = Gravity.CENTER
        t.setPadding(px(14f), px(10f), px(14f), px(10f))
        t.minHeight = px(42f)
        val normal = when (kind) { 'y' -> shape("#FFD400", 10f, "#FFD400"); 'r' -> shape("#59C81E63", 10f, "#E0457F"); else -> shape("#0DFFFFFF", 10f, "#3378AAFF") }
        focusable(t, normal, lit(10f))
        t.setOnFocusChangeListener { _, has -> t.setTextColor(if (has) ink else Color.parseColor(color)) }
        t.setOnClickListener { onClick() }
        return t
    }

    // A row with a name and its choices: «◀ the one chosen ▶» in yellow; ◀ ▶ or OK change it.
    // "pick" is told the place chosen.
    internal fun option(label: String, choices: List<String>, now: Int, pick: (Int) -> Unit): LinearLayout {
        val r = LinearLayout(a)
        r.gravity = Gravity.CENTER_VERTICAL
        r.layoutDirection = View.LAYOUT_DIRECTION_RTL
        r.setPadding(px(14f), px(6f), px(14f), px(6f))
        r.minimumHeight = px(42f)
        val n = text(label, 15f)
        n.maxLines = 2
        val v = text("", 14f, "#FFD400", true)
        v.maxLines = 1
        r.addView(n, LinearLayout.LayoutParams(0, wrap, 1f))
        r.addView(v, LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = px(10f) })
        var sel = now.coerceIn(0, maxOf(0, choices.size - 1))
        // "No" and "yes" read as a cross or a tick; other choices as «◀ the one chosen ▶».
        val yesNo = choices.size == 2 && choices[0] == "نەخێر"
        fun paint() {
            val c = choices.getOrElse(sel) { "" }
            v.text = if (yesNo) (if (sel == 1) "✓ " else "✕ ") + c else "◀ $c ▶"
            Fonts.fit(v)
        }
        paint()
        fun go(by: Int) {
            if (choices.isEmpty()) return
            sel = ((sel + by) % choices.size + choices.size) % choices.size
            paint()
            pick(sel)
        }
        focusable(r, shape("#0DFFFFFF", 10f, "#3378AAFF"), lit(10f))
        r.setOnFocusChangeListener { _, has -> n.setTextColor(if (has) ink else Color.WHITE); v.setTextColor(if (has) ink else yellow) }
        r.setOnKeyListener { _, k, e ->
            if (e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (k) {
                KeyEvent.KEYCODE_DPAD_LEFT -> { go(1); true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { go(-1); true }
                else -> false
            }
        }
        r.setOnClickListener { go(1) }
        return r
    }

    // The name of what is open, on the blue bar of the window.
    internal fun title(s: String) { barTitle.text = s; Fonts.fit(barTitle) }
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

    // A window of the receiver: the blue bar with a name and an English name, the yellow line, then its body.
    private fun window(name: String, en: String, body: View): Triple<LinearLayout, TextView, TextView> {
        val w = LinearLayout(a)
        w.orientation = LinearLayout.VERTICAL
        w.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF5122860.toInt(), 0xF7081230.toInt())).also {
            it.cornerRadius = 14 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        w.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.layoutDirection = View.LAYOUT_DIRECTION_RTL
        bar.setPadding(px(14f), 0, px(14f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        val t = text(name, 16f, "#FFFFFF", true)
        val e = text(en, 11f, "#D9FFFFFF")
        bar.addView(t)
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(e)
        w.addView(bar, LinearLayout.LayoutParams(fill, px(38f)))
        w.addView(View(a).also { it.setBackgroundColor(yellow) }, LinearLayout.LayoutParams(fill, px(2f)))
        w.addView(body, LinearLayout.LayoutParams(fill, 0, 1f))
        return Triple(w, t, e)
    }

    fun show() {
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(a)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.background = GradientDrawable(GradientDrawable.Orientation.TR_BL, intArrayOf(Color.parseColor("#163A9A"), Color.parseColor("#0A1638"), Color.parseColor("#040810")))
        root.setPadding(px(if (big) 22f else 10f), px(if (big) 14f else 10f), px(if (big) 22f else 10f), px(6f))

        val top = LinearLayout(a)
        top.gravity = Gravity.CENTER_VERTICAL
        top.addView(text("ڕێکخستن · Hawez HD", 18f, "#FFFFFF", true))
        top.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        val clock = text(SimpleDateFormat(if (prefs.getBoolean("clock12", false)) "h:mm" else "HH:mm", Locale.US).format(java.util.Date()), 20f, "#FFFFFF", true)
        clock.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        top.addView(clock)
        root.addView(top, lp())

        // The sections: each an icon and a name, yellow under the remote, framed in yellow while open.
        for ((i, p) in shown.map { sections[it] }.withIndex()) {
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.layoutDirection = View.LAYOUT_DIRECTION_RTL
            r.setPadding(px(12f), 0, px(12f), 0)
            val icon = HomeIcon(p.icon, Color.WHITE)
            val n = text(p.name, 15f)
            n.maxLines = 1
            r.addView(ImageView(a).also { it.setImageDrawable(icon) }, LinearLayout.LayoutParams(px(19f), px(19f)))
            r.addView(n, LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = px(10f) })
            val st = StateListDrawable()
            st.addState(intArrayOf(android.R.attr.state_focused), lit(9f))
            st.addState(intArrayOf(android.R.attr.state_selected), shape("#26FFD400", 9f, "#99FFD400"))
            st.addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
            r.background = st
            r.isFocusable = true
            r.isClickable = true
            r.setOnFocusChangeListener { _, has ->
                n.setTextColor(if (has) ink else Color.WHITE); icon.color = if (has) ink else Color.WHITE; icon.invalidateSelf()
                if (has) open(i)
            }
            r.setOnClickListener { open(i); page.getChildAt(0)?.let { v -> if (v.isFocusable) v.requestFocus() else page.focusSearch(View.FOCUS_DOWN)?.requestFocus() } }
            items.add(r)
        }

        // The page of the section open, in its window.
        page.orientation = LinearLayout.VERTICAL
        page.setPadding(px(10f), px(4f), px(10f), px(10f))
        val scroll = ScrollView(a)
        scroll.isVerticalScrollBarEnabled = false
        scroll.addView(page, ViewGroup.LayoutParams(fill, wrap))
        val (content, t, e) = window("", "", scroll)
        barTitle = t
        barEn = e

        if (big) {
            val list = LinearLayout(a)
            list.orientation = LinearLayout.VERTICAL
            list.setPadding(px(8f), px(6f), px(8f), px(8f))
            for (r in items) list.addView(r, LinearLayout.LayoutParams(fill, px(40f)).also { it.topMargin = px(3f) })
            val (side, _, _) = window("بەشەکان", "SECTIONS", list)
            val body = LinearLayout(a)
            body.layoutDirection = View.LAYOUT_DIRECTION_RTL
            body.addView(side, LinearLayout.LayoutParams(px(230f), fill))
            body.addView(content, LinearLayout.LayoutParams(0, fill, 1f).also { it.marginStart = px(14f) })
            root.addView(body, lp(h = 0, top = 12f, weight = 1f))
        } else {
            val strip = LinearLayout(a)
            strip.layoutDirection = View.LAYOUT_DIRECTION_RTL
            for (r in items) strip.addView(r, LinearLayout.LayoutParams(wrap, px(38f)).also { it.marginStart = px(4f) })
            val roll = HorizontalScrollView(a)
            roll.isHorizontalScrollBarEnabled = false
            roll.addView(strip)
            root.addView(roll, lp(top = 8f))
            root.addView(content, lp(h = 0, top = 8f, weight = 1f))
        }
        val version = try { a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
        val keys = text("▲ ▼ بەشەکان   ·   ◀ ▶ گۆڕین   ·   OK هەڵبژاردن   ·   BACK گەڕانەوە   ·   Hawez HD $version", 12f, "#9FB0D8")
        keys.gravity = Gravity.CENTER
        root.addView(keys, lp(top = 6f))

        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setOnDismissListener { pages.stop() }
        // BACK on the page goes back to its section first; on the sections it closes Settings.
        dialog.setOnKeyListener { _, k, ev ->
            if (k == KeyEvent.KEYCODE_BACK && ev.action == KeyEvent.ACTION_UP && at >= 0 && items.none { it.hasFocus() }) {
                items[at].requestFocus(); true
            } else false
        }
        dialog.show()
        dialog.window?.setLayout(fill, fill)
        val first = shown.indexOf(start).coerceIn(0, items.size - 1)
        open(first)
        items[first].requestFocus()
    }

    // Opens a section: its row is framed, its name goes on the bar and its page is drawn.
    private fun open(i: Int) {
        if (i == at) return
        at = i
        items.forEachIndexed { k, v -> v.isSelected = k == i }
        val p = sections[shown[i]]
        barTitle.text = p.name
        barEn.text = p.en
        Fonts.fit(barTitle)
        pages.stop()
        page.removeAllViews()
        when (p.id) {
            0 -> { title("ئەژمێر و بەشداری"); account() }
            1 -> { title("لێدەر و دەنگ"); player() }
            2 -> lookGallery()
            3 -> { title("قفڵی منداڵان"); pages.lock() }
            4 -> { title("تۆڕ و تاقیکردنەوەی خێرایی"); pages.network() }
            5 -> { title("نوێکردنەوەی ئەپ"); pages.update() }
            6 -> { title("پەیوەندی"); pages.contact() }
            10 -> features()
            8 -> prayerPage()
            else -> { title("دەربارە"); pages.about() }
        }
    }

    internal fun again() {
        val i = at
        at = -1
        open(i)
    }

    // A choice kept as a word in Settings: "keys" are the words kept, "names" what is shown.
    private fun choice(label: String, key: String, keys: List<String>, names: List<String>, start: String) =
        add(option(label, names, keys.indexOf(prefs.getString(key, start) ?: start).coerceAtLeast(0)) {
            prefs.edit().putString(key, keys[it]).apply()
            onLook()
        }, 6f)

    private fun yesNo(label: String, key: String, start: Boolean, then: (Boolean) -> Unit = {}) =
        add(option(label, listOf("نەخێر", "بەڵێ"), if (prefs.getBoolean(key, start)) 1 else 0) {
            prefs.edit().putBoolean(key, it == 1).apply()
            onLook()
            then(it == 1)
        }, 6f)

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
        choice("شێوەی دەنگ (Volume)", "vol_style", listOf("capsule", "bar"), listOf("کەپسوول", "شریت"), "capsule")
        choice("پەڕەی نوێکردنەوەی ئەپ", "upd_look", listOf("steps", "card"), listOf("هەنگاوەکان", "کارتی شووشەیی"), "steps")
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
        fun infoMs(
