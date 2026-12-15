package com.hawez.iptv

import android.os.SystemClock
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.BufferedInputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream

// One programme of a channel's guide: when it starts and ends (milliseconds), its name, and its kind as the
// guide's first <category> writes it ("Sports", "News"…; empty when the guide has none; Genre.kt).
class Prog(val start: Long, val stop: Long, val title: String, val genre: String = "")

// The programme on air at "now", and the one after it; null where the guide has none.
fun nowNext(list: List<Prog>?, now: Long): Pair<Prog?, Prog?> {
    if (list.isNullOrEmpty()) return Pair(null, null)
    val on = list.firstOrNull { it.start <= now && now < it.stop }
    val next = list.firstOrNull { it.start >= (on?.stop ?: now) && it !== on }
    return Pair(on, next)
}

// A channel's name made plain for matching it with the guide: small letters and digits only, without the
// words for picture sizes. "Kurdsat News HD" and "kurdsat news" are then the same.
fun plainName(s: String): String =
    s.lowercase(Locale.ROOT).replace(Regex("\\b(hd|fhd|uhd|sd|4k|hevc)\\b"), "").filter { it.isLetterOrDigit() }

// A time as the guide writes it: "20261208080000 +0300" (the zone may be missing: then it is UTC).
fun xmltvTime(s: String?): Long {
    val t = s?.trim() ?: return 0L
    return try {
        SimpleDateFormat("yyyyMMddHHmmss Z", Locale.US).parse(t)?.time ?: 0L
    } catch (_: Exception) {
        try {
            val f = SimpleDateFormat("yyyyMMddHHmmss", Locale.US)
            f.timeZone = TimeZone.getTimeZone("UTC")
            f.parse(t.take(14))?.time ?: 0L
        } catch (_: Exception) { 0L }
    }
}

// The programme guide (EPG). It is a file in the XMLTV form, plain or packed (.gz), whose address the list
// names in its first line (url-tvg="..."), as the admin page writes it. Only the channels of the list are
// kept, and only from an hour ago to a day and a half ahead. A channel is found in the guide by its tvg-id,
// or else by its name.
object Epg {
    // How often the guide is read again while the app stays open.
    private const val AGAIN_MS = 6 * 3600_000L

    @Volatile
    private var byUrl: Map<String, List<Prog>> = emptyMap()
    private var from = ""
    private var at = 0L
    private var busy = false

    // What is on now and next on a channel.
    fun of(c: Channel, now: Long = System.currentTimeMillis()): Pair<Prog?, Prog?> = nowNext(byUrl[c.url], now)

    // Every programme of a channel that the guide holds (an hour back to a day and a half ahead).
    fun all(c: Channel): List<Prog> = byUrl[c.url] ?: emptyList()

    // Reads the guide in the background, when the list names one and it was not read lately.
    @Synchronized
    fun load(url: String, list: List<Channel>) {
        val u = url.trim()
        if (u.isEmpty() || list.isEmpty() || busy) return
        if (u == from && SystemClock.elapsedRealtime() - at < AGAIN_MS && byUrl.isNotEmpty()) return
        busy = true
        Thread {
            try {
                val c = URL(u).openConnection() as HttpURLConnection
                c.connectTimeout = 15000
                c.readTimeout = 60000
                c.setRequestProperty("User-Agent", "Mozilla/5.0")
                c.inputStream.use { byUrl = read(it, list, System.currentTimeMillis()) }
                synchronized(this) { from = u; at = SystemClock.elapsedRealtime() }
            } catch (_: Throwable) {
            } finally {
                synchronized(this) { busy = false }
            }
        }.start()
    }

    // Reads a guide, plain or packed, and keeps what the channels of "list" need.
    fun read(raw: InputStream, list: List<Channel>, now: Long): Map<String, List<Prog>> {
        var input: InputStream = BufferedInputStream(raw)
        input.mark(4)
        val packed = input.read() == 0x1f && input.read() == 0x8b
        input.reset()
        if (packed) input = GZIPInputStream(input)

        val lo = now - 3600_000L
        val hi = now + 36 * 3600_000L
        val ids = HashSet<String>()
        val names = HashMap<String, String>()
        var wanted: Map<String, List<String>>? = null
        val progs = HashMap<String, ArrayList<Prog>>()

        val xp = Xml.newPullParser()
        xp.setInput(input, null)
        var chId: String? = null
        var inName = false
        var cur: String? = null
        var start = 0L
        var stop = 0L
        var inTitle = false
        var title: String? = null
        var inKind = false
        var kind: String? = null
        var ev = xp.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (xp.name) {
                    "channel" -> chId = xp.getAttributeValue(null, "id")?.also { ids.add(it) }
                    "display-name" -> inName = chId != null
                    "programme" -> {
                        val w = wanted ?: match(list, ids, names).also { wanted = it }
                        val id = xp.getAttributeValue(null, "channel")
                        cur = if (id != null && w.containsKey(id)) id else null
                        if (cur != null) {
                            start = xmltvTime(xp.getAttributeValue(null, "start"))
                            stop = xmltvTime(xp.getAttributeValue(null, "stop"))
                            if (stop <= start || stop < lo || start > hi) cur = null
                        }
                        title = null
                        kind = null
                    }
                    "title" -> if (cur != null && title == null) {
                        inTitle = true
                        title = ""
                    }
                    "category" -> if (cur != null && kind == null) {
                        inKind = true
                        kind = ""
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inName) chId?.let { val k = plainName(xp.text); if (!names.containsKey(k)) names[k] = it }
                    // A name may come in pieces (around "&amp;" and the like).
                    if (inTitle) title += xp.text
                    if (inKind) kind += xp.text
                }
                XmlPullParser.END_TAG -> when (xp.name) {
                    "display-name" -> inName = false
                    "channel" -> chId = null
                    "title" -> inTitle = false
                    "category" -> inKind = false
                    "programme" -> {
                        val id = cur
                        val t = title?.trim()
                        if (id != null && !t.isNullOrEmpty()) progs.getOrPut(id) { ArrayList() }.add(Prog(start, stop, t, kind?.trim() ?: ""))
                        cur = null
                    }
                }
            }
            ev = xp.next()
        }

        val out = HashMap<String, List<Prog>>()
        val w = wanted ?: return out
        for ((id, urls) in w) {
            val p = progs[id]?.sortedBy { it.start } ?: continue
            for (u in urls) out[u] = p
        }
        return out
    }

    // Which channel of the guide each channel of the list is: guide id -> the links of the list's channels.
    private fun match(list: List<Channel>, ids: Set<String>, names: Map<String, String>): Map<String, List<String>> {
        val m = HashMap<String, ArrayList<String>>()
        for (c in list) {
            val id = when {
                c.tid.isNotEmpty() && c.tid in ids -> c.tid
                else -> names[plainName(c.name)] ?: c.tid.ifEmpty { null }
            } ?: continue
            m.getOrPut(id) { ArrayList() }.add(c.url)
        }
        return m
    }
}
