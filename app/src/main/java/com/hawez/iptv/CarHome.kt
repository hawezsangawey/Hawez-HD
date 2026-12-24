package com.hawez.iptv

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// The launcher of a car's screen, chosen when this device is a car (DeviceForm.kt) and Hawez Launcher is the home (Home.kt):
// the buttons down the left, by the driver; the speed, the next prayer and this trip beside them; the map (CarMap.kt), and
// under it the phone, the music and the weather. What plays from Hawez HD (CarSound.kt) is a small button at the top, only
// while it plays. Drawn on 1280 × 720 and made as wide or as tall as the screen; upright on a screen held so.
class CarHome(val a: HomeActivity) {
    companion object { const val INK = 0xFF1C3E96.toInt() }

    val prefs = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private val lang = Lang.code(a)
    val dir = if (lang == "en") View.LAYOUT_DIRECTION_LTR else View.LAYOUT_DIRECTION_RTL
    fun say(ku: String, ar: String, en: String) = when (lang) { "ar" -> ar; "en" -> en; else -> ku }

    val root = FrameLayout(a)
    private val stage = FrameLayout(a)
    private var k = 1f
    // A screen held upright.
    var tall = false
        private set
    fun u(v: Float) = (v * k + .5f).toInt()

    private lateinit var map: CarMap
    private lateinit var dial: CarDial
    private lateinit var clock: TextView
    private lateinit var day: TextView
    private lateinit var date: TextView
    private lateinit var degrees: TextView
    private lateinit var sky: ImageView
    private lateinit var hours: LinearLayout
    private lateinit var prayer: TextView
    private lateinit var prayerAt: TextView
    private lateinit var prayerIn: TextView
    private lateinit var km: TextView
    private lateinit var time: TextView
    private lateinit var way: TextView
    private lateinit var pill: LinearLayout
    private lateinit var pillName: TextView
    private lateinit var pillSign: ImageView
    private var built = false
    private var front = false

    // The place of the car, its speed and this trip (CarTrip.kt).
    private val drive = CarTrip(a, prefs)
    val last get() = drive.last

    // ---------------- small parts ----------------

