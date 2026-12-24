package com.hawez.iptv

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.media3.common.util.UnstableApi
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// The tablet (sample 1, revised): on its side, a glass panel at the left with the mark, the search, the categories and
// the channels; at the right the picture in its own shape (16:9), under it the channel's card, and a bar of buttons. A
// touch on the picture fills the screen with it; a touch there, or Back, brings the rest again. It is the phone look
// (PhoneLook.kt) in two columns: the list, the categories and the search are the same.
internal fun PhoneLook.buildWide() {
    val video = a.findViewById<View>(R.id.videoBox)
    root = video.parent as FrameLayout
    val panel = a.findViewById<View>(R.id.panel)
    root.removeView(panel.parent as View)
    val back = Backdrop(a, glass)
    root.addView(back, 0, FrameLayout.LayoutParams(-1, -1))
    a.window.statusBarColor = if (glass) 0xFF142F7A.toInt() else 0xFF07163A.toInt()
    a.window.navigationBarColor = if (glass) 0xFF2A2468.toInt() else 0xFF0A2A5E.toInt()
    a.window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
    ui = FrameLayout(a)
    root.addView(ui, FrameLayout.LayoutParams(-1, -1))
    val mask = CornerMask(a, back, FloatArray(8) { px(22f).toFloat() }, 0x59FFFFFF, 1.5f * d)
    root.addView(mask, FrameLayout.LayoutParams(0, 0))

    val left = LinearLayout(a)
    left.orientation = LinearLayout.VERTICAL
    left.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x33FFFFFF, 0x14FFFFFF)).also {
        it.cornerRadius = px(26f).toFloat(); it.setStroke(maxOf(1, px(1.5f)), 0x59FFFFFF)
    }
    left.addView(header(), LinearLayout.LayoutParams(-1, px(44f)).also { it.setMargins(px(14f), px(12f), px(14f), 0) })
    chipRoll = HorizontalScrollView(a)
    chipRoll.isHorizontalScrollBarEnabled = false
    chipRoll.layoutDirection = dir
    chipRow.layoutDirection = dir
    chipRow.setPaddingRelative(px(14f), 0, px(6f), 0)
    chipRoll.addView(chipRow)
    left.addView(chipRoll, LinearLayout.LayoutParams(-1, px(38f)).also { it.topMargin = px(12f) })
    val row = LinearLayout(a)
    row.layoutDirection = dir
    row.gravity = Gravity.CENTER_VERTICAL
    row.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
    row.addView(count)
    left.addView(row, LinearLayout.LayoutParams(-1, px(28f)).also { it.setMargins(px(18f), px(8f), px(18f), 0) })
    list.layoutDirection = dir
    list.itemAnimator = null
    list.adapter = adapter
    list.clipToPadding = false
    list.layoutManager = LinearLayoutManager(a)
    list.setPadding(px(8f), px(4f), px(8f), px(8f))
    list.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
        override fun onChildViewAttachedToWindow(view: View) = Fonts.watch(view)
        override fun onChildViewDetachedFromWindow(view: View) {}
    })
    left.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
    ui.addView(left)

    val s = TabletSide(this, video, back, mask, left)
    side = s
    video.setOnClickListener { s.full() }
    // The size of the screen as it is now (the system's bars, a window beside this one).
    root.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob -> if (r - l != or - ol || b - t != ob - ot) root.post { s.place() } }
    root.post { s.place() }
    Fonts.watch(ui)
    a.onBackPressedDispatcher.addCallback(a, backCall)
    root.post(tick)
}

// The right of the tablet: where the picture is, the channel's card and the buttons under it.
@OptIn(UnstableApi::class)
internal class TabletSide(private val p: PhoneLook, private val video: View, private val back: View, private val mask: View, private val left: View) {
    private val a = p.a
    private fun px(v: Float) = p.px(v)
    private val card = LinearLayout(a)
    private val logo = ImageView(a)
    private val num = p.text("", 14f, 0xFFFFE066.toInt(), true)
    private val name = p.text("", 20f, Color.WHITE, true)
    private val now = p.text("", 14f, 0xE6FFFFFF.toInt())
    private val clock = p.text("", 22f, Color.WHITE, true)
    private val done = Thin(a, 0xFF19D3FF.toInt(), 0x40FFFFFF)
    private val facts = LinearLayout(a)
    private val bar = LinearLayout(a)
    private val heart = Glyph(a, Glyph.HEART)
    private var said = emptyList<String>()
    private var isFull = false
    // Back leaves the full picture first.
    private val leave = object : OnBackPressedCallback(false) { override fun handleOnBackPressed() = full() }

