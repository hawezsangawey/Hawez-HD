package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import coil.imageLoader
import coil.request.ImageRequest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// The receiver skins chosen in Settings → ڕووکار → «لیستی کەناڵەکان» (pref list_style): each has its info bar
// when zapping (SkinBar, through infoFor in InfoLine.kt) and its channel list (SkinList.kt). Everything is drawn
// on one canvas as on a drawing 1600 × 900 (IcFrame in Icone.kt keeps 2% free at every side): the shapes and the
// words by Pen, the logos as they come. The looks: SkinR.kt (r1, r2), SkinS.kt (s4, s5), SkinU.kt (u1),
// SkinC.kt (c1), SkinB.kt (b1), SkinW.kt (w1), SkinV.kt (v1), SkinH.kt (h1), SkinF.kt (f1), SkinI.kt (i1).
object Skins {
    val ids = listOf("r1", "r2", "s4", "s5", "u1", "c1", "b1", "w1", "v1", "h1", "f1", "i1")
    val names = listOf("وەنەوشەیی و زێڕین", "سەوزی تێکەڵاو", "کەوانەیی", "شێوەی IPTV", "فول شاشە", "سەتەلایتی تاریک",
        "شینی ڕیسیڤەر", "ڕۆلێکس", "مۆری شاهانە", "HDBox", "FamilyBox", "iStar")

    fun of(c: Context): String? {
        if (PhoneLook.phone(c)) return null
        val s = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("list_style", null)
        return if (s in ids) s else null
    }

    fun on(c: Context) = of(c) != null

    fun look(id: String): SkinLook = when (id) {
        "r1" -> SkinR(false)
        "r2" -> SkinR(true)
        "s4" -> SkinWheel()
        "s5" -> SkinSplit()
        "c1" -> SkinClassic()
        "b1" -> SkinBlue()
        "w1" -> SkinWatch()
        "v1" -> SkinViolet()
        "h1" -> SkinH()
        "f1" -> SkinF()
        "i1" -> SkinI()
        else -> SkinGuide()
    }

    private var looked = false
    private var face: Typeface? = null

    // The app's Kurdish font (as Fonts.kt finds it), for the words drawn on the canvas.
    fun kurdish(c: Context): Typeface? {
        if (!looked) {
            looked = true
            face = try {
                c.assets.list("fonts")?.sorted()?.firstOrNull { it.endsWith(".ttf", true) || it.endsWith(".otf", true) }
                    ?.let { Typeface.createFromAsset(c.assets, "fonts/$it") }
            } catch (_: Exception) { null }
        }
        return face
    }

    // The logos, loaded once and kept; the views waiting for one are drawn again when it comes.
    private val logos = HashMap<String, Drawable?>()
    private val waiting = ArrayList<java.lang.ref.WeakReference<View>>()

    fun logo(v: View, url: String): Drawable? {
        if (url.isEmpty()) return null
        if (logos.containsKey(url)) return logos[url]
        logos[url] = null
        if (waiting.none { it.get() === v }) waiting.add(java.lang.ref.WeakReference(v))
        val r = ImageRequest.Builder(v.context).data(url).allowHardware(false).size(256)
            .target(onSuccess = { d -> logos[url] = d; waiting.removeAll { it.get() == null }; waiting.forEach { it.get()?.invalidate() } })
            .build()
        v.context.imageLoader.enqueue(r)
        return null
    }
}

// What a skin shows: the channel, its programmes, the stream and the list around it.
class SkinData {
    var list: List<Channel> = emptyList()
    var sel = 0
    var ch: Channel? = null
    var num = 0
    var group = ""
    var groups: List<String> = emptyList()
    var gi = 0
    var favs: Set<String> = emptySet()
    var label = ""
    var coding = ""
    var audio = ""
    var rate = ""
    var s = 0
    var q = 0
    var now = 0L
    var clock = ""
    var date = ""
    var epgOn = true
    // For C1 (SkinC.kt): the city and its temperature, when the home screen has read the weather, and the TV's
    // address on the home network.
    var city = ""
    var temp = ""
    var ip = ""
    // For SkinB, SkinW and SkinV: the picture's size, shape and frames, words under the picture or not, the network
    // (netKind) and the next prayer.
    var size = ""
    var shape = ""
    var fps = ""
    var sub = false
    var net = 0
    var pray = ""

    fun at(off: Int): Pair<Channel?, Int> {
        if (list.isEmpty()) return Pair(null, -1)
        val i = sel + off
        val j = if (list.size > 9) Math.floorMod(i, list.size) else i
        return Pair(list.getOrNull(j), j)
    }