    fun word(s: String, size: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * k)
        it.setTextColor(col)
        it.isSingleLine = true
        it.ellipsize = TextUtils.TruncateAt.END
        it.includeFontPadding = false
        it.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(it)
    }

    private fun write(t: TextView, s: String) { if (t.tag != s) { t.tag = s; t.text = s; Fonts.fit(t) } }

    fun glass(fill: Int = 0x24FFFFFF, r: Float = 30f, edge: Int = 0x45FFFFFF) = GradientDrawable().also {
        it.setColor(fill); it.cornerRadius = r * k; if (edge != 0) it.setStroke(maxOf(1, u(1f)), edge)
    }

    fun touch(d: Drawable?, r: Float): Drawable = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), d ?: ColorDrawable(Color.TRANSPARENT),
        GradientDrawable().also { it.setColor(Color.WHITE); it.cornerRadius = r * k })

    fun line() = LinearLayout(a).also { it.gravity = Gravity.CENTER_VERTICAL; it.layoutDirection = dir }
    fun icon(kind: String, col: Int = Color.WHITE) = ImageView(a).also { it.setImageDrawable(CarIcon(kind, col)) }
    private fun at(x: Float, y: Float, w: Float, h: Float) = FrameLayout.LayoutParams(u(w), u(h), Gravity.TOP or Gravity.LEFT).also { it.leftMargin = u(x); it.topMargin = u(y) }

    // ---------------- the screen ----------------

    fun build() {
        root.layoutDirection = View.LAYOUT_DIRECTION_LTR
        root.addView(Backdrop(a, true), FrameLayout.LayoutParams(-1, -1))
        root.addView(stage, FrameLayout.LayoutParams(-1, -1))
        a.setContentView(root)
        a.window.statusBarColor = 0xFF142F7A.toInt()
        a.window.navigationBarColor = 0xFF3A2C7A.toInt()
        root.post { if (!a.isDestroyed) { place(root.width, root.height); if (front) resume() } }
    }

    private fun place(pw: Int, ph: Int) {
        if (pw <= 0 || ph <= 0 || built) return
        tall = ph > pw
        k = if (tall) pw / 800f else minOf(pw / 1280f, ph / 720f)
        val w = pw / k
        val h = ph / k
        map = CarMap(this)
        map.build()
        dial = CarDial(a)
        stage.addView(dock(), at(22f, 22f, 104f, h - 44))
        stage.addView(top(), at(150f, 26f, w - 178, 84f))
        val speed = FrameLayout(a)
        speed.background = glass()
        speed.addView(dial, FrameLayout.LayoutParams(-1, -1).also { it.setMargins(u(12f), u(12f), u(12f), u(12f)) })
        if (tall) {
            val room = w - 174
            val half = (room - 20) / 2
            val m = maxOf(260f, h - 750)
            stage.addView(map.view, at(148f, 128f, room, m))
            var y = 148 + m
            stage.addView(speed, at(148f, y, half, 300f))
            stage.addView(prayers(), at(168 + half, y, half, 140f))
            stage.addView(trip(), at(168 + half, y + 160, half, 140f))
            y += 320
            stage.addView(phone(), at(148f, y, half, 110f))
            stage.addView(music(), at(168 + half, y, half, 110f))
            stage.addView(weather(), at(148f, y + 130, room, 110f))
        } else {
            stage.addView(speed, at(148f, 128f, 300f, h - 410))
            stage.addView(prayers(), at(148f, h - 264, 300f, 112f))
            stage.addView(trip(), at(148f, h - 132, 300f, 110f))
            stage.addView(map.view, at(468f, 128f, w - 494, h - 280))
            val third = (w - 494 - 40) / 3
            stage.addView(phone(), at(468f, h - 132, third, 110f))
            stage.addView(music(), at(488 + third, h - 132, third, 110f))
            stage.addView(weather(), at(508 + 2 * third, h - 132, third, 110f))
        }
        Fonts.watch(stage)
        built = true
    }

    // Down the left: home, Hawez HD, the way, the camera, Android's settings, every app.
    private fun dock(): View {
        val d = LinearLayout(a)
        d.orientation = LinearLayout.VERTICAL
        d.gravity = Gravity.CENTER_HORIZONTAL
        d.background = glass(r = 36f)
        d.setPadding(0, u(14f), 0, u(14f))
        fun put(v: View, back: Drawable?, says: String, act: () -> Unit) {
            val b = FrameLayout(a)
            b.background = touch(back, 24f)
            b.contentDescription = says
            b.addView(v, FrameLayout.LayoutParams(u(if (v.tag == "h") 52f else 36f), u(if (v.tag == "h") 48f else 36f), Gravity.CENTER))
            b.setOnClickListener { act() }
            if (d.childCount > 0) d.addView(View(a), LinearLayout.LayoutParams(1, 0, 1f))
            d.addView(b, LinearLayout.LayoutParams(u(76f), u(76f)))
        }
        put(icon("home", INK), glass(Color.WHITE, 24f, 0), say("سەرەکی", "الرئيسية", "Home")) { map.refresh() }
        put(ImageView(a).also { it.setImageResource(R.drawable.logo_h); it.tag = "h" }, glass(0x29FFFFFF, 24f, 0x4DFFFFFF), "Hawez HD") { hawez() }
        put(icon("nav"), null, say("نەخشە", "الخريطة", "Map")) { map.app() }
        val cam = say("کامێرا", "الكاميرا", "Camera")
        put(icon("cam"), null, cam) { open("cam", cam, null) }
        put(icon("set"), null, say("ڕێکخستن", "الإعدادات", "Settings")) { go(Intent(Settings.ACTION_SETTINGS)) }
        put(icon("grid"), null, say("هەموو ئەپەکان", "كل التطبيقات", "All apps")) { HomeApps.all(a) { a.launchApp(it) } }
        return d
    }

    private fun top(): View {
        val r = LinearLayout(a)
        r.gravity = Gravity.CENTER_VERTICAL
        r.layoutDirection = View.LAYOUT_DIRECTION_LTR
        clock = word("", if (tall) 54f else 64f, Color.WHITE, true)
        r.addView(clock)
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        day = word("", 22f, Color.WHITE, true)
        date = word("", 17f, 0xB8FFFFFF.toInt())
        col.addView(day)
        col.addView(date, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = u(5f) })
        r.addView(col, LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = u(20f) })
        r.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        // What plays: stop and go, its name (a touch opens Hawez HD), the next one.
        pill = LinearLayout(a)
        pill.gravity = Gravity.CENTER_VERTICAL
        pill.background = glass(r = 28f)
        pill.visibility = View.GONE
        val b = FrameLayout(a)
        b.background = touch(glass(Color.WHITE, 21f, 0), 21f)
        pillSign = ImageView(a)
        b.addView(pillSign, FrameLayout.LayoutParams(u(20f), u(20f), Gravity.CENTER))
        b.setOnClickListener { CarSound.toggle() }
        pill.addView(b, LinearLayout.LayoutParams(u(42f), u(42f)).also { it.leftMargin = u(7f) })
        pillName = word("", 17f, Color.WHITE, true)
        pillName.maxWidth = u(if (tall) 90f else 190f)
        pillName.setOnClickListener { hawez() }
        pill.addView(pillName, LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = u(12f) })
        val n = FrameLayout(a)
        n.background = touch(null, 21f)
        n.addView(icon("next"), FrameLayout.LayoutParams(u(20f), u(20f), Gravity.CENTER))
        n.setOnClickListener { CarSound.next() }
        pill.addView(n, LinearLayout.LayoutParams(u(48f), u(42f)).also { it.leftMargin = u(4f) })
        r.addView(pill, LinearLayout.LayoutParams(-2, u(56f)).also { it.rightMargin = u(22f) })
        r.addView(word(City.now(a), 20f, 0xCCFFFFFF.toInt()).also { it.maxWidth = u(140f); it.visibility = if (tall) View.GONE else View.VISIBLE })
        degrees = word("", 25f, Color.WHITE, true)
        r.addView(degrees, LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = u(12f) })
        sky = ImageView(a)
        r.addView(sky, LinearLayout.LayoutParams(u(30f), u(30f)).also { it.leftMargin = u(9f) })
        return r
    }

    private fun prayers(): View {
        val r = line()
        r.background = touch(glass(), 30f)
        r.setPadding(u(20f), 0, u(20f), 0)
        r.addView(icon("moon", 0xFFFFE066.toInt()), LinearLayout.LayoutParams(u(36f), u(36f)))
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        prayer = word("", 17f, 0xB8FFFFFF.toInt())
        prayerAt = word("", 30f, Color.WHITE, true)
        prayerIn = word("", 15f, 0xB8FFFFFF.toInt())
        col.addView(prayer)
        col.addView(prayerAt, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = u(3f) })
        r.addView(col, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = u(15f) })
        r.addView(prayerIn, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = u(6f) })
        r.setOnClickListener { City.show(a) { minute(); weatherNow() } }
        return r
    }

    // How far and how long since the car set out, and where it is going; held: from nothing again.
    private fun trip(): View {
        val r = line()
        r.background = touch(glass(), 30f)
        fun one(name: String): TextView {
            val col = LinearLayout(a)
            col.orientation = LinearLayout.VERTICAL
            col.gravity = Gravity.CENTER_HORIZONTAL
            val v = word("–", 23f, Color.WHITE, true)
            col.addView(v)
            col.addView(word(name, 15f, 0xB8FFFFFF.toInt()), LinearLayout.LayoutParams(-2, -2).also { it.topMargin = u(5f) })
            r.addView(col, LinearLayout.LayoutParams(0, -2, 1f))
            return v
        }
        km = one(say("ئەم گەشتە", "هذه الرحلة", "This trip"))
        time = one(say("کات", "الوقت", "Time"))
        way = one(say("ئاڕاستە", "الاتجاه", "Heading"))
        r.setOnLongClickListener { drive.fresh(); tripNow(); Toastish.say(a, say("گەشتەکە لە سفرەوە دەستی پێکرد", "بدأت الرحلة من الصفر", "The trip starts from zero")); true }
        return r
    }

    private fun card(sign: String, c1: Long, c2: Long, name: String, small: String, act: () -> Unit): LinearLayout {
        val r = line()
        r.background = touch(glass(), 30f)
        r.setPadding(u(18f), 0, u(14f), 0)
        r.addView(ImageView(a).also { it.setImageDrawable(CarIcon(sign, Color.WHITE, c1.toInt() to c2.toInt())) }, LinearLayout.LayoutParams(u(62f), u(62f)))
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.addView(word(name, 22f, Color.WHITE, true))
        col.addView(word(small, 15f, 0xB8FFFFFF.toInt()), LinearLayout.LayoutParams(-2, -2).also { it.topMargin = u(5f) })
        r.addView(col, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = u(14f) })
        r.setOnClickListener { act() }
        return r
    }

    private fun phone(): View {
        val n = say("تەلەفۆن", "الهاتف", "Phone")
        return card("phone", 0xFF3FD98A, 0xFF1BA35F, n, say("پەیوەندی", "اتصال", "Calls")) { open("phone", n, Intent(Intent.ACTION_DIAL)) }
            .also { it.setOnLongClickListener { choose("phone", n); true } }
    }

    private fun music(): View {
        val n = say("گۆرانی", "الموسيقى", "Music")
        return card("music", 0xFFB57BFF, 0xFF7B3FE4, n, say("ئەپی گۆرانی", "تطبيق الموسيقى", "Music app")) {
            open("music", n, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)) }
            .also { it.setOnLongClickListener { choose("music", n); true } }
    }

    private fun weather(): View {
        hours = LinearLayout(a)
        hours.layoutDirection = View.LAYOUT_DIRECTION_LTR
        hours.gravity = Gravity.CENTER
        hours.background = glass()
        hours.setPadding(u(8f), 0, u(8f), 0)
        return hours
    }

    // ---------------- other apps ----------------

    fun go(i: Intent): Boolean = try { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: Exception) { false }

    private fun hawez() { go(Intent(a, MainActivity::class.java)) }

    // ---------------- while it is in front ----------------

    fun resume() {
        front = true
        CarSound.home = true
        if (!built) return
        CarSound.tell = { sound() }
        sound()
        map.refresh()
        tick.run()
        drive.start({ v, w -> dial.set(v); if (w.isNotEmpty()) write(way, w); map.at(last) }, { tripNow() })
        map.at(last)
        weatherNow()
    }

    fun pause() {
        front = false
        CarSound.home = false
        CarSound.tell = {}
        root.removeCallbacks(tick)
        drive.stop()
        if (built) map.pause()
    }

    private fun tripNow() { write(km, drive.far()); write(time, drive.long()) }

    fun destroy() { if (built) map.drop() }

    private fun sound() {
        val c = CarSound.now
        pill.visibility = if (c == null) View.GONE else View.VISIBLE
        if (c == null) return
        write(pillName, c.name)
        pillSign.setImageDrawable(CarIcon(if (CarSound.going) "pause" else "play", INK))
    }

    private var minuteAt = -1L
    private val tick = object : Runnable {
        override fun run() {
            root.removeCallbacks(this)
            root.postDelayed(this, 1000)
            // In a tunnel the GPS is silent: no old speed is shown as the one now.
            if (drive.silent) dial.set(-1)
            val m = System.currentTimeMillis() / 60_000
            if (m != minuteAt) { minuteAt = m; minute(); if (m % 30 == 0L) weatherNow() }
        }
    }

    private fun minute() {
        val now = Date()
        val twelve = prefs.getBoolean("clock12", false)
        write(clock, SimpleDateFormat(if (twelve) "h:mm" else "HH:mm", Locale.US).format(now))
        val i = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) - 1
        write(day, listOf("یەکشەممە", "دووشەممە", "سێشەممە", "چوارشەممە", "پێنجشەممە", "هەینی", "شەممە")[i])
        write(date, SimpleDateFormat("dd.MM.yyyy", Locale.US).format(now))
        val (n, at) = Prayer.next(a)
        write(prayer, Prayer.NAMES[n])
        write(prayerAt, SimpleDateFormat(if (twelve) "h:mm" else "HH:mm", Locale.US).format(Date(at)))
        val left = ((at - now.time + 59_999) / 60_000).toInt()
        write(prayerIn, String.format(Locale.US, "%d:%02d ", left / 60, left % 60) + say("ماوە", "متبقٍ", "left"))
        tripNow()
    }

    private fun weatherNow() = CarSky.ask(a) { l ->
        if (!built || l.isEmpty()) return@ask
        fun col(s: String) = if (s == "sun" || s == "moon") 0xFFFFE066.toInt() else 0xFFCFE0FF.toInt()
        write(degrees, "${l[0].temp}°")
        sky.setImageDrawable(CarIcon(l[0].sign, col(l[0].sign)))
        hours.removeAllViews()
        for (x in l.drop(1)) {
            val c = LinearLayout(a)
            c.orientation = LinearLayout.VERTICAL
            c.gravity = Gravity.CENTER_HORIZONTAL
            c.addView(word(String.format(Locale.US, "%02d", x.h), 15f, 0xB8FFFFFF.toInt()))
            c.addView(icon(x.sign, col(x.sign)), LinearLayout.LayoutParams(u(27f), u(27f)).also { it.topMargin = u(6f); it.bottomMargin = u(5f) })
            c.addView(word("${x.temp}°", 19f, Color.WHITE, true))
            hours.addView(c, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }
}
