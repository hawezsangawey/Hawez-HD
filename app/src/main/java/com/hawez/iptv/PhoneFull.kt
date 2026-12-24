package com.hawez.iptv

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// A phone on its side (sample 3). The picture fills the whole screen, also beside the camera; what is wider than 16:9 is
// filled by cutting a little of the top and the bottom, and a button gives the whole picture back («ph_fill»). A touch
// brings the buttons for four seconds. «کەناڵەکان» makes the picture a little smaller and puts the categories and the
// channels beside it, so that the list covers nothing; a touch on the picture, or Back, fills the screen again.
// "turns": the phone look turned the screen (PhoneLook.kt), and Back turns it upright; else the phone was turned by hand.
@OptIn(UnstableApi::class)
internal class PhoneFull(private val p: PhoneLook, private val turns: Boolean) {
    private val a = p.a
    private val video = a.findViewById<ViewGroup>(R.id.videoBox)
    private val root = video.parent as FrameLayout
    private val back = Backdrop(a, PhoneLook.style(a) != "classic")
    private val mask = CornerMask(a, back, FloatArray(8) { px(22f).toFloat() }, 0x59FFFFFF, 1.5f * p.d)
    // The buttons over the full picture; what stands under the small one, and beside it.
    private val over = FrameLayout(a)
    private val under = LinearLayout(a)
    private val side = LinearLayout(a)
    private val list = RecyclerView(a)
    private val adapter = PhoneAdapter(a, false, p.dir, { tap(it) }, { heart(it) })
    private val chips = LinearLayout(a)
    private val chipRoll = HorizontalScrollView(a)
    private var open = false

    // What is said of the channel, over the picture and under it.
    private val names = ArrayList<TextView>()
    private val progs = ArrayList<TextView>()
    private val logos = ArrayList<ImageView>()
    private val hearts = ArrayList<Glyph>()
    private val sounds = ArrayList<Glyph>()
    private val mutes = ArrayList<Glyph>()
    private val lives = ArrayList<View>()
    private val play = Glyph(a, Glyph.PLAY)
    private val pause = Glyph(a, Glyph.PAUSE)
    private val from = p.text("", 13f, Color.WHITE)
    private val to = p.text("", 13f, Color.WHITE)
    private val bar = Thin(a, 0xFFFFE066.toInt(), 0x40FFFFFF)

    private var seenGroups: List<String>? = null
    private var seenGi = -1
    private var seenShown: List<Channel>? = null
    private var seenUrl: String? = null
    private var seenFavs: Set<String>? = null
    private var at = 0L

    private fun px(v: Float) = p.px(v)
    private fun fills() = p.prefs.getBoolean("ph_fill", true)

    private val hide = Runnable { over.animate().alpha(0f).setDuration(250).withEndAction { over.visibility = View.GONE }.start() }
    private val tick = object : Runnable {
        override fun run() { if (a.isDestroyed) return; check(); root.postDelayed(this, 500) }
    }
    private val leave = object : OnBackPressedCallback(turns) {
        override fun handleOnBackPressed() { if (open) list(false) else p.turn(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) }
    }

    @Suppress("DEPRECATION")
    fun build() {
        a.window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        if (Build.VERSION.SDK_INT >= 28) a.window.attributes = a.window.attributes.also {
            it.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        // The usual list and the usual card are for a remote: neither is shown here.
        root.removeView(a.findViewById<View>(R.id.panel).parent as View)
        a.findViewById<View>(R.id.infoBar).translationY = 100_000f
        root.addView(back, 0, FrameLayout.LayoutParams(-1, -1))
        buttons()
        beside()
        var i = root.indexOfChild(video) + 1
        for (v in listOf(mask, under, side, over)) root.addView(v, i++, FrameLayout.LayoutParams(-1, -1))
        video.setOnClickListener { if (open) list(false) else if (over.visibility == View.VISIBLE) { over.removeCallbacks(hide); hide.run() } else wake() }
        root.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob -> if (r - l != or - ol || b - t != ob - ot) root.post { place() } }
        a.onBackPressedDispatcher.addCallback(a, leave)
        for (v in listOf<View>(over, under, side)) Fonts.watch(v)
        root.post { place(); wake() }
        root.post(tick)
    }

    private fun wake() {
        if (open) return
        over.removeCallbacks(hide)
        over.animate().cancel()
        over.visibility = View.VISIBLE
        over.alpha = 1f
        over.postDelayed(hide, 4000)
    }

