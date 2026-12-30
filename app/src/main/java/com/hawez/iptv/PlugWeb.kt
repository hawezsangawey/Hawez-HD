package com.hawez.iptv

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import org.json.JSONArray
import org.json.JSONObject
import java.lang.ref.WeakReference
import java.security.SecureRandom
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

// «Web Control»: the channels put in order, made favourites, hidden or played from the browser of a phone or a computer in the
// same home (PlugWebPage.kt), by the small server of the phone remote (PhoneRemote.kt), which passes these addresses on. The phone
// reads the QR code; a computer opens the short address and writes the six digits shown on the TV (eight wrong tries, and they are
// of no use until the window is opened again). Only names go to the browser, never a channel's link. What is changed is what Edit
// mode changes on the TV: this TV's own order, favourites and hidden channels, not the panel's list.
object PlugWeb {
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var code = ""
    private var wrong = 0
    private var screen: WeakReference<MainActivity>? = null

    fun forget() { code = "" }

    // Asked without the secret: the page for the six digits, or the way in when they are right. Null: not ours.
    fun enter(path: String, q: Map<String, String>, secret: String): String? {
        if (code.isEmpty() || q.containsKey("t") || path != "/" && path != "/in") return null
        if (path == "/") return PlugWebPage.enter("")
        synchronized(this) {
            if (q["c"] == code) { wrong = 0; return "<!doctype html><script>location.replace('/c?t=$secret')</script>" }
            if (++wrong >= 8) { code = ""; return PlugWebPage.enter("زۆر هەوڵ درا. لەسەر تیڤی Web Control دووبارە بکەرەوە.") }
        }
        return PlugWebPage.enter("کۆدەکە هەڵەیە")
    }

    // Asked with the secret: the kind of the answer and the answer, or null when the address is not ours.
    fun answer(path: String, q: Map<String, String>, secret: String): Pair<String, String>? = when (path) {
        "/c" -> "text/html" to PlugWebPage.html(secret)
        "/cl" -> "application/json" to on { list(it) }
        "/cm", "/cf", "/ch", "/cp" -> "text/plain" to on { a -> change(a, path, q) }
        else -> null
    }

    // Done on the app's own thread, on the screen of the channels.
    private fun on(f: (MainActivity) -> String): String {
        val a = PrayerAlert.front() as? MainActivity ?: return "away"
        var r = "slow"
        val done = CountDownLatch(1)
        main.post {
            r = try { if (a.editMode) "edit" else f(a) } catch (_: Exception) { "bad" }
            done.countDown()
        }
        done.await(4, TimeUnit.SECONDS)
        return r
    }

    // A channel's number for the browser is its place in the list as it came; another list came: the page asks for it again.
    private fun stamp(a: MainActivity) = System.identityHashCode(a.original).toString()

    private fun list(a: MainActivity): String {
        val at = java.util.IdentityHashMap<Channel, Int>()
        a.original.forEachIndexed { i, c -> at[c] = i }
        val f = Lists.favs(a)
        val h = a.ed.hidden()
        val l = JSONArray()
        for (c in a.master) {
            val i = at[c] ?: continue
            l.put(JSONArray().put(i).put(c.name).put(c.group).put(if (isRadio(c)) 1 else 0).put(if (c.pin) 1 else 0).put(if (c.url in f) 1 else 0).put(if (c.url in h) 1 else 0))
        }
        return JSONObject().put("v", stamp(a)).put("l", l).put("now", a.onAir?.let { at[it] } ?: -1).toString()
    }

