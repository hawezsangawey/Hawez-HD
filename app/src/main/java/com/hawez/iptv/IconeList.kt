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
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.util.UnstableApi
import coil.load
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.math.roundToInt

// The weather where the device is, from our server (/weather), at most once every half hour: "☁ 20°C", or "".
object Weather {
    @Volatile
    private var text = ""
    private var at = 0L

    fun now(c: Context): String {
        val t = System.currentTimeMillis()
        if (at != 0L && t - at < 30 * 60_000) return text
        at = t
        val api = c.getString(R.string.api_url).trimEnd('/')
        Thread {
            try {
                val k = URL("$api/weather").openConnection() as HttpURLConnection
                k.connectTimeout = 8000
                k.readTimeout = 8000
                val o = JSONObject(k.inputStream.bufferedReader().use { it.readText() })
                k.disconnect()
                text = if (o.has("t")) (o.optString("sky") + " " + Math.round(o.getDouble("t")) + "°C").trim() else ""
            } catch (_: Exception) {
                // Asked again in five minutes.
                at = t - 25 * 60_000
            }
        }.start()
        return text
    }
}

// The colours of a channel's box when it has no logo, picked by its name.
private val BOXES = arrayOf("#963C96", "#1C3E96", "#0E64A0", "#1E8C3A", "#B0331D", "#8A6A1D", "#534AB7", "#C8102E")

// A channel's logo in its box, or the first word of its name when it has none.
internal class LogoBox(a: Activity) : FrameLayout(a) {
    private val img = ImageView(a)
    private val word = TextView(a)
    private val back = GradientDrawable()

    init {
        img.scaleType = ImageView.ScaleType.FIT_CENTER
        addView(img, LayoutParams(-1, -1))
        word.gravity = Gravity.CENTER
        word.setTextColor(Color.WHITE)
        word.typeface = Typeface.DEFAULT_BOLD
        word.maxLines = 2
        addView(word, LayoutParams(-1, -1))
        background = back
    }

    fun set(c: Channel, s: Float, font: Float) {
        back.cornerRadius = 4 * s
        back.setStroke(maxOf(1, s.toInt()), Color.parseColor("#40FFFFFF"))
        val p = Math.max(2, (3 * s).toInt())
        img.setPadding(p, p, p, p)
        if (c.logo.isNotEmpty()) {
            back.orientation = GradientDrawable.Orientation.TOP_BOTTOM
            back.colors = intArrayOf(Color.parseColor("#2A3550"), Color.parseColor("#0B1430"))
            word.visibility = View.GONE
            img.visibility = View.VISIBLE
            img.load(c.logo)
        } else {
            back.orientation = GradientDrawable.Orientation.TOP_BOTTOM
            back.colors = intArrayOf(Color.parseColor(BOXES[Math.abs(c.name.hashCode()) % BOXES.size]), Color.parseColor("#0B1430"))
            img.setImageDrawable(null)
            img.visibility = View.GONE
            word.visibility = View.VISIBLE
            word.text = c.name.trim().split(" ").firstOrNull { it.isNotEmpty() }?.take(7)?.uppercase(Locale.ROOT) ?: ""
            word.setTextSize(TypedValue.COMPLEX_UNIT_PX, font)
            Fonts.fit(word)
        }
    }
}

