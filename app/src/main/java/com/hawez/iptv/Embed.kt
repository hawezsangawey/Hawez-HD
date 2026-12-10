package com.hawez.iptv

import android.os.Handler
import android.os.Looper
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DefaultHttpDataSource
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

// A channel whose link is a web page with a player in it (an "embed" link) and not a stream: ok.ru, a YouTube live,
// and pages whose address says "embed". The player cannot play a page, so the stream is first found in it, here on
// the device: such streams are often given only to the address (IP) and the browser that asked for the page, and
// only for a while.
// The page is read again each time the channel is played, so a stream whose time is up is replaced by a new one.
// The admin panel needs nothing for it: the page's address is put as the channel's link.
object Embed {
    // The browser that the page and its stream are asked for as, unless the channel names another (M3u.kt).
    const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    // YouTube gives a live's list of pieces (HLS) to Safari, which plays such lists by itself; to other browsers
    // it gives a stream that needs a token of its own. Its live HLS needs no such token.
    private const val SAFARI = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.4 Safari/605.1.15"
    private val ytId = listOf(
        Regex("^https?://(?:www\\.|m\\.)?youtube(?:-nocookie)?\\.com/(?:live|embed|shorts|v)/([A-Za-z0-9_-]{11})", RegexOption.IGNORE_CASE),
        Regex("^https?://(?:www\\.|m\\.)?youtube\\.com/watch\\?(?:.*&)?v=([A-Za-z0-9_-]{11})", RegexOption.IGNORE_CASE),
        Regex("^https?://youtu\\.be/([A-Za-z0-9_-]{11})", RegexOption.IGNORE_CASE))
    private val main by lazy { Handler(Looper.getMainLooper()) }

    // Whether a link is such a page: one whose address has none of the endings of a stream (Kinds.kt).
    fun of(link: String): Boolean {
        if (!Kinds.unknown(link)) return false
        val u = try { URL(link.trim()) } catch (_: Exception) { return false }
        val host = u.host.lowercase(Locale.ROOT)
        return host == "ok.ru" || host.endsWith(".ok.ru") || youtube(host) || "embed" in u.path.lowercase(Locale.ROOT)
    }

    private fun youtube(host: String) = host == "youtu.be" || host == "youtube.com" || host.endsWith(".youtube.com") || host.endsWith("youtube-nocookie.com")

    // The browser a page is asked for as: Safari for YouTube, the one above for the rest.
    fun uaFor(link: String): String {
        val host = try { URL(link.trim()).host.lowercase(Locale.ROOT) } catch (_: Exception) { "" }
        return if (youtube(host)) SAFARI else UA
    }

    // What the channel's server is told: what its owner asked for, or the usual; for a page, the browser above,
    // and the page's site as the place the stream is opened from (Referer), as a browser does.
    fun tell(http: DefaultHttpDataSource.Factory?, c: Channel, usual: String) {
        val page = of(c.url)
        http?.setUserAgent(c.agent.ifEmpty { if (page) uaFor(c.url) else usual })
        val ref = c.referer.ifEmpty { if (page) site(c.url) else "" }
        http?.setDefaultRequestProperties(if (ref.isEmpty()) emptyMap() else mapOf("Referer" to ref))
    }

    // Reads the page away from the main thread; "done" is told the stream there (null: none was found in it).
    fun find(link: String, c: Channel?, done: (String?) -> Unit) {
        Thread {
            val s = try { stream(link, c?.agent?.ifEmpty { null } ?: uaFor(link)) } catch (_: Exception) { null }
            // The player is told what the stream is, as its address may not say it.
            if (s != null) Kinds.put(s.first, s.second)
            main.post { done(s?.first) }
        }.start()
    }

    private fun stream(link: String, ua: String): Pair<String, String>? {
        val page = get(pageOf(link), ua, null) ?: return null
        fromPage(page)?.let { return it }
        // ok.ru may give the video's details only on asking for them: the address of that is in the page.
        val more = Regex("metadataUrl\":\"([^\"]+)\"").find(plain(page))?.groupValues?.get(1) ?: return null
        val url = if (more.startsWith("http")) more else "https://ok.ru" + (if (more.startsWith("/")) "" else "/") + more
        return get(url, ua, "")?.let { fromPage(it) }
    }

