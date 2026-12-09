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

// Settings, over the whole screen in the look of the channel list: the sections in a list on the right,
// and the one chosen on the left. Moving to a section with the remote opens it. The sections for the lock,
// the network and the contacts are in SettingsPages.kt.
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
    private val items = ArrayList<LinearLayout>()
    private val pages = SettingsPages(this)
    private var at = -1
    // Draws the screen again in the look chosen (Looks.kt); set by show().
    internal var paint: () -> Unit = {}

    private val sections = listOf(
        Pair(0, "ئەژمێر و بەشداری"), Pair(1, "لێدەر و پەخش"), Pair(2, "ڕووکار"), Pair(10, "تایبەتمەندییەکان"), Pair(3, "قفڵی منداڵان"),
        Pair(4, "تۆڕ و تاقیکردنەوەی خێرایی"), Pair(5, "نوێکردنەوەی ئەپ"), Pair(6, "پەیوەندی"), Pair(7, "دەربارە")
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
        val root = FrameLayout(a)
        val glows = ArrayList<ImageView>()
        for (g in listOf(Gravity.TOP or Gravity.RIGHT, Gravity.BOTTOM or Gravity.LEFT)) {
            val glow = ImageView(a)
            glows.add(glow)
            glow.setImageResource(R.drawable.glow)
            glow.scaleType = ImageView.ScaleType.FIT_XY
            glow.alpha = 0.5f
            root.addView(glow, FrameLayout.LayoutParams(px(520f), px(520f), g).also { it.setMargins(-px(160f), -px(160f), -px(160f), -px(180f)) })
        }
        val win = LinearLayout(a)
        win.orientation = LinearLayout.HORIZONTAL
        win.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.addView(win, FrameLayout.LayoutParams(fill, fill).also { val m = px(if (big) 20f else 10f); it.setMargins(m, m, m, m) })

        // The list of sections.
        val nav = LinearLayout(a)
        nav.orientation = LinearLayout.VERTICAL
        paint = {
            val l = Looks.now(a)
            root.background = Looks.screen(a)
            glows[0].setColorFilter(l.glowA)
            glows[1].setColorFilter(l.glowB)
            nav.background = Looks.card(a, 24f, false)
        }
        paint()
        nav.setPadding(px(12f), px(12f), px(12f), px(12f))
        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        val mark = ImageView(a)
        mark.setImageResource(R.drawable.logo_h)
        head.addView(mark, LinearLayout.LayoutParams(px(30f), px(28f)))
        head.addView(text("Settings", 22f, "#FFFFFF", true), LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = px(10f) })
        nav.addView(head, lp())
        // The place of each section in the list, and its kind (its sign and its page).
        for ((i, p) in sections.withIndex()) {
            val s = p.second
            val item = LinearLayout(a)
            item.gravity = Gravity.CENTER_VERTICAL
            item.setPadding(px(12f), px(if (big) 8f else 6f), px(12f), px(if (big) 8f else 6f))
            val sign = ImageView(a)
            sign.setImageDrawable(Sign(p.first))
            item.addView(sign, LinearLayout.LayoutParams(px(20f), px(20f)))
            val word = text(s, 15f)
            word.maxLines = 1
            item.addView(word, LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = px(10f) })
            item.setOnFocusChangeListener { _, has -> if (has) open(i) }
            item.setOnClickListener { open(i) }
            items.add(item)
            nav.addView(item, lp(top = 5f))
        }
        val version = try { a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
        nav.addView(View(a), lp(h = 0, weight = 1f))
        val ver = text("Hawez HD · وەشان $version", 12f, "#99FFFFFF")
        ver.gravity = Gravity.CENTER
        nav.addView(ver, lp())
        val navScroll = ScrollView(a)
        navScroll.isFillViewport = true
        navScroll.addView(nav, ViewGroup.LayoutParams(fill, wrap))
        win.addView(navScroll, LinearLayout.LayoutParams(px(if (big) 260f else 190f), fill))

        // The section chosen.
        page.orientation = LinearLayout.VERTICAL
        page.setPadding(px(20f), px(16f), px(20f), px(16f))
        val scroll = ScrollView(a)
        scroll.background = shape("#B8060E26", 24f, "#33FFFFFF")
        scroll.addView(page, ViewGroup.LayoutParams(fill, wrap))
        win.addView(scroll, LinearLayout.LayoutParams(0, fill, 1f).also { it.marginStart = px(14f) })

        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setOnDismissListener { pages.stop() }
        dialog.show()
        dialog.window?.setLayout(fill, fill)
        open(0)
        items[0].requestFocus()
    }

    // Opens a section: its item turns yellow and its page is drawn.
    private fun open(i: Int) {
        if (i == at) return
        at = i
        for ((k, item) in items.withIndex()) {
            val on = k == i
            focusable(item, shape(if (on) "#FFD400" else "#0FFFFFFF", 14f, if (on) "#FFD400" else "#1AFFFFFF"),
                shape(if (on) "#FFD400" else "#33FFFFFF", 14f, "#FFFFFF", 2.5f))
            val sign = item.getChildAt(0) as ImageView
            (sign.drawable as Sign).color = Color.parseColor(if (on) "#0A1A44" else "#FFE066")
            sign.invalidate()
            (item.getChildAt(1) as TextView).setTextColor(Color.parseColor(if (on) "#0A1A44" else "#FFFFFF"))
        }
        pages.stop()
        page.removeAllViews()
        title(sections[i].second)
        when (sections[i].first) {
            0 -> account()
            1 -> player()
            2 -> look()
            3 -> pages.lock()
            4 -> pages.network()
            5 -> pages.update()
            6 -> pages.contact()
            10 -> features()
            else -> pages.about()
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
        choice("دەنگی بنەڕەت (بۆ کەناڵی چەند دەنگ)", "lang", listOf("", "ku", "ar", "en"), listOf("خۆکار", "کوردی", "عەرەبی", "ئینگلیزی"), "")
        note("گۆڕینی Buffer دوای داخستن و کردنەوەی ئەپەکە کار دەکات.")
    }

    private fun look() {
        lookChoices()
        choice("شێوەی Resolution لەسەر کارتی کەناڵ", "res_style", listOf("p", "name"), listOf("1080p", "FHD 1080p"), "p")
        choice("ماوەی دەرکەوتنی کارتی کەناڵ", "info_s", listOf("3", "5", "8"), listOf("٣ چرکە", "٥ چرکە", "٨ چرکە"), "5")
        yesNo("کاتژمێری ١٢ کاتژمێری", "clock12", false)
        yesNo("بەرنامەکان (EPG) لەسەر کارتی کەناڵ", "epg_on", true)
        yesNo("کردنەوەی خۆکار لە کاتی هەڵکردنی تەلەفیزیۆن", "autostart", true) { if (it) AutoStart.offer(a, true) }
        yesNo("دوو جار Back بۆ دەرچوون لە ئەپ", "dback", true)
        yesNo("پۆلی دوایین سەیرکراوەکان", "recent_on", true)
        yesNo("یارییەکانی ئەمڕۆ لە کاتی کردنەوەی ئەپ", "games_start", false)
        yesNo("بیرخستنەوەی بەرنامەکان (لە خشتەی بەرنامەکان)", "remind_on", true)
        note("دڵخواز: لەسەر کەناڵێک OK دابگرە و بەری مەدە. ژمارەی کەناڵ بە دوگمەی ژمارەکان، 0 بۆ کەناڵی پێشوو.")
    }

    companion object {
        // How long the channel card stays, as chosen in Settings (milliseconds).
        fun infoMs(c: Context): Long = (c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("info_s", "5")?.toLongOrNull() ?: 5L) * 1000
    }
}
