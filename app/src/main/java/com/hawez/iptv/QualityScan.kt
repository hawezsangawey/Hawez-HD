package com.hawez.iptv

import android.content.Context
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.net.HttpURLConnection
import java.net.URL

// How sharp each channel is (the word in its row of the list, RowParts.kt), looked at by the app itself: every channel once in
// two days, one after the other, while a channel is watched. A link with several sizes (Auto) names them in its list: the
// highest is taken. Any other is only opened until its first piece says its size: nothing of it is drawn or heard.
// It waits while the channel on air is short of data, and does not work on a line that is paid by what is used (a SIM card),
// nor while a VPN or a capture app is found (Guard.kt).
@OptIn(UnstableApi::class)
object QualityScan {
    private const val AGENT = "Mozilla/5.0"
    private val main = Handler(Looper.getMainLooper())
    private var asked = 0L
    private var busy = false
    private var queue = ArrayDeque<Channel>()
    private var fresh = false
    private var drawn = 0L
    // The player that opens the links: no picture, no sound.
    private var player: ExoPlayer? = null
    private var http: DefaultHttpDataSource.Factory? = null
    private var told: ((Int) -> Unit)? = null
    private val late = Runnable { tell(0) }
    // The server of the channel on air, when a stream of it was just opened a second time.
    private var beside = ""

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("quality", Context.MODE_PRIVATE)
    private fun host(link: String) = try { URL(link.trim()).host.lowercase() } catch (_: Exception) { "" }

    // The servers that gave the channel on air no more when a second stream was opened: not opened beside it again.
    private fun single(c: Context): Set<String> = prefs(c).getStringSet("!single", null) ?: emptySet()

    // Called every two seconds with the whole list (Downs.look); looks once a minute whether there is work.
    fun look(a: MainActivity, list: List<Channel>) {
        val now = SystemClock.elapsedRealtime()
        if (asked == 0L) asked = now - 30_000
        if (busy || now - asked < 60_000) return
        asked = now
        if (list.isEmpty() || !may(a)) return
        val work = list.filter { !isRadio(it) && !Premium.locked(it.url) && !YouTube.of(it.url) && Quality.due(a, it) }.distinctBy { it.url }
        if (work.isEmpty()) return
        queue = ArrayDeque(work)
        busy = true
        fresh = false
        drawn = now
        next(a)
    }

    // Only where the list that shows it is used: the usual style, on a television or in a car.
    private fun may(a: MainActivity): Boolean = a.findViewById<View?>(R.id.panel) != null && Style2.of(a).isEmpty() && !Skins.on(a) && !IconeList.on(a) && !RxList.on(a) &&
        Guard.found(a) == null && Downs.online(a) &&
        (a.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager)?.isActiveNetworkMetered == false

    private fun next(a: MainActivity) {
        // The app went away: what is left is taken up when it is back.
        val air = a.exo()
        if (air == null || a.isDestroyed || !may(a)) return end(a)
        val short = a.onAir() != null && air.playWhenReady && air.playbackState == Player.STATE_BUFFERING
        if (beside.isNotEmpty()) {
            if (short || air.playbackState == Player.STATE_IDLE) prefs(a).edit().putStringSet("!single", single(a) + beside).apply()
            beside = ""
        }
        if (short) { main.postDelayed({ next(a) }, 5000); return }
        val now = SystemClock.elapsedRealtime()
        if (fresh && now - drawn > 60_000) { fresh = false; drawn = now; a.adapter.refresh() }
        val c = queue.removeFirstOrNull() ?: return end(a)
        link(a, c, listOf(c.url) + c.alts, 0)
    }

    private fun end(a: MainActivity) {
        busy = false
        told = null
        main.removeCallbacks(late)
        player?.release()
        player = null
        http = null
        if (fresh && !a.isDestroyed) a.adapter.refresh()
        fresh = false
    }

    // The channel's links in turn, until one tells.
    private fun link(a: MainActivity, c: Channel, all: List<String>, i: Int) {
        val l = all.getOrNull(i)
        if (l == null) { done(a, c, 0); return }
        fun after(h: Int) { if (h > 0) done(a, c, h) else link(a, c, all, i + 1) }
        when {
            Premium.locked(l) || YouTube.of(l) -> after(0)
            // A web page: the stream in it is found first (Embed.kt).
            Embed.of(l) -> Embed.find(l, c) { if (it == null) after(0) else read(a, c, it) { h -> after(h) } }
            else -> read(a, c, l) { h -> after(h) }
        }
    }

    private fun done(a: MainActivity, c: Channel, h: Int) {
        Quality.found(a, c, h)
        if (h > 0) fresh = true
        main.postDelayed({ next(a) }, if (beside.isEmpty()) 1000 else 4000)
    }

    // First what the link's own list says; when it says no size, or the link is no list, the stream itself.
    private fun read(a: MainActivity, c: Channel, l: String, after: (Int) -> Unit) {
        val path = l.substringBefore('?').lowercase()
        val list = path.endsWith(".m3u8") || path.endsWith(".mpd") || Kinds.mime(l).let { it == MimeTypes.APPLICATION_M3U8 || it == MimeTypes.APPLICATION_MPD }
        // A stream in one piece from the server of the channel on air: some give a code one line at a time.
        if (!list && a.onAir() != null) {
            val h = host(l)
            if (h.isNotEmpty() && h == a.onAir()?.let { host(it.url) }) {
                if (h in single(a)) { after(0); return }
                beside = h
            }
        }
        if (!l.startsWith("http", true) || !list && !Kinds.unknown(l)) { open(a, c, l, after); return }
        Thread {
            val said = try { ask(l, c) } catch (_: Exception) { null }
            main.post {
                when {
                    a.exo() == null || a.isDestroyed || said == null -> after(0)
                    said.first > 0 -> after(said.first)
                    c.drm.isNotEmpty() -> after(0)
                    else -> open(a, c, said.second, after)
                }
            }
        }.start()
    }