// The iCone channel list, chosen in Settings → Look ("list_style" = icone): as on the iCone Iron Pro receiver, a
// column of channels down the left over the picture, each with its logo, number, name and the programme on now, and
// the chosen one fixed in its place near the bottom, as the cell of the iCone bar (Icone.kt). The channels move past
// it: Up and Down one at a time, CH+ and CH- a page; Left and Right change the category; OK plays the channel, and OK
// again on the one playing, or Back, closes the list. The colour keys do what they do on the usual list.
// "list" is the open category; "playing", "play" and "group" come from the screen (MainActivity.kt).
class IconeList(
    private val a: AppCompatActivity,
    private val list: () -> List<Channel>,
    private val playing: () -> Channel?,
    private val play: (Channel) -> Unit,
    private val group: (Int) -> Unit,
    private val groupName: () -> String
) {
    private var root: FrameLayout? = null
    private var bar: IconeBar? = null
    private val rows = ArrayList<Pair<Int, Row>>()
    private var sel = 0
    private var page = 7
    private var back: OnBackPressedCallback? = null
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

    // One channel of the column: its logo box, its number, a star when it is a favourite, its name, and under them
    // the programme on now.
    private inner class Row(s: Float) : LinearLayout(a) {
        val logo = LogoBox(a)
        val num = line(18f * s, "#FFFFFF")
        val star = line(15f * s, "#D5DCEA")
        val name = line(18f * s, "#FFFFFF")
        val prog = line(15f * s, "#2FA8FF")
        var at = -1

        init {
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            background = Shade(intArrayOf(0xE6122858.toInt(), 0xE6081434.toInt(), 0xE6040C22.toInt()), floatArrayOf(0f, 0.55f, 1f), bottom = 0x475A8CE6)
            setPadding((8 * s).toInt(), 0, (8 * s).toInt(), 0)
            addView(logo, LayoutParams((60 * s).toInt(), (46 * s).toInt()))
            val col = LinearLayout(a)
            col.orientation = VERTICAL
            val top = LinearLayout(a)
            top.gravity = Gravity.CENTER_VERTICAL
            top.addView(num)
            top.addView(star, LayoutParams(-2, -2).also { it.marginStart = (6 * s).toInt() })
            top.addView(name, LayoutParams(0, -2, 1f).also { it.marginStart = (6 * s).toInt() })
            col.addView(top)
            prog.gravity = Gravity.LEFT
            col.addView(prog, LayoutParams(-1, -2).also { it.topMargin = (4 * s).toInt() })
            addView(col, LayoutParams(0, -2, 1f).also { it.marginStart = (10 * s).toInt() })
            star.text = "★"
            isClickable = true
            setOnClickListener { if (at >= 0) { sel = at; enter() } }
        }

        fun set(c: Channel?, i: Int, s: Float, favs: Set<String>, now: Long) {
            at = if (c == null) -1 else i
            visibility = if (c == null) View.INVISIBLE else View.VISIBLE
            if (c == null) return
            logo.set(c, s, 13 * s)
            num.text = (i + 1).toString()
            star.visibility = if (c.url in favs) View.VISIBLE else View.GONE
            name.text = c.name
            Fonts.fit(name)
            val t = if (a.getSharedPreferences("kurdtv", 0).getBoolean("epg_on", true)) Epg.of(c, now).first?.title ?: "" else ""
            // As on the receiver, a programme in Latin letters is written in capitals.
            prog.text = if (Fonts.isKurdish(t)) t else t.uppercase(Locale.ROOT)
            Fonts.fit(prog)
        }
    }

    private fun line(px: Float, color: String): TextView {
        val t = TextView(a)
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, px)
        t.setTextColor(Color.parseColor(color))
        t.isSingleLine = true
        t.ellipsize = TextUtils.TruncateAt.END
        t.includeFontPadding = false
        return t
    }

    // Set aside for now: the iCone list is not offered in Settings, and does not open even where it was chosen before.
    private fun on() = false

    private fun isPlaying(c: Channel?) = c != null && c.url == playing()?.url

    val isOpen get() = root != null

    // Opens the list on the channel playing, or brings it up to date when it is open already; false when Settings
    // has the usual list, or there is no channel yet.
    fun open(): Boolean {
        if (!on() || list().isEmpty()) return false
        sel = placeIn(list(), playing()).coerceAtLeast(0)
        if (root == null) build()
        render()
        hideZap()
        return true
    }

    fun close() {
        val r = root ?: return
        r.removeCallbacks(tick)
        (r.parent as? ViewGroup)?.removeView(r)
        root = null
        bar = null
        rows.clear()
        back?.isEnabled = false
    }

    private fun build() {
        val content = a.findViewById<FrameLayout>(android.R.id.content)
        val (w, h) = Pair(content.width.takeIf { it > 0 } ?: screenOf(a).first, content.height.takeIf { it > 0 } ?: screenOf(a).second)
        val s = iconeScale(w, h)
        fun px(v: Float) = (v * s).toInt()
        val r = FrameLayout(a)
        r.layoutDirection = View.LAYOUT_DIRECTION_LTR
        // A touch on the picture closes the list.
        r.isClickable = true
        r.setOnClickListener { close() }
        val rowH = px(66f)
        val cellTop = h - px(246f)
        page = maxOf(1, (cellTop - px(12f)) / rowH)
        for (i in 1..page) {
            val row = Row(s)
            r.addView(row, FrameLayout.LayoutParams(px(306f), rowH).also { it.leftMargin = px(24f); it.topMargin = cellTop - i * rowH })
            rows.add(Pair(-i, row))
        }
        var k = 1
        var y = cellTop + px(82f)
        while (y < h) {
            val row = Row(s)
            r.addView(row, FrameLayout.LayoutParams(px(306f), rowH).also { it.leftMargin = px(24f); it.topMargin = y })
            rows.add(Pair(k++, row))
            y += rowH
        }
        val b = IconeBar(a, null)
        b.place(w, h)
        b.root.layoutParams = FrameLayout.LayoutParams(w - px(48f), px(206f)).also { it.leftMargin = px(24f); it.topMargin = cellTop }
        b.root.getChildAt(1)?.setOnClickListener { close() }
        r.addView(b.root)
        content.addView(r, FrameLayout.LayoutParams(-1, -1))
        Fonts.watch(r)
        root = r
        bar = b
        if (back == null) back = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = close()
        }.also { a.onBackPressedDispatcher.addCallback(a, it) }
        back?.isEnabled = true
        r.postDelayed(tick, 2000)
    }

    // The channels around the chosen one. A list longer than the column goes round; a shorter one has gaps.
    private fun render() {
        val l = list()
        val b = bar ?: return
        if (l.isEmpty()) return close()
        sel = Math.floorMod(sel, l.size)
        val s = b.scale
        val favs = Lists.favs(a)
        val now = System.currentTimeMillis()
        val round = l.size > rows.size + 1
        for ((off, row) in rows) {
            val i = sel + off
            val j = if (round) Math.floorMod(i, l.size) else i
            row.set(l.getOrNull(j), j, s, favs, now)
        }
        val c = l[sel]
        b.groupName = groupName()
        b.channel(c, sel)
        if (isPlaying(c)) fill(b)
        val sig = Meters.signal(a)
        b.meters(sig, Meters.quality(a, sig))
    }

    // The facts of the stream playing, as the player knows them.
    @OptIn(UnstableApi::class)
    private fun fill(b: IconeBar) {
        val p = (a as? PlayerScreen)?.exo() ?: return
        val v = p.videoFormat
        val au = p.audioFormat
        b.facts(if (v != null && v.height > 0) "${v.height}p" else "", codecName(v?.sampleMimeType),
            if (v != null && v.frameRate > 0) "${v.frameRate.roundToInt()}fps" else "",
            audioName(au?.sampleMimeType, au?.channelCount ?: 0), false, p.isCurrentMediaItemLive)
        b.rate(maxOf(v?.bitrate ?: 0, 0).toLong())
    }

    // The channel card of the screen stays hidden while the list is up: the bar shows the same.
    private fun hideZap() {
        a.findViewById<View>(R.id.infoBar)?.let { it.animate().cancel(); it.visibility = View.GONE }
    }

    private fun enter() {
        val c = list().getOrNull(sel) ?: return
        if (isPlaying(c)) { close(); return }
        play(c)
        hideZap()
        render()
    }

    // A key of the remote while the list is up; false for the keys it leaves to the screen.
    fun key(e: KeyEvent): Boolean {
        if (root == null) return false
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> { sel--; render() }
            KeyEvent.KEYCODE_DPAD_DOWN -> { sel++; render() }
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> { sel -= page; render() }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> { sel += page; render() }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                group(if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
                sel = placeIn(list(), playing()).coerceAtLeast(0)
                render()
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> if (e.repeatCount == 0) enter()
            // Editing needs the usual list; a number goes straight to its channel.
            KeyEvent.KEYCODE_PROG_YELLOW -> { close(); return false }
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_LAST_CHANNEL -> { close(); return false }
            KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_PROG_GREEN, KeyEvent.KEYCODE_PROG_BLUE, KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK,
            KeyEvent.KEYCODE_CAPTIONS -> return false
        }
        return true
    }
}
