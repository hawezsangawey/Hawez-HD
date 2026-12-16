package com.hawez.iptv

import android.app.ActivityManager
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.media.AudioManager
import android.os.Build
import android.os.StatFs
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Locale

// «ڕێکخستن» of «Hawez Home» (Home.kt), inside the launcher, as in the samples W1 and T1–T3: the sections on the right,
// what is in the one under the remote on the left. What Android lets an app do is done here (Wi-Fi, the volume,
// the picture size, the app's cache); the rest opens that page of Android's own settings.
class HomeSettings(val a: HomeActivity) {
    val y = Color.parseColor("#FFD400")
    val ink = Color.parseColor("#0A1A44")
    val dp = a.resources.displayMetrics.density
    fun px(v: Float) = (v * dp).toInt()
    private val d = Dialog(a)
    private lateinit var title: TextView
    private lateinit var en: TextView
    lateinit var body: LinearLayout
    private val items = ArrayList<View>()
    private var at = -1
    private val wifi = HomeWifi(this)
    private val sections = listOf(
        Triple("wifi", "Wi-Fi و تۆڕ", "WIRELESS"), Triple("tv", "شاشە", "DISPLAY"), Triple("radio", "دەنگ", "SOUND"),
        Triple("star", "Bluetooth", "BLUETOOTH"), Triple("tv", "سەرچاوە / HDMI", "INPUTS"), Triple("sun", "کات و زمان", "DATE & TIME"),
        Triple("grid", "شوێنی هەڵگرتن", "STORAGE"), Triple("grid", "ئەپەکان", "APPS"), Triple("gear", "دەربارە", "ABOUT"))

    fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(col)
        it.maxLines = 1
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(it)
    }

    fun round(col: Int, r: Float, edge: Int = 0) = GradientDrawable().also {
        it.setColor(col); it.cornerRadius = r * dp; if (edge != 0) it.setStroke(px(1f), edge)
    }

    // A row of the content: its name, its value, and what OK, ◀ and ▶ do. Yellow under the remote.
    fun row(name: String, value: String, ok: (() -> Unit)? = null, side: ((Int) -> Unit)? = null, extra: View? = null): TextView {
        val r = LinearLayout(a)
        r.gravity = Gravity.CENTER_VERTICAL
        r.layoutDirection = View.LAYOUT_DIRECTION_RTL
        r.setPadding(px(14f), 0, px(14f), 0)
        val n = word(name, 15f)
        val v = word(value, 14f, 0xCCFFFFFF.toInt())
        v.textDirection = View.TEXT_DIRECTION_ANY_RTL
        r.addView(n)
        r.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        if (extra != null) r.addView(extra, LinearLayout.LayoutParams(-2, -2).also { it.marginEnd = px(10f) })
        r.addView(v)
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(y, Color.parseColor("#F5B800"))).also { it.cornerRadius = 10 * dp })
        s.addState(intArrayOf(), round(0x0DFFFFFF, 10f, 0x3378AAFF))
        r.background = s
        r.isFocusable = true
        r.isClickable = true
        r.setOnFocusChangeListener { _, has -> n.setTextColor(if (has) ink else Color.WHITE); v.setTextColor(if (has) ink else 0xCCFFFFFF.toInt()) }
        r.setOnClickListener { ok?.invoke() }
        if (side != null) r.setOnKeyListener { _, k, e ->
            if (e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            when (k) {
                KeyEvent.KEYCODE_DPAD_LEFT -> { side(1); true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { side(-1); true }
                else -> false
            }
        }
        body.addView(r, LinearLayout.LayoutParams(-1, px(44f)).also { it.topMargin = px(6f) })
        return v
    }

    fun note(s: String) = body.addView(word(s, 12f, 0xAAFFFFFF.toInt()).also { it.gravity = Gravity.START }, LinearLayout.LayoutParams(-1, -2).also { it.setMargins(px(4f), px(10f), px(4f), px(2f)) })

    // A page of Android's own settings, when an app cannot do it itself.
    fun system(action: String) {
        try { a.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        catch (_: Exception) { try { a.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
    }

    private fun window(t: String, e: String): Pair<LinearLayout, LinearLayout> {
        val w = LinearLayout(a)
        w.orientation = LinearLayout.VERTICAL
        w.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF5122860.toInt(), 0xF7081230.toInt())).also { it.cornerRadius = 14 * dp; it.setStroke(px(1f), 0x5978AAFF) }
        w.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.layoutDirection = View.LAYOUT_DIRECTION_RTL
        bar.setPadding(px(14f), 0, px(14f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        val tt = word(t, 15f); val ee = word(e, 11f, 0xCCFFFFFF.toInt())
        bar.addView(tt); bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f)); bar.addView(ee)
        if (t.isEmpty()) { title = tt; en = ee }
        w.addView(bar, LinearLayout.LayoutParams(-1, px(36f)))
        w.addView(View(a).also { it.setBackgroundColor(y) }, LinearLayout.LayoutParams(-1, px(2f)))
        val b = LinearLayout(a)
        b.orientation = LinearLayout.VERTICAL
        b.setPadding(px(10f), px(6f), px(10f), px(10f))
        w.addView(b, LinearLayout.LayoutParams(-1, -1))
        return w to b
    }

    fun show(section: Int = 0) {
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = FrameLayout(a)
        root.background = GradientDrawable(GradientDrawable.Orientation.TR_BL, intArrayOf(Color.parseColor("#163A9A"), Color.parseColor("#0A1638"), Color.parseColor("#040810")))
        val stage = FrameLayout(a)
        root.addView(stage, FrameLayout.LayoutParams(px(960f), px(540f), Gravity.CENTER))
        root.post { val k = minOf(root.width / (960 * dp), root.height / (540 * dp)); stage.scaleX = k; stage.scaleY = k }
        val (sw, sb) = window("ڕێکخستن", "SETTINGS")
        for ((i, s) in sections.withIndex()) {
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.layoutDirection = View.LAYOUT_DIRECTION_RTL
            r.setPadding(px(12f), 0, px(12f), 0)
            val icon = HomeIcon(s.first, Color.WHITE)
            val n = word(s.second, 15f)
            r.addView(ImageView(a).also { it.setImageDrawable(icon) }, LinearLayout.LayoutParams(px(20f), px(20f)))
            r.addView(n, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(11f) })
            val st = StateListDrawable()
            st.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(y, Color.parseColor("#F5B800"))).also { it.cornerRadius = 9 * dp })
            st.addState(intArrayOf(android.R.attr.state_selected), round(0x26FFD400, 9f, 0x99FFD400.toInt()))
            st.addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
            r.background = st
            r.isFocusable = true
            r.setOnFocusChangeListener { _, has ->
                n.setTextColor(if (has) ink else Color.WHITE); icon.color = if (has) ink else Color.WHITE; icon.invalidateSelf()
                if (has) open(i)
            }
            r.setOnClickListener { body.getChildAt(0)?.let { v -> if (v.isFocusable) v.requestFocus() else body.focusSearch(View.FOCUS_DOWN)?.requestFocus() } }
            items.add(r)
            sb.addView(r, LinearLayout.LayoutParams(-1, px(41f)).also { it.topMargin = px(3f) })
        }
        stage.addView(sw, FrameLayout.LayoutParams(px(236f), px(458f), Gravity.TOP or Gravity.START).also { it.leftMargin = px(702f); it.topMargin = px(60f) })
        val (cw, cb) = window("", "")
        val sc = ScrollView(a)
        sc.isVerticalScrollBarEnabled = false
        body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        sc.addView(body)
        cb.addView(sc, LinearLayout.LayoutParams(-1, -1))
        stage.addView(cw, FrameLayout.LayoutParams(px(666f), px(458f), Gravity.TOP or Gravity.START).also { it.leftMargin = px(22f); it.topMargin = px(60f) })
        val head = word("ڕێکخستن · Hawez Home", 16f, Color.WHITE, true)
        stage.addView(head, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).also { it.setMargins(0, px(20f), px(22f), 0) })
        d.setContentView(root)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        d.setOnKeyListener { _, k, e ->
            // Back on the content goes back to the sections first.
            if (k == KeyEvent.KEYCODE_BACK && e.action == KeyEvent.ACTION_UP && items.none { it.hasFocus() } && at >= 0) { items[at].requestFocus(); true } else false
        }
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        items.getOrNull(section)?.requestFocus()
    }

    fun again() { val i = at; at = -1; open(i) }

    private fun open(i: Int) {
        if (i == at) return
        at = i
        items.forEachIndexed { k, v -> v.isSelected = k == i }
        val s = sections[i]
        title.text = s.second; en.text = s.third
        Fonts.fit(title)
        body.removeAllViews()
        when (i) {
            0 -> wifi.fill()
            1 -> display()
            2 -> sound()
            3 -> { row("Bluetooth", "کۆنتڕۆڵ و بڵندگۆ", { system(Settings.ACTION_BLUETOOTH_SETTINGS) }); row("مۆبایل وەک ڕیمۆت", if (PhoneRemote.running()) "● چالاکە" else "QR", { PhoneRemote.show(a) }); note("پەیوەستکردنی ئامێر لە ڕێکخستنی ئەندرۆید دەکرێت.") }
            4 -> { row("سەرچاوەکان", "HDMI / AV", { system("android.settings.TV_INPUT_SETTINGS") }); note("گۆڕینی سەرچاوە لەسەر هەندێک ئامێر تەنها لە ڕێکخستنی ئەندرۆید دەبێت.") }
            5 -> {
                row("شار (کەشوهەوا و کاتی بانگ)", City.now(a), { City.show(a) { again() } })
                row("ئاگادارکردنەوەی بانگ و ڕەمەزان", Hijri.text(a), { PrayerAlert.settings(a) { again() } })
                row("کات و بەروار", "خۆکار", { system(Settings.ACTION_DATE_SETTINGS) })
                row("زمانی ئەندرۆید", Locale.getDefault().displayLanguage, { system(Settings.ACTION_LOCALE_SETTINGS) })
            }
            6 -> storage()
            7 -> { row("بەڕێوەبردنی ئەپەکان", "${HomeApps.list(a).size} ئەپ", { system(Settings.ACTION_APPLICATION_SETTINGS) }); row("هەموو ئەپەکان", "", { HomeApps.all(a) { a.launchApp(it) } }) }
            8 -> about()
        }
    }

    private fun display() {
        val m = a.resources.displayMetrics
        @Suppress("DEPRECATION") val hz = try { a.windowManager.defaultDisplay.refreshRate } catch (_: Throwable) { 60f }
        row("ڕێزۆلووشن", "${maxOf(m.widthPixels, m.heightPixels)}×${minOf(m.widthPixels, m.heightPixels)} · ${Math.round(hz)}Hz", { system(Settings.ACTION_DISPLAY_SETTINGS) })
        val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        val zooms = listOf("fit" to "Fit", "fill" to "Fill", "zoom" to "Zoom")
        lateinit var v: TextView
        fun z() = zooms.firstOrNull { it.first == p.getString("zoom", "fit") }?.second ?: "Fit"
        v = row("قەبارەی وێنەی کەناڵ", "◀ ${z()} ▶", side = { by ->
            val i = zooms.indexOfFirst { it.first == p.getString("zoom", "fit") }.coerceAtLeast(0)
            p.edit().putString("zoom", zooms[((i + by) % 3 + 3) % 3].first).apply(); v.text = "◀ ${z()} ▶"
        })
        // The LIVE window of the home screen (HomeLive.kt): the picture, its sound, and the screensaver's minutes.
        lateinit var lv: TextView
        lateinit var ls: TextView
        fun yes(b: Boolean) = if (b) "✓" else "✕"
        lv = row("ڤیدیۆی ڕاستەوخۆ لە شاشەی سەرەکی", yes(HomeLive.on(a)), {
            p.edit().putBoolean("home_live", !HomeLive.on(a)).apply(); lv.text = yes(HomeLive.on(a))
        })
        ls = row("دەنگی ڤیدیۆکە", yes(HomeLive.sound(a)), {
            p.edit().putBoolean("home_live_sound", !HomeLive.sound(a)).apply(); ls.text = yes(HomeLive.sound(a))
        })
        val mins = listOf(5, 10, 30, 60, 0)
        lateinit var sv: TextView
        fun m() = HomeLive.saver(a).let { if (it == 0) "◀ هەرگیز ▶" else "◀ $it خولەک ▶" }
        sv = row("Screensaver ی Hawez", m(), side = { by ->
            val i = mins.indexOf(HomeLive.saver(a)).coerceAtLeast(0)
            p.edit().putInt("home_saver", mins[((i + by) % mins.size + mins.size) % mins.size]).apply(); sv.text = m()
        })
        row("Screensaver ی ئەندرۆید", "", { system(Settings.ACTION_DREAM_SETTINGS) })
        row("ڕێکخستنی شاشەی ئەندرۆید", "", { system(Settings.ACTION_DISPLAY_SETTINGS) })
    }

    private fun sound() {
        val am = a.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        lateinit var v: TextView
        fun t() = "◀ ${am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / maxOf(max, 1)} ▶"
        v = row("قەبارەی دەنگ", t(), side = { by ->
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (by > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0); v.text = t()
        })
        if (Build.VERSION.SDK_INT >= 23) {
            lateinit var mute: TextView
            fun mt() = if (am.isStreamMute(AudioManager.STREAM_MUSIC)) "کوژاوە" else "هەڵکراو"
            mute = row("دەنگ", mt(), {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, 0); mute.text = mt()
            })
        }
        row("دەرچوونی دەنگ و Dolby", "", { system(Settings.ACTION_SOUND_SETTINGS) })
    }

    private fun storage() {
        val st = StatFs(a.filesDir.path)
        fun gb(b: Long) = String.format(Locale.US, "%.1f GB", b / 1_073_741_824.0)
        row("شوێنی هەڵگرتن", "${gb(st.totalBytes - st.availableBytes)} / ${gb(st.totalBytes)}", { system(Settings.ACTION_INTERNAL_STORAGE_SETTINGS) })
        lateinit var c: TextView
        fun size(f: File): Long = if (f.isDirectory) (f.listFiles()?.sumOf { size(it) } ?: 0L) else f.length()
        c = row("پاککردنەوەی Cache ی Hawez", String.format(Locale.US, "%.0f MB", size(a.cacheDir) / 1_048_576.0), {
            a.cacheDir.listFiles()?.forEach { it.deleteRecursively() }; c.text = "0 MB"
        })
    }

    private fun about() {
        val mem = ActivityManager.MemoryInfo().also { (a.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it) }
        val ver = try { a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
        val ip = try {
            NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }.firstOrNull { !it.isLoopbackAddress && it is Inet4Address }?.hostAddress
        } catch (_: Exception) { null }
        row("ئامێر", "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}")
        row("وەشانی Hawez HD", ver)
        row("بیرگە (RAM)", String.format(Locale.US, "%.1f / %.1f GB", (mem.totalMem - mem.availMem) / 1_073_741_824.0, mem.totalMem / 1_073_741_824.0))
        row("IP", ip ?: "—")
        row("دووبارە هەڵکردنەوەی Hawez", "", { ReceiverMenu.restart(a) })
        row("ڕێکخستنی ئەندرۆید", "", { system(Settings.ACTION_SETTINGS) })
    }
}
