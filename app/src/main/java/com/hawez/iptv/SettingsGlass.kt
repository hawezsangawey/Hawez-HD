package com.hawez.iptv

import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// Settings on a screen that is touched, a phone, a tablet or a car (SettingsTouch.kt): its parts, in glass. The pages are
// those of the television; only what they are made of is drawn another way: rows that stand together in one glass
// group with a line between them, a switch for «no / yes», choices side by side, or a small window when they are many.

internal const val GLASS_ROW = "row"
private const val GROUP = "group"
internal const val GLASS_INK = 0xFF1C3E96.toInt()

// The same size a little bigger in a car.
internal fun SettingsScreen.u(v: Float) = px(v * grow)

// A text in the language chosen.
internal fun SettingsScreen.say(ku: String, ar: String, en: String) = when (Lang.code(a)) { "ar" -> ar; "en" -> en; else -> ku }

internal fun SettingsScreen.glass(fill: Int = 0x24FFFFFF, r: Float = 24f, edge: Int = 0x45FFFFFF) = GradientDrawable().also {
    it.setColor(fill)
    it.cornerRadius = px(r).toFloat()
    if (edge != 0) it.setStroke(maxOf(1, px(1f)), edge)
}

// The wave under a finger, and a white edge where a remote or a knob stands.
internal fun SettingsScreen.touched(normal: Drawable?, r: Float): Drawable {
    val s = StateListDrawable()
    s.addState(intArrayOf(android.R.attr.state_focused), glass(0x33FFFFFF, r, Color.WHITE))
    s.addState(intArrayOf(), normal ?: ColorDrawable(Color.TRANSPARENT))
    return RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), s, GradientDrawable().also { it.setColor(Color.WHITE); it.cornerRadius = px(r).toFloat() })
}

// Puts a view on the page: rows one after another share a group.
internal fun SettingsScreen.glassAdd(v: View, top: Float) {
    if (v.tag != GLASS_ROW) { page.addView(v, lp(top = top)); return }
    val last = page.getChildAt(page.childCount - 1)
    val g = if (last?.tag == GROUP) last as LinearLayout else group().also { page.addView(it, lp(top = if (page.childCount == 0) 4f else 14f)) }
    into(g, v)
}

internal fun SettingsScreen.group(): LinearLayout {
    val g = LinearLayout(a)
    g.tag = GROUP
    g.orientation = LinearLayout.VERTICAL
    g.background = glass()
    g.clipToOutline = true
    return g
}

internal fun SettingsScreen.into(g: LinearLayout, v: View) {
    if (g.childCount > 0) g.addView(View(a).also { it.setBackgroundColor(0x26FFFFFF) }, LinearLayout.LayoutParams(fill, maxOf(1, px(.8f))).also { it.marginStart = u(60f) })
    g.addView(v, lp())
}

