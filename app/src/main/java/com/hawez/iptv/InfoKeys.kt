package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// The channel card "keys" (Settings → the info bar → «کارت بە دوگمەکان»). On top, from the left: the number
// (with the channels above and below it), the logo, the name with LIVE and a green heart for a favourite, and
// every label of the picture and the sound, always there: pale, and lit when the channel has it; then the clock
// and the Hawez name. Under it the guide (now, how long is left, next) beside the network and the S and Q bars.
// Under a line, what the remote's keys do while a channel fills the screen: the four colours (green makes the
// channel a favourite, yellow opens Multi-View), 0 back to the channel before, named, then OK, ◀ ▶, MENU and ⏸.
// A phone has no remote and less room: there the keys and the Hawez name are left out.
class InfoKeys(private val a: Activity, private val box: LinearLayout) : InfoView {
    private val dp = a.resources.displayMetrics.density
    private val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val prefs = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private val skin = Looks.now(a)

    private val num: TextView
    private val up: TextView
    private val down: TextView
    private val logo: ImageView
    private val name: TextView
    private val live: TextView
    private val heart: TextView
    private val res: List<TextView>
    private val h264: TextView
    private val h265: TextView
    private val codec: TextView
    private val hdr: TextView
    private val fps: TextView
    private val sound: TextView
    private val dolby: TextView
    private val six: TextView
    private val clock: TextView
    private val date: TextView
    private val guide: LinearLayout
    private val nowTitle: TextView
    private val nowDone = Progress()
    private val nowLeft: TextView
    private val next: TextView
    private val group: TextView
    private val netIcon = NetIcon()
    private val netText: TextView
    private val barS = Segments(dp)
    private val barQ = Segments(dp)
    private val tvS: TextView
    private val tvQ: TextView
    private var yellow: TextView? = null
    private var recall: LinearLayout? = null
    private var recallName: TextView? = null
    private var shift: View? = null
    private var channel: Channel? = null
    private var bps = 0L

    private fun px(v: Float) = (v * dp).toInt()
    private fun sz(tv: Float, phone: Float) = if (big) tv else phone

    private fun text(sp: Float, color: Int, bold: Boolean = false, s: String = ""): TextView {
        val t = TextView(a)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(color)
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        t.includeFontPadding = false
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(t)
        return t
    }

    private fun round(fill: Int, r: Float, stroke: Int? = null) = GradientDrawable().also {
        it.setColor(fill)
        it.cornerRadius = r * dp
        if (stroke != null) it.setStroke(px(1f), stroke)
    }

    private fun row(): LinearLayout {
        val r = LinearLayout(a)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        return r
    }

