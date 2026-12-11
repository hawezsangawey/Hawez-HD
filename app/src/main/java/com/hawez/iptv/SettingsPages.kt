package com.hawez.iptv

import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.URL

// The sections of Settings that do more than keep a choice: the parental lock, the network test, the
// contacts, the update and "about". They draw into the page of SettingsScreen ("s").
class SettingsPages(private val s: SettingsScreen) {
    private val a = s.a
    private val main = Handler(Looper.getMainLooper())
    // Raised each time the page changes, so work started for an older page says nothing.
    @Volatile private var round = 0
    // The PIN was given while Settings is open: the locks may be changed.
    private var trusted = false

    fun stop() {
        round++
    }

    // Reads an address away from the screen and tells "then" the text, or null, on the screen.
    fun ask(address: String, then: (String?) -> Unit) {
        val mine = round
        Thread {
            val answer = try { read(address) } catch (_: Exception) { null }
            main.post { if (mine == round) then(answer) }
        }.start()
    }

    private fun read(address: String): String {
        val c = URL(address).openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 10000
        try {
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    // ---------------- the parental lock ----------------

    fun lock() {
        val pin = Lock.pin(a)
        val box = s.card()
        box.addView(s.text("بە PIN پۆلە دیاریکراوەکان دادەخرێن؛ کەناڵی ئەو پۆلانە بێ PIN ناکرێنەوە.", 15f, "#CFD8EE"))
        s.add(box, 12f)
        if (pin.isEmpty()) {
            s.add(s.button("دانانی PIN", 'y') {
                Lock.ask(a, "PINـێکی نوێ بنووسە (٤ ژمارە)") { typed ->
                    Lock.setPin(a, typed)
                    trusted = true
                    Lock.opened()
                    s.again()
                    true
                }
            })
            return
        }
        if (!trusted) {
            s.add(s.button("کردنەوە بە PIN بۆ گۆڕین", 'y') {
                Lock.ask(a, "PIN بنووسە") { typed ->
                    val ok = typed == Lock.pin(a)
                    if (ok) { trusted = true; Lock.opened(); s.again() }
                    ok
                }
            })
            return
        }
        val closed = HashSet(Lock.closed(a))
        val all = s.groups()
        if (all.isEmpty()) s.note("هیچ پۆلێک نییە.")
        for (g in all) {
            s.add(s.option(g, listOf("کراوە", "داخراو 🔒"), if (g in closed) 1 else 0) {
                if (it == 1) closed.add(g) else closed.remove(g)
                Lock.setClosed(a, closed)
            }, 8f)
        }
        s.add(s.button("گۆڕینی PIN") {
            Lock.ask(a, "PINـی نوێ بنووسە") { typed ->
                Lock.setPin(a, typed)
                Lock.setClosed(a, closed)
                true
            }
        }, 14f)
        s.add(s.button("لابردنی PIN و کردنەوەی هەموو پۆلەکان", 'r') {
            Lock.setPin(a, "")
            s.again()
        }, 8f)
    }

    // ---------------- the network ----------------

    fun network() {
        val kind = netKind(a)
        val box = s.card()
        box.orientation = LinearLayout.HORIZONTAL
        box.gravity = Gravity.CENTER_VERTICAL
        val icon = ImageView(a)
        val ni = NetIcon()
        ni.kind = kind
        icon.setImageDrawable(ni)
        box.addView(icon, LinearLayout.LayoutParams(s.px(34f), s.px(34f)))
        val words = s.text(netWords(a, kind, true), 18f, "#FFFFFF", true)
        box.addView(words, LinearLayout.LayoutParams(s.wrap, s.wrap).also { it.marginStart = s.px(12f) })
        s.add(box, 12f)

        val meter = s.card()
        meter.gravity = Gravity.CENTER_HORIZONTAL
        val speed = s.text("—", 44f, "#FFD400", true)
        speed.textDirection = View.TEXT_DIRECTION_LTR
        meter.addView(speed)
        meter.addView(s.text("Mbps", 14f, "#AAB6D3"))
        val ping = s.text("", 15f, "#CFD8EE")
        meter.addView(ping, s.lp(s.wrap, top = 6f))
        val advice = s.text("", 15f, "#FFFFFF")
        advice.gravity = Gravity.CENTER
        meter.addView(advice, s.lp(s.wrap, top = 6f))
        s.add(meter, 10f)

        lateinit var go: TextView
        go = s.button("دەستپێکردنی تاقیکردنەوە", 'y') {
            go.isEnabled = false
            go.text = "خەریکی تاقیکردنەوەیە…"
            Fonts.fit(go)
            advice.text = ""
            test(speed, ping) { mbps ->
                go.isEnabled = true
                go.text = "دووبارە تاقیکردنەوە"
                Fonts.fit(go)
                advice.text = when {
                    mbps == null -> "تاقیکردنەوە سەرکەوتوو نەبوو، ئینتەرنێت بپشکنە"
                    mbps >= 25 -> "بەسە بۆ 4K ✓"
                    mbps >= 8 -> "بەسە بۆ FHD 1080p ✓"
                    mbps >= 5 -> "بەسە بۆ HD 720p"
                    else -> "خاوە؛ Buffer لە «لێدەر و پەخش» بکە «زۆر»"
                }
                Fonts.fit(advice)
            }
        }
        s.add(go)
        s.note("تاقیکردنەوەکە نزیکەی ٨ چرکە دەخایەنێت و هەندێک داتا بەکاردەهێنێت.")
    }

    // Ping to the app's server (the best of three), then a download for up to eight seconds.
    private fun test(speed: TextView, ping: TextView, done: (Double?) -> Unit) {
        val mine = round
        val api = a.getString(R.string.api_url).trimEnd('/') + "/app"
        fun ui(f: () -> Unit) = main.post { if (mine == round) f() }
        Thread {
            var best = Long.MAX_VALUE
            for (i in 0 until 3) {
                val t0 = SystemClock.elapsedRealtime()
                try { read(api); best = minOf(best, SystemClock.elapsedRealtime() - t0) } catch (_: Exception) {}
            }
            ui {
                ping.text = if (best == Long.MAX_VALUE) "Ping: —" else "Ping: $best ms"
                Fonts.fit(ping)
            }
            var got = 0L
            val start = SystemClock.elapsedRealtime()
            var shown = start
            try {
                val c = URL("https://speed.cloudflare.com/__down?bytes=200000000").openConnection() as HttpURLConnection
                c.connectTimeout = 10000
                c.readTimeout = 10000
                try {
                    val input = c.inputStream
                    val buf = ByteArray(64 * 1024)
                    while (mine == round) {
                        val n = input.read(buf)
                        if (n < 0) break
                        got += n
                        val now = SystemClock.elapsedRealtime()
                        if (now - shown > 300) {
                            shown = now
                            val m = got * 8.0 / ((now - start) / 1000.0) / 1e6
                            ui { speed.text = String.format(java.util.Locale.US, "%.1f", m) }
                        }
                        if (now - start > 8000) break
                    }
                } finally {
                    c.disconnect()
                }
            } catch (_: Exception) {}
            val secs = (SystemClock.elapsedRealtime() - start) / 1000.0
            val mbps = if (got < 100_000 || secs <= 0) null else got * 8.0 / secs / 1e6
            ui {
                speed.text = if (mbps == null) "—" else String.format(java.util.Locale.US, "%.1f", mbps)
                done(mbps)
            }
        }.start()
    }

    // ---------------- the contacts ----------------

    fun contact() {
        val c = M3u.contact
        val cards = ArrayList<View>()
        for (k in CONTACTS) {
            val raw = (c[k.key] ?: "").trim()
            if (raw.isEmpty()) continue
            val link = contactLink(k.key, raw) ?: continue
            cards.add(qrCard(k.name, k.color, k.short, contactShown(k.key, raw), link))
        }
        if (cards.isEmpty()) {
            val box = s.card()
            box.addView(s.text("هێشتا زانیاری پەیوەندی دانەنراوە.", 16f, "#CFD8EE"))
            s.add(box, 12f)
            return
        }
        s.note("بە کامێرای مۆبایلەکەت QRـەکە بخوێنەرەوە.")
        var row: LinearLayout? = null
        for ((i, v) in cards.withIndex()) {
            if (!s.big || i % 3 == 0) {
                row = LinearLayout(a)
                s.add(row, 10f)
            }
            row!!.addView(v, LinearLayout.LayoutParams(0, s.wrap, 1f).also { if (i % 3 != 0 && s.big) it.marginStart = s.px(10f) })
        }
        // On a television the last row keeps its cards the same width as the others.
        if (s.big && cards.size % 3 != 0) repeat(3 - cards.size % 3) { row!!.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f).also { it.marginStart = s.px(10f) }) }
        val hours = c["h"] ?: ""
        val place = c["p"] ?: ""
        if (hours.isNotEmpty() || place.isNotEmpty()) {
            val box = s.card()
            if (hours.isNotEmpty()) box.addView(s.text("کاتی کار: $hours", 15f, "#FFFFFF"))
            if (place.isNotEmpty()) box.addView(s.text("شوێن: $place", 15f, "#FFFFFF"))
            s.add(box, 10f)
        }
    }