    // The page that is read: ok.ru's player page (/videoembed/123) for its pages of a video or a live; YouTube's
    // watch page for its lives, its player and its short links (/live/ID, /embed/ID, youtu.be/ID). A channel's own
    // live page (youtube.com/@name/live) is read as it is: YouTube shows its live on it.
    fun pageOf(link: String): String {
        val l = link.trim()
        val m = Regex("^https?://(?:[a-z.]*\\.)?ok\\.ru/(?:video|live|videoembed)/(\\d+)", RegexOption.IGNORE_CASE).find(l)
        if (m != null) return "https://ok.ru/videoembed/" + m.groupValues[1]
        for (r in ytId) r.find(l)?.let { return "https://www.youtube.com/watch?v=" + it.groupValues[1] }
        return l
    }

    // The stream written in a page, and its kind: on ok.ru, the live's list of pieces (HLS) first, then the
    // video's, then its DASH, then its best file; on YouTube, a live's list of pieces (hlsManifestUrl; a video that
    // is not live has none); on any other page, the first HLS or DASH address in it.
    fun fromPage(html: String): Pair<String, String>? {
        val t = plain(html)
        fun key(vararg k: String): String? {
            for (name in k) Regex("\"$name\"\\s*:\\s*\"(https?://[^\"]+)\"").find(t)?.let { return it.groupValues[1] }
            return null
        }
        key("hlsMasterPlaylistUrl", "hlsManifestUrl", "ondemandHls")?.let { return Pair(it, MimeTypes.APPLICATION_M3U8) }
        key("liveDashManifestUrl", "ondemandDash")?.let { return Pair(it, MimeTypes.APPLICATION_MPD) }
        for (q in listOf("full", "hd", "sd", "low", "lowest", "mobile")) {
            Regex("\"name\"\\s*:\\s*\"$q\"\\s*,\\s*\"url\"\\s*:\\s*\"(https?://[^\"]+)\"").find(t)?.let { return Pair(it.groupValues[1], "") }
        }
        Regex("https?://[^\"'\\s<>]+?\\.m3u8[^\"'\\s<>]*").find(t)?.let { return Pair(it.value, MimeTypes.APPLICATION_M3U8) }
        Regex("https?://[^\"'\\s<>]+?\\.mpd[^\"'\\s<>]*").find(t)?.let { return Pair(it.value, MimeTypes.APPLICATION_MPD) }
        return null
    }

    // A page's text with what hides an address undone: HTML's &quot; and the like, and the backslashes of text
    // written inside text (ok.ru writes the video's details as text inside its player's settings).
    fun plain(html: String): String {
        var t = html.replace("&quot;", "\"").replace("&#34;", "\"").replace("&#39;", "'").replace("&#x27;", "'")
            .replace("&apos;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
        repeat(3) { t = unslash(t) }
        return t
    }

    // One level of the backslashes of JSON text: \" \/ \\ and &.
    private fun unslash(s: String): String {
        if ('\\' !in s) return s
        val b = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length) {
                val n = s[i + 1]
                if (n == 'u' && i + 5 < s.length) {
                    val code = s.substring(i + 2, i + 6).toIntOrNull(16)
                    if (code != null) { b.append(code.toChar()); i += 6; continue }
                }
                when (n) {
                    '"', '/', '\\' -> { b.append(n); i += 2; continue }
                }
            }
            b.append(ch)
            i++
        }
        return b.toString()
    }

    // The site of an address, as a browser names it in Referer: "https://ok.ru/".
    private fun site(link: String): String = try { URL(link.trim()).let { it.protocol + "://" + it.host + "/" } } catch (_: Exception) { "" }

    // A page as text (two megabytes at most); "body" sends it as a form (POST). Null when it cannot be read.
    private fun get(url: String, ua: String, body: String?): String? {
        val k = URL(url).openConnection() as HttpURLConnection
        k.connectTimeout = 10000
        k.readTimeout = 10000
        k.setRequestProperty("User-Agent", ua)
        k.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        k.setRequestProperty("Referer", site(url))
        try {
            if (body != null) {
                k.requestMethod = "POST"
                k.doOutput = true
                k.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                k.outputStream.use { it.write(body.toByteArray()) }
            }
            if (k.responseCode >= 400) return null
            val out = java.io.ByteArrayOutputStream()
            k.inputStream.use { s ->
                val buf = ByteArray(16384)
                while (out.size() < 2_000_000) {
                    val r = s.read(buf)
                    if (r < 0) break
                    out.write(buf, 0, r)
                }
            }
            return out.toString("UTF-8")
        } finally {
            k.disconnect()
        }
    }
}
