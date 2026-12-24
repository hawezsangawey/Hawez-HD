package com.hawez.iptv

import android.content.Context
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Rect
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.recyclerview.widget.RecyclerView

// The phone look, chosen in Settings → Look ("phone_look": "classic" for Classic Glass, sample 1, or "glass"
// for Liquid Glass, sample 5; empty = the usual screen). On a phone held upright: the picture at the top, the
// categories under it, the channels, and a bar of buttons at the bottom. A tablet has the same in two columns, on its
// side ("wide", TabletLook.kt). Car screens and televisions keep the usual screen. A touch on the picture turns the screen on its side for the full picture, as the
// usual screen; Back there turns it upright again. The channels and categories are those of MainActivity.
class PhoneLook(internal val a: MainActivity) {
    var on = false
        private set
    internal var glass = false
    // A tablet: the list at the left, the picture and the channel's card at the right (TabletLook.kt).
    internal var wide = false
    internal var side: TabletSide? = null
    internal val d = a.resources.displayMetrics.density
    internal val prefs = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    internal val lang = Lang.code(a)
    internal val dir = if (lang == "en") View.LAYOUT_DIRECTION_LTR else View.LAYOUT_DIRECTION_RTL
    internal val accent get() = if (glass) Color.WHITE else 0xFFFFE066.toInt()
    internal val onAccent get() = if (glass) 0xFF1C3E96.toInt() else 0xFF0A1A44.toInt()
    internal lateinit var root: FrameLayout
    internal lateinit var ui: FrameLayout
    internal lateinit var chipRoll: HorizontalScrollView
    internal val chipRow by lazy { LinearLayout(a) }
    internal val list by lazy { RecyclerView(a) }
    internal val adapter by lazy { PhoneAdapter(a, glass && !wide, dir, { tap(it) }, { heart(it) }) }
    internal val search by lazy { EditText(a) }
    internal val live by lazy { text(say("ڕاستەوخۆ", "مباشر", "LIVE"), 11.5f, Color.WHITE, true) }
    internal val title by lazy { text("", if (glass) 14f else 17f, Color.WHITE, true) }
    internal val sub by lazy { text("", if (glass) 11.5f else 12f, 0xD1FFFFFF.toInt()) }
    internal val bar by lazy { Thin(a, 0xFFFFE066.toInt(), 0x40FFFFFF) }
    internal val info by lazy { FrameLayout(a) }
    internal val heading by lazy { text("", 17f, Color.WHITE, true) }
    internal val count by lazy { text("", 12.5f, 0xB8FFFFFF.toInt()) }
    internal val pause by lazy { Glyph(a, Glyph.PAUSE) }
    internal val play by lazy { Glyph(a, Glyph.PLAY) }
    internal val mute by lazy { Glyph(a, Glyph.MUTE) }
    internal val sound by lazy { Glyph(a, Glyph.SOUND) }
    internal val navs = ArrayList<Pair<Glyph, View>>()
    internal var logoRow: View? = null
    internal var findRow: View? = null
    internal var query = ""
    internal var seenGroups: List<String>? = null
    internal var seenShown: List<Channel>? = null
    internal var seenFavs: Set<String>? = null
    internal var seenGi = -1
    internal var seenUrl: String? = null
    internal var epgAt = 0L
    internal val fade = Runnable { info.animate().alpha(0f).setDuration(400).start() }
    internal val tick = object : Runnable {
        override fun run() { check(); root.postDelayed(this, 500) }
    }
    // Back closes the search first.
    internal val backCall = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() = closeSearch()
    }

    companion object {
        val STYLES = listOf(Pair("", "ئاسایی"), Pair("classic", "Classic Glass"), Pair("glass", "Liquid Glass"))

        // A screen for fingers: a phone or a tablet, as chosen or as found (DeviceForm.kt).
        fun phone(c: Context) = DeviceForm.of(c).let { it == "phone" || it == "tablet" }

        fun style(c: Context): String {
            if (!phone(c)) return ""
            val s = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("phone_look", "") ?: ""
            return if (STYLES.any { it.first == s }) s else ""
        }
    }

    internal fun px(v: Float) = (v * d + 0.5f).toInt()
    internal fun say(ku: String, ar: String, en: String) = when (lang) { "ar" -> ar; "en" -> en; else -> ku }

    // Called once from MainActivity.onCreate; true when the phone look is built (the usual list then stays away).
    fun start(): Boolean {
        val st = style(a)
        if (DeviceForm.of(a) == "tablet") {
            if (a.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            if (a.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE) return false
            wide = true
            glass = st != "classic"
            on = true
            buildWide()
            return true
        }
        if (st.isEmpty()) {
            if (a.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED) a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            return false
        }
        a.window.decorView.post { resumeBack() }
        if (a.requestedOrientation == ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) { sideways(); return false }
        if (a.requestedOrientation != ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) a.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        if (a.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE) return false
        glass = st == "glass"
        build()
        on = true
        return true
    }

    // Turning the screen makes the screen anew. The channel on air stays, even where Settings does not open
    // the app on the channel watched last: that is set for the turn and put back after it.
    internal fun turn(o: Int) {
        if (wide) { side?.full(); return }
        if (!prefs.getBoolean("resume", true)) prefs.edit().putBoolean("resume", true).putBoolean("resume_turn", true).apply()
        a.requestedOrientation = o
    }

    internal fun resumeBack() {
        if (prefs.getBoolean("resume_turn", false)) prefs.edit().putBoolean("resume", false).remove("resume_turn").apply()
    }

    // On its side: the full picture with nothing over it; Back turns the screen upright again.
    @Suppress("DEPRECATION")
    internal fun sideways() {
        a.window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        a.onBackPressedDispatcher.addCallback(a, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = turn(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT)
        })
    }

    internal fun build() {
        val video = a.findViewById<View>(R.id.videoBox)
        root = video.parent as FrameLayout
        // The usual list stays out of the way: it is taken off the screen.
        val panel = a.findViewById<View>(R.id.panel)
        root.removeView(panel.parent as View)
        val back = Backdrop(a, glass)
        root.addView(back, 0, FrameLayout.LayoutParams(-1, -1))
        a.window.statusBarColor = if (glass) 0xFF0E2466.toInt() else 0xFF07163A.toInt()
        a.window.navigationBarColor = if (glass) 0xFF2A2468.toInt() else 0xFF0A2A5E.toInt()
        // The keyboard of the search lies over the bottom of the screen; nothing moves under it.
        a.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)

        val w = a.resources.displayMetrics.widthPixels
        val cx = if (glass) 0 else px(16f)
        val cy = if (glass) 0 else px(64f)
        val cw = w - 2 * cx
        val ch = cw * 9 / 16
        video.layoutParams = at(cw, ch, cx, cy)
        video.setOnClickListener { turn(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) }
        a.findViewById<View>(R.id.radioLogo)?.let { it.layoutParams = it.layoutParams.also { p -> p.width = px(150f); p.height = px(84f) } }
        a.findViewById<TextView>(R.id.radioName)?.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)

        ui = FrameLayout(a)
        root.addView(ui, FrameLayout.LayoutParams(-1, -1))
        cardOver(cw, ch, cx, cy)
        var y = cy + ch
        if (glass) {
            y += px(12f)
            ui.addView(mini(), at(w - px(32f), px(58f), px(16f), y))
            y += px(70f)
            val box = findBox(0x24FFFFFF, 0x59FFFFFF)
            ui.addView(box, at(w - px(32f), px(46f), px(16f), y))
            y += px(58f)
        } else {
            ui.addView(header(), at(w - px(36f), px(44f), px(18f), px(10f)))
            y += px(14f)
        }
        chipRoll = HorizontalScrollView(a)
        chipRoll.isHorizontalScrollBarEnabled = false
        chipRoll.layoutDirection = dir
        chipRow.layoutDirection = dir
        chipRow.setPaddingRelative(px(16f), 0, px(8f), 0)
        chipRoll.addView(chipRow)
        ui.addView(chipRoll, at(w, px(38f), 0, y))
        y += px(50f)
        if (!glass) {
            val row = LinearLayout(a)
            row.layoutDirection = dir
            row.gravity = Gravity.CENTER_VERTICAL
            row.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(count)
            ui.addView(row, at(w - px(40f), px(28f), px(20f), y))
            y += px(34f)
        }
        listArea(w, y)
        ui.addView(navBar(), FrameLayout.LayoutParams(if (glass) minOf(w - px(90f), px(320f)) else w - px(24f),
            px(if (glass) 62f else 66f), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).also { it.bottomMargin = px(if (glass) 16f else 14f) })

        // The corners of the picture, rounded over everything else.
        val r = px(if (glass) 28f else 22f).toFloat()
        val radii = if (glass) floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r) else FloatArray(8) { r }
        root.addView(CornerMask(a, back, radii, if (glass) 0 else 0x59FFFFFF, if (glass) 0f else 1.5f * d), at(cw, ch, cx, cy))

        Fonts.watch(ui)
        a.onBackPressedDispatcher.addCallback(a, backCall)
        root.post(tick)
    }

    internal fun radioMode() = a.groups.firstOrNull() == a.getString(R.string.all_radios)

    internal fun sporty(g: String) = listOf("sport", "وەرزش", "رياض", "ورزش").any { g.contains(it, ignoreCase = true) }

    internal fun nav(i: Int) {
        closeSearch()
        when (i) {
            0 -> if (radioMode()) a.toggleRadio() else pick(0)
            1 -> {
                if (radioMode()) a.toggleRadio()
                val g = a.groups.indexOfFirst { sporty(it) }
                if (g >= 0) pick(g) else a.showPackages()
            }
            2 -> a.toggleRadio()
            3 -> {
                val g = a.groups.indexOf(Lists.FAV)
                if (g >= 0) pick(g)
                else Toast.makeText(a, say("هێشتا هیچ کەناڵێکی دڵخوازت نییە: پەنجە لەسەر کەناڵێک ڕابگرە",
                    "لا توجد قنوات مفضلة بعد: اضغط مطولاً على قناة", "No favourites yet: press and hold a channel"), Toast.LENGTH_LONG).show()
            }
            else -> a.showSettings()
        }
        check(true)
    }

    internal fun pick(i: Int) {
        if (i !in a.groups.indices) return
        if (query.isNotEmpty()) closeSearch()
        a.gi = i
        a.applyGroup()
        check(true)
        list.scrollToPosition(0)
    }

    internal fun tap(c: Channel) {
        if (c.url == a.onAir()?.url) turn(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) else { a.playChannel(c); check(true) }
    }

    internal fun heart(c: Channel) {
        val i = a.shown.indexOf(c)
        if (i >= 0) a.fav(i)
        check(true)
    }

    internal fun openSearch() {
        logoRow?.visibility = View.GONE
        findRow?.visibility = View.VISIBLE
        search.requestFocus()
        (a.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(search, 0)
        backCall.isEnabled = true
    }

    internal fun closeSearch() {
        if (search.text.isNotEmpty()) search.setText("")
        (a.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(search.windowToken, 0)
        search.clearFocus()
        logoRow?.visibility = View.VISIBLE
        findRow?.visibility = View.GONE
        backCall.isEnabled = false
    }

    internal fun typed(q: String) {
        if (q == query) return
        // Looked for among all the channels, not only the category open.
        if (query.isEmpty() && q.isNotEmpty() && a.gi != 0) { a.gi = 0; a.applyGroup() }
        query = q
        if (glass && !wide) backCall.isEnabled = q.isNotEmpty()
        check(true)
        list.scrollToPosition(0)
    }

    // What MainActivity shows now, looked at every half second and when something is touched here;
    // only what has changed is drawn again.
    internal fun check(force: Boolean = false) {
        if (!on) return
        val favs = Lists.favs(a)
        val url = a.onAir()?.url ?: ""
        val now = System.currentTimeMillis()
        if (a.groups != seenGroups) { seenGroups = a.groups; chips() }
        if (force || a.gi != seenGi) { seenGi = a.gi; marks() }
        val moved = a.shown !== seenShown
        val turned = url != seenUrl
        // The programme on now is looked at again every half minute.
        if (force || moved || turned || favs != seenFavs || now - epgAt > 30_000) {
            seenShown = a.shown
            seenFavs = favs
            seenUrl = url
            epgAt = now
            fill(url, favs, now)
            if (moved && query.isEmpty()) list.scrollToPosition(maxOf(0, a.shown.indexOfFirst { it.url == url }))
            card(turned)
        }
        states()
    }

    internal fun chips() {
        chipRow.removeAllViews()
        for (i in a.groups.indices) {
            val t = text(a.groups[i], 14f, Color.WHITE)
            t.gravity = Gravity.CENTER
            t.setPadding(px(16f), 0, px(16f), 0)
            t.setOnClickListener { pick(i) }
            chipRow.addView(t, LinearLayout.LayoutParams(-2, px(36f)).also { it.marginEnd = px(8f) })
            Fonts.watch(t)
        }
        marks()
    }

    // The category open, among the categories and the buttons at the bottom.
    internal fun marks() {
        for (i in 0 until chipRow.childCount) {
            val t = chipRow.getChildAt(i) as TextView
            val sel = i == a.gi
            t.background = if (sel) shape(accent, 18f) else shape(0x1FFFFFFF, 18f, if (glass) 0x52FFFFFF else 0x3DFFFFFF)
            t.setTextColor(if (sel) onAccent else Color.WHITE)
        }
        chipRow.getChildAt(a.gi)?.let { c ->
            chipRoll.post { val r = Rect(); c.getHitRect(r); chipRoll.requestChildRectangleOnScreen(chipRow, r, false) }
        }
        val g = a.groups.getOrNull(a.gi) ?: ""
        val now = when { radioMode() -> 2; g == Lists.FAV -> 3; sporty(g) -> 1; else -> 0 }
        for (i in navs.indices) {
            val (glyph, v) = navs[i]
            if (glass) {
                v.background = if (i == now) shape(0xEBFFFFFF.toInt(), 24f) else null
                glyph.color = if (i == now) 0xFF1C3E96.toInt() else Color.WHITE
            } else {
                val c = if (i == now) 0xFFFFE066.toInt() else 0xB8FFFFFF.toInt()
                glyph.color = c
                (v as TextView).setTextColor(c)
            }
        }
        heading.text = if (radioMode()) say("وێستگەکانی ڕادیۆ", "محطات الراديو", "Radio stations") else say("کەناڵەکان", "القنوات", "Channels")
    }

    internal fun fill(url: String, favs: Set<String>, now: Long) {
        val src = a.shown
        val shown = if (query.isEmpty()) src else src.filter { found(it.name, query) }
        val nums = IntArray(shown.size) { if (query.isEmpty()) it + 1 else src.indexOf(shown[it]) + 1 }
        adapter.set(shown, nums, url, favs, now)
        val n = shown.size
        count.text = say("$n کەناڵ", "$n قناة", "$n channels")
    }

    // The channel on air, over the picture (Classic Glass) or under it (Liquid Glass).
    internal fun card(changed: Boolean) {
        side?.let { it.card(); return }
        val c = a.onAir()
        val p = if (c != null && prefs.getBoolean("epg_on", true)) Epg.of(c).first else null
        val n = placeIn(a.shown, c) + 1
        val num = if (n > 0) "$n · " else ""
        if (glass) {
            title.text = c?.name ?: ""
            sub.text = p?.title ?: c?.group ?: ""
        } else {
            title.text = p?.title ?: c?.name ?: ""
            sub.text = if (c == null) "" else num + (if (p != null) c.name else c.group)
            bar.visibility = if (p == null) View.GONE else View.VISIBLE
            if (p != null && p.stop > p.start) bar.part = (System.currentTimeMillis() - p.start).toFloat() / (p.stop - p.start)
            if (changed && c != null) {
                info.removeCallbacks(fade)
                info.animate().cancel()
                info.alpha = 1f
                info.postDelayed(fade, 6000)
            }
        }
    }

    // What the player says now: live or not, playing or stopped, with sound or without.
    internal fun states() {
        side?.let { it.states(); return }
        val p = a.exo()
        live.visibility = if (p?.isCurrentMediaItemLive == true) View.VISIBLE else View.GONE
        if (!glass) return
        val going = p?.playWhenReady != false
        pause.visibility = if (going) View.VISIBLE else View.GONE
        play.visibility = if (going) View.GONE else View.VISIBLE
        val quiet = p != null && p.volume == 0f
        mute.visibility = if (quiet) View.VISIBLE else View.GONE
        sound.visibility = if (quiet) View.GONE else View.VISIBLE
    }
}
