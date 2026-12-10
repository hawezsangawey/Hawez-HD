package com.hawez.iptv

import android.os.Handler
import android.os.Looper
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

// What kind of stream a link is, for links that do not say it in their address. The player knows a link by its
// ending: .m3u8 (HLS), .mpd (DASH), .ism (Smooth Streaming), or a file's (.ts, .mp4 ...); rtmp:// and rtsp:// by
// their start. A link like ".../live.php?id=5" or ".../user/pass/123" says nothing, and is played as a stream in one
// piece, as most such links are (a .ts stream). Only when the player cannot read it that way are its first bytes
// read here; what it is is kept for as long as the app is open, and the player is told (Drm.kt, mediaItem). So a
// link that already plays is never asked for one time more: some servers let a code have one line at a time.
object Kinds {
    // link -> its kind: a MimeTypes value, or "" for one the player reads by itself (a .ts stream, a file).
    private val seen = ConcurrentHashMap<String, String>()
    private val main = Handler(Looper.getMainLooper())
    private val known = listOf(".m3u8", ".mpd", ".ism", ".isml", "/manifest", ".ts", ".mp4", ".m4v", ".mkv", ".webm",
        ".flv", ".mov", ".avi", ".mp3", ".aac", ".m4a", ".ogg", ".opus", ".wav", ".flac")

    // What the player is to be told the link is; null to let it judge by the address.
    fun mime(link: String): String? = seen[link]?.ifEmpty { null }

    // A link whose kind is known from elsewhere: a stream found in a web page (Embed.kt).
    fun put(link: String, mime: String) { seen[link] = mime }

    // Whether a link says nothing of its kind: an http address whose path has none of the endings the player knows.
    fun unknown(link: String): Boolean {
        val l = link.trim().lowercase(Locale.ROOT)
        if (!l.startsWith("http://") && !l.startsWith("https://")) return false
        val path = l.substringBefore('?').substringBefore('#')
        return known.none { path.endsWith(it) }
    }

    // After the player could not read a link as a stream in one piece: true when it went to look at what the link
    // is; "again" is then told the link, to play it once more. Any other failure is left to the caller.
    fun retry(e: PlaybackException, link: String, c: Channel?, again: (String) -> Unit): Boolean =
        (e.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED ||
            e.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED) && ask(link, c, again)

    // Links that could not be read, and when: played as they are, and looked at again after a minute.
    private val failed = ConcurrentHashMap<String, Long>()
    // The links being looked at, and who waits for each.
    private val waiting = HashMap<String, MutableList<(String) -> Unit>>()

    // Looks at a link that does not say what it is, once: true when it went to look; "done" is told the link on the
    // main thread when that is known (also when it could not be read: the player then tries it as it is).
    fun ask(link: String, c: Channel?, done: (String) -> Unit): Boolean {
        if (seen.containsKey(link) || !unknown(link)) return false
        val t = failed[link]
        if (t != null && System.nanoTime() - t < 60_000_000_000L) return false
        synchronized(waiting) {
            val w = waiting[link]
            if (w != null) { w.add(done); return true }
            waiting[link] = mutableListOf(done)
        }
        Thread {
            val k = try { look(link, c) } catch (_: Exception) { null }
            if (k == null) failed[link] = System.nanoTime() else { seen[link] = k; failed.remove(link) }
            val all = synchronized(waiting) { waiting.remove(link) } ?: emptyList()
            main.post { all.forEach { it(link) } }
        }.start()
        return true
    }

    // The first two thousand bytes, and what the server says the stream is. A list of pieces starts #EXTM3U (HLS);
    // DASH and Smooth Streaming are XML of their own. Anything else is played as it is; null when it cannot be read.
    private fun look(link: String, c: Channel?): String? {
        var u = link
        // Up to three moves to another address, also from http to https and back.
        for (hop in 0 until 4) {
            val k = URL(u).openConnection() as HttpURLConnection
            k.connectTimeout = 6000
            k.readTimeout = 6000
            k.instanceFollowRedirects = false
            k.setRequestProperty("User-Agent", c?.agent?.ifEmpty { null } ?: "Mozilla/5.0")
            if (c != null && c.referer.isNotEmpty()) k.setRequestProperty("Referer", c.referer)
            try {
                val code = k.responseCode
                val next = k.getHeaderField("Location")
                if (code in 300..399 && next != null) { u = URL(URL(u), next).toString(); continue }
                if (code >= 400) return null
                val type = (k.contentType ?: "").lowercase(Locale.ROOT)
                val head = ByteArray(2048)
                var n = 0
                k.inputStream.use { s ->
                    while (n < head.size) {
                        val r = s.read(head, n, head.size - n)
                        if (r < 0) break
                        n += r
                    }
                }
                val text = String(head, 0, n, Charsets.UTF_8).trimStart('﻿', ' ', '\r', '\n', '\t')
                return when {
                    text.startsWith("#EXTM3U") || "mpegurl" in type -> MimeTypes.APPLICATION_M3U8
                    "<MPD" in text || "dash+xml" in type -> MimeTypes.APPLICATION_MPD
                    "<SmoothStreamingMedia" in text || "vnd.ms-sstr" in type -> MimeTypes.APPLICATION_SS
                    else -> ""
                }
            } finally {
                k.disconnect()
            }
        }
        return null
    }
}
