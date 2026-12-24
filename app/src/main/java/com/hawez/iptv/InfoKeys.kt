package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// The channel card "keys" («کارت بە دوگمەکان»), under a thin line of colours. On top: the number, the logo on its tile, the
// name with its category, the language of the sound and a heart for a favourite, the labels of the picture and the sound
// (lit when the channel has them), the weather, the clock, the Hawez name. Under it the next prayer, with a word of the
// programme, beside the network and S and Q; under a line, what the remote's keys do.
// A phone has no remote and less room: there the keys and the Hawez name are left out.
class InfoKeys(a: Activity, private val box: LinearLayout) : InfoParts(a), InfoView {
    private val prefs = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)

    private val num: TextView
    private val up: TextView
    private val down: TextView
    private val logo: ImageView
    private val name: TextView
    private val lang: TextView
    private val mid: LinearLayout
    private val sky = SkyIcon("cloud")
    private var skyBox: LinearLayout? = null
    private var degrees: TextView? = null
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
    private val prayer: TextView
    private val prayerAt: TextView
    private val prayerIn: TextView
    private val nowTitle: TextView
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

    init {
        box.removeAllViews()
        box.orientation = LinearLayout.VERTICAL
        box.layoutDirection = View.LAYOUT_DIRECTION_LTR
        box.background = LayerDrawable(arrayOf(Looks.card(a, 24f), ColorLine(dp, 24f)))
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
        logo.setPadding(px(4f), px(4f), px(4f), px(4f))
        top.addView(logo, LinearLayout.LayoutParams(px(sz(84f, 58f)), px(sz(56f, 40f))).also { it.marginStart = px(sz(14f, 10f)) })

        mid = LinearLayout(a)
        mid.orientation = LinearLayout.VERTICAL
        val nameRow = row()
        name = text(sz(24f, 18f), white, true)
        // A long name moves until all of it was read; the category is written whole beside it (room, below).
        name.also { t -> t.isSingleLine = true; t.ellipsize = TextUtils.TruncateAt.MARQUEE; t.marqueeRepeatLimit = -1; t.isSelected = true }
        nameRow.addView(name)
        group = chip()
        add(nameRow, group, 9f)
        lang = chip()
        lang.setCompoundDrawables(AvIcon("sound").also { it.setBounds(0, 0, px(13f), px(13f)) }, null, null, null)
        lang.compoundDrawablePadding = px(4f)
        add(nameRow, lang, 7f)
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
            if (g == 0 && i == 0) labels.addView(t) else add(labels, t, if (i == 0) 9f else 4f)
        }
        mid.addView(labels, LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = px(6f) })
        top.addView(mid, LinearLayout.LayoutParams(0, wrap, 1f).also { it.marginStart = px(sz(14f, 10f)) })

        val time = LinearLayout(a)
        time.orientation = LinearLayout.VERTICAL
        time.gravity = Gravity.END
        // The weather, on a television.
        if (big) {
            val w = LinearLayout(a)
            w.orientation = LinearLayout.VERTICAL
            w.gravity = Gravity.CENTER_HORIZONTAL
            w.addView(ImageView(a).also { it.setImageDrawable(sky) }, LinearLayout.LayoutParams(px(24f), px(24f)))
            degrees = text(14f, white, true).also { w.addView(it, LinearLayout.LayoutParams(wrap, wrap).also { l -> l.topMargin = px(3f) }) }
            w.visibility = View.GONE
            add(top, w, 10f)
            skyBox = w
        }
        clock = text(sz(26f, 19f), white, true)
        date = text(sz(13f, 11f), pale)
        time.addView(clock)
        time.addView(date, LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = px(3f) })
        add(top, time, 12f)
        // The clock keeps the room it needs on every screen; the name beside it gives way.
        date.text = "چوارشەممە ٢٨/١٢"
        Fonts.fit(date)
        time.layoutParams.width = maxOf(clock.paint.measureText("88:88"), date.paint.measureText(date.text.toString())).toInt() + px(6f)
        date.text = ""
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
        guide.addView(ImageView(a).also { it.setImageDrawable(SkyIcon("moon")) }, LinearLayout.LayoutParams(px(16f), px(16f)))
        prayer = text(sz(14f, 12f), skin.accent)
        add(guide, prayer, 7f)
        prayerAt = text(sz(15f, 12f), white, true)
        add(guide, prayerAt, 8f)
        prayerIn = text(sz(13f, 11f), pale)
        add(guide, prayerIn, 8f)
        nowTitle = text(sz(13f, 11f), pale)
        nowTitle.gravity = Gravity.END
        guide.addView(nowTitle, LinearLayout.LayoutParams(0, wrap, 1f).also { it.marginStart = px(14f) })
        foot.addView(guide, grow())
        val icon = ImageView(a)
        icon.setImageDrawable(netIcon)
        foot.addView(icon, LinearLayout.LayoutParams(px(19f), px(19f)).also { it.marginStart = px(12f) })
        netText = text(sz(13f, 11f), pale)
        add(foot, netText, 5f)
        // S over Q, as under the channel list.
        val two = LinearLayout(a)
        two.orientation = LinearLayout.VERTICAL
        tvS = meterRow(a, two, "S", barS, big)
        tvQ = meterRow(a, two, "Q", barQ, big)
        foot.addView(two, LinearLayout.LayoutParams(px(sz(190f, 130f)), wrap).also { it.marginStart = px(14f) })
        box.addView(foot, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap).also { it.topMargin = px(8f) })

        if (big) keys(white)
        facts("", "", "", "", false, false)
        now = WeakReference(this)
    }

    // The name has what the words beside it leave, and at least its own hundred.
    private fun room() {
        if (mid.width == 0) { mid.post { if (mid.width > 0) room() }; return }
        val any = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        fun w(v: View, gap: Float) = if (v.visibility == View.GONE) 0 else { v.measure(any, any); v.measuredWidth + px(gap) }
        // Set only when it changed: each time it is set, a moving name begins again.
        fun most(t: TextView, m: Int) { if (t.maxWidth != m) t.maxWidth = m }
        val least = px(sz(110f, 80f))
        val beside = w(lang, 7f) + w(heart, 8f)
        most(group, maxOf(least, mid.width - least - px(9f) - beside))
        most(name, maxOf(least, mid.width - w(group, 9f) - beside))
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
        LogoTile.put(logo, c.logo, 12f)
        name.text = c.name
        Fonts.fit(name)
        group.text = c.group
        Fonts.fit(group)
        group.visibility = if (c.group.isEmpty()) View.GONE else View.VISIBLE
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
        // What this channel's picture is, for the word in its row of the list (RowParts.kt).
        Quality.learn(a, (a as? MainActivity)?.onAir, h)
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
        hdr.visibility = if (isHdr) View.VISIBLE else View.GONE
        fps.text = if (frames.isEmpty()) "fps" else frames.replace(" ", "")
        light(fps, frames.isNotEmpty())
        val kind = audio.substringBefore(" ")
        val isDolby = kind.startsWith("Dolby")
        sound.text = if (kind.isEmpty() || isDolby) "AAC" else kind
        light(sound, kind.isNotEmpty() && !isDolby)
        sound.visibility = if (isDolby) View.GONE else View.VISIBLE
        dolby.visibility = if (isDolby) View.VISIBLE else View.GONE
        dolby.text = if (isDolby) kind else "Dolby"
        light(dolby, isDolby)
        light(six, audio.endsWith("5.1"))
        // The language of the sound, when the channel says it.
        val l = if (audio.isEmpty()) "" else languageName((a as? PlayerScreen)?.exo()?.audioFormat?.language)
        if (lang.tag != l) {
            lang.tag = l
            lang.text = l
            Fonts.fit(lang)
            lang.visibility = if (l.isEmpty()) View.GONE else View.VISIBLE
            room()
        }
    }

    // The bitrate of the stream, after the network (bits a second; 0 = unknown).
    override fun rate(bps: Long) {
        this.bps = bps
        network()
    }

    // The S and Q bars, every two seconds; the clock, the network, the guide and the heart go with them.
    override fun meters(s: Int, q: Int) {
        barS.set(s, "#FFD400")
        barQ.set(q, "#2ED47A")
        tvS.text = "$s%"
        tvQ.text = "$q%"
        tick()
    }

    // The green heart, when the channel on air is a favourite.
    fun marks() {
        val c = channel
        heart.visibility = if (c != null && c.url in Lists.favs(a)) View.VISIBLE else View.GONE
        room()
    }

    private fun tick() {
        marks()
        network()
        val now = System.currentTimeMillis()
        clock.text = SkyNow.clock(a, now)
        val cal = Calendar.getInstance()
        date.text = DAYS[cal.get(Calendar.DAY_OF_WEEK) - 1] + " " + kurdishDigits(SimpleDateFormat("d/M", Locale.US).format(Date(now)))
        Fonts.fit(date)
        val (n, at, left) = SkyNow.prayer(a)
        prayer.text = n
        prayerAt.text = at
        prayerIn.text = "$left ماوە"
        val c = channel
        // The programme; without one, said in English as satellite receivers do.
        val guided = prefs.getBoolean("epg_on", true)
        val on = if (c == null || !guided) null else Epg.of(c, now).first
        nowTitle.text = if (on != null) a.getString(R.string.epg_now) + ": " + on.title else if (guided) "No EPG Information" else "EPG Off"
        nowTitle.setTextColor(if (on != null) 0xD9FFFFFF.toInt() else 0x8CFFFFFF.toInt())
        for (t in listOf(prayer, prayerIn, nowTitle)) Fonts.fit(t)
        val w = SkyNow.now(a)
        skyBox?.visibility = if (w == null) View.GONE else View.VISIBLE
        if (w != null) { degrees?.text = "${w.first}°"; sky.kind = w.second }
    }

    private fun network() {
        val kind = netKind(a)
        netIcon.kind = kind
        netText.text = rateText(bps)
    }

    companion object {
        // The card on the screen now, for the keys (barKey, below).
        var now: WeakReference<InfoKeys>? = null
        private val DAYS = listOf("یەکشەممە", "دووشەممە", "سێشەممە", "چوارشەممە", "پێنجشەممە", "هەینی", "شەممە")
    }
}