    fun epg(c: Channel?): Pair<Prog?, Prog?> = if (c == null || !epgOn) Pair(null, null) else Epg.of(c, now)
    fun done(p: Prog?) = Style2.done(p, now)
    fun hm(t: Long, twelve: Boolean) = SimpleDateFormat(if (twelve) "hh:mm" else "HH:mm", Locale.US).format(Date(t))
    fun span(p: Prog?, twelve: Boolean) = if (p == null) "" else hm(p.start, twelve) + " – " + hm(p.stop, twelve)
    fun facts() = listOf(label, coding, audio).filter { it.isNotEmpty() }
}

// A look: its bar alone, and its list (with the bar or the facts it keeps beside the list).
abstract class SkinLook {
    abstract fun bar(p: Pen, d: SkinData)
    abstract fun list(p: Pen, d: SkinData)
    open val rows = 9
    // Where the picture goes while the list is up (S5), on the drawing; null: it stays whole.
    open val window: RectF? = null
    // Drawn again every second (the hands of the watch, SkinW.kt).
    open val ticks = false
}

// Drawing on the drawing's units: shapes with gradients, words in the right font, bars, chips, logos and keys.
class Pen(val c: Canvas, private val v: View) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ku = Skins.kurdish(v.context)
    var twelve = false
    // Drawing the list, where the green key is another than on a channel.
    var inList = false

    // Draws in units of a screen 960 wide (the size of the samples).
    fun at960(draw: () -> Unit) {
        c.save()
        c.scale(1600f / 960f, 1600f / 960f)
        draw()
        c.restore()
    }

    private fun shade(l: Float, t: Float, r: Float, b: Float, c1: Int, c2: Int, across: Boolean) {
        p.shader = if (c1 == c2) null else if (across) LinearGradient(l, 0f, r, 0f, c1, c2, Shader.TileMode.CLAMP)
        else LinearGradient(0f, t, 0f, b, c1, c2, Shader.TileMode.CLAMP)
        // A shader is drawn as clear as the paint's colour is: with one, the colour is whole.
        p.color = if (p.shader == null) c1 else 0xFFFFFFFF.toInt()
    }

    fun box(l: Float, t: Float, r: Float, b: Float, rad: Float, c1: Int, c2: Int = c1, across: Boolean = false, edge: Int = 0, ew: Float = 2f) {
        p.style = Paint.Style.FILL
        shade(l, t, r, b, c1, c2, across)
        c.drawRoundRect(RectF(l, t, r, b), rad, rad, p)
        p.shader = null
        if (edge != 0) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = ew
            p.color = edge
            c.drawRoundRect(RectF(l, t, r, b), rad, rad, p)
            p.style = Paint.Style.FILL
        }
    }

    // A shape through the points x0, y0, x1, y1 …
    fun shape(pts: FloatArray, c1: Int, c2: Int = c1, across: Boolean = false, edge: Int = 0) {
        val path = Path()
        var l = Float.MAX_VALUE; var t = Float.MAX_VALUE; var r = -Float.MAX_VALUE; var b = -Float.MAX_VALUE
        for (i in pts.indices step 2) {
            if (i == 0) path.moveTo(pts[0], pts[1]) else path.lineTo(pts[i], pts[i + 1])
            l = minOf(l, pts[i]); r = maxOf(r, pts[i]); t = minOf(t, pts[i + 1]); b = maxOf(b, pts[i + 1])
        }
        path.close()
        p.style = Paint.Style.FILL
        shade(l, t, r, b, c1, c2, across)
        c.drawPath(path, p)
        p.shader = null
        if (edge != 0) { p.style = Paint.Style.STROKE; p.strokeWidth = 2f; p.color = edge; c.drawPath(path, p); p.style = Paint.Style.FILL }
    }

    // The light on the top half of a shape.
    fun gloss(l: Float, t: Float, r: Float, b: Float, rad: Float, a: Int = 50) =
        box(l + 2, t + 2, r - 2, t + (b - t) * 0.45f, rad, (a shl 24) or 0xFFFFFF, 0x00FFFFFF)

    fun line(x1: Float, y1: Float, x2: Float, y2: Float, col: Int, w: Float = 2f) {
        p.color = col; p.strokeWidth = w; c.drawLine(x1, y1, x2, y2, p)
    }

    // Words with their middle at y; "align": -1 from x, 0 round x, 1 up to x; cut to "max" wide with "…".
    fun text(own: String, x: Float, y: Float, size: Float, col: Int, bold: Boolean = false, align: Int = -1, max: Float = 0f): Float {
        if (own.isEmpty()) return 0f
        // As the owner changed it in the panel (Words, Lang.kt).
        val s = Words.of(own) ?: own
        val k = Fonts.isKurdish(s)
        p.typeface = if (k && ku != null) Typeface.create(ku, if (bold) Typeface.BOLD else Typeface.NORMAL) else if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        p.textSize = size
        p.color = col
        p.textAlign = Paint.Align.LEFT
        var w = s
        if (max > 0 && p.measureText(w) > max) {
            while (w.length > 1 && p.measureText("$w…") > max) w = w.dropLast(1)
            w = "$w…"
        }
        val tw = p.measureText(w)
        val x0 = when { align < 0 -> x; align == 0 -> x - tw / 2; else -> x - tw }
        c.drawText(w, x0, y + size * 0.35f, p)
        p.typeface = null
        return tw
    }

    fun bar(x0: Float, y: Float, x1: Float, h: Float, part: Int, track: Int, fill: Int) {
        box(x0, y - h / 2, x1, y + h / 2, h / 2, track)
        if (part > 0) box(x0, y - h / 2, x0 + (x1 - x0) * part.coerceAtMost(100) / 100f, y + h / 2, h / 2, fill)
    }

    fun segs(x0: Float, y: Float, n: Int, w: Float, h: Float, gap: Float, part: Int, on: Int, off: Int) {
        val lit = Math.round(part * n / 100f)
        for (i in 0 until n) box(x0 + i * (w + gap), y - h / 2, x0 + i * (w + gap) + w, y + h / 2, 2f, if (i < lit) on else off)
    }

    // Small labels side by side from x; the place after the last.
    fun chips(x: Float, y: Float, items: List<String>, fill: Int, ink: Int, edge: Int = 0): Float {
        var at = x
        for (t in items) {
            p.typeface = Typeface.DEFAULT_BOLD; p.textSize = 15f
            val w = p.measureText(t) + 18
            box(at, y - 12, at + w, y + 12, 5f, fill, edge = edge, ew = 1.5f)
            text(t, at + w / 2, y, 15f, ink, true, 0)
            at += w + 8
        }
        return at
    }

    // A channel's logo in a white box (or none, when "back" is clear), or the first word of its name when it has none.
    fun logo(ch: Channel?, cx: Float, cy: Float, w: Float, h: Float, rad: Float = 9f, back: Int = 0xFFFFFFFF.toInt()) {
        box(cx - w / 2, cy - h / 2, cx + w / 2, cy + h / 2, rad, back)
        if (ch == null) return
        val d = Skins.logo(v, ch.logo)
        if (d != null && d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
            val k = minOf((w - 10) / d.intrinsicWidth, (h - 8) / d.intrinsicHeight)
            val dw = d.intrinsicWidth * k; val dh = d.intrinsicHeight * k
            d.setBounds((cx - dw / 2).toInt(), (cy - dh / 2).toInt(), (cx + dw / 2).toInt(), (cy + dh / 2).toInt())
            d.draw(c)
        } else text(ch.name.trim().split(" ").firstOrNull { it.isNotEmpty() }?.take(6)?.uppercase(Locale.ROOT) ?: "", cx, cy, h * 0.3f, if (back ushr 24 < 128) 0xFFFFFFFF.toInt() else 0xFF333344.toInt(), true, 0, w - 8)
    }

    // The colour keys and what they do: in the list as SkinList.kt has them, on a channel as MainActivity.
    fun words() = listOf(0xFFE5484D.toInt() to "پۆلەکان", 0xFF2EB872.toInt() to (if (inList) "دڵخواز" else "TV / Radio"),
        0xFFF5C518.toInt() to "دەستکاری", 0xFF2F7BF5.toInt() to "Menu")

    // The same from x.
    fun keys(x: Float, y: Float, size: Float = 18f, col: Int = 0xFFFFFFFF.toInt(), gap: Float = 22f) {
        var at = x
        for ((k, word) in words()) {
            box(at, y - 8, at + 34, y + 9, 8f, k)
            at += 42
            at += text(word, at, y, size, col) + gap
        }
    }
}