    // A round glass button; every touch of one keeps the buttons a while more.
    private fun round(size: Float, vararg g: Glyph, act: () -> Unit) = FrameLayout(a).also { b ->
        b.background = p.shape(0xA6182A68.toInt(), size / 2, 0x45FFFFFF)
        for (x in g) b.addView(x, FrameLayout.LayoutParams(px(size * .46f), px(size * .46f), Gravity.CENTER))
        b.setOnClickListener { act(); check(); wake() }
    }

    private fun arrow(kind: String, turn: Float, size: Float, says: String, act: () -> Unit) = round(size, act = act).also { b ->
        b.contentDescription = says
        b.addView(ImageView(a).also { it.setImageDrawable(HomeIcon(kind)); it.rotation = turn }, FrameLayout.LayoutParams(px(size * .46f), px(size * .46f), Gravity.CENTER))
    }

    private fun heartButton() = round(42f, Glyph(a, Glyph.HEART).also { hearts.add(it) }) { a.onAir()?.let { heart(it) } }
    private fun soundButton() = round(42f, Glyph(a, Glyph.SOUND).also { sounds.add(it) }, Glyph(a, Glyph.MUTE).also { mutes.add(it) }) {
        a.exo()?.let { it.volume = if (it.volume > 0f) 0f else 1f }
    }

    private fun logo(row: LinearLayout, w: Float, h: Float) {
        val v = ImageView(a)
        v.scaleType = ImageView.ScaleType.FIT_CENTER
        v.setPadding(px(4f), px(4f), px(4f), px(4f))
        v.background = p.shape(0x59000000, 11f, 0x40FFFFFF)
        logos.add(v)
        row.addView(v, LinearLayout.LayoutParams(px(w), px(h)))
    }

    private fun live() = p.text(p.say("ڕاستەوخۆ", "مباشر", "LIVE"), 11.5f, Color.WHITE, true).also {
        it.background = p.shape(0xFFE0263B.toInt(), 9f)
        it.setPadding(px(9f), px(4f), px(9f), px(4f))
        lives.add(it)
    }

    private fun line() = LinearLayout(a).also { it.gravity = Gravity.CENTER_VERTICAL; it.layoutDirection = p.dir }
    private fun gap(w: Int, h: Int, s: Float) = LinearLayout.LayoutParams(w, h).also { it.marginStart = px(s) }

