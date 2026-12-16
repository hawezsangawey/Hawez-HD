package com.hawez.iptv

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// How long each channel is watched, for the panel's list of the most watched channels and of who is watching
// now. The minutes are added up here and sent to the server (/stat) every two hours (fewer questions to the
// server, on Cloudflare's free plan), and when the app goes to the background. Only whole minutes go; what is left
// over waits for the next time.
object Watch {
    private const val EVERY = 2 * 60 * 60 * 1000L
    private val mins = HashMap<String, Double>()
    private val main = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var name = ""
    private var since = 0L
    private var ticking = false
    private val tick = object : Runnable {
        override fun run() {
            send()
            main.postDelayed(this, EVERY)
        }
    }

    // Minutes of a channel, rounded down; what is sent of them.
    fun whole(m: Double): Int = m.toInt()

    // A channel starts playing.
    fun play(ctx: Context, c: Channel) {
        app = ctx.applicationContext
        add()
        name = c.name.take(60)
        since = SystemClock.elapsedRealtime()
        if (!ticking) {
            ticking = true
            main.postDelayed(tick, EVERY)
        }
    }

    // The app goes to the background: nothing is playing any more.
    fun stop() {
        add()
        name = ""
        since = 0L
        main.removeCallbacks(tick)
        ticking = false
        send()
    }

    private fun add() {
        if (name.isEmpty() || since == 0L) return
        val now = SystemClock.elapsedRealtime()
        mins[name] = (mins[name] ?: 0.0) + (now - since) / 60000.0
        since = now
    }

    private fun send() {
        val ctx = app ?: return
        add()
        val code = ctx.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("code", "") ?: ""
        if (code.isEmpty()) return
        val w = JSONObject()
        for ((ch, m) in mins.entries.toList()) {
            val n = whole(m)
            if (n > 0) {
                w.put(ch, n)
                mins[ch] = m - n
            }
        }
        val body = JSONObject()
            .put("code", code).put("device", Access.deviceKey(ctx)).put("kind", Access.kind(ctx)).put("now", name).put("w", w)
        val api = ctx.getString(R.string.api_url).trimEnd('/')
        Thread {
            try {
                val c = URL("$api/stat").openConnection() as HttpURLConnection
                c.connectTimeout = 15000
                c.readTimeout = 15000
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("content-type", "application/json")
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                c.responseCode
                c.disconnect()
            } catch (_: Exception) {}
        }.start()
    }
}