// The canvas of a skin: the list ("list") or the bar alone.
class SkinView(c: Context, var look: SkinLook, private val list: Boolean) : View(c) {
    val data = SkinData()

    override fun onDraw(canvas: Canvas) {
        if (data.ch == null) return
        val f = IcFrame(width, height)
        canvas.save()
        canvas.translate(f.ox, f.oy)
        canvas.scale(f.s, f.s)
        val pen = Pen(canvas, this)
        pen.twelve = context.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getBoolean("clock12", false)
        pen.inList = list
        if (look.ticks) data.now = System.currentTimeMillis()
        if (list) look.list(pen, data) else look.bar(pen, data)
        canvas.restore()
        // Only while it is seen: a hidden view is not drawn, and the next second is not asked for.
        if (look.ticks && !list) postInvalidateDelayed(1000 - System.currentTimeMillis() % 1000)
    }
}

// Fills the time, the clock and the stream's facts into "d".
internal fun skinTime(a: Activity, d: SkinData) {
    val prefs = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    d.now = System.currentTimeMillis()
    d.epgOn = prefs.getBoolean("epg_on", true)
    d.clock = d.hm(d.now, prefs.getBoolean("clock12", false))
    d.date = SimpleDateFormat("dd/MM/yyyy", Locale.US).format(Date(d.now))
    d.city = prefs.getString("city", "") ?: ""
    d.temp = try {
        org.json.JSONObject(prefs.getString("home_wx", "") ?: "").optJSONObject("current")?.optDouble("temperature_2m")
            ?.takeIf { !it.isNaN() }?.let { String.format(Locale.US, "%.1f°C", it) } ?: ""
    } catch (_: Exception) { "" }
    d.ip = localIp()
    if (d.now - prayAt > 30_000 || prayAt > d.now) {
        prayAt = d.now
        prayKept = try { Prayer.next(a, d.now).let { (i, at) -> "بانگی " + Prayer.NAMES[i] + " " + d.hm(at, prefs.getBoolean("clock12", false)) } } catch (_: Exception) { "" }
        netKept = netKind(a)
    }
    d.pray = prayKept
    d.net = netKept
}