// A row: its tile, its name, a short line under it, and at the end a word, an arrow or a switch.
internal fun SettingsScreen.glassRow(icon: SetIcon?, name: String, sub: String = "", value: String = "", end: View? = null, lit: Boolean = false, act: () -> Unit): LinearLayout {
    val r = LinearLayout(a)
    r.tag = GLASS_ROW
    r.gravity = Gravity.CENTER_VERTICAL
    r.layoutDirection = dir
    r.setPadding(u(14f), u(7f), u(14f), u(7f))
    r.minimumHeight = u(if (sub.isEmpty()) 54f else 62f)
    if (icon != null) r.addView(ImageView(a).also { it.setImageDrawable(icon) }, LinearLayout.LayoutParams(u(34f), u(34f)).also { it.marginEnd = u(12f) })
    val col = LinearLayout(a)
    col.orientation = LinearLayout.VERTICAL
    val n = text(name, 16f, if (lit) "#1C3E96" else "#FFFFFF", lit)
    n.maxLines = 2
    col.addView(n)
    if (sub.isNotEmpty()) col.addView(text(sub, 12.5f, "#B8C4E4").also { it.maxLines = 2 }, lp(top = 2f))
    r.addView(col, LinearLayout.LayoutParams(0, wrap, 1f))
    val v = text(value, 14f, if (lit) "#1C3E96" else "#B8C4E4")
    v.isSingleLine = true
    v.ellipsize = TextUtils.TruncateAt.END
    v.maxWidth = u(170f)
    v.id = android.R.id.text2
    r.addView(v, LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = u(10f) })
    if (end != null) r.addView(end, LinearLayout.LayoutParams(u(48f), u(28f)).also { it.marginStart = u(8f) })
    else r.addView(ImageView(a).also { it.setImageDrawable(HomeIcon(if (dir == View.LAYOUT_DIRECTION_RTL) "back" else "fwd", if (lit) GLASS_INK else 0x99FFFFFF.toInt())) },
        LinearLayout.LayoutParams(u(17f), u(17f)).also { it.marginStart = u(6f) })
    r.background = touched(if (lit) glass(0xF2FFFFFF.toInt(), 18f, 0) else null, if (lit) 18f else 0f)
    r.isFocusable = true
    r.isClickable = true
    r.setOnClickListener { act() }
    return r
}

// A choice, as option() of the television: a switch, choices side by side, or a row that opens them all.
internal fun SettingsScreen.glassOption(label: String, choices: List<String>, now: Int, pick: (Int) -> Unit): LinearLayout {
    var sel = now.coerceIn(0, maxOf(0, choices.size - 1))
    if (choices.size == 2 && (choices[0] == "نەخێر" || choices[0] == "کراوە")) {
        val k = Knob(a)
        k.layoutDirection = dir
        k.set(sel == 1)
        val icon = if (choices[0] == "کراوە") SetIcon("lock", 'r') else SetIcon.of(label)
        return glassRow(icon, label, end = k) { sel = 1 - sel; k.set(sel == 1, true); pick(sel) }
    }
    if (choices.size in 2..4 && choices.sumOf { it.length } <= (if (broad) 60 else 32)) {
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.layoutDirection = dir
        box.addView(text(label, 14f, "#C9D3EE"), LinearLayout.LayoutParams(fill, wrap).also { it.setMargins(u(8f), px(8f), u(8f), u(6f)) })
        val bar = LinearLayout(a)
        bar.layoutDirection = dir
        bar.background = glass(0x47000A2E, 15f, 0)
        bar.setPadding(u(4f), u(4f), u(4f), u(4f))
        val all = ArrayList<TextView>()
        fun paint() = all.forEachIndexed { i, t ->
            t.background = touched(if (i == sel) glass(Color.WHITE, 12f, 0) else null, 12f)
            t.setTextColor(if (i == sel) GLASS_INK else 0xE6FFFFFF.toInt())
        }
        for ((i, c) in choices.withIndex()) {
            val t = text(c, 14.5f, "#FFFFFF")
            t.gravity = Gravity.CENTER
            t.isSingleLine = true
            t.isFocusable = true
            t.setOnClickListener { if (sel != i) { sel = i; paint(); pick(i) } }
            all.add(t)
            bar.addView(t, LinearLayout.LayoutParams(0, u(40f), 1f).also { if (i > 0) it.marginStart = u(3f) })
        }
        paint()
        box.addView(bar)
        return box
    }
    lateinit var row: LinearLayout
    row = glassRow(SetIcon.of(label), label, value = choices.getOrElse(sel) { "" }) {
        glassPick(label, choices, sel) { i ->
            sel = i
            row.findViewById<TextView>(android.R.id.text2)?.let { it.text = choices[i]; Fonts.fit(it) }
            pick(i)
        }
    }
    return row
}

