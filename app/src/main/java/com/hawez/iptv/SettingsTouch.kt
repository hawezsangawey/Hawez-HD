package com.hawez.iptv

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Settings on a screen that is touched. A phone: the sections in glass groups under the days left on the code, and each
// opens over them, with an arrow back. A tablet: the sections on one side and the one open on the other. A car: the same
// with bigger rows, «ئۆتۆمبێل» first, a button back to the channel, and it closes by itself when nothing is touched.
// The parts: SettingsGlass.kt; the pages: SettingsScreen.draw.
class TouchSettings(private val s: SettingsScreen) {
    private val a = s.a
    private val car = s.car
    private val wide = s.broad
    private val rtl = s.dir == View.LAYOUT_DIRECTION_RTL

    private class Part(val id: Int, val name: String, val icon: SetIcon, val value: () -> String = { "" })

    private val days: Int? get() = daysLeft(s.prefs.getString("expires", "") ?: "", System.currentTimeMillis())
    private val endless get() = s.prefs.getString("expires", "") == "none"

    private val parts = listOf(
        Part(11, s.say("ئۆتۆمبێل", "السيارة", "Car"), SetIcon("car", 'o')),
        Part(2, if (car) s.say("ڕووکار و زمان", "المظهر واللغة", "Look and language") else "ڕووکار", SetIcon("sun", if (car) 'c' else 'o')) {
            if (car) "" else PhoneLook.STYLES.firstOrNull { it.first == PhoneLook.style(a) }?.second.orEmpty()
                .let { if (DeviceForm.of(a) == "tablet" && PhoneLook.style(a).isEmpty()) "Liquid Glass" else it }
        },
        Part(9, s.say("زمان", "اللغة", "Language"), SetIcon("globe", 'b')) { s.say("کوردی", "العربية", "English") },
        Part(1, "لێدەر و دەنگ", SetIcon("play", 'p')),
        Part(8, "کاتی بانگ", SetIcon("moon", 'g')) { if (car) "" else City.now(a) },
        Part(0, s.say("کۆدەکەم", "رمزي", "My code"), SetIcon("key", 'b')) { if (endless) "∞" else days?.let { "${maxOf(0, it)} " + s.say("ڕۆژ", "يوم", "days") } ?: "" },
        Part(12, s.say("زیاتر", "المزيد", "More"), SetIcon("info", 'k')),
        Part(10, "پلاگینەکان", SetIcon("plug", 'c')) { "${Features.all.count { it !== Features.HOME && Features.on(a, it) }} " + s.say("چالاک", "مفعّل", "on") },
        Part(3, "قفڵی منداڵان", SetIcon("lock", 'r')) { if (Lock.pin(a).isEmpty()) s.say("کوژاوە", "متوقف", "Off") else "PIN" },
        Part(4, "تۆڕ", SetIcon("wifi", 'b')) { netWords(a, netKind(a), false).substringBefore(" ·") },
        Part(5, "نوێکردنەوە", SetIcon("down", 'g')),
        Part(6, "پەیوەندی", SetIcon("chat", 'p')),
        Part(7, "دەربارە", SetIcon("info", 'k')),
        Part(14, s.say("لەنچەری سەیارە", "لانشر السيارة", "Car launcher"), SetIcon("car", 'b')),
        // What is not in Settings: tools, signal, weather, keys (ReceiverMenu.kt), where nothing else opens it.
        Part(13, s.say("ئامرازەکان و مێنیووی سەرەکی", "الأدوات والقائمة الرئيسية", "Tools and main menu"), SetIcon("menu", 'o')))

    private val general = listOf(2, 9, 1, 8)
    private val rest = (if (car) listOf(14) else emptyList()) + listOf(10, 3, 4, 5, 6, 7) +
        (if (car || DeviceForm.of(a) == "phone" && PhoneLook.style(a).isEmpty()) listOf(13) else emptyList())

    private var cur = -1
    // Opened from «زیاتر» of the car: Back goes there first.
    private var under = false
    private val title = s.text("", if (wide) 24f else 20f, "#FFFFFF", true)
    private val side = ScrollView(a)
    private val roll = ScrollView(a)
    private val inner = LinearLayout(a)
    private lateinit var root: FrameLayout

    // A car: closed after three quarters of a minute with no touch, unless a window of its own is open.
    private val leave = object : Runnable {
        override fun run() { if (!s.dialog.isShowing) return; if (root.hasWindowFocus()) s.dialog.dismiss() else rest45() }
    }
    private fun rest45() { if (car) { root.removeCallbacks(leave); root.postDelayed(leave, 45_000) } }

