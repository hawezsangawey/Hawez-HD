package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.app.Instrumentation
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom

// «مۆبایل وەک ڕیمۆت» (sample P3): the app opens a small web server on the home network; the TV shows a QR code
// of its address, and the phone's camera opens a remote and a keyboard (RemotePage.kt) in the phone's browser.
// No app on the phone and no server of ours: nothing goes past the home's router.
// Each start makes a new secret (the "t" in the address), and every request without it is refused, so another
// device on the same Wi-Fi cannot press the TV's keys. The keys reach the app's own screens only (Android lets
// no app press keys in another app); the volume works everywhere.
object PhoneRemote {
    private val Y = Color.parseColor("#FFD400")
    private val INK = Color.parseColor("#0A1A44")
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var server: ServerSocket? = null
    @Volatile private var secret = ""
    private val phones = HashMap<String, Long>()

    fun running() = server != null

    // The TV's address on the home network (Wi-Fi or cable).
    private fun address(): String? = try {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
    } catch (_: Exception) { null }

    internal fun start(c: Context): Boolean {
        if (server != null) return true
        val r = SecureRandom()
        secret = (1..10).map { "abcdefghjkmnpqrstuvwxyz23456789"[r.nextInt(31)] }.joinToString("")
        for (port in 8765..8770) {
            try {
                val s = ServerSocket(port, 8, InetAddress.getByName("0.0.0.0"))
                server = s
                val app = c.applicationContext
                Thread({ serve(app, s) }, "phone-remote").also { it.isDaemon = true }.start()
                return true
            } catch (_: Exception) {}
        }
        return false
    }

    fun stop() { val s = server; server = null; PlugWeb.forget(); try { s?.close() } catch (_: Exception) {}; synchronized(phones) { phones.clear() } }

    internal fun link(page: String = ""): String? { val ip = address() ?: return null; val s = server ?: return null; return "http://$ip:${s.localPort}/$page?t=$secret" }

    fun connected(): Int = synchronized(phones) { val now = SystemClock.elapsedRealtime(); phones.values.count { now - it < 120_000 } }

    private fun serve(c: Context, s: ServerSocket) {
        while (server === s) {
            val k = try { s.accept() } catch (_: Exception) { break }
            try { answer(c, k) } catch (_: Exception) {} finally { try { k.close() } catch (_: Exception) {} }
        }
    }