    init {
        card.orientation = LinearLayout.VERTICAL
        card.background = p.shape(0x29FFFFFF, 24f, 0x6BFFFFFF)
        card.setPadding(px(16f), px(12f), px(16f), px(12f))
        card.layoutDirection = p.dir
        val top = LinearLayout(a)
        top.gravity = Gravity.CENTER_VERTICAL
        logo.scaleType = ImageView.ScaleType.FIT_CENTER
        logo.setPadding(px(4f), px(4f), px(4f), px(4f))
        logo.background = p.shape(0x33000000, 14f, 0x40FFFFFF)
        top.addView(logo, LinearLayout.LayoutParams(px(64f), px(46f)))
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        val line = LinearLayout(a)
        line.gravity = Gravity.CENTER_VERTICAL
        line.addView(num)
        line.addView(name, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(8f) })
        col.addView(line)
        col.addView(now, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(4f) })
        top.addView(col, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(12f); it.marginEnd = px(10f) })
        p.live.background = p.shape(0xFFE0263B.toInt(), 9f)
        p.live.setPadding(px(9f), px(4f), px(9f), px(4f))
        p.live.visibility = View.GONE
        top.addView(p.live)
        top.addView(clock, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(12f) })
        card.addView(top)
        done.layoutDirection = p.dir
        card.addView(done, LinearLayout.LayoutParams(-1, px(4f)).also { it.topMargin = px(10f) })
        facts.layoutDirection = View.LAYOUT_DIRECTION_LTR
        card.addView(facts, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(9f) })
        p.ui.addView(card)

        bar.layoutDirection = View.LAYOUT_DIRECTION_LTR
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.background = p.shape(0x2EFFFFFF, 26f, 0x73FFFFFF)
        fun put(v: List<View>, act: () -> Unit) {
            val cell = FrameLayout(a)
            for (x in v) cell.addView(x, FrameLayout.LayoutParams(px(22f), px(22f), Gravity.CENTER))
            cell.setOnClickListener { act(); p.check(true) }
            bar.addView(cell, LinearLayout.LayoutParams(0, -1, 1f))
        }
        put(listOf(Skip(a, true))) { a.step(-1) }
        put(listOf(p.pause, p.play)) { a.exo()?.let { it.playWhenReady = !it.playWhenReady } }
        put(listOf(Skip(a, false))) { a.step(1) }
        put(listOf(heart)) { val i = placeIn(a.shown, a.onAir()); if (i >= 0) a.fav(i) }
        put(listOf(p.sound, p.mute)) { a.exo()?.let { it.volume = if (it.volume > 0f) 0f else 1f } }
        put(listOf(Glyph(a, Glyph.RADIO))) { a.toggleRadio() }
        put(listOf(Glyph(a, Glyph.SETTINGS))) { a.showSettings() }
        put(listOf(Glyph(a, Glyph.FULL))) { full() }
        p.ui.addView(bar)
        a.onBackPressedDispatcher.addCallback(a, leave)
    }

    // Everything in its place: the picture as wide as there is room for, in 16:9, the card and the buttons under it.
    fun place() {
        val w = p.root.width
        val h = p.root.height
        if (w <= 0 || h <= 0) return
        if (isFull) { video.layoutParams = FrameLayout.LayoutParams(-1, -1); return }
        val g = px(14f)
        val lw = (w * 32 / 100).coerceIn(px(270f), px(400f))
        val ch = px(126f)
        val bh = px(54f)
        val room = w - lw - 3 * g
        val vw = minOf(room, (h - 4 * g - ch - bh) * 16 / 9)
        val vh = vw * 9 / 16
        val x = lw + 2 * g
        left.layoutParams = p.at(lw, h - 2 * g, g, g)
        video.layoutParams = p.at(vw, vh, x + (room - vw) / 2, g)
        mask.layoutParams = p.at(vw, vh, x + (room - vw) / 2, g)
        card.layoutParams = p.at(room, ch, x, 2 * g + vh)
        bar.layoutParams = p.at(room, bh, x, h - g - bh)
    }

    @Suppress("DEPRECATION")
    fun full() {
        isFull = !isFull
        leave.isEnabled = isFull
        val v = if (isFull) View.GONE else View.VISIBLE
        p.ui.visibility = v
        mask.visibility = v
        back.visibility = v
        a.window.decorView.systemUiVisibility = if (isFull) View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE else View.SYSTEM_UI_FLAG_VISIBLE
        place()
    }

    // The channel on air and its programmes.
    fun card() {
        val c = a.onAir()
        val t = System.currentTimeMillis()
        val hm = SimpleDateFormat(if (p.prefs.getBoolean("clock12", false)) "h:mm" else "HH:mm", Locale.US)
        val (on, next) = if (c != null && p.prefs.getBoolean("epg_on", true)) Epg.of(c, t) else Pair(null, null)
        val n = placeIn(a.shown, c) + 1
        num.text = if (n > 0) String.format(Locale.US, "%03d", n) else ""
        name.text = c?.name ?: ""
        now.text = when {
            on != null -> hm.format(Date(on.start)) + " " + on.title + (if (next != null) "   ·   " + hm.format(Date(next.start)) + " " + next.title else "")
            else -> c?.group ?: ""
        }
        done.visibility = if (on == null) View.INVISIBLE else View.VISIBLE
        if (on != null && on.stop > on.start) done.part = (t - on.start).toFloat() / (on.stop - on.start)
        if (c == null || c.logo.isEmpty()) logo.setImageDrawable(null) else logo.load(c.logo)
        val f = c != null && c.url in Lists.favs(a)
        heart.filled = f
        heart.color = if (f) 0xFFFF6FB0.toInt() else Color.WHITE
    }

    // What the player says now, twice a second: only what has changed is written.
    fun states() {
        val x = a.exo()
        p.live.visibility = if (x?.isCurrentMediaItemLive == true) View.VISIBLE else View.GONE
        val going = x?.playWhenReady != false
        p.pause.visibility = if (going) View.VISIBLE else View.GONE
        p.play.visibility = if (going) View.GONE else View.VISIBLE
        val quiet = x != null && x.volume == 0f
        p.mute.visibility = if (quiet) View.VISIBLE else View.GONE
        p.sound.visibility = if (quiet) View.GONE else View.VISIBLE
        val time = SimpleDateFormat(if (p.prefs.getBoolean("clock12", false)) "h:mm" else "HH:mm", Locale.US).format(Date())
        if (time != clock.text.toString()) clock.text = time
        val v = x?.videoSize
        val s = Meters.signal(a)
        val l = listOf(if (v == null || v.width == 0) "" else resolutionLabel(v.width, v.height, "name"), codecName(x?.videoFormat?.sampleMimeType),
            audioName(x?.audioFormat?.sampleMimeType, x?.audioFormat?.channelCount ?: 0), "S $s%", "Q ${Meters.quality(a, s)}%").filter { it.isNotEmpty() }
        if (l == said) return
        said = l
        facts.removeAllViews()
        for (w in l) {
            val t: TextView = p.text(w, 12f, Color.WHITE, true)
            t.setPadding(px(9f), px(4f), px(9f), px(4f))
            t.background = p.shape(0x33FFFFFF, 9f)
            facts.addView(t, LinearLayout.LayoutParams(-2, -2).also { it.marginEnd = px(7f) })
        }
    }

    // The channel before, the channel after: a triangle and a line.
    private class Skip(c: android.content.Context, private val before: Boolean) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG).also { it.color = Color.WHITE }
        override fun onDraw(c: Canvas) {
            val s = minOf(width, height) / 24f
            c.save()
            if (before) c.scale(-1f, 1f, width / 2f, height / 2f)
            c.scale(s, s)
            c.drawPath(Path().also { it.moveTo(5f, 4f); it.lineTo(16f, 12f); it.lineTo(5f, 20f); it.close() }, p)
            c.drawRect(17f, 4f, 20f, 20f, p)
            c.restore()
        }
    }
}
