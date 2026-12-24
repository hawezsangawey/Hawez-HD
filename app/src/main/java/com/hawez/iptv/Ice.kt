package com.hawez.iptv

import android.content.Context
import android.os.SystemClock
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

// «سڕکردن»: when a VPN or a capture app is used (Guard.kt) the app gives nothing for five minutes; the second time for a day;
// the third time, and each after it, for a week. One use is one time, however long it lasts. It is kept here and on the
// server (ice.js), which knows the device also after the app was deleted, and which has the last word: a device let go in
// the panel is let go here within ten minutes.
object Ice {
    private val SPAN = longArrayOf(5 * 60_000L, 86_400_000L, 7 * 86_400_000L)
    @Volatile private var busy = false
    private var asked = 0L
    private var tries = 0
    // Since when nothing stands in the way: a VPN that drops and comes back by itself is still the same use.
    private var clear = 0L

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)

    // How long it is still frozen (ms); 0 when it is not. A clock put back does not make it longer than its span.
    fun left(c: Context): Long {
        val p = prefs(c)
        val l = p.getLong("ice_until", 0L) - System.currentTimeMillis()
        if (l <= 0) return 0
        val most = SPAN[(p.getInt("ice_n", 1) - 1).coerceIn(0, 2)]
        if (l > most + 60_000) { p.edit().putLong("ice_until", System.currentTimeMillis() + most).apply(); return most }
        return l
    }

    // A VPN ("vpn") or a capture app ("tool") is there now.
    fun seen(c: Context, why: String) {
        clear = 0L
        val p = prefs(c)
        if (!p.getBoolean("ice_in", false)) {
            val e = p.edit().putBoolean("ice_in", true)
            if (left(c) == 0L) {
                val n = p.getInt("ice_n", 0) + 1
                e.putInt("ice_n", n).putLong("ice_until", System.currentTimeMillis() + SPAN[minOf(n, 3) - 1]).putString("ice_due", why)
                // Told at once, also when the server was just asked.
                asked = 0L
                tries = 0
            }
            e.apply()
        }
        tell(c)
    }

    // Nothing is there now.
    fun gone(c: Context) {
        val p = prefs(c)
        if (p.getBoolean("ice_in", false)) {
            val now = SystemClock.elapsedRealtime()
            if (clear == 0L) clear = now
            if (now - clear > 60_000) { clear = 0L; p.edit().putBoolean("ice_in", false).apply() }
        }
        if (left(c) > 0 || p.contains("ice_due")) tell(c)
    }

    // What the viewer reads while it is frozen; null when it is not.
    fun words(c: Context): String? {
        val l = left(c)
        if (l == 0L) return null
        val s = (l + 999) / 1000
        val rest = when {
            s < 3600 -> String.format(Locale.US, "%d:%02d", s / 60, s % 60)
            s < 86_400 -> "${s / 3600} کاتژمێر و ${s % 3600 / 60} خولەک"
            else -> "${s / 86_400} ڕۆژ و ${s % 86_400 / 3600} کاتژمێر"
        }
        val next = when (prefs(c).getInt("ice_n", 1)) {
            1 -> "\nجاری دووەم یەک ڕۆژ، و جاری سێیەم یەک هەفتە سڕ دەکرێت"
            2 -> "\nجاری داهاتوو یەک هەفتە سڕ دەکرێت"
            else -> ""
        }
        return "ئەپەکە سڕکراوە، چونکە VPN یان ئەپی Sniffer بەکارهات\nماوە: $rest$next"
    }

    // What the server said of this device: how many times, and how many seconds are left.
    fun take(c: Context, o: JSONObject) {
        val left = o.optLong("left", 0L)
        prefs(c).edit().putInt("ice_n", o.optInt("n", 0)).putLong("ice_until", if (left > 0) System.currentTimeMillis() + left * 1000 else 0L).remove("ice_due").apply()
    }

    // Tells the server of a new time (at once, and when it did not answer three times more, a minute between), or asks how it
    // stands; that, and what still could not be told, each ten minutes.
    private fun tell(c: Context) {
        val app = c.applicationContext
        val due = prefs(app).getString("ice_due", null)
        val now = SystemClock.elapsedRealtime()
        if (busy || asked != 0L && now - asked < (if (due != null && tries < 4) 60_000L else 600_000L)) return
        if (due == null && left(app) == 0L) return
        asked = now
        tries++
        busy = true
        Thread {
            try { ask(app, due, false) } catch (_: Exception) {}
            busy = false
        }.start()
    }

    private fun ask(c: Context, due: String?, again: Boolean) {
        val code = (prefs(c).getString("code", "") ?: "").trim().uppercase(Locale.ROOT)
        val k = URL(c.getString(R.string.api_url).trimEnd('/') + "/strike?" + Access.who(c) + "&code=" + java.net.URLEncoder.encode(code, "UTF-8") +
            (if (due == null) "&ask=1" else "&why=$due")).openConnection() as HttpURLConnection
        k.requestMethod = "POST"
        k.connectTimeout = 8000
        k.readTimeout = 8000
        Seal.sign(k, "/strike", code, Access.deviceKey(c))
        try {
            val status = k.responseCode
            val o = JSONObject((if (status < 400) k.inputStream else k.errorStream)?.bufferedReader()?.use { it.readText() } ?: "{}")
            if (status == 401 && !again && o.has("now")) {
                Seal.skew = o.optLong("now") - System.currentTimeMillis() / 1000
                return ask(c, due, true)
            }
            // A new time that came while this was on its way is still to be told.
            if (status == 200 && o.optBoolean("ok") && prefs(c).getString("ice_due", null) == due) take(c, o)
        } finally { k.disconnect() }
    }
}