    // The highest size a list names, or 0 and the link to open: its best stream, or the link itself. Null: no answer.
    private fun ask(link: String, c: Channel): Pair<Int, String>? {
        var u = link
        for (hop in 0 until 5) {
            val k = URL(u).openConnection() as HttpURLConnection
            k.connectTimeout = 7000
            k.readTimeout = 7000
            k.instanceFollowRedirects = false
            k.setRequestProperty("User-Agent", c.agent.ifEmpty { if (Embed.of(c.url)) Embed.uaFor(c.url) else AGENT })
            if (c.referer.isNotEmpty()) k.setRequestProperty("Referer", c.referer)
            try {
                val code = k.responseCode
                val to = k.getHeaderField("Location")
                if (code in 300..399 && to != null) { u = URL(URL(u), to).toString(); continue }
                if (code >= 400) return null
                val out = java.io.ByteArrayOutputStream()
                val b = ByteArray(4096)
                k.inputStream.use { s ->
                    while (out.size() < 1_000_000) {
                        val n = s.read(b)
                        if (n < 0) break
                        out.write(b, 0, n)
                        // Not a list: a stream in one piece has no end.
                        if (out.size() >= 1024 && !isList(out.toString("UTF-8"))) return Pair(0, link)
                    }
                }
                val t = out.toString("UTF-8")
                if ("<MPD" in t) return Pair(Regex("\\bheight=\"(\\d+)\"").findAll(t).mapNotNull { it.groupValues[1].toIntOrNull() }.maxOrNull() ?: 0, link).also { if (Kinds.unknown(link)) Kinds.put(link, MimeTypes.APPLICATION_MPD) }
                if ("#EXTM3U" !in t) return Pair(0, link)
                if (Kinds.unknown(link)) Kinds.put(link, MimeTypes.APPLICATION_M3U8)
                return best(t, u, link)
            } finally { k.disconnect() }
        }
        return null
    }

    private fun isList(t: String) = t.take(1024).let { "#EXTM3U" in it || "<MPD" in it || "<?xml" in it }

    // Of a list of several streams (Auto): the highest of them.
    private fun best(t: String, base: String, link: String): Pair<Int, String> {
        var high = 0
        var rate = -1L
        var to = link
        val lines = t.lines().map { it.trim() }
        for ((i, s) in lines.withIndex()) {
            if (!s.startsWith("#EXT-X-STREAM-INF")) continue
            Regex("RESOLUTION=(\\d+)x(\\d+)", RegexOption.IGNORE_CASE).find(s)?.let { high = maxOf(high, lines(it.groupValues[1].toInt(), it.groupValues[2].toInt())) }
            val r = Regex("[:,]BANDWIDTH=(\\d+)").find(s)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
            val v = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") } ?: continue
            if (r > rate) { rate = r; to = URL(URL(base), v).toString() }
        }
        if (high == 0 && to != link && Kinds.unknown(to)) Kinds.put(to, MimeTypes.APPLICATION_M3U8)
        return Pair(high, to)
    }

    // A wide film picture (1920 × 800) counts as the size it is cut from (1080).
    private fun lines(w: Int, h: Int) = maxOf(h, minOf(w, 7680) * 9 / 16)

    private fun open(a: MainActivity, c: Channel, l: String, after: (Int) -> Unit) {
        val p = player ?: make(a).also { player = it }
        Embed.tell(http, c, AGENT)
        told = after
        main.removeCallbacks(late)
        main.postDelayed(late, 12_000)
        p.setMediaItem(mediaItem(l, c))
        p.prepare()
    }

    private fun tell(h: Int) {
        val t = told ?: return
        told = null
        main.removeCallbacks(late)
        player?.stop()
        player?.clearMediaItems()
        // After the player has finished telling what it was telling.
        main.post { if (busy) t(h) }
    }

    private fun make(a: MainActivity): ExoPlayer {
        val ds = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent(AGENT)
        http = ds
        val app = a.applicationContext
        val p = ExoPlayer.Builder(app)
            .setMediaSourceFactory(DefaultMediaSourceFactory(app).setDataSourceFactory(DefaultDataSource.Factory(app, ds)))
            .build()
        // Nothing is chosen to be played: the link is opened only until it says what is in it.
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        p.playWhenReady = false
        p.addListener(object : Player.Listener {
            override fun onTracksChanged(tracks: Tracks) {
                if (tracks.groups.isEmpty()) return
                var h = 0
                for (g in tracks.groups) if (g.type == C.TRACK_TYPE_VIDEO) for (i in 0 until g.length) g.getTrackFormat(i).let { h = maxOf(h, lines(it.width, it.height)) }
                tell(h)
            }

            override fun onPlayerError(error: PlaybackException) = tell(0)
        })
        return p
    }
}
