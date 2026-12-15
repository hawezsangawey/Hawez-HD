package com.hawez.iptv

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import coil.load
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// «Hawez Home»: the app as the TV's home screen (launcher), in the receiver's blue. Off until it is put on in
// «ڕووکارەکان» (RxExtras.kt); then the HOME key comes here. On the right the apps of the TV with their own banner or
// icon; in the middle six quick buttons and the channel watched last; under them the weather and the last channels.
// Wi-Fi is in «ڕێکخستن» (HomeSettings.kt); the children's mode in HomeKids.kt.
// The channels are read from the list the app keeps (playlist.m3u): nothing is asked of the server.
class HomeActivity : AppCompatActivity() {
    private val y = Color.parseColor("#FFD400")
    private val ink = Color.parseColor("#0A1A44")
    private val dp by lazy { resources.displayMetrics.density }
    private fun px(v: Float) = (v * dp).toInt()
    private val prefs by lazy { getSharedPreferences("kurdtv", Context.MODE_PRIVATE) }
    private lateinit var clock: TextView
    private lateinit var weather: LinearLayout
    private lateinit var lastBox: FrameLayout
    private lateinit var recent: LinearLayout
    private lateinit var apps: LinearLayout
    private val tick = object : Runnable {
        override fun run() { clock.text = SimpleDateFormat("HH:mm", Locale.US).format(Date()); clock.postDelayed(this, 20_000) }
    }

    companion object {
        // Whether the app is set to be the home screen; turns it on or off (the HOME entry of the manifest).
        fun on(c: Context) = c.packageManager.getComponentEnabledSetting(ComponentName(c, HomeActivity::class.java)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED

        fun set(c: Context, yes: Boolean) = c.packageManager.setComponentEnabledSetting(ComponentName(c, HomeActivity::class.java),
            if (yes) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
            PackageManager.DONT_KILL_APP)

        // Opens a channel of the list on the whole screen: it is kept as the last one and the app starts on it.
        fun play(c: Context, url: String) {
            c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).edit().putString("last", url).commit()
            c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        }
    }