// All the choices of a row, in a window: from the bottom of a phone, in the middle of a wide screen.
private fun SettingsScreen.glassPick(label: String, choices: List<String>, sel: Int, done: (Int) -> Unit) {
    val d = Dialog(a)
    d.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val outer = FrameLayout(a)
    outer.setOnClickListener { d.dismiss() }
    val win = LinearLayout(a)
    win.orientation = LinearLayout.VERTICAL
    win.layoutDirection = dir
    win.isClickable = true
    win.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFC24489F.toInt(), 0xFC2C2A72.toInt())).also {
        it.cornerRadius = px(28f).toFloat(); it.setStroke(maxOf(1, px(1f)), 0x45FFFFFF)
    }
    win.setPadding(u(10f), u(16f), u(10f), u(10f))
    val head = text(label, 17f, "#FFFFFF", true)
    head.setPadding(u(12f), 0, u(12f), u(10f))
    win.addView(head)
    val list = LinearLayout(a)
    list.orientation = LinearLayout.VERTICAL
    val roll = ScrollView(a)
    roll.isVerticalScrollBarEnabled = false
    roll.addView(list)
    for ((i, c) in choices.withIndex()) {
        val t = text(c, 16f, if (i == sel) "#1C3E96" else "#FFFFFF", i == sel)
        t.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        t.setPadding(u(16f), 0, u(16f), 0)
        t.background = touched(if (i == sel) glass(Color.WHITE, 16f, 0) else null, 16f)
        t.isFocusable = true
        t.setOnClickListener { d.dismiss(); if (i != sel) done(i) }
        list.addView(t, LinearLayout.LayoutParams(fill, u(48f)))
    }
    win.addView(roll, LinearLayout.LayoutParams(fill, 0, 1f))
    val dm = a.resources.displayMetrics
    val tall = minOf(u(66f) + choices.size * u(48f), dm.heightPixels * 7 / 10)
    outer.addView(win, FrameLayout.LayoutParams(minOf(dm.widthPixels - px(24f), u(420f)), tall, (if (broad) Gravity.CENTER_VERTICAL else Gravity.BOTTOM) or Gravity.CENTER_HORIZONTAL)
        .also { it.bottomMargin = if (broad) 0 else px(14f) })
    d.setContentView(outer)
    d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    d.show()
    d.window?.setLayout(fill, fill)
    roll.post { roll.scrollTo(0, maxOf(0, sel * u(48f) - roll.height / 2)) }
}

// A button: white ("y"), red ("r") or glass.
internal fun SettingsScreen.glassButton(label: String, kind: Char, act: () -> Unit): TextView {
    val t = text(label, 16f, if (kind == 'y') "#1C3E96" else "#FFFFFF", kind == 'y')
    t.gravity = Gravity.CENTER
    t.setPadding(u(14f), u(10f), u(14f), u(10f))
    t.minHeight = u(50f)
    t.background = touched(when (kind) { 'y' -> glass(Color.WHITE, 18f, 0); 'r' -> glass(0x73E0355B, 18f, 0x99FF7A93.toInt()); else -> glass(r = 18f) }, 18f)
    t.isFocusable = true
    t.setOnClickListener { act() }
    return t
}

// Two columns side by side on a wide screen; on a phone one under the other.
private fun SettingsScreen.columns(one: () -> Unit, two: () -> Unit) {
    if (!broad) { one(); two(); return }
    val whole = page
    val r = LinearLayout(a)
    r.layoutDirection = dir
    for ((i, f) in listOf(one, two).withIndex()) {
        page = LinearLayout(a).also { it.orientation = LinearLayout.VERTICAL }
        f()
        r.addView(page, LinearLayout.LayoutParams(0, wrap, 1f).also { if (i > 0) it.marginStart = u(14f) })
    }
    page = whole
    page.addView(r, lp(top = 4f))
}