    private fun qrCard(name: String, color: String, short: String, shown: String, link: String): View {
        val box = s.card()
        box.gravity = Gravity.CENTER_HORIZONTAL
        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        val mark = s.text(short, 12f, "#FFFFFF", true)
        mark.gravity = Gravity.CENTER
        mark.background = s.shape(color, 7f)
        head.addView(mark, LinearLayout.LayoutParams(s.px(28f), s.px(24f)))
        head.addView(s.text(name, 16f, "#FFFFFF", true), LinearLayout.LayoutParams(s.wrap, s.wrap).also { it.marginStart = s.px(8f) })
        box.addView(head)
        val m = Qr.make(link)
        if (m != null) {
            val q = ImageView(a)
            q.setImageDrawable(QrDrawable(m))
            box.addView(q, LinearLayout.LayoutParams(s.px(130f), s.px(130f)).also { it.topMargin = s.px(8f) })
        }
        val t = s.text(shown, 14f, "#FFD400", true)
        t.textDirection = View.TEXT_DIRECTION_LTR
        t.maxLines = 1
        box.addView(t, LinearLayout.LayoutParams(s.wrap, s.wrap).also { it.topMargin = s.px(6f) })
        // On a phone the card opens the app itself.
        s.focusable(box, s.shape("#12FFFFFF", 18f, color, 1.5f), s.shape("#26FFFFFF", 18f, "#FFFFFF", 2.5f))
        box.setOnClickListener {
            try { a.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(link))) } catch (_: Exception) {}
        }
        return box
    }

    // ---------------- the update and "about" ----------------

    fun update() {
        @Suppress("DEPRECATION")
        val installed = try { a.packageManager.getPackageInfo(a.packageName, 0).versionCode } catch (_: Exception) { 0 }
        val box = s.card()
        box.addView(s.text("وەشانی ئێستا", 13f, "#AAB6D3"))
        box.addView(s.text("1.$installed", 26f, "#FFFFFF", true))
        val state = s.text("", 15f, "#CFD8EE")
        box.addView(state, s.lp(top = 6f))
        val go = s.button("نوێکردنەوە", 'y') { s.dialog.dismiss(); UpdateNotice.check(a) }
        go.visibility = View.GONE
        val look = s.button("پشکنین بۆ وەشانی نوێ") {}
        look.setOnClickListener {
            state.text = "خەریکی پشکنینە…"
            Fonts.fit(state)
            ask(a.getString(R.string.api_url).trimEnd('/') + "/app") { answer ->
                val up = if (answer == null) null else newerThan(installed, answer)
                state.text = when {
                    answer == null -> "نەتوانرا پشکنین بکرێت، ئینتەرنێت بپشکنە"
                    up == null -> "نوێترین وەشانت هەیە ✓"
                    else -> "وەشانی 1.${up.version} بەردەستە"
                }
                Fonts.fit(state)
                go.visibility = if (up != null) View.VISIBLE else View.GONE
            }
        }
        s.add(box, 12f)
        s.add(look)
        s.add(go)
    }

    fun about() {
        val box = s.card()
        box.gravity = Gravity.CENTER_HORIZONTAL
        val mark = ImageView(a)
        mark.setImageResource(R.drawable.logo_h)
        box.addView(mark, LinearLayout.LayoutParams(s.px(70f), s.px(65f)).also { it.topMargin = s.px(6f) })
        box.addView(s.text("Hawez HD", 26f, "#FFFFFF", true), LinearLayout.LayoutParams(s.wrap, s.wrap).also { it.topMargin = s.px(8f) })
        val version = try { a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
        for (line in listOf("وەشان $version", "ئامێر: " + Access.deviceTag(a), Build.MANUFACTURER + " " + Build.MODEL, "Android " + Build.VERSION.RELEASE)) {
            val t = s.text(line, 15f, "#CFD8EE")
            t.gravity = Gravity.CENTER
            t.typeface = Typeface.DEFAULT
            box.addView(t, LinearLayout.LayoutParams(s.wrap, s.wrap).also { it.topMargin = s.px(4f) })
        }
        // FFmpeg plays the sound that Android cannot (build.gradle.kts); its licence asks that it be named.
        val ff = s.text("This app uses FFmpeg (ffmpeg.org), licensed under the LGPL 2.1.", 12f, "#8F9BB8")
        ff.gravity = Gravity.CENTER
        ff.typeface = Typeface.DEFAULT
        box.addView(ff, LinearLayout.LayoutParams(s.wrap, s.wrap).also { it.topMargin = s.px(12f) })
        s.add(box, 12f)
    }
}
