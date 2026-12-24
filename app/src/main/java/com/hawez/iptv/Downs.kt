package com.hawez.iptv

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// The channels that do not play on this device now: they stand at the end of the list, pale, and go back to their
// own place when they work again. A channel is counted out only after its links have failed twice while the internet was
// there, so one short stop moves nothing. It comes back when it plays, when its server answers again (looked at every
// ten minutes while the app is open), or after twelve hours, to be tried anew. The order of the viewer (Edit) and
// the channels pinned in the panel are not touched. Kept in "kurdtv" as "downs": { link: when it went }.
object Downs {
    private const val KEY = "downs"
    private const val LOOK_MS = 10 * 60_000L
    private const val LONG_MS = 12 * 3_600_000L
    private val fails = HashMap<String, Int>()
    private var map: HashMap<String, Long>? = null
    private var looked = 0L
    private val main = Handler(Looper.getMainLooper())

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)

    private fun all(c: Context): HashMap<String, Long> = map ?: HashMap<String, Long>().also { m ->
        try { val o = JSONObject(prefs(c).getString(KEY, "{}") ?: "{}"); for (k in o.keys()) m[k] = o.optLong(k) } catch (_: Exception) {}
        map = m
    }

    private fun save(c: Context) = prefs(c).edit().putString(KEY, JSONObject(all(c) as Map<*, *>).toString()).apply()

    // The internet itself is there (Android has checked it), so a channel that fails is down by itself.
    @Suppress("DEPRECATION")
    internal fun online(c: Context): Boolean = try {
        val m = c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        if (Build.VERSION.SDK_INT >= 23) m.getNetworkCapabilities(m.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        else m.activeNetworkInfo?.isConnected == true
    } catch (_: Exception) { false }

    // Every link of the channel on air has failed.
    fun fail(c: Context, ch: Channel?) {
        if (ch == null || Premium.locked(ch.url) || !online(c)) return
        val n = (fails[ch.url] ?: 0) + 1
        fails[ch.url] = n
        if (n < 2 || all(c).containsKey(ch.url)) return
        all(c)[ch.url] = System.currentTimeMillis()
        save(c)
    }

    // It plays.
    fun ok(c: Context, ch: Channel?) {
        val u = ch?.url ?: return
        fails.remove(u)
        if (all(c).remove(u) != null) save(c)
    }

    fun links(c: Context): Set<String> = all(c).keys

    // The list with the channels that are down at its end, in their own order.
    fun last(c: Context, l: List<Channel>): List<Channel> {
        val d = all(c)
        if (d.isEmpty()) return l
        val (out, rest) = l.partition { it.url in d && !it.pin }
        return if (out.isEmpty() || rest.isEmpty()) l else rest + out
    }

    // Now and then (MainActivity.onMeters): do those that are down answer again? At most six at a time, away from the screen.
    fun look(c: Context, list: List<Channel>) {
        // How sharp each channel is, looked at every two days (QualityScan.kt).
        (c as? MainActivity)?.let { QualityScan.look(it, list) }
        val now = SystemClock.elapsedRealtime()
        if (now - looked < LOOK_MS) return
        looked = now
        val d = all(c)
        if (d.isEmpty() || list.isEmpty()) return
        val t = System.currentTimeMillis()
        val by = list.associateBy { it.url }
        // Gone from the list, or down for long: forgotten.
        if (d.entries.removeAll { it.key !in by || t - it.value > LONG_MS }) save(c)
        if (!online(c) || Guard.found(c) != null) return
        val ask = d.keys.mapNotNull { by[it] }.filter { it.url.startsWith("http") && it.drm.isEmpty() && !YouTube.of(it.url) && !Embed.of(it.url) }.shuffled().take(6)
        if (ask.isEmpty()) return
        val app = c.applicationContext
        Thread { for (ch in ask) if (answers(ch)) main.post { ok(app, ch) } }.start()
    }

    private fun answers(ch: Channel): Boolean = try {
        val k = URL(ch.url).openConnection() as HttpURLConnection
        k.connectTimeout = 6000
        k.readTimeout = 6000
        k.setRequestProperty("User-Agent", ch.agent.ifEmpty { "Mozilla/5.0" })
        if (ch.referer.isNotEmpty()) k.setRequestProperty("Referer", ch.referer)
        try {
            if (k.responseCode !in 200..299) false else {
                val b = ByteArray(2048)
                val n = k.inputStream.use { it.read(b) }
                // A list of pieces must be one, not a page that says there is nothing.
                n > 0 && (!ch.url.substringBefore('?').endsWith(".m3u8") || String(b, 0, n).contains("#EXTM3U"))
            }
        } finally { k.disconnect() }
    } catch (_: Exception) { false }
}