// «ئۆتۆمبێل»: what a car's screen shows (CarLook.kt), how much is kept ahead, the shape of the picture.
internal fun SettingsScreen.carPage() {
    columns({ yesNo("خێراییپێو", "car_speed", true); yesNo("کارتی زیکر", "car_zikr", true) },
        { yesNo("دۆخی شەو", "car_night", true); yesNo("دۆخی سووک", "car_light", false) })
    columns({ buffer() }, { zoom() })
    form()
    val mb = prefs.getLong("car_used", 0L) / 1_048_576.0
    val used = if (mb >= 1024) String.format(java.util.Locale.US, "%.1f GB", mb / 1024) else "${mb.toInt()} MB"
    note(say("ئینتەرنێتی ئەمڕۆ", "إنترنت اليوم", "Internet today") + ": " + used)
    note(say("دۆخی شەو: دوای خۆرئاوابوون شاشە کز دەبێت. دۆخی سووک: بۆ شاشەی کۆن. گۆڕینی Buffer دوای کردنەوەی ئەپەکە کار دەکات.",
        "الوضع الليلي: تخفت الشاشة بعد الغروب. الوضع الخفيف: للشاشات القديمة. يعمل تغيير Buffer بعد إعادة فتح التطبيق.",
        "Night: the screen dims after sunset. Light: for old screens. A new Buffer works after the app is opened again."))
}

// The looks of a phone or a tablet, chosen by their pictures; the screen is made anew in the one chosen.
internal fun SettingsScreen.glassLooks() {
    val tablet = DeviceForm.of(a) == "tablet"
    val all = PhoneLook.STYLES.filter { !tablet || it.first.isNotEmpty() }
    val was = prefs.getString("phone_look", "").let { k -> if (all.any { it.first == k }) k else if (tablet) "glass" else "" }
    val r = LinearLayout(a)
    r.layoutDirection = dir
    for ((i, one) in all.withIndex()) {
        val on = one.first == was
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        val f = FrameLayout(a)
        f.setPadding(px(3f), px(3f), px(3f), px(3f))
        f.background = touched(glass(if (on) Color.WHITE else 0x24FFFFFF, 19f, 0), 19f)
        f.addView(View(a).also { it.background = LookMini(one.first, tablet, dp) }, FrameLayout.LayoutParams(fill, fill))
        f.isFocusable = true
        f.setOnClickListener {
            if (on) return@setOnClickListener
            prefs.edit().putString("phone_look", one.first).apply()
            dialog.dismiss()
            a.recreate()
        }
        col.addView(f, LinearLayout.LayoutParams(fill, px(if (tablet) 130f else 170f)))
        val t = text(one.second, 14f, if (on) "#FFFFFF" else "#C9D3EE", on)
        t.gravity = Gravity.CENTER
        t.isSingleLine = true
        col.addView(t, lp(top = 7f))
        r.addView(col, LinearLayout.LayoutParams(0, wrap, 1f).also { if (i > 0) it.marginStart = px(12f) })
    }
    add(r, 4f)
}

// The plugins, as rows with a switch.
internal fun SettingsScreen.glassFeatures(list: List<Features.One>, names: Map<String, Triple<String, String, String>>, done: (Features.One) -> Unit) {
    val signs = mapOf(Features.PREVIEW.key to "play b", Features.FAST.key to "gauge o", Features.ALERTS.key to "bell r", Features.MULTI.key to "grid p",
        Features.SHIFT.key to "clock c", Features.SCORES.key to "list g", Features.HOME.key to "menu k", Features.STILL.key to "moon p", Features.PROFILES.key to "user y")
    for (f in list) {
        // A row on the home screen of a television: there is none here.
        if (f === Features.HOME) continue
        val (_, name, short) = names[f.key] ?: Triple("", f.name, "")
        val (sign, col) = (signs[f.key] ?: "grid k").split(" ")
        val k = Knob(a)
        k.layoutDirection = dir
        k.set(Features.on(a, f))
        add(glassRow(SetIcon(sign, col[0]), name, short, end = k) {
            k.set(!k.on, true)
            prefs.edit().putBoolean(f.key, k.on).apply()
            onLook()
            done(f)
        })
    }
}
