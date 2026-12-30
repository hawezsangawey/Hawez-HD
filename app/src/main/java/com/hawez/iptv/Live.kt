package com.hawez.iptv

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// What the server says besides the list (/status): the words to show while the service is under repair, and
// the words for a device that was sent away from its code. Read each time a list comes in, then every six hours
// (every two minutes while under repair): the server answers 100,000 asks a day on Cloudflare's free plan.
// With it come the words of the app changed in the panel (Words, Lang.kt), what is new (WhatsNew.kt)
// and the plugins written there (PlugHtml.kt).
// Also: the reminders of the guide, and the extra rows of the red button.
class Live(
    private val a: PlayerScreen,
    private val all: () -> List<Channel>,
    private val play: (Channel) -> Unit,
    private val kicked: (String) -> Unit
) {
    private val h = Handler(Looper.getMainLooper())
    private var repair: Dialog? = null
    private var asked = 0L
    private var started = false
    private var gamesShown = false
    private val prefs get() = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private val tick = object : Runnable {
        override fun run() {
            if (a.isFinishing || a.isDestroyed) return
            remind()
            // Settings → Features: a match about to start, and the row of the TV's home screen.
            if (repair == null) { MatchAlert.check(a, all(), a.onAir(), play); HomeRow.sync(a, all()); Scores.tick(a) }
            val every = if (repair != null) 2 * 60_000L else 6 * 60 * 60_000L
            if (SystemClock.elapsedRealtime() - asked >= every - 1000) check()
            h.postDelayed(this, 30_000L)
        }
    }

    // The rows the red button's window shows after the categories, and what each holds.
    // Multi-View is there when Settings → Features has it (MultiView.kt).
    val extras get() = listOf("📅 خشتەی بەرنامەکان", "⚽ یارییەکانی ئەمڕۆ") + if (Features.on(a, Features.MULTI)) listOf("🔲 Multi-View") else emptyList()
    fun counts(): List<Int> {
        val now = System.currentTimeMillis()
        return listOf(all().count { Epg.of(it, now).first != null }, Games.last.count { gameState(it.at, now) < 2 }) +
            if (Features.on(a, Features.MULTI)) listOf(MultiView.count(a)) else emptyList()
    }

    // A row of the red button's window past the categories; false when "i" is a category.
    fun pick(i: Int): Boolean {
        when (i) {
            0 -> Guide.show(a, all(), play)
            1 -> Games.fetch(a) { Games.show(a, it, all(), play) }
            2 -> if (Features.on(a, Features.MULTI)) MultiView.show(a, all(), play) else return false
            else -> return false
        }
        return true
    }

    // The guide's own key on remotes that have one.
    fun key(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_GUIDE) return false
        Guide.show(a, all(), play)
        return true
    }

    // A list came in: what follows it.
    fun loaded() {
        if (repair == null) a.hold(false)
        AutoStart.offer(a)
        Expiry.check(a)
        check()
        // Today's matches when the app opens, when Settings asks for that and there are some.
        Games.fetch(a) { g ->
            if (!gamesShown && prefs.getBoolean("games_start", false) && g.any { gameState(it.at, System.currentTimeMillis()) < 2 }) {
                gamesShown = true
                Games.show(a, g, all(), play)
            }
        }
        if (!started) { started = true; h.postDelayed(tick, 30_000L) }
    }

    fun check() {
        asked = SystemClock.elapsedRealtime()
        val code = prefs.getString("code", "") ?: ""
        val u = a.getString(R.string.api_url).trimEnd('/') + "/status?device=" + Access.deviceKey(a) + "&code=" + URLEncoder.encode(code, "UTF-8")
        Thread {
            val o = try {
                val c = URL(u).openConnection() as HttpURLConnection
                c.connectTimeout = 10000
                c.readTimeout = 10000
                try { JSONObject(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
            } catch (_: Exception) { null } ?: return@Thread
            a.runOnUiThread { if (!a.isFinishing && !a.isDestroyed) { Words.keep(a, o.optJSONObject("words")); WhatsNew.keep(a, o.optJSONArray("news")); PlugHtml.keep(a, o.optJSONArray("plugs")); said(o.optString("maint"), o.optString("kick")) } }
        }.start()
    }

    private fun said(maint: String, kick: String) {
        if (kick.isNotEmpty()) {
            // This device is out of its code: the code is forgotten here, and the code screen says why.
            prefs.edit().putString("code", "").apply()
            a.hold(true)
            kicked(if (kick == "-") "ئەم ئامێرە لە کۆدەکە دەرکرا" else kick)
            return
        }
        if (maint.isNotEmpty()) showRepair(maint) else if (repair != null) {
            repair?.dismiss()
            repair = null
            a.hold(false)
        }
    }

    // While the service is under repair: the words over everything, and no picture. Back leaves the app.
    private fun showRepair(words: String) {
        a.hold(true)
        val old = repair
        if (old != null) { (old.window?.decorView?.findViewWithTag<android.widget.TextView>("w"))?.text = words; return }
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setCancelable(false)
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER
        box.setPadding(Look.px(a, 40f), Look.px(a, 40f), Look.px(a, 40f), Look.px(a, 40f))
        box.addView(Look.text(a, "🛠", 64f, "#FFD400").also { it.gravity = Gravity.CENTER })
        box.addView(Look.text(a, "چاکسازی", 30f, "#FFE066", true).also { it.gravity = Gravity.CENTER })
        val w = Look.text(a, words, 22f, "#FFFFFF")
        w.gravity = Gravity.CENTER
        w.tag = "w"
        box.addView(w, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = Look.px(a, 14f) })
        box.addView(Look.text(a, "کاتێک تەواو بوو، خۆی دەگەڕێتەوە.", 16f, "#AAB6D3").also { it.gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).also { it.topMargin = Look.px(a, 18f) })
        d.setContentView(box)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.parseColor("#F2060E26")))
        d.setOnKeyListener { _, k, e ->
            if (k == KeyEvent.KEYCODE_BACK && e.action == KeyEvent.ACTION_UP) a.moveTaskToBack(true)
            true
        }
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        repair = d
    }

    // A programme that was marked in the guide is starting: does the viewer want it?
    private fun remind() {
        if (repair != null || !Reminders.on(a)) return
        for (r in Reminders.take(a, System.currentTimeMillis())) {
            val c = all().firstOrNull { it.url == r.url } ?: continue
            Ask.box(a, "⏰ " + r.title, "ئێستا لەسەر " + r.ch + " دەست پێدەکات.", null, "سەیرکردن") { play(c) }
        }
    }
}

// A channel that would not play is told to the server (once in ten minutes for the same channel): the panel
// shows the channels many devices could not open.
object Problems {
    private val told = HashMap<String, Long>()

    fun report(ctx: Context, c: Channel?, err: String) {
        if (c == null) return
        val now = SystemClock.elapsedRealtime()
        val last = told[c.url]
        if (last != null && now - last < 10 * 60_000L) return
        told[c.url] = now
        val p = ctx.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        val code = p.getString("code", "") ?: ""
        if (code.isEmpty()) return
        val body = JSONObject().put("code", code).put("device", Access.deviceKey(ctx)).put("ch", c.name.take(60))
            .put("err", err.removePrefix("ERROR_CODE_").take(40)).toString()
        val u = ctx.getString(R.string.api_url).trimEnd('/') + "/report"
        Thread {
            try {
                val k = URL(u).openConnection() as HttpURLConnection
                k.requestMethod = "POST"
                k.doOutput = true
                k.connectTimeout = 10000
                k.readTimeout = 10000
                k.setRequestProperty("content-type", "application/json")
                k.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                k.responseCode
                k.disconnect()
            } catch (_: Exception) {}
        }.start()
    }
}