    private fun answer(c: Context, k: Socket) {
        k.soTimeout = 4000
        val inp = k.getInputStream().bufferedReader(Charsets.UTF_8)
        val first = inp.readLine() ?: return
        while (true) { val l = inp.readLine() ?: break; if (l.isEmpty()) break }
        val target = first.split(' ').getOrNull(1) ?: "/"
        val path = target.substringBefore('?')
        val q = target.substringAfter('?', "").split('&').mapNotNull {
            val i = it.indexOf('='); if (i <= 0) null else it.substring(0, i) to try { URLDecoder.decode(it.substring(i + 1), "UTF-8") } catch (_: Exception) { "" }
        }.toMap()
        val out = k.getOutputStream()
        fun send(code: String, type: String, body: String) {
            val b = body.toByteArray(Charsets.UTF_8)
            out.write(("HTTP/1.1 $code\r\nContent-Type: $type; charset=utf-8\r\nContent-Length: ${b.size}\r\n" +
                "Cache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII))
            out.write(b)
            out.flush()
        }
        // «Web Control» (PlugWeb.kt): the six digits, for a computer that has no camera.
        PlugWeb.enter(path, q, secret)?.let { send("200 OK", "text/html", it); return }
        if (q["t"] != secret || secret.isEmpty()) { send("403 Forbidden", "text/plain", "QR ـەکە لەسەر تیڤییەکە دووبارە بخوێنەوە"); return }
        synchronized(phones) { phones[k.inetAddress.hostAddress ?: "?"] = SystemClock.elapsedRealtime() }
        when (path) {
            "/" -> send("200 OK", "text/html", RemotePage.html(secret))
            "/k" -> send("200 OK", "text/plain", if (key(c, q["c"] ?: "")) "ok" else "no")
            "/s" -> send("200 OK", "text/plain", if (type(q["v"] ?: "")) "ok" else "no")
            else -> PlugWeb.answer(path, q, secret)?.let { (kind, body) -> send("200 OK", kind, body) } ?: send("404 Not Found", "text/plain", "")
        }
    }

    private val CODES = mapOf(
        "up" to KeyEvent.KEYCODE_DPAD_UP, "down" to KeyEvent.KEYCODE_DPAD_DOWN, "left" to KeyEvent.KEYCODE_DPAD_LEFT,
        "right" to KeyEvent.KEYCODE_DPAD_RIGHT, "ok" to KeyEvent.KEYCODE_DPAD_CENTER, "back" to KeyEvent.KEYCODE_BACK,
        "menu" to KeyEvent.KEYCODE_MENU, "chup" to KeyEvent.KEYCODE_CHANNEL_UP, "chdn" to KeyEvent.KEYCODE_CHANNEL_DOWN,
        "red" to KeyEvent.KEYCODE_PROG_RED, "green" to KeyEvent.KEYCODE_PROG_GREEN, "yellow" to KeyEvent.KEYCODE_PROG_YELLOW,
        "blue" to KeyEvent.KEYCODE_PROG_BLUE, "info" to KeyEvent.KEYCODE_INFO, "del" to KeyEvent.KEYCODE_DEL) +
        (0..9).associate { "$it" to KeyEvent.KEYCODE_0 + it }

    // One key from the phone. Runs on the server's thread.
    private fun key(c: Context, name: String): Boolean {
        val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        when (name) {
            "volup" -> { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI); return true }
            "voldn" -> { am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI); return true }
            "mute" -> {
                if (Build.VERSION.SDK_INT >= 23) am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI)
                else am.setStreamMute(AudioManager.STREAM_MUSIC, true)
                return true
            }
            "home" -> {
                main.post {
                    val to = if (LauncherInfo.active(c)) HomeActivity::class.java else MainActivity::class.java
                    try { c.startActivity(Intent(c, to).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) } catch (_: Exception) {}
                }
                return true
            }
        }
        val code = CODES[name] ?: return false
        // As if pressed on the remote, into the window in front (a menu or a window over the screen too).
        try { Instrumentation().sendKeyDownUpSync(code); return true } catch (_: Exception) {}
        // When that is not allowed, to the screen of the app in front.
        val a = PrayerAlert.front() ?: return false
        main.post {
            val t = SystemClock.uptimeMillis()
            a.dispatchKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
            a.dispatchKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
        }
        return true
    }

    // Words typed on the phone, put into the box being written in (a search, an address, a name).
    private fun type(s: String): Boolean {
        val a = PrayerAlert.front() ?: return false
        var done = false
        val lock = Object()
        main.post {
            val box = (a.currentFocus as? EditText) ?: RxKeyboard.last?.get()?.takeIf { it.isShown }
            if (box != null) { box.setText(s); box.setSelection(box.text.length); done = true }
            synchronized(lock) { lock.notifyAll() }
        }
        synchronized(lock) { lock.wait(1500) }
        return done
    }

    // The window on the TV: the QR code, three steps, how many phones are on it, and a way to stop it.
    fun show(a: Activity) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
            it.text = s; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); it.setTextColor(col)
            if (bold) it.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(it)
        }
        val ok = start(a)
        val url = if (ok) link() else null
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val win = LinearLayout(a)
        win.orientation = LinearLayout.VERTICAL
        win.layoutDirection = View.LAYOUT_DIRECTION_RTL
        win.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#122860"), Color.parseColor("#081230"))).also {
            it.cornerRadius = 16 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        win.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(px(18f), 0, px(18f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(word("📱 مۆبایل وەک ڕیمۆت", 17f, Color.WHITE, true))
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(word("PHONE REMOTE", 11f, 0xCCFFFFFF.toInt()))
        win.addView(bar, LinearLayout.LayoutParams(-1, px(46f)))
        win.addView(View(a).also { it.setBackgroundColor(Y) }, LinearLayout.LayoutParams(-1, px(2f)))

        val body = LinearLayout(a)
        body.gravity = Gravity.CENTER_VERTICAL
        body.setPadding(px(18f), px(16f), px(18f), px(16f))
        val m = url?.let { Qr.make(it) }
        if (m != null) {
            val q = ImageView(a)
            q.setImageDrawable(QrDrawable(m))
            q.setPadding(px(8f), px(8f), px(8f), px(8f))
            q.background = GradientDrawable().also { it.setColor(Color.WHITE); it.cornerRadius = 10 * dp }
            body.addView(q, LinearLayout.LayoutParams(px(170f), px(170f)))
        }
        val steps = LinearLayout(a)
        steps.orientation = LinearLayout.VERTICAL
        if (url == null) {
            steps.addView(word(if (ok) "تیڤییەکە بە Wi-Fi یان کێبڵ بە ئینتەرنێتی ماڵەوە پەیوەست نییە." else "نەکرایەوە، دووبارە هەوڵ بدەرەوە.", 15f))
        } else {
            for ((i, s) in listOf("مۆبایل و تیڤی لە یەک Wi-Fi بن", "بە کامێرای مۆبایل QR ـەکە بخوێنەوە", "ڕیمۆت و کیبۆرد لە مۆبایلەکە دەکرێتەوە").withIndex())
                steps.addView(word("${Hijri.kd(i + 1)}.  $s", 15f), LinearLayout.LayoutParams(-2, -2).also { it.bottomMargin = px(8f) })
            steps.addView(word("ئەپ دانانی ناوێت · تەنها لەناو ماڵەکەت کار دەکات", 12f, 0xB3FFFFFF.toInt()))
            val shown = word(url.substringBefore("?"), 12f, Y)
            shown.textDirection = View.TEXT_DIRECTION_LTR
            steps.addView(shown, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(4f) })
        }
        body.addView(steps, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(18f) })
        win.addView(body)

        val foot = LinearLayout(a)
        foot.gravity = Gravity.CENTER_VERTICAL
        foot.setPadding(px(18f), px(8f), px(18f), px(8f))
        foot.setBackgroundColor(0x4D000000)
        val count = word("", 13f, Color.parseColor("#2EE59D"))
        foot.addView(count, LinearLayout.LayoutParams(0, -2, 1f))
        val stopB = word("ڕاگرتن", 14f, Color.WHITE, true)
        stopB.gravity = Gravity.CENTER
        stopB.setPadding(px(18f), px(6f), px(18f), px(6f))
        val st = StateListDrawable()
        st.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().also { it.setColor(Y); it.cornerRadius = 10 * dp })
        st.addState(intArrayOf(), GradientDrawable().also { it.setColor(0x14FFFFFF); it.cornerRadius = 10 * dp; it.setStroke(px(1f), 0x4078AAFF) })
        stopB.background = st
        stopB.isFocusable = true
        stopB.setOnFocusChangeListener { _, has -> stopB.setTextColor(if (has) INK else Color.WHITE) }
        stopB.setOnClickListener { stop(); Toastish.say(a, "ڕیمۆتی مۆبایل ڕاگیرا"); d.dismiss() }
        foot.addView(stopB)
        win.addView(foot, LinearLayout.LayoutParams(-1, -2))

        val outer = FrameLayout(a)
        outer.setBackgroundColor(0x8C000008.toInt())
        val dm = a.resources.displayMetrics
        outer.addView(win, FrameLayout.LayoutParams(minOf((dm.widthPixels * .8f).toInt(), px(600f)), -2, Gravity.CENTER))
        d.setContentView(outer)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        val tick = object : Runnable {
            override fun run() {
                if (!d.isShowing) return
                val n = connected()
                count.text = if (n > 0) "● پەیوەستبوو: ${Hijri.kd(n)} مۆبایل" else "○ چاوەڕێی مۆبایل…"
                count.setTextColor(if (n > 0) Color.parseColor("#2EE59D") else 0xB3FFFFFF.toInt())
                main.postDelayed(this, 2000)
            }
        }
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        stopB.requestFocus()
        win.post(tick)
    }
}