// The next prayer and the network, looked for twice a minute.
private var prayAt = 0L
private var prayKept = ""
private var netKept = 0

// The kind of stream, from its address.
internal fun streamKind(url: String): String {
    val u = url.substringBefore('?').substringBefore('|').lowercase()
    return when {
        u.startsWith("rtmp") -> "RTMP"
        u.startsWith("rtsp") -> "RTSP"
        u.endsWith(".m3u8") || "m3u8" in u -> "HLS"
        u.endsWith(".mpd") -> "DASH"
        u.endsWith(".mp4") || u.endsWith(".mkv") -> "MP4"
        u.endsWith(".ts") -> "TS"
        u.startsWith("http") && !u.contains(".") -> "WEB"
        else -> "HLS"
    }
}

// The TV's address on the home network (as 192.168.1.20), looked for at most once a minute.
private var ipAt = 0L
private var ipKept = ""
internal fun localIp(): String {
    if (System.currentTimeMillis() - ipAt < 60_000) return ipKept
    ipAt = System.currentTimeMillis()
    ipKept = try {
        java.net.NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }.firstOrNull { it is java.net.Inet4Address && !it.isLoopbackAddress }?.hostAddress ?: ""
    } catch (_: Exception) { "" }
    return ipKept
}

// The skin's info bar when zapping, as one of the cards of infoFor (InfoLine.kt).
class SkinBar(private val a: Activity, private val box: LinearLayout, id: String) : InfoView {
    private val v = SkinView(a, Skins.look(id), false)

    init {
        box.removeAllViews()
        box.background = null
        box.setPadding(0, 0, 0, 0)
        box.addView(v)
        place()
    }

    private fun place() {
        val (w, h) = screenOf(a)
        (box.layoutParams as? FrameLayout.LayoutParams)?.let {
            it.width = ViewGroup.LayoutParams.MATCH_PARENT
            it.height = ViewGroup.LayoutParams.MATCH_PARENT
            it.gravity = Gravity.BOTTOM
            it.setMargins(0, 0, 0, 0)
            box.layoutParams = it
        }
        v.layoutParams = LinearLayout.LayoutParams(w, h)
    }

    override fun channel(c: Channel, index: Int) {
        place()
        v.data.ch = c
        v.data.num = index + 1
        v.data.group = c.group
        v.data.favs = Lists.favs(a)
        facts("", "", "", "", false, false)
        rate(0)
    }

    @OptIn(UnstableApi::class)
    override fun facts(size: String, coding: String, frames: String, audio: String, isHdr: Boolean, isLive: Boolean) {
        val p = Regex("(\\d{3,4})p").find(size)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        v.data.label = when { p == 0 -> ""; p >= 2000 -> "4K"; p >= 1000 -> "FHD"; p >= 700 -> "HD"; else -> "SD" }
        v.data.coding = coding
        v.data.audio = audio
        v.data.size = size
        v.data.fps = frames
        val e = if (size.isEmpty()) null else (a as? PlayerScreen)?.exo()
        val r = e?.videoFormat?.let { if (it.height > 0) it.width.toFloat() / it.height else 0f } ?: 0f
        v.data.shape = if (r in 1.7f..1.86f) "16:9" else if (r in 1.2f..1.4f) "4:3" else ""
        v.data.sub = e?.currentTracks?.groups?.any { it.type == C.TRACK_TYPE_TEXT } == true
        skinTime(a, v.data)
        v.invalidate()
    }

    override fun rate(bps: Long) {
        v.data.rate = rateText(bps)
        v.invalidate()
    }

    override fun meters(s: Int, q: Int) {
        v.data.s = s
        v.data.q = q
        skinTime(a, v.data)
        v.invalidate()
    }
}