    private fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(this).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(col)
        it.maxLines = 1
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(it)
    }

    private fun round(col: Int, r: Float, edge: Int = 0) = GradientDrawable().also {
        it.setColor(col); it.cornerRadius = r * dp; if (edge != 0) it.setStroke(px(1f), edge)
    }

    // A receiver window: navy, a blue title bar with its English name, a yellow line. Returns it and its body.
    private fun window(title: String, en: String): Pair<LinearLayout, LinearLayout> {
        val w = LinearLayout(this)
        w.orientation = LinearLayout.VERTICAL
        w.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF5122860.toInt(), 0xF7081230.toInt())).also {
            it.cornerRadius = 14 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        w.clipToOutline = true
        val bar = LinearLayout(this)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(px(14f), 0, px(14f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(word(title, 15f))
        bar.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(word(en, 11f, 0xCCFFFFFF.toInt()))
        w.addView(bar, LinearLayout.LayoutParams(-1, px(36f)))
        w.addView(View(this).also { it.setBackgroundColor(y) }, LinearLayout.LayoutParams(-1, px(2f)))
        val body = LinearLayout(this)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(px(10f), px(10f), px(10f), px(10f))
        w.addView(body, LinearLayout.LayoutParams(-1, -1))
        return w to body
    }

    // Anything the remote stops on: yellow with dark words while on it; "words" change colour with it.
    private fun focusable(v: View, r: Float, words: List<TextView>, icons: List<HomeIcon> = emptyList(), go: () -> Unit) {
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(y, Color.parseColor("#F5B800"))).also { it.cornerRadius = r * dp; it.setStroke(px(2f), Color.WHITE) })
        s.addState(intArrayOf(), v.background ?: round(0x10FFFFFF, r, 0x4078AAFF))
        v.background = s
        v.isFocusable = true
        v.isClickable = true
        val cols = words.map { it.currentTextColor }
        v.setOnFocusChangeListener { _, has ->
            words.forEachIndexed { i, t -> t.setTextColor(if (has) ink else cols[i]) }
            icons.forEach { it.color = if (has) ink else y; it.invalidateSelf() }
        }
        v.setOnClickListener { go() }
    }

    private fun at(l: Float, t: Float, w: Float, h: Float) = FrameLayout.LayoutParams(px(w), px(h)).also {
        it.gravity = Gravity.TOP or Gravity.START; it.leftMargin = px(l); it.topMargin = px(t)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = FrameLayout(this)
        root.layoutDirection = View.LAYOUT_DIRECTION_LTR
        root.background = GradientDrawable(GradientDrawable.Orientation.TR_BL, intArrayOf(Color.parseColor("#163A9A"), Color.parseColor("#0A1638"), Color.parseColor("#040810")))
        // Drawn on 960 × 540, scaled to the TV; 2% free at every side.
        val stage = FrameLayout(this)
        root.addView(stage, FrameLayout.LayoutParams(px(960f), px(540f), Gravity.CENTER))
        setContentView(root)
        root.post {
            val k = minOf(root.width / (960 * dp), root.height / (540 * dp))
            stage.scaleX = k; stage.scaleY = k
        }

        // Top: the H and the name on the right, the clock and the weather on the left.
        val top = LinearLayout(this)
        top.gravity = Gravity.CENTER_VERTICAL
        clock = word("", 22f, Color.WHITE, true)
        top.addView(clock)
        top.addView(ImageView(this).also { it.setImageDrawable(HomeIcon("sun", y)) }, LinearLayout.LayoutParams(px(20f), px(20f)).also { it.leftMargin = px(14f) })
        val sky = word("", 13f)
        top.addView(sky, LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = px(6f) })
        top.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        top.addView(word("Hawez ", 16f, Color.WHITE, true))
        top.addView(word("HD", 16f, y, true))
        top.addView(ImageView(this).also { it.setImageResource(R.drawable.logo_h) }, LinearLayout.LayoutParams(px(26f), px(24f)).also { it.leftMargin = px(10f) })
        stage.addView(top, at(22f, 12f, 916f, 40f))

        // Right: the apps of the TV.
        val (aw, ab) = window("ئەپەکان", "APPS")
        val scroll = ScrollView(this)
        scroll.isVerticalScrollBarEnabled = false
        apps = LinearLayout(this)
        apps.orientation = LinearLayout.VERTICAL
        scroll.addView(apps)
        ab.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        ab.addView(keys(), LinearLayout.LayoutParams(-1, px(22f)).also { it.topMargin = px(4f) })
        stage.addView(aw, at(748f, 60f, 190f, 458f))

        // Middle: six quick buttons and the last channel.
        val (lw, lb) = window("ڕاستەوخۆ", "LIVE")
        val live = LinearLayout(this)
        lb.addView(live, LinearLayout.LayoutParams(-1, -1))
        lastBox = FrameLayout(this)
        val grid = LinearLayout(this)
        grid.orientation = LinearLayout.VERTICAL
        val quick = listOf(
            ("tv" to "کەناڵەکان") to { openApp() },
            ("radio" to "ڕادیۆ") to { HomeGo.open(this, "radio") },
            ("star" to "دڵخواز") to { HomeGo.open(this, "fav") },
            ("grid" to "هەموو ئەپەکان") to { HomeApps.all(this) { launchApp(it) } },
            ("kid" to "منداڵان") to { HomeKids.enter(this) },
            ("gear" to "ڕێکخستن") to { openSettings(1) })
        for (r in 0 until 3) {
            val row = LinearLayout(this)
            for (c in 0 until 2) {
                val (t, go) = quick[r * 2 + c]
                val v = LinearLayout(this)
                v.gravity = Gravity.CENTER_VERTICAL
                v.setPadding(px(12f), 0, px(12f), 0)
                val n = word(t.second, 15f, Color.WHITE, true)
                val icon = HomeIcon(t.first, y)
                v.addView(ImageView(this).also { it.setImageDrawable(icon) }, LinearLayout.LayoutParams(px(24f), px(24f)))
                v.addView(n, LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = px(10f) })
                v.background = round(0x10FFFFFF, 10f, 0x4078AAFF)
                focusable(v, 10f, listOf(n), listOf(icon), go)
                if (r == 0 && c == 0) v.id = View.generateViewId().also { first = it }
                row.addView(v, LinearLayout.LayoutParams(0, px(54f), 1f).also { if (c == 1) it.leftMargin = px(8f) })
            }
            grid.addView(row, LinearLayout.LayoutParams(-1, -2).also { if (r > 0) it.topMargin = px(8f) })
        }
        live.addView(lastBox, LinearLayout.LayoutParams(px(330f), -1))
        live.addView(grid, LinearLayout.LayoutParams(0, -2, 1f).also { it.leftMargin = px(12f) })
        stage.addView(lw, at(226f, 60f, 508f, 232f))

        // Bottom: the weather and the last channels.
        val (rw, rb) = window("بەردەوامبوون", "RECENT")
        recent = LinearLayout(this)
        recent.orientation = LinearLayout.VERTICAL
        rb.addView(recent, LinearLayout.LayoutParams(-1, -1))
        stage.addView(rw, at(482f, 306f, 252f, 212f))
        val (ww, wb) = window("کەشوهەوا", "WEATHER")
        weather = wb
        stage.addView(ww, at(226f, 306f, 244f, 212f))
        HomeWeather.show(this, wb, sky)
    }

    private var first = 0

    override fun onResume() {
        super.onResume()
        tick.run()
        fillApps()
        fillChannels()
        if (first != 0) findViewById<View>(first)?.requestFocus()
        if (HomeKids.on(this) && !HomeKids.showing()) HomeKids.show(this)
        idle()
    }

    // The screensaver: after ten minutes with no key, the big clock (Standby.kt); any key wakes it.
    private val saver = Runnable { if (!isFinishing) Standby.show(this) {} }
    private fun idle() { clock.removeCallbacks(saver); clock.postDelayed(saver, 10 * 60_000L) }
    override fun onUserInteraction() { super.onUserInteraction(); idle() }

    override fun onPause() {
        super.onPause()
        clock.removeCallbacks(tick)
        clock.removeCallbacks(saver)
    }

    // Back does nothing here.
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {}

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode == KeyEvent.KEYCODE_PROG_BLUE && e.action == KeyEvent.ACTION_UP) { openSettings(1); return true }
        return super.dispatchKeyEvent(e)
    }

    // «ڕێکخستن» (HomeSettings.kt); told again when a permission comes back.
    private var settings: HomeSettings? = null
    private fun openSettings(at: Int) { settings = HomeSettings(this).also { it.show(at) } }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        settings?.again()
    }

    private fun openApp() = startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun launchApp(r: ResolveInfo) {
        val i = packageManager.getLeanbackLaunchIntentForPackage(r.activityInfo.packageName)
            ?: packageManager.getLaunchIntentForPackage(r.activityInfo.packageName) ?: return
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }

    // Under the rail, what the colour keys do there: red hides, green and yellow move, OK held or Menu: more.
    private fun keys(): LinearLayout {
        val k = LinearLayout(this)
        k.gravity = Gravity.CENTER
        for ((col, s) in listOf(Color.parseColor("#E11D48") to "شاردن", Color.parseColor("#22C55E") to "▲", y to "▼", 0 to "☰")) {
            if (col != 0) k.addView(View(this).also { it.background = GradientDrawable().also { g -> g.shape = GradientDrawable.OVAL; g.setColor(col) } },
                LinearLayout.LayoutParams(px(9f), px(9f)).also { it.leftMargin = px(8f); it.rightMargin = px(3f) })
            k.addView(word(s, 11f, 0xCCFFFFFF.toInt()), LinearLayout.LayoutParams(-2, -2).also { if (col == 0) it.leftMargin = px(8f) })
        }
        return k
    }

    fun refreshApps(focus: Int = -1) {
        fillApps()
        if (focus >= 0) apps.post { apps.getChildAt(minOf(focus, apps.childCount - 1))?.requestFocus() }
    }

    // Keys on an app of the rail (see keys()).
    private fun appKey(r: ResolveInfo, i: Int, k: Int): Boolean {
        val pkg = r.activityInfo.packageName
        when (k) {
            KeyEvent.KEYCODE_PROG_RED -> { HomeOrder.hide(this, pkg, true); Toastish.say(this, "شاردرایەوە · لە «هەموو ئەپەکان» دەگەڕێتەوە"); refreshApps(i) }
            KeyEvent.KEYCODE_PROG_GREEN -> refreshApps(HomeOrder.move(this, pkg, -1))
            KeyEvent.KEYCODE_PROG_YELLOW -> refreshApps(HomeOrder.move(this, pkg, 1))
            KeyEvent.KEYCODE_MENU -> HomeAppMenu.show(this, r) { refreshApps(i) }
            else -> return false
        }
        return true
    }

    // The apps in the rail: the TV's own banner when it has one, else its icon with its name.
    private fun fillApps() {
        apps.removeAllViews()
        for ((i, r) in HomeApps.list(this).take(12).withIndex()) {
            val box = FrameLayout(this)
            box.background = round(0x14FFFFFF, 10f, 0x3378AAFF)
            box.setPadding(px(3f), px(3f), px(3f), px(3f))
            val banner: Drawable? = try { r.activityInfo.loadBanner(packageManager) ?: r.activityInfo.applicationInfo.loadBanner(packageManager) } catch (_: Exception) { null }
            val name = word(r.loadLabel(packageManager).toString(), 13f, Color.WHITE, true)
            if (banner != null) {
                box.addView(ImageView(this).also { it.setImageDrawable(banner); it.scaleType = ImageView.ScaleType.FIT_CENTER }, FrameLayout.LayoutParams(-1, -1))
            } else {
                val row = LinearLayout(this)
                row.gravity = Gravity.CENTER
                row.addView(ImageView(this).also { it.setImageDrawable(r.loadIcon(packageManager)) }, LinearLayout.LayoutParams(px(34f), px(34f)))
                row.addView(name, LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = px(8f) })
                box.addView(row, FrameLayout.LayoutParams(-1, -1))
            }
            focusable(box, 10f, listOf(name)) { launchApp(r) }
            box.setOnLongClickListener { HomeAppMenu.show(this, r) { refreshApps(i) }; true }
            box.setOnKeyListener { _, k, e -> e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 && appKey(r, i, k) }
            apps.addView(box, LinearLayout.LayoutParams(-1, px(64f)).also { it.bottomMargin = px(8f) })
        }
    }

    // The last channel and the four before it, from the list the app keeps.
    private fun fillChannels() {
        Thread {
            val all = try { M3u.parse(File(filesDir, "playlist.m3u").readText(), getString(R.string.other_group)) } catch (_: Exception) { emptyList() }
            val urls = Lists.recent(this).ifEmpty { listOfNotNull(prefs.getString("last", null)) }
            val chans = urls.mapNotNull { u -> all.firstOrNull { it.url == u } }.ifEmpty { all.take(5) }
            runOnUiThread { showLast(chans.firstOrNull(), all.indexOf(chans.firstOrNull())); showRecent(chans.drop(1).take(4), all) }
        }.start()
    }

    private fun showLast(c: Channel?, n: Int) {
        lastBox.removeAllViews()
        lastBox.background = round(Color.parseColor("#0B1430"), 10f, y)
        if (c == null) { lastBox.addView(word("هێشتا کەناڵ نییە", 14f).also { it.gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1)); return }
        val logo = ImageView(this)
        logo.scaleType = ImageView.ScaleType.FIT_CENTER
        if (c.logo.isNotEmpty()) logo.load(c.logo)
        lastBox.addView(logo, FrameLayout.LayoutParams(px(150f), px(96f), Gravity.CENTER).also { it.bottomMargin = px(24f) })
        val tag = word("● LIVE", 10f, Color.WHITE, true)
        tag.setPadding(px(6f), px(1f), px(6f), px(1f))
        tag.background = round(Color.parseColor("#E11D48"), 4f)
        lastBox.addView(tag, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).also { it.setMargins(0, px(8f), px(8f), 0) })
        val line = LinearLayout(this)
        line.gravity = Gravity.CENTER_VERTICAL
        val name = word(c.name, 15f, Color.WHITE, true)
        line.addView(word(String.format(Locale.US, "%03d  ", n + 1), 15f, y, true))
        line.addView(name)
        lastBox.addView(line, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.START).also { it.setMargins(px(12f), 0, px(12f), px(10f)) })
        focusable(lastBox, 10f, listOf(name)) { play(this, c.url) }
    }

    private fun showRecent(list: List<Channel>, all: List<Channel>) {
        recent.removeAllViews()
        for (r in 0 until 2) {
            val row = LinearLayout(this)
            for (k in 0 until 2) {
                val c = list.getOrNull(r * 2 + k)
                val t = FrameLayout(this)
                if (c != null) {
                    t.background = round(0x18FFFFFF, 10f, 0x3378AAFF)
                    val logo = ImageView(this)
                    logo.scaleType = ImageView.ScaleType.FIT_CENTER
                    if (c.logo.isNotEmpty()) logo.load(c.logo)
                    t.addView(logo, FrameLayout.LayoutParams(px(60f), px(36f), Gravity.TOP or Gravity.START).also { it.setMargins(px(8f), px(8f), 0, 0) })
                    t.addView(word(String.format(Locale.US, "%03d", all.indexOf(c) + 1), 12f, y, true), FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).also { it.setMargins(0, px(6f), px(8f), 0) })
                    val n = word(c.name, 13f, Color.WHITE, true)
                    t.addView(n, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).also { it.setMargins(px(6f), 0, px(8f), px(6f)) })
                    focusable(t, 10f, listOf(n)) { play(this, c.url) }
                }
                row.addView(t, LinearLayout.LayoutParams(0, px(76f), 1f).also { if (k == 1) it.leftMargin = px(8f) })
            }
            recent.addView(row, LinearLayout.LayoutParams(-1, -2).also { if (r == 1) it.topMargin = px(8f) })
        }
    }
}
