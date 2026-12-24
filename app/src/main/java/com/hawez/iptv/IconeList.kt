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


// The iCone channel list, chosen in Settings → ڕووکار → «لیستی کەناڵەکان» ("list_style" = icone), as sample IB5b:
// a dark column down the left over the picture, nine channels to the column, each with its number, a blue line, its
// logo, its name and the programme on now; the chosen one stands out of the column as the block of the iCone bar
// (Icone.kt), which stands at the bottom to its right. The channels move past it: Up and Down one at a time, CH+ and
// CH- a column; Left and Right change the category; OK plays the channel, and OK again on the one playing
// closes the list and leaves the bar for a while; Back closes both. Red: the categories (IconeGroups.kt); green: a favourite or not; yellow and blue as on the screen.
class IconeList(
    private val a: AppCompatActivity,
    private val list: () -> List<Channel>,
    private val playing: () -> Channel?,
    private val play: (Channel) -> Unit,
    private val group: (Int) -> Unit,
    private val groupName: () -> String
) {
    companion object {
        fun on(c: Context): Boolean = !PhoneLook.phone(c) &&
            c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("list_style", null) == "icone"
    }

    private var root: FrameLayout? = null
    // A receiver skin (Skin.kt) chosen in Settings: its own list takes the place of this one.
    private val skin by lazy { SkinList(a, list, playing, play, group, groupName) }
    private var bar: IconeBar? = null
    private var groups: IconeGroups? = null
    private val rows = ArrayList<Pair<Int, Row>>()
    private var sel = 0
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

    // One channel of the column, 400 × 90 of the drawing.
    private inner class Row(val f: IcFrame) : FrameLayout(a) {
        val num = line(24f, Color.WHITE, Gravity.RIGHT)
        val logo = IcLogo(a)
        val name = line(23f, Color.WHITE, Gravity.LEFT)
        val prog = line(17f, IC_BLUE, Gravity.LEFT)
        var at = -1

        private fun px(v: Float) = (v * f.s).toInt()
        private fun line(size: Float, color: Int, g: Int) = TextView(a).also {
            it.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * f.s)
            it.setTextColor(color)
            it.isSingleLine = true
            it.ellipsize = TextUtils.TruncateAt.END
            it.includeFontPadding = false
            it.gravity = g or Gravity.CENTER_VERTICAL
        }

        private fun pin(v: View, x: Float, y: Float, w: Float, h: Float) =
            addView(v, LayoutParams(px(w), px(h)).also { it.leftMargin = px(x); it.topMargin = px(y) })

        init {
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            pin(num, 0f, 30f, 62f, 30f)
            val bar = View(a)
            bar.setBackgroundColor(0xFF468CC0.toInt())
            pin(bar, 85f, 20f, 2f, 50f)
            pin(logo, 94f, 17f, 62f, 56f)
            pin(name, 165f, 16f, 225f, 30f)
            pin(prog, 165f, 47f, 225f, 24f)
            isClickable = true
            setOnClickListener { if (at >= 0) { sel = at; enter() } }
        }

        fun set(c: Channel?, i: Int, favs: Set<String>, now: Long) {
            at = if (c == null) -1 else i
            visibility = if (c == null) View.INVISIBLE else View.VISIBLE
            if (c == null) return
            logo.set(c, 13 * f.s)
            num.text = (i + 1).toString()
            name.text = payName(c, (if (c.url in favs) "★ " else "") + c.name)
            Fonts.fit(name)
            val t = if (a.getSharedPreferences("kurdtv", 0).getBoolean("epg_on", true)) Epg.of(c, now).first?.title ?: "" else ""
            prog.text = t.ifEmpty { "No Information" }
            Fonts.fit(prog)
        }
    }

    private fun isPlaying(c: Channel?) = c != null && c.url == playing()?.url

    val isOpen get() = root != null || skin.isOpen

    // Opens the list on the channel playing; false when Settings has another list, or there is no channel yet.
    fun open(): Boolean {
        if (Skins.on(a)) { closeOwn(); return skin.open() }
        skin.close()
        if (!on(a) || list().isEmpty()) return false
        sel = placeIn(list(), playing()).coerceAtLeast(0)
        if (root == null) build()
        render()
        hideZap()
        return true
    }

    fun close() {
        skin.close()
        closeOwn()
    }

    private fun closeOwn() {
        val r = root ?: return
        r.removeCallbacks(tick)
        (r.parent as? ViewGroup)?.removeView(r)
        root = null
        bar = null
        groups = null
        rows.clear()
        back?.isEnabled = false
    }

    private fun build() {
        val content = a.findViewById<FrameLayout>(android.R.id.content)
        val (w, h) = Pair(content.width.takeIf { it > 0 } ?: screenOf(a).first, content.height.takeIf { it > 0 } ?: screenOf(a).second)
        val f = IcFrame(w, h)
        fun px(v: Float) = (v * f.s).toInt()
        val r = FrameLayout(a)
        r.layoutDirection = View.LAYOUT_DIRECTION_LTR
        // A touch on the picture closes the list.
        r.isClickable = true
        r.setOnClickListener { close() }
        val side = View(a)
        side.background = GradientDrawable().also { it.setColor(0xF0060B11.toInt()); it.setStroke(px(2f).coerceAtLeast(1), 0xFF252A2D.toInt()) }
        r.addView(side, FrameLayout.LayoutParams((f.ox + 400 * f.s).toInt() + px(2f), h).also { it.leftMargin = -px(2f) })
        // Seven above the block of the bar, two under it.
        for ((off, centre) in (-7..-1).map { it to 45f + (it + 7) * 90f } + listOf(1 to 765f, 2 to 855f)) {
            val row = Row(f)
            r.addView(row, FrameLayout.LayoutParams(px(400f), px(90f)).also {
                it.leftMargin = f.ox.toInt(); it.topMargin = (f.oy + (centre - 45f) * f.s).toInt()
            })
            rows.add(Pair(off, row))
        }
        val b = IconeBar(a, null, true)
        b.place(w, h)
        r.addView(b.root)
        content.addView(r, FrameLayout.LayoutParams(-1, -1))
        Fonts.watch(r)
        root = r
        bar = b
        if (back == null) back = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (groups != null) shut() else close() }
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
        val favs = Lists.favs(a)
        val now = System.currentTimeMillis()
        val round = l.size > rows.size + 1
        for ((off, row) in rows) {
            val i = sel + off
            val j = if (round) Math.floorMod(i, l.size) else i
            row.set(l.getOrNull(j), j, favs, now)
        }
        val c = l[sel]
        b.groupName = groupName()
        b.channel(c, sel)
        if (isPlaying(c)) fill(b)
        val sig = Meters.signal(a)
        b.meters(sig, Meters.quality(a, sig))
    }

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
        // On the channel already playing: the list goes, and the bar stays for a while as when zapping.
        if (isPlaying(c)) { val m = a as? MainActivity; if (m != null) m.setFullscreen(true) else close(); return }
        play(c)
        hideZap()
        render()
    }

    // The categories over the list (IconeGroups.kt); a channel chosen there plays, a category chosen opens.
    private fun groupsOpen() {
        val r = root ?: return
        val m = a as? MainActivity ?: return
        val f = IcFrame(r.width.takeIf { it > 0 } ?: screenOf(a).first, r.height.takeIf { it > 0 } ?: screenOf(a).second)
        groups = IconeGroups(a, r, f, m.groups, m.gi, { g -> pick(m, g) }, { g, c -> pick(m, g); sel = placeIn(list(), c).coerceAtLeast(0); enter() })
    }

    private fun pick(m: MainActivity, g: Int) {
        shut()
        if (g != m.gi) { m.gi = g; m.applyGroup() }
        sel = placeIn(list(), playing()).coerceAtLeast(0)
        render()
    }

    private fun shut() {
        groups?.close()
        groups = null
    }

    // A key of the remote while the list is up; false for the keys it leaves to the screen.
    fun key(e: KeyEvent): Boolean {
        if (skin.isOpen) return skin.key(e)
        if (root == null) return false
        if (groups != null && e.keyCode in listOf(KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_PROG_RED)) {
            if (e.repeatCount == 0) shut()
            return true
        }
        groups?.let { if (it.key(e)) return true }
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> { sel--; render() }
            KeyEvent.KEYCODE_DPAD_DOWN -> { sel++; render() }
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> { sel -= rows.size; render() }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> { sel += rows.size; render() }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                group(if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
                sel = placeIn(list(), playing()).coerceAtLeast(0)
                render()
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> if (e.repeatCount == 0) enter()
            KeyEvent.KEYCODE_PROG_RED -> if (e.repeatCount == 0) groupsOpen()
            KeyEvent.KEYCODE_PROG_GREEN -> if (e.repeatCount == 0) { (a as? MainActivity)?.fav(sel); render() }
            // Editing needs the usual list; a number goes straight to its channel.
            KeyEvent.KEYCODE_PROG_YELLOW -> { close(); return false }
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_LAST_CHANNEL -> { close(); return false }
            KeyEvent.KEYCODE_PROG_BLUE, KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_HOME,
            KeyEvent.KEYCODE_GUIDE, KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK, KeyEvent.KEYCODE_CAPTIONS -> return false
        }
        return true
    }
}