    fun show(first: Int) {
        val classic = PhoneLook.style(a) == "classic"
        root = object : FrameLayout(a) {
            // Back from Android's page of the home app: whether it is on now.
            override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); if (has && cur == 14) again() }
            override fun dispatchTouchEvent(e: MotionEvent): Boolean { rest45(); return super.dispatchTouchEvent(e) }
        }
        root.addView(Backdrop(a, !classic), FrameLayout.LayoutParams(-1, -1))
        s.barTitle = title
        s.page.orientation = LinearLayout.VERTICAL
        s.page.setPadding(s.px(if (wide) 20f else 16f), s.px(4f), s.px(if (wide) 20f else 16f), s.px(26f))
        for (v in listOf(side, roll)) { v.isVerticalScrollBarEnabled = false; v.layoutDirection = s.dir }
        roll.addView(s.page, ViewGroup.LayoutParams(-1, -2))
        inner.orientation = LinearLayout.VERTICAL
        if (wide) split() else {
            inner.addView(head(title) { home() }, LinearLayout.LayoutParams(-1, s.px(62f)))
            inner.addView(roll, LinearLayout.LayoutParams(-1, 0, 1f))
            root.addView(side, FrameLayout.LayoutParams(-1, -1))
            root.addView(inner, FrameLayout.LayoutParams(-1, -1))
            inner.visibility = View.GONE
        }
        list()
        s.dialog.setContentView(root)
        s.dialog.window?.let {
            it.setBackgroundDrawable(ColorDrawable(0xFF142F7A.toInt()))
            it.statusBarColor = if (classic) 0xFF07163A.toInt() else 0xFF142F7A.toInt()
            it.navigationBarColor = if (classic) 0xFF0E5A8F.toInt() else 0xFF3A2C7A.toInt()
        }
        s.dialog.setOnDismissListener { root.removeCallbacks(leave); s.clear() }
        s.dialog.setOnKeyListener { _, k, e -> if (k == KeyEvent.KEYCODE_BACK && e.action == KeyEvent.ACTION_UP && !e.isCanceled) back() else false }
        s.dialog.show()
        s.dialog.window?.setLayout(-1, -1)
        val id = s.idAt(first)
        if (id != null) open(id) else if (wide) open(if (car) 11 else 2)
        rest45()
    }

    // One step back: from a page to where it was opened; true when there was one.
    private fun back(): Boolean {
        if (under) { open(12); return true }
        if (wide || cur < 0) return false
        home()
        return true
    }

    // A round arrow and a name.
    private fun head(t: TextView, act: () -> Unit): View {
        val r = LinearLayout(a)
        r.gravity = Gravity.CENTER_VERTICAL
        r.layoutDirection = s.dir
        r.setPadding(s.px(16f), 0, s.px(16f), 0)
        val b = FrameLayout(a)
        b.background = s.touched(s.glass(r = 22f), 22f)
        b.isFocusable = true
        b.addView(ImageView(a).also { it.setImageDrawable(HomeIcon(if (rtl) "fwd" else "back")) }, FrameLayout.LayoutParams(s.px(22f), s.px(22f), Gravity.CENTER))
        b.setOnClickListener { act() }
        r.addView(b, LinearLayout.LayoutParams(s.px(44f), s.px(44f)))
        t.maxLines = 1
        r.addView(t, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = s.px(12f) })
        return r
    }

    // A tablet and a car: the sections, and the one open in a glass window beside them.
    private fun split() {
        val row = LinearLayout(a)
        row.layoutDirection = s.dir
        row.setPadding(s.px(14f), s.px(14f), s.px(14f), s.px(14f))
        val left = LinearLayout(a)
        left.orientation = LinearLayout.VERTICAL
        if (!car) left.addView(head(s.text("ڕێکخستن", 24f, "#FFFFFF", true)) { s.dialog.dismiss() }, LinearLayout.LayoutParams(-1, s.px(56f)).also { it.bottomMargin = s.px(6f) })
        left.addView(side, LinearLayout.LayoutParams(-1, 0, 1f))
        if (car) left.addView(s.glassButton("▶  " + s.say("گەڕانەوە بۆ کەناڵ", "العودة إلى القناة", "Back to the channel"), 'y') { s.dialog.dismiss() }, s.lp(top = 10f))
        val w = a.resources.displayMetrics.widthPixels
        row.addView(left, LinearLayout.LayoutParams((w * (if (car) .3f else .32f)).toInt().coerceIn(s.px(230f), s.px(400f)), -1))
        inner.background = s.glass(0x1FFFFFFF, 28f)
        inner.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.layoutDirection = s.dir
        bar.setPadding(s.px(24f), s.px(14f), s.px(24f), s.px(8f))
        bar.addView(title, LinearLayout.LayoutParams(0, -2, 1f))
        if (car) bar.addView(s.text(SimpleDateFormat(if (s.prefs.getBoolean("clock12", false)) "h:mm" else "HH:mm", Locale.US).format(Date()), 24f, "#FFFFFF", true))
        inner.addView(bar)
        inner.addView(roll, LinearLayout.LayoutParams(-1, 0, 1f))
        row.addView(inner, LinearLayout.LayoutParams(0, -1, 1f).also { it.marginStart = s.px(14f) })
        root.addView(row, FrameLayout.LayoutParams(-1, -1))
    }

    private fun rows(ids: List<Int>): LinearLayout {
        val g = s.group()
        for (id in ids) {
            val p = parts.first { it.id == id }
            s.into(g, s.glassRow(p.icon, p.name, value = p.value(), lit = wide && (id == cur || id == 12 && under)) { open(id) })
        }
        return g
    }

    // The sections: drawn again each time one is opened or left, for what each says of itself.
    private fun list() {
        val at = side.scrollY
        side.removeAllViews()
        val c = LinearLayout(a)
        c.orientation = LinearLayout.VERTICAL
        c.layoutDirection = s.dir
        if (car) c.addView(rows(listOf(11, 2, 1, 8, 0, 12)))
        else if (wide) {
            c.addView(code())
            c.addView(rows(general + rest), s.lp(top = 12f))
        } else {
            c.setPadding(s.px(16f), 0, s.px(16f), s.px(30f))
            // The arrow of the sections closes Settings.
            c.addView(head(s.text("ڕێکخستن", 26f, "#FFFFFF", true)) { s.dialog.dismiss() }.also { it.setPadding(0, 0, 0, 0) }, LinearLayout.LayoutParams(-1, s.px(68f)))
            c.addView(code())
            c.addView(label(s.say("گشتی", "عام", "General")))
            c.addView(rows(general))
            c.addView(label(s.say("زیاتر", "المزيد", "More")))
            c.addView(rows(rest))
        }
        side.addView(c, ViewGroup.LayoutParams(-1, -2))
        side.post { side.scrollTo(0, at) }
    }

    private fun label(t: String) = s.text(t, 14f, "#C9D3EE").also { it.setPadding(s.px(8f), s.px(16f), s.px(8f), s.px(7f)) }

    // The days left on the code, in a ring, and the code; a touch opens the account.
    private fun code(): View {
        val d = days
        val color = if (endless || d != null && d > 30) "#2EE59D" else if (d == null) "#CFD8EE" else if (d > 7) "#FFD400" else "#FF4D6D"
        val r = LinearLayout(a)
        r.gravity = Gravity.CENTER_VERTICAL
        r.layoutDirection = s.dir
        r.setPadding(s.px(15f), s.px(13f), s.px(15f), s.px(13f))
        r.background = s.touched(s.glass(if (wide && cur == 0) 0x4DFFFFFF else 0x24FFFFFF), 24f)
        val ring = FrameLayout(a)
        ring.background = Ring(s.dp * .72f, color).also { it.part = if (endless) 1f else (d ?: 0) / 365f }
        ring.addView(s.text(if (endless) "∞" else d?.let { "${maxOf(0, it)}" } ?: "—", 19f, "#FFFFFF", true).also { it.isSingleLine = true }, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        r.addView(ring, LinearLayout.LayoutParams(s.px(68f), s.px(68f)))
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.addView(s.text(when { endless -> "بێ بەسەرچوون"; d == null -> "ئەژمێر"; d < 0 -> "بەسەرچووە"; else -> "$d ڕۆژ ماوە" }, 17f, "#FFFFFF", true))
        val c = s.prefs.getString("code", "") ?: ""
        if (c.isNotEmpty()) col.addView(s.text(c, 14f, "#FFE066", true).also { it.textDirection = View.TEXT_DIRECTION_LTR; it.isSingleLine = true }, s.lp(ViewGroup.LayoutParams.WRAP_CONTENT, top = 5f))
        r.addView(col, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = s.px(14f) })
        r.addView(ImageView(a).also { it.setImageDrawable(HomeIcon(if (rtl) "back" else "fwd", 0x99FFFFFF.toInt())) }, LinearLayout.LayoutParams(s.px(18f), s.px(18f)))
        r.isFocusable = true
        r.setOnClickListener { open(0) }
        return r
    }

    private fun home() {
        cur = -1
        s.clear()
        list()
        inner.visibility = View.GONE
        side.visibility = View.VISIBLE
    }

    private fun open(id: Int) {
        if (id == 13) { s.dialog.dismiss(); (a as? MainActivity)?.receiver(); return }
        under = car && id in rest
        cur = id
        draw()
        roll.scrollTo(0, 0)
        if (wide) { list(); return }
        side.visibility = View.GONE
        inner.visibility = View.VISIBLE
        inner.alpha = 0f
        inner.translationX = s.px(if (rtl) -40f else 40f).toFloat()
        inner.animate().alpha(1f).translationX(0f).setDuration(180).start()
    }

    private fun draw() {
        s.clear()
        s.title(parts.first { it.id == cur }.name)
        when (cur) {
            9 -> s.langChoice()
            11 -> s.carPage()
            12 -> s.page.addView(rows(rest))
            14 -> s.carLauncherPage()
            else -> s.draw(cur)
        }
    }

    // The page open, drawn again where it stood.
    fun again() {
        if (cur < 0) return
        val y = roll.scrollY
        draw()
        roll.post { roll.scrollTo(0, y) }
    }
}
