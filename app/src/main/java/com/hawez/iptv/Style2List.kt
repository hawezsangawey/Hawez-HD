package com.hawez.iptv

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.util.UnstableApi
import kotlin.math.abs
import kotlin.math.roundToInt

// The channel list of the second kind of style (Style2Bar.kt), over the picture, with its info bar. "rich": each
// channel a capsule down the left, the chosen one bigger with now and next, the bar at the bottom. "band": the
// channels in a black and gold panel, the chosen one stretched across the screen as the gold band (the bar).
// Up/Down a channel, CH+/CH- a page, Left/Right the category. OK plays it: the list leaves, the bar stays a while.
class Style2List(
    private val a: AppCompatActivity,
    private val list: () -> List<Channel>,
    private val playing: () -> Channel?,
    private val play: (Channel) -> Unit,
    private val group: (Int) -> Unit,
    private val groupName: () -> String
) {
    private val dp = a.resources.displayMetrics.density
    private var kind = ""
    private var root: FrameLayout? = null
    private var side: FrameLayout? = null
    private var bar: Style2Bar? = null
    private var barBox: LinearLayout? = null
    private var head: TextView? = null
    private var big: Big? = null
    private val rows = ArrayList<Pair<Int, Row>>()
    private var sel = 0
    private var page = 5
    private var away = false
    private var back: OnBackPressedCallback? = null
    private val band get() = kind == "band"
    private val accent get() = if (band) 0xFFD4AF37.toInt() else 0xFFFFE066.toInt()
    private val tick = object : Runnable {
        override fun run() {
            val r = root ?: return
            val b = bar ?: return
            val sig = Meters.signal(a)
            if (isPlaying(list().getOrNull(sel))) fill(b)
            b.meters(sig, Meters.quality(a, sig))
            r.postDelayed(this, 2000)
        }
    }
    private val leave = Runnable { close() }

    private fun px(v: Float) = (v * dp).toInt()

    private fun text(sp: Float, color: Int, bold: Boolean = false): TextView {
        val t = TextView(a)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(color)
        t.isSingleLine = true
        t.ellipsize = TextUtils.TruncateAt.END
        t.includeFontPadding = false
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        return t
    }

    private fun round(fill: Int, r: Float, stroke: Int? = null, w: Float = 1f) = GradientDrawable().also {
        it.setColor(fill)
        it.cornerRadius = r * dp
        if (stroke != null) it.setStroke(px(w), stroke)
    }

    private fun tag(t: TextView, s: String) {
        t.text = s
        t.visibility = if (s.isEmpty()) View.GONE else View.VISIBLE
        Fonts.fit(t)
    }

    // One channel of the list: number, logo, name, the programme on air over how far it has gone, its picture size.
    private inner class Row : LinearLayout(a) {
        val num = text(14f, accent, true)
        val logo = LogoBox(a)
        val name = text(15f, Color.WHITE, true)
        val prog = text(11f, 0xFFB9C0DA.toInt())
        val done = Fill(0x33FFFFFF, accent)
        val size = text(10f, if (band) 0xFFD4AF37.toInt() else Color.WHITE, true)
        var at = -1

        init {
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            background = if (band) null else round(0xE6151B3C.toInt(), 16f)
            setPadding(px(12f), 0, px(10f), 0)
            num.minWidth = px(30f)
            addView(num)
            addView(logo, LayoutParams(px(34f), px(22f)).also { it.marginStart = px(6f) })
            addView(name, LayoutParams(0, -2, 1f).also { it.marginStart = px(10f) })
            val g = LinearLayout(a)
            g.orientation = VERTICAL
            prog.gravity = Gravity.END
            prog.textDirection = View.TEXT_DIRECTION_RTL
            g.addView(prog, LayoutParams(-1, -2))
            val line = View(a)
            line.background = done
            g.addView(line, LayoutParams(-1, px(3f)).also { it.topMargin = px(3f) })
            addView(g, LayoutParams(px(104f), -2).also { it.marginStart = px(8f) })
            size.background = round(if (band) 0xFF151515.toInt() else 0x33FFFFFF, 5f)
            size.setPadding(px(5f), px(2f), px(5f), px(2f))
            addView(size, LayoutParams(-2, -2).also { it.marginStart = px(8f) })
            isClickable = true
            setOnClickListener { if (at >= 0) { sel = at; enter() } }
        }

        fun set(c: Channel?, i: Int, now: Long, far: Int) {
            at = if (c == null) -1 else i
            visibility = if (c == null) View.INVISIBLE else View.VISIBLE
            if (c == null) return
            alpha = (1f - 0.13f * (far - 1)).coerceAtLeast(0.45f)
            num.text = (i + 1).toString()
            logo.set(c, dp * 0.6f, 9 * dp)
            name.text = c.name
            val on = if (guideOn()) Epg.of(c, now).first else null
            prog.text = on?.title ?: ""
            done.set(Style2.done(on, now))
            tag(size, Style2.quality(c))
            for (t in listOf(name, prog)) Fonts.fit(t)
        }
    }

    // The chosen channel of "rich": a bigger capsule with now and next.
    private inner class Big : LinearLayout(a) {
        val num = text(19f, 0xFF14100A.toInt(), true)
        val logo = LogoBox(a)
        val name = text(19f, Color.WHITE, true)
        val size = text(10.5f, 0xFF14100A.toInt(), true)
        val epg = text(10.5f, 0xFF14100A.toInt(), true)
        val heart = text(15f, 0xFFFF4F9A.toInt(), true)
        val now = text(12.5f, Color.WHITE, true)
        val next = text(12f, 0xFFDCD6F5.toInt())
        val done = Fill(0x40FFFFFF, 0xFFFFE066.toInt())

        init {
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(0xFA9B3FB5.toInt(), 0xFA3A3FB0.toInt())).also {
                it.cornerRadius = 30 * dp
                it.setStroke(px(1.5f), 0x66FFFFFF)
            }
            setPadding(px(10f), px(6f), px(16f), px(6f))
            num.gravity = Gravity.CENTER
            num.background = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(0xFFFFE066.toInt()) }
            addView(num, LayoutParams(px(42f), px(42f)))
            addView(logo, LayoutParams(px(50f), px(34f)).also { it.marginStart = px(10f) })
            val col = LinearLayout(a)
            col.orientation = VERTICAL
            val top = LinearLayout(a)
            top.gravity = Gravity.CENTER_VERTICAL
            top.addView(name, LayoutParams(-2, -2))
            name.maxWidth = px(150f)
            for ((t, c) in listOf(Pair(size, 0xFFFFE066.toInt()), Pair(epg, 0xFF2EE6A0.toInt()))) {
                t.background = round(c, 5f)
                t.setPadding(px(5f), px(1f), px(5f), px(1f))
                top.addView(t, LayoutParams(-2, -2).also { it.marginStart = px(6f) })
            }
            heart.text = "♥︎"
            top.addView(heart, LayoutParams(-2, -2).also { it.marginStart = px(6f) })
            col.addView(top)
            val mid = LinearLayout(a)
            mid.layoutDirection = View.LAYOUT_DIRECTION_RTL
            mid.addView(now, LayoutParams(0, -2, 1f))
            next.gravity = Gravity.END
            mid.addView(next, LayoutParams(0, -2, 1f).also { it.marginStart = px(10f) })
            col.addView(mid, LayoutParams(-1, -2).also { it.topMargin = px(5f) })
            val line = View(a)
            line.background = done
            col.addView(line, LayoutParams(-1, px(4f)).also { it.topMargin = px(5f) })
            addView(col, LayoutParams(0, -2, 1f).also { it.marginStart = px(12f) })
        }

        fun set(c: Channel, i: Int, t: Long) {
            num.text = (i + 1).toString()
            logo.set(c, dp * 0.8f, 11 * dp)
            name.text = c.name
            tag(size, Style2.quality(c))
            val (on, after) = if (guideOn()) Epg.of(c, t) else Pair(null, null)
            tag(epg, if (on != null || after != null) "EPG" else "")
            heart.visibility = if (c.url in Lists.favs(a)) View.VISIBLE else View.GONE
            now.text = if (on == null) "" else "ئێستا: " + on.title
            next.text = if (after == null) "" else "دواتر: " + after.title
            done.set(Style2.done(on, t))
            for (v in listOf(name, now, next)) Fonts.fit(v)
        }
    }

    private fun guideOn() = a.getSharedPreferences("kurdtv", 0).getBoolean("epg_on", true)

    private fun isPlaying(c: Channel?) = c != null && c.url == playing()?.url

    val isOpen get() = root != null

    // Opens the list on the channel playing; false when Settings has the usual style, or there is no channel yet.
    fun open(): Boolean {
        val k = Style2.of(a)
        if (k.isEmpty() || list().isEmpty()) return false
        if (root != null && k != kind) close()
        kind = k
        sel = placeIn(list(), playing()).coerceAtLeast(0)
        if (root == null) build() else come()
        render()
        hideZap()
        return true
    }

    fun close() {
        val r = root ?: return
        r.removeCallbacks(tick)
        r.removeCallbacks(leave)
        (r.parent as? ViewGroup)?.removeView(r)
        root = null
        side = null
        bar = null
        big = null
        rows.clear()
        away = false
        back?.isEnabled = false
    }

    private fun build() {
        val content = a.findViewById<FrameLayout>(android.R.id.content)
        val h = content.height.takeIf { it > 0 } ?: screenOf(a).second
        val r = FrameLayout(a)
        r.layoutDirection = View.LAYOUT_DIRECTION_LTR
        r.isClickable = true
        r.setOnClickListener { close() }
        // The list in its own layer, which leaves when a channel is chosen.
        val s = FrameLayout(a)
        r.addView(s, FrameLayout.LayoutParams(-1, -1))
        val box = LinearLayout(a)
        val b = Style2Bar(a, box, kind)
        box.isClickable = true
        box.setOnClickListener { close() }
        val w0 = content.width.takeIf { it > 0 } ?: screenOf(a).first
        // The bar measured first, so the rows fit around it.
        box.measure(View.MeasureSpec.makeMeasureSpec(w0 - px(if (band) 20f else 32f), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        val barH = box.measuredHeight.takeIf { it > 0 } ?: px(if (band) 146f else 160f)
        val barTop = if (band) (h - barH) / 2 - px(10f) else h - barH - px(14f)
        r.addView(box, FrameLayout.LayoutParams(-1, barH).also {
            it.leftMargin = px(if (band) 10f else 16f)
            it.rightMargin = px(if (band) 10f else 16f)
            it.topMargin = barTop
        })
        val w = px(340f)
        val top = px(if (band) 18f else 12f)
        if (band) {
            val panel = View(a)
            panel.background = round(0xF20B0A08.toInt(), 22f, 0x99D4AF37.toInt(), 1.5f)
            s.addView(panel, FrameLayout.LayoutParams(w, h - px(32f)).also { it.leftMargin = px(24f); it.topMargin = px(16f) })
        }
        val hd = text(15f, Color.WHITE, true)
        s.addView(hd, FrameLayout.LayoutParams(w - px(24f), -2).also { it.leftMargin = px(36f); it.topMargin = top + px(4f) })
        head = hd
        val rowH = px(if (band) 30f else 32f)
        val step = rowH + px(if (band) 2f else 6f)
        val first = top + px(32f)
        val x = px(if (band) 30f else 20f)
        val rw = if (band) w - px(12f) else w
        if (band) {
            // Rows above the band and below it, in the panel; the colour keys at its foot.
            var y = barTop - px(4f) - step
            var k = -1
            while (y >= first) { add(s, k--, x, y, rw, rowH); y -= step }
            y = barTop + barH + px(4f)
            k = 1
            while (y + rowH <= h - px(56f)) { add(s, k++, x, y, rw, rowH); y += step }
            s.addView(keys(), FrameLayout.LayoutParams(w - px(24f), -2).also { it.leftMargin = px(36f); it.topMargin = h - px(46f) })
        } else {
            // Four rows above the chosen capsule (fewer on a short screen), and the rest down to the bar.
            val bigH = px(64f)
            val above = minOf(4, maxOf(1, (barTop - first - bigH - px(10f)) / step / 2 + 1))
            val bigTop = first + above * step
            for (k in 1..above) add(s, -k, x, bigTop - k * step, rw, rowH)
            val bg = Big()
            bg.isClickable = true
            bg.setOnClickListener { enter() }
            s.addView(bg, FrameLayout.LayoutParams(w + px(60f), bigH).also { it.leftMargin = x; it.topMargin = bigTop })
            big = bg
            var y = bigTop + bigH + px(6f)
            var k = 1
            while (y + rowH <= barTop - px(8f)) { add(s, k++, x, y, rw, rowH); y += step }
        }
        page = maxOf(1, rows.size)
        content.addView(r, FrameLayout.LayoutParams(-1, -1))
        Fonts.watch(r)
        root = r
        side = s
        bar = b
        barBox = box
        if (back == null) back = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = close()
        }.also { a.onBackPressedDispatcher.addCallback(a, it) }
        back?.isEnabled = true
        s.alpha = 0f
        s.translationX = -px(40f).toFloat()
        s.animate().alpha(1f).translationX(0f).setDuration(260).start()
        r.postDelayed(tick, 2000)
    }

    private fun add(s: FrameLayout, off: Int, x: Int, y: Int, w: Int, h: Int) {
        val row = Row()
        s.addView(row, FrameLayout.LayoutParams(w, h).also { it.leftMargin = x; it.topMargin = y })
        rows.add(Pair(off, row))
    }

    // The four colour keys, at the foot of the gold panel.
    private fun keys(): LinearLayout {
        val r = LinearLayout(a)
        r.gravity = Gravity.CENTER_VERTICAL
        r.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val yellow = if (Features.on(a, Features.MULTI)) "Multi-View" else "دەنگ و زمان"
        for ((i, k) in listOf(0xFFE5484D, 0xFF2EB872, 0xFFF5C518, 0xFF2F7BF5).withIndex()) {
            val dot = View(a)
            dot.background = round(k.toInt(), 4f)
            r.addView(dot, LinearLayout.LayoutParams(px(16f), px(10f)).also { if (i > 0) it.marginStart = px(10f) })
            val t = text(11f, 0xFFF5EBD0.toInt(), true)
            t.text = listOf("پۆلەکان", "♥︎ دڵخواز", yellow, "ڕێکخستن")[i]
            r.addView(t, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(4f) })
        }
        return r
    }

    // The channels around the chosen one. A list longer than the rows goes round; a shorter one has gaps.
    private fun render() {
        val l = list()
        val b = bar ?: return
        if (l.isEmpty()) return close()
        sel = Math.floorMod(sel, l.size)
        val now = System.currentTimeMillis()
        val round = l.size > rows.size + 1
        for ((off, row) in rows) {
            val i = sel + off
            val j = if (round) Math.floorMod(i, l.size) else i
            row.set(l.getOrNull(j), j, now, abs(off))
        }
        val c = l[sel]
        big?.set(c, sel, now)
        head?.let {
            it.text = "◀  ${groupName()}  ▶     کەناڵ ${sel + 1}/${l.size}"
            it.setTextColor(accent)
            Fonts.fit(it)
        }
        b.channel(c, sel)
        if (isPlaying(c)) fill(b)
        val sig = Meters.signal(a)
        b.meters(sig, Meters.quality(a, sig))
    }

    @OptIn(UnstableApi::class)
    private fun fill(b: Style2Bar) {
        val p = (a as? PlayerScreen)?.exo() ?: return
        val v = p.videoFormat
        val au = p.audioFormat
        b.facts(if (v != null && v.height > 0) "${v.height}p" else "", codecName(v?.sampleMimeType),
            if (v != null && v.frameRate > 0) "${v.frameRate.roundToInt()}fps" else "",
            audioName(au?.sampleMimeType, au?.channelCount ?: 0), false, p.isCurrentMediaItemLive)
        b.rate(maxOf(v?.bitrate ?: 0, 0).toLong())
    }

    // The channel card of the screen stays hidden while this is up: the bar here shows the same.
    private fun hideZap() {
        a.findViewById<View>(R.id.infoBar)?.let { it.animate().cancel(); it.visibility = View.GONE }
    }

    // A channel chosen: it plays, the list slides away to the left, and the bar stays a while alone.
    private fun enter() {
        val c = list().getOrNull(sel) ?: return
        if (isPlaying(c)) { close(); return }
        play(c)
        hideZap()
        render()
        val s = side ?: return
        away = true
        s.animate().cancel()
        s.animate().translationX(-px(420f).toFloat()).alpha(0f).setDuration(380).start()
        root?.removeCallbacks(leave)
        root?.postDelayed(leave, SettingsScreen.infoMs(a))
    }

    // The list back, after it left.
    private fun come() {
        val s = side ?: return
        root?.removeCallbacks(leave)
        if (!away) return
        away = false
        s.animate().cancel()
        s.animate().translationX(0f).alpha(1f).setDuration(300).start()
    }

    // A key of the remote while the list is up; false for the keys it leaves to the screen.
    fun key(e: KeyEvent): Boolean {
        if (root == null) return false
        val nav = e.keyCode in listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT)
        if (away && nav) { come(); return true }
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> { sel--; render() }
            KeyEvent.KEYCODE_DPAD_DOWN -> { sel++; render() }
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> { come(); sel -= page; render() }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> { come(); sel += page; render() }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                group(if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
                sel = placeIn(list(), playing()).coerceAtLeast(0)
                render()
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER ->
                if (e.repeatCount == 0) { if (away) close() else enter() }
            // Green: the channel playing a favourite or not. Yellow: Multi-View, or the sound and subtitles.
            KeyEvent.KEYCODE_PROG_GREEN -> {
                val i = placeIn(list(), playing())
                if (i >= 0) (a as? MainActivity)?.fav(i)
                render()
            }
            KeyEvent.KEYCODE_PROG_YELLOW -> {
                val p = a as? PlayerScreen ?: return false
                close()
                if (Features.on(a, Features.MULTI)) MultiView.show(p, list()) { play(it) } else TrackMenu.show(a, p.exo())
            }
            // A number goes straight to its channel.
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_LAST_CHANNEL -> { close(); return false }
            KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_PROG_BLUE, KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK,
            KeyEvent.KEYCODE_CAPTIONS -> return false
        }
        return true
    }
}