    private fun change(a: MainActivity, path: String, q: Map<String, String>): String {
        if (q["v"] != stamp(a)) return "old"
        val c = a.original.getOrNull(q["i"]?.toIntOrNull() ?: -1) ?: return "old"
        when (path) {
            "/cm" -> {
                // Within its own category, as it stands in the whole list.
                val group = a.master.filter { it.group == c.group && isRadio(it) == isRadio(c) }
                a.master = ChannelOrder.place(a.master, group, setOf(c.url), q["to"]?.toIntOrNull() ?: return "bad") ?: return "bad"
                ChannelOrder.save(a.orderFile, a.master)
            }
            "/cf" -> Lists.toggleFav(a, c.url)
            "/ch" -> {
                val h = a.ed.hidden()
                a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).edit()
                    .putStringSet(Profiles.key(a, "hidden"), HashSet(if (c.url in h) h - c.url else h + c.url)).apply()
            }
            // A locked one asks for its PIN on the TV.
            "/cp" -> { a.playChannel(c); return "ok" }
        }
        screen = WeakReference(a)
        main.removeCallbacks(again)
        main.postDelayed(again, 700)
        return "ok"
    }

    // The list on the TV again, once the changes have stopped coming, in the category it was in.
    private val again = Runnable {
        val a = screen?.get() ?: return@Runnable
        if (a.isFinishing || a.isDestroyed || a.editMode) return@Runnable
        val g = a.groups.getOrNull(a.gi)
        a.rebuild()
        val i = a.groups.indexOf(g)
        if (i > 0) { a.gi = i; a.applyGroup() }
    }

    fun show(a: MainActivity) {
        val w = RxWin(a, "Web Control · ڕێکخستن لە مۆبایل یان کۆمپیوتەر", "Web", .8f, listOf(RxWin.NONE to "BACK گەڕانەوە (بەردەوام کار دەکات)"))
        val url = if (PhoneRemote.start(a)) PhoneRemote.link("c") else null
        if (url == null) {
            w.body.addView(w.word("تیڤییەکە بە Wi-Fi یان کێبڵ بە ئینتەرنێتی ماڵەوە پەیوەست نییە.", 16f), LinearLayout.LayoutParams(-1, w.px(80f)))
            w.show()
            return
        }
        val r = SecureRandom()
        synchronized(this) { code = (1..6).joinToString("") { r.nextInt(10).toString() }; wrong = 0 }
        val row = w.line()
        Qr.make(url)?.let { m ->
            val v = ImageView(a)
            v.setImageDrawable(QrDrawable(m))
            v.setPadding(w.px(8f), w.px(8f), w.px(8f), w.px(8f))
            v.background = GradientDrawable().also { it.setColor(Color.WHITE); it.cornerRadius = w.px(10f).toFloat() }
            row.addView(v, LinearLayout.LayoutParams(w.px(176f), w.px(176f)))
        }
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        fun add(s: String, sp: Float, c: Int = Color.WHITE, bold: Boolean = false, top: Float = 0f, ltr: Boolean = false) = w.word(s, sp, c, bold).also {
            if (ltr) it.textDirection = View.TEXT_DIRECTION_LTR
            col.addView(it, LinearLayout.LayoutParams(-2, -2).also { p -> p.topMargin = w.px(top) })
        }
        add("مۆبایل: بە کامێرا QR ـەکە بخوێنەوە", 16f, Color.WHITE, true)
        add("کۆمپیوتەر: ئەم ناونیشانە بکەرەوە و کۆدەکە بنووسە", 16f, Color.WHITE, true, 10f)
        add(url.substringBefore("/c?"), 17f, RxWin.YELLOW, true, 5f, true)
        add(code.chunked(3).joinToString(" "), 30f, RxWin.YELLOW, true, 2f, true)
        add("هەردووکیان دەبێت لە یەک Wi-Fi بن. گۆڕینەکان تەنها بۆ ئەم تیڤییەن.", 12f, 0xFFB9C0DA.toInt(), false, 8f)
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = w.px(18f) })
        w.body.addView(row, LinearLayout.LayoutParams(-1, -2))
        val foot = w.line()
        val n = w.word("", 14f, 0xFF2EE59D.toInt(), true)
        foot.addView(n, LinearLayout.LayoutParams(0, -2, 1f))
        val stop = w.word("ڕاگرتن", 15f, Color.WHITE, true)
        stop.setPadding(w.px(20f), w.px(7f), w.px(20f), w.px(7f))
        w.focusable(stop, listOf(stop))
        stop.setOnClickListener { PhoneRemote.stop(); a.say("Web Control ڕاگیرا"); w.d.dismiss() }
        foot.addView(stop)
        w.body.addView(foot, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = w.px(12f) })
        w.show(stop)
        val tick = object : Runnable {
            override fun run() {
                if (!w.d.isShowing) return
                val k = PhoneRemote.connected()
                n.text = if (k > 0) "● پەیوەستبوو: ${Hijri.kd(k)}" else "○ چاوەڕوانی…"
                Fonts.fit(n)
                main.postDelayed(this, 2000)
            }
        }
        main.post(tick)
    }
}