    private fun at(start: Float) = LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = px(start) }
    private fun add(r: LinearLayout, v: View, start: Float) = r.addView(v, at(start))
    private fun grow() = LinearLayout.LayoutParams(0, wrap, 1f)

    // A label of the picture or the sound: lit (the channel has it) or pale.
    private fun label(s: String): TextView {
        val t = text(sz(11f, 9f), Color.WHITE, true, s)
        t.setPadding(px(5f), px(2f), px(5f), px(2f))
        light(t, false)
        return t
    }

    private fun light(t: TextView, on: Boolean, gold: Boolean = false) {
        t.background = if (on) round(if (gold) skin.accent else 0xEBFFFFFF.toInt(), 6f)
        else round(Color.TRANSPARENT, 6f, 0x38FFFFFF)
        t.setTextColor(if (on) skin.ink else 0x61FFFFFF)
    }

    init {
        box.removeAllViews()
        box.orientation = LinearLayout.VERTICAL
        box.layoutDirection = View.LAYOUT_DIRECTION_LTR
        box.background = Looks.card(a, 24f)
        box.setPadding(px(sz(22f, 14f)), px(sz(12f, 9f)), px(sz(22f, 14f)), px(sz(10f, 9f)))
        val white = Color.WHITE
        val pale = 0xD9FFFFFF.toInt()

        // The top row: number, logo, name and labels, clock, the Hawez name.
        val top = row()
        val numBox = LinearLayout(a)
        numBox.orientation = LinearLayout.VERTICAL
        numBox.gravity = Gravity.CENTER_HORIZONTAL
        num = text(sz(24f, 18f), skin.ink, true)
        num.background = round(skin.accent, 12f)
        num.setPadding(px(10f), px(2f), px(10f), px(2f))
        numBox.addView(num)
        val near = row()
        up = text(sz(10f, 9f), 0xBFFFFFFF.toInt(), true)
        down = text(sz(10f, 9f), 0xBFFFFFFF.toInt(), true)
        near.addView(up)
        add(near, down, 6f)
        numBox.addView(near, LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = px(3f) })
        top.addView(numBox)
        logo = ImageView(a)
        logo.scaleType = ImageView.ScaleType.FIT_CENTER
        logo.background = round(0x26FFFFFF, 10f, 0x66FFFFFF)
        logo.setPadding(px(4f), px(4f), px(4f), px(4f))
        top.addView(logo, LinearLayout.LayoutParams(px(sz(80f, 58f)), px(sz(54f, 40f))).also { it.marginStart = px(sz(14f, 10f)) })

        val mid = LinearLayout(a)
        mid.orientation = LinearLayout.VERTICAL
        val nameRow = row()
        name = text(sz(24f, 18f), white, true)
        name.maxWidth = px(sz(400f, 220f))
        nameRow.addView(name)
        live = text(sz(11f, 9f), white, true, "LIVE")
        live.background = round(0xFFE11D48.toInt(), 5f)
        live.setPadding(px(6f), px(2f), px(6f), px(2f))
        add(nameRow, live, 10f)
        heart = text(sz(18f, 15f), 0xFF2EE59D.toInt(), true, "♥︎")
        add(nameRow, heart, 8f)
        mid.addView(nameRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap))
        // The labels in five groups: size, coding, HDR, frames, sound.
        val labels = row()
        res = listOf("SD", "HD", "FHD", "4K").map { label(it) }
        h264 = label("H.264")
        h265 = label("H.265")
        codec = label("")
        hdr = label("HDR")
        fps = label("fps")
        sound = label("AAC")
        dolby = label("Dolby")
        six = label("5.1")
        val groups = listOf(res, listOf(h264, h265, codec), listOf(hdr), listOf(fps), listOf(sound, dolby, six))
        for ((g, list) in groups.withIndex()) for ((i, t) in list.withIndex()) {
            if (g == 0 && i == 0) labels.addView(t) else add(labels, t, if (i == 0) 10f else 4f)
        }
        mid.addView(labels, LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = px(6f) })
        top.addView(mid, LinearLayout.LayoutParams(0, wrap, 1f).also { it.marginStart = px(sz(14f, 10f)) })

        val time = LinearLayout(a)
        time.orientation = LinearLayout.VERTICAL
        time.gravity = Gravity.END
        clock = text(sz(26f, 19f), white, true)
        date = text(sz(13f, 11f), pale)
        time.addView(clock)
        time.addView(date, LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = px(3f) })
        add(top, time, 12f)
        if (big) {
            val sep = View(a)
            sep.setBackgroundColor(0x59FFFFFF)
            top.addView(sep, LinearLayout.LayoutParams(px(1f), px(46f)).also { it.marginStart = px(14f) })
            val brand = LinearLayout(a)
            brand.orientation = LinearLayout.VERTICAL
            brand.gravity = Gravity.CENTER_HORIZONTAL
            val mark = ImageView(a)
            mark.setImageResource(R.drawable.logo_h)
            brand.addView(mark, LinearLayout.LayoutParams(px(28f), px(26f)))
            val word = text(17f, skin.accent, true, brandName)
            val fontId = a.resources.getIdentifier("my_font", "font", a.packageName)
            val own = if (fontId == 0) null else try { androidx.core.content.res.ResourcesCompat.getFont(a, fontId) } catch (_: Exception) { null }
            if (own != null) word.setTypeface(own, Typeface.BOLD)
            brand.addView(word, LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = px(3f) })
            add(top, brand, 14f)
        }
        box.addView(top)

        // The guide on the left, read from the right as Kurdish is; the network and S and Q on the right.
        val foot = row()
        guide = row()
        guide.layoutDirection = View.LAYOUT_DIRECTION_RTL
        guide.background = round(0x2E000000, 10f)
        guide.setPadding(px(10f), px(4f), px(10f), px(4f))
        guide.addView(text(sz(13f, 11f), skin.accent, true, a.getString(R.string.epg_now)))
        nowTitle = text(sz(14f, 12f), white, true)
        nowTitle.maxWidth = px(sz(170f, 110f))
        add(guide, nowTitle, 8f)
        val bar = View(a)
        bar.background = nowDone
        guide.addView(bar, LinearLayout.LayoutParams(px(sz(60f, 40f)), px(5f)).also { it.marginStart = px(8f) })
        nowLeft = text(sz(13f, 11f), skin.accent)
        add(guide, nowLeft, 8f)
        next = text(sz(13f, 11f), pale)
        guide.addView(next, LinearLayout.LayoutParams(0, wrap, 1f).also { it.marginStart = px(8f) })
        foot.addView(guide, grow())
        group = text(sz(13f, 11f), pale)
        group.maxWidth = px(sz(110f, 80f))
        add(foot, group, 12f)
        val icon = ImageView(a)
        icon.setImageDrawable(netIcon)
        foot.addView(icon, LinearLayout.LayoutParams(px(16f), px(16f)).also { it.marginStart = px(12f) })
        netText = text(sz(13f, 11f), pale)
        add(foot, netText, 5f)
        tvS = meter(foot, "S", barS)
        tvQ = meter(foot, "Q", barQ)
        box.addView(foot, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap).also { it.topMargin = px(8f) })

        if (big) keys(white)
        facts("", "", "", "", false, false)
        now = WeakReference(this)
    }

    // "S", ten small squares, and the number after them.
    private fun meter(r: LinearLayout, s: String, bar: Segments): TextView {
        add(r, text(13f, Color.WHITE, true, s), 14f)
        val v = View(a)
        v.background = bar
        r.addView(v, LinearLayout.LayoutParams(px(56f), px(7f)).also { it.marginStart = px(6f) })
        val t = text(13f, Color.WHITE)
        add(r, t, 6f)
        return t
    }

    // A key of the remote as it looks: framed, with its name on it.
    private fun cap(s: String, color: Int = Color.WHITE): TextView {
        val t = text(11f, color, true, s)
        t.gravity = Gravity.CENTER
        t.minWidth = px(22f)
        t.background = round(0x1FFFFFFF, 5f, color and 0x00FFFFFF or (0x99 shl 24))
        t.setPadding(px(5f), px(2f), px(5f), px(2f))
        return t
    }

    private fun hint(r: LinearLayout, key: TextView, what: String, start: Float): LinearLayout {
        val h = row()
        h.addView(key)
        add(h, text(13f, 0xE0FFFFFF.toInt(), false, what), 6f)
        add(r, h, start)
        return h
    }

    // The row of the keys, on a television only.
    private fun keys(white: Int) {
        val line = View(a)
        line.setBackgroundColor(0x40FFFFFF)
        box.addView(line, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(1f)).also { it.topMargin = px(8f) })
        val r = row()
        for ((i, k) in listOf(0xFFE5484D, 0xFF2EB872, 0xFFF5C518, 0xFF2F7BF5).withIndex()) {
            val one = row()
            val dot = View(a)
            dot.background = round(k.toInt(), 4f)
            one.addView(dot, LinearLayout.LayoutParams(px(22f), px(14f)))
            if (i == 1) add(one, text(14f, white, true, "♥︎"), 6f)
            val t = text(14f, white, true, listOf("پۆلەکان", "دڵخواز", "", "ڕێکخستن")[i])
            if (i == 2) yellow = t
            add(one, t, 6f)
            if (i == 0) r.addView(one) else add(r, one, 14f)
        }
        // The gap before 0, 0 high (a bare view took the whole screen).
        r.addView(View(a), LinearLayout.LayoutParams(0, 0, 1f))
        // 0: back to the channel before, by its number and name.
        val back = row()
        back.background = round(0x24FFE066, 9f, 0x8CFFE066.toInt())
        back.setPadding(px(5f), px(2f), px(9f), px(2f))
        back.addView(cap("0", 0xFFFFE066.toInt()))
        add(back, text(14f, 0xFFFFE066.toInt(), true, "↺"), 5f)
        val nm = text(13f, white, true)
        nm.maxWidth = px(140f)
        add(back, nm, 5f)
        r.addView(back)
        recall = back
        recallName = nm
        hint(r, cap("OK"), "لیست", 12f)
        hint(r, cap("◀︎ ▶︎"), "دەنگ", 12f)
        hint(r, cap("MENU"), "زمان", 12f)
        shift = hint(r, cap("❚❚"), "ڕاگرتن", 12f)
        box.addView(r, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap).also { it.topMargin = px(7f) })
    }

    // A new channel: its number and the ones beside it, logo, name, category, and the channel before it.
    override fun channel(c: Channel, index: Int) {
        channel = c
        num.text = String.format(Locale.US, "%02d", index + 1)
        val list = (a as? MainActivity)?.shown ?: emptyList()
        val n = list.size
        val i = placeIn(list, c)
        up.visibility = if (n > 1 && i >= 0) View.VISIBLE else View.GONE
        down.visibility = up.visibility
        if (n > 1 && i >= 0) {
            up.text = String.format(Locale.US, "▲%02d", (i + 1) % n + 1)
            down.text = String.format(Locale.US, "▼%02d", (i - 1 + n) % n + 1)
        }
        if (c.logo.isEmpty()) logo.setImageDrawable(null) else logo.load(c.logo)
        name.text = c.name
        Fonts.fit(name)
        group.text = c.group
        Fonts.fit(group)
        val before = (a as? MainActivity)?.prev
        recall?.visibility = if (before == null || before.url == c.url) View.GONE else View.VISIBLE
        if (before != null) {
            val k = placeIn(list, before)
            recallName?.text = (if (k >= 0) String.format(Locale.US, "%02d ", k + 1) else "") + before.name
            recallName?.let { Fonts.fit(it) }
        }
        shift?.visibility = if (Features.on(a, Features.SHIFT)) View.VISIBLE else View.GONE
        yellow?.let {
            it.text = if (Features.on(a, Features.MULTI)) "Multi-View" else "دەنگ و زمان"
            Fonts.fit(it)
        }
        facts("", "", "", "", false, false)
        rate(0)
        tick()
    }

    // What the player says of the picture and the sound: the labels it names are lit, the others pale.
    override fun facts(size: String, coding: String, frames: String, audio: String, isHdr: Boolean, isLive: Boolean) {
        val h = Regex("(\\d{3,4})p").find(size)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val tier = when { h == 0 -> -1; h >= 2000 -> 3; h >= 1000 -> 2; h >= 700 -> 1; else -> 0 }
        for ((i, t) in res.withIndex()) {
            t.text = listOf("SD", "HD", "FHD", "4K")[i] + if (i == tier) " ${h}p" else ""
            light(t, i == tier, true)
        }
        light(h264, coding == "H.264")
        light(h265, coding == "HEVC")
        codec.text = coding
        codec.visibility = if (coding.isEmpty() || coding == "H.264" || coding == "HEVC") View.GONE else View.VISIBLE
        light(codec, true)
        light(hdr, isHdr)
        fps.text = if (frames.isEmpty()) "fps" else frames.replace(" ", "")
        light(fps, frames.isNotEmpty())
        val kind = audio.substringBefore(" ")
        val isDolby = kind.startsWith("Dolby")
        sound.text = if (kind.isEmpty() || isDolby) "AAC" else kind
        light(sound, kind.isNotEmpty() && !isDolby)
        dolby.text = if (isDolby) kind else "Dolby"
        light(dolby, isDolby)
        light(six, audio.endsWith("5.1"))
        live.visibility = if (isLive) View.VISIBLE else View.GONE
    }

    // The bitrate of the stream, after the network (bits a second; 0 = unknown).
    override fun rate(bps: Long) {
        this.bps = bps
        network()
    }

    // The S and Q bars, every two seconds; the clock, the network, the guide and the heart go with them.
    override fun meters(s: Int, q: Int) {
        barS.set(s, "#FFD400")
        barQ.set(q, "#2EE59D")
        tvS.text = "$s%"
        tvQ.text = "$q%"
        tick()
    }

    // The green heart, when the channel on air is a favourite.
    fun marks() {
        val c = channel
        heart.visibility = if (c != null && c.url in Lists.favs(a)) View.VISIBLE else View.GONE
    }

    private fun tick() {
        marks()
        network()
        val now = System.currentTimeMillis()
        val hm = SimpleDateFormat(if (prefs.getBoolean("clock12", false)) "h:mm" else "HH:mm", Locale.US)
        clock.text = hm.format(Date(now))
        val cal = Calendar.getInstance()
        date.text = DAYS[cal.get(Calendar.DAY_OF_WEEK) - 1] + " " + kurdishDigits(SimpleDateFormat("d/M", Locale.US).format(Date(now)))
        Fonts.fit(date)
        val c = channel
        val (on, after) = if (c == null || !prefs.getBoolean("epg_on", true)) Pair(null, null) else Epg.of(c, now)
        guide.visibility = if (on == null && after == null) View.INVISIBLE else View.VISIBLE
        nowTitle.text = on?.title ?: "—"
        nowDone.set(if (on == null) 0 else ((now - on.start) * 100 / (on.stop - on.start)).toInt())
        nowLeft.text = if (on == null) "" else a.getString(R.string.epg_left, kurdishDigits(((on.stop - now + 59_999) / 60_000).toString()))
        next.text = if (after == null) "" else a.getString(R.string.epg_next) + " " + hm.format(Date(after.start)) + " · " + after.title
        for (t in listOf(nowTitle, nowLeft, next)) Fonts.fit(t)
    }

    private fun network() {
        val kind = netKind(a)
        netIcon.kind = kind
        val r = rateText(bps)
        netText.text = netWords(a, kind, false) + if (r.isEmpty()) "" else " · $r"
    }

    companion object {
        // The card on the screen now, for the keys (barKey, below).
        var now: WeakReference<InfoKeys>? = null
        private val DAYS = listOf("یەکشەممە", "دووشەممە", "سێشەممە", "چوارشەممە", "پێنجشەممە", "هەینی", "شەممە")
    }
}

// The keys this card (and InfoGold) names, while a channel fills the screen with it: green makes the channel a favourite or
// not, yellow opens Multi-View (or the sound and the subtitles, when Multi-View is off in Settings → Features).
// With any other card, in the list, and for every other key, the keys do as before (MainActivity).
fun MainActivity.barKey(e: KeyEvent): Boolean {
    val k = e.keyCode
    if (k != KeyEvent.KEYCODE_PROG_GREEN && k != KeyEvent.KEYCODE_PROG_YELLOW) return false
    if (Looks.barOf(this) !in listOf("keys", "gold")) return false
    if (findViewById<View?>(R.id.panel)?.visibility == View.VISIBLE) return false
    val c = onAir() ?: return false
    if (k == KeyEvent.KEYCODE_PROG_GREEN) {
        val i = placeIn(shown, c)
        if (i < 0) return false
        fav(i)
        InfoKeys.now?.get()?.marks()
        InfoGold.now?.get()?.marks()
    } else if (Features.on(this, Features.MULTI)) MultiView.show(this, shown) { playChannel(it) }
    else TrackMenu.show(this, exo())
    return true
}