    // Over the full picture: the channel and the small buttons at the top, stop and the channel before and after in the
    // middle, the list and how far the programme has gone at the bottom.
    private fun buttons() {
        over.visibility = View.GONE
        over.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xB3050A23.toInt(), 0x1A050A23, 0x1A050A23, 0xD9050A23.toInt()))
        val top = line()
        if (turns) top.addView(arrow(if (p.dir == View.LAYOUT_DIRECTION_RTL) "fwd" else "back", 0f, 42f, p.say("گەڕانەوە", "رجوع", "Back")) {
            p.turn(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT) }, LinearLayout.LayoutParams(px(42f), px(42f)).also { it.marginEnd = px(12f) })
        logo(top, 56f, 40f)
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.addView(p.text("", 17f, Color.WHITE, true).also { names.add(it) })
        col.addView(p.text("", 13f, 0xD9FFFFFF.toInt()).also { progs.add(it) }, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(4f) })
        top.addView(col, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(12f); it.marginEnd = px(12f) })
        top.addView(heartButton(), gap(px(42f), px(42f), 0f))
        top.addView(soundButton(), gap(px(42f), px(42f), 9f))
        top.addView(round(42f, Glyph(a, Glyph.FULL)) { p.prefs.edit().putBoolean("ph_fill", !fills()).apply() }
            .also { it.contentDescription = p.say("قەبارەی وێنە", "حجم الصورة", "Picture size") }, gap(px(42f), px(42f), 9f))
        // The phone look has Settings in its bar at the bottom; the usual screen has no other way to it here.
        if (!turns) top.addView(round(42f, Glyph(a, Glyph.SETTINGS)) { a.showSettings() }, gap(px(42f), px(42f), 9f))
        over.addView(top, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))

        val mid = LinearLayout(a)
        mid.gravity = Gravity.CENTER_VERTICAL
        mid.layoutDirection = View.LAYOUT_DIRECTION_LTR
        mid.addView(arrow("back", 90f, 52f, p.say("کەناڵی پێشوو", "القناة السابقة", "Previous channel")) { a.step(-1) }, LinearLayout.LayoutParams(px(52f), px(52f)))
        for (g in listOf(play, pause)) g.color = 0xFF1C3E96.toInt()
        mid.addView(round(72f, play, pause) { a.exo()?.let { it.playWhenReady = !it.playWhenReady } }.also { it.background = p.shape(Color.WHITE, 36f) },
            LinearLayout.LayoutParams(px(72f), px(72f)).also { it.marginStart = px(34f); it.marginEnd = px(34f) })
        mid.addView(arrow("back", -90f, 52f, p.say("کەناڵی دواتر", "القناة التالية", "Next channel")) { a.step(1) }, LinearLayout.LayoutParams(px(52f), px(52f)))
        over.addView(mid, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))

        val low = line()
        val go = line()
        go.background = p.shape(0xCC182A68.toInt(), 22f, 0x59FFFFFF)
        go.setPadding(px(16f), 0, px(18f), 0)
        go.addView(ImageView(a).also { it.setImageDrawable(HomeIcon("menu")) }, LinearLayout.LayoutParams(px(20f), px(20f)))
        go.addView(p.text(p.say("کەناڵەکان", "القنوات", "Channels"), 15f, Color.WHITE, true), gap(-2, -2, 9f))
        go.setOnClickListener { list(true) }
        low.addView(go, LinearLayout.LayoutParams(-2, px(44f)))
        low.addView(live(), gap(-2, -2, 14f))
        low.addView(from, gap(-2, -2, 14f))
        bar.layoutDirection = p.dir
        low.addView(bar, LinearLayout.LayoutParams(0, px(5f), 1f).also { it.marginStart = px(12f); it.marginEnd = px(12f) })
        low.addView(to)
        over.addView(low, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
    }

    // With the list open: the channel under the picture, the categories and the channels beside it.
    private fun beside() {
        under.gravity = Gravity.CENTER_VERTICAL
        under.layoutDirection = p.dir
        logo(under, 48f, 34f)
        under.addView(p.text("", 15f, Color.WHITE, true).also { names.add(it) }, gap(-2, -2, 10f))
        under.addView(p.text("", 13f, 0xD9FFFFFF.toInt()).also { progs.add(it) }, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(10f); it.marginEnd = px(8f) })
        under.addView(live())
        under.addView(heartButton(), gap(px(38f), px(38f), 10f))
        under.addView(soundButton(), gap(px(38f), px(38f), 8f))
        under.addView(round(42f, Glyph(a, Glyph.FULL)) { list(false) }, gap(px(38f), px(38f), 8f))

        side.orientation = LinearLayout.VERTICAL
        chips.layoutDirection = p.dir
        chipRoll.layoutDirection = p.dir
        chipRoll.isHorizontalScrollBarEnabled = false
        chipRoll.addView(chips)
        side.addView(chipRoll, LinearLayout.LayoutParams(-1, px(36f)).also { it.bottomMargin = px(8f) })
        list.layoutDirection = p.dir
        list.itemAnimator = null
        list.adapter = adapter
        list.layoutManager = LinearLayoutManager(a)
        list.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) = Fonts.watch(view)
            override fun onChildViewDetachedFromWindow(view: View) {}
        })
        side.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun list(on: Boolean) {
        open = on
        leave.isEnabled = turns || on
        // The religious shoulder has no room beside the list; it comes back with the full picture.
        if (on) Shoulder.close() else Shoulder.place(a, a.onAir(), true)
        place()
        check()
        if (on) list.scrollToPosition(maxOf(0, a.shown.indexOfFirst { it.url == a.onAir()?.url } - 1)) else wake()
    }

    // The camera's side of the screen, left and right.
    private fun cut(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT < 28) return Pair(0, 0)
        val c = a.window.decorView.rootWindowInsets?.displayCutout ?: return Pair(0, 0)
        return Pair(c.safeInsetLeft, c.safeInsetRight)
    }

    private fun place() {
        val w = root.width
        val h = root.height
        if (w <= 0 || h <= 0) return
        val (cl, cr) = cut()
        for (v in listOf(back, mask, under, side)) v.visibility = if (open) View.VISIBLE else View.GONE
        if (!open) {
            video.layoutParams = FrameLayout.LayoutParams(-1, -1)
            over.setPadding(maxOf(px(26f), cl + px(8f)), px(16f), maxOf(px(26f), cr + px(8f)), px(18f))
            shape()
            return
        }
        over.removeCallbacks(hide)
        over.animate().cancel()
        over.visibility = View.GONE
        val g = px(14f)
        val l = maxOf(g, cl + px(6f))
        val r = maxOf(g, cr + px(6f))
        val low = px(52f)
        val room = w - l - r - g
        val vw = minOf(room - (room * 32 / 100).coerceIn(px(210f), px(330f)), (h - g - low) * 16 / 9)
        val vh = vw * 9 / 16
        val lw = room - vw
        // The writing's side has the list: the right in Kurdish and Arabic, the left in English.
        val rtl = p.dir == View.LAYOUT_DIRECTION_RTL
        val vx = if (rtl) l else l + lw + g
        val y = maxOf(g, (h - vh - low) / 2)
        video.layoutParams = p.at(vw, vh, vx, y)
        mask.layoutParams = p.at(vw, vh, vx, y)
        under.layoutParams = p.at(vw, low, vx, y + vh)
        side.layoutParams = p.at(lw, h - g, if (rtl) l + vw + g else l, g)
        shape()
    }

    // The picture's shape: filling the screen, or whole. A narrow picture (4:3) is never cut.
    private fun shape() {
        val v = a.findViewById<PlayerView>(R.id.player) ?: return
        val s = a.exo()?.videoSize
        val narrow = s != null && s.height > 0 && s.width * s.pixelWidthHeightRatio / s.height < 1.5f
        val want = if (!open && fills() && !narrow) AspectRatioFrameLayout.RESIZE_MODE_ZOOM else AspectRatioFrameLayout.RESIZE_MODE_FIT
        if (v.resizeMode != want) v.resizeMode = want
    }

    private fun tap(c: Channel) { if (c.url == a.onAir()?.url) list(false) else { a.playChannel(c); check() } }

    private fun heart(c: Channel) { val i = a.shown.indexOf(c); if (i >= 0) a.fav(i); check() }

    private fun groups() {
        chips.removeAllViews()
        for ((i, g) in a.groups.withIndex()) {
            val t = p.text(g, 13.5f, Color.WHITE)
            t.gravity = Gravity.CENTER
            t.setPadding(px(14f), 0, px(14f), 0)
            t.setOnClickListener { if (i != a.gi) { a.gi = i; a.applyGroup() }; check(); list.scrollToPosition(0) }
            chips.addView(t, LinearLayout.LayoutParams(-2, px(34f)).also { it.marginEnd = px(7f) })
            Fonts.watch(t)
        }
    }

    // What MainActivity and the player say now, twice a second; only what has changed is drawn again.
    private fun check() {
        shape()
        val c = a.onAir()
        val x = a.exo()
        val now = System.currentTimeMillis()
        val favs = Lists.favs(a)
        if (open && Shoulder.shown) Shoulder.close()
        if (a.groups != seenGroups) { seenGroups = a.groups; seenGi = -1; groups() }
        if (a.gi != seenGi) {
            seenGi = a.gi
            for (i in 0 until chips.childCount) (chips.getChildAt(i) as TextView).let {
                it.background = if (i == seenGi) p.shape(Color.WHITE, 17f) else p.shape(0x24FFFFFF, 17f, 0x45FFFFFF)
                it.setTextColor(if (i == seenGi) 0xFF1C3E96.toInt() else Color.WHITE)
            }
        }
        val turned = c?.url != seenUrl
        if (turned || a.shown !== seenShown || favs != seenFavs || now - at > 30_000) {
            seenShown = a.shown; seenUrl = c?.url; seenFavs = favs; at = now
            adapter.set(a.shown, IntArray(a.shown.size) { it + 1 }, c?.url ?: "", favs, now)
            val on = if (c != null && p.prefs.getBoolean("epg_on", true)) Epg.of(c, now).first else null
            for (t in names) t.text = c?.name ?: ""
            for (t in progs) t.text = on?.title ?: c?.group ?: ""
            for (v in logos) { v.visibility = if (c == null || c.logo.isEmpty()) View.GONE else View.VISIBLE; if (c != null && c.logo.isNotEmpty()) v.load(c.logo) }
            val hm = SimpleDateFormat(if (p.prefs.getBoolean("clock12", false)) "h:mm" else "HH:mm", Locale.US)
            from.text = if (on == null) "" else hm.format(Date(on.start))
            to.text = if (on == null) "" else hm.format(Date(on.stop))
            bar.visibility = if (on == null) View.INVISIBLE else View.VISIBLE
            if (on != null && on.stop > on.start) bar.part = (now - on.start).toFloat() / (on.stop - on.start)
            val f = c != null && c.url in favs
            for (g in hearts) { g.filled = f; g.color = if (f) 0xFFFF6FB0.toInt() else Color.WHITE }
        }
        val going = x?.playWhenReady != false
        pause.visibility = if (going) View.VISIBLE else View.GONE
        play.visibility = if (going) View.GONE else View.VISIBLE
        val quiet = x != null && x.volume == 0f
        for (g in mutes) g.visibility = if (quiet) View.VISIBLE else View.GONE
        for (g in sounds) g.visibility = if (quiet) View.GONE else View.VISIBLE
        val l = x?.isCurrentMediaItemLive == true
        for (v in lives) v.visibility = if (l) View.VISIBLE else View.GONE
    }
}
