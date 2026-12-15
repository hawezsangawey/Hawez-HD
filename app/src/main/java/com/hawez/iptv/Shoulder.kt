package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Calendar
import java.util.TimeZone
import org.json.JSONObject
import com.hawez.iptv.ShoulderLook.GOLD
import com.hawez.iptv.ShoulderLook.GREEN
import com.hawez.iptv.ShoulderLook.text

// «شانی ئاینی»: on the channels the panel chose (shoulder.js), the picture is made smaller into the top right, and
// round it (ShoulderLook.kt): on the left, in a glass card, the prayer times of the panel's city with the Hijri date,
// a gold crescent filling up to the next call, and the Telegram channel; under the picture, the panel's lines one
// after another (dhikr, verses, hadith…) with their kind (it follows the line: «فەرموودە» for a hadith), and under
// that the running line of the panel's notices («ئاگاداری») with the clock. At a prayer's time, for a minute, the line
// says it is the time of that call. Only the picture is made smaller: the info bar keeps its size, over everything.
// It stays while the channel list is open over the picture (OK), not only on the whole screen.
// The panel's settings are asked for every half hour, its notices every ten minutes.
object Shoulder {
    private val NAMES = listOf("بەیانی", "خۆرهەڵاتن", "نیوەڕۆ", "عەسر", "ئێوارە", "خەوتنان")
    private val KINDS = mapOf("zikr" to "زیکر", "ayah" to "ئایەت", "hadith" to "فەرموودە", "dua" to "دوعا", "name" to "ناوەکانی خوا", "other" to "")
    private val h = Handler(Looper.getMainLooper())
    private var asked = 0L
    private var notesAt = 0L
    private var notes = ""
    private var view: FrameLayout? = null
    private var box: ViewGroup? = null
    private var boxBack: android.graphics.drawable.Drawable? = null
    var shown = false
        private set
    private var owner: Activity? = null
    private var line = 0
    private var lineAt = 0L
    private var said = ""
    private var u = 1f
    private lateinit var rows: List<Pair<TextView, TextView>>
    private lateinit var date: TextView
    private lateinit var moon: Crescent
    private lateinit var left: TextView
    private lateinit var leftFor: TextView
    private lateinit var tg: LinearLayout
    private lateinit var tgName: TextView
    private lateinit var kind: TextView
    private lateinit var main: TextView
    private lateinit var run: RunLine
    private lateinit var clock: TextView

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private fun cfg(c: Context): JSONObject? = try { JSONObject(prefs(c).getString("sh_cfg", "") ?: "") } catch (_: Exception) { null }

    // Whether this channel gets the shoulder now: the panel turned it on and chose it, and the picture is the TV's
    // (the whole screen, or under the channel list).
    private fun wanted(c: Context, ch: Channel?, full: Boolean): Boolean {
        val o = cfg(c) ?: return false
        if (!full || ch == null || isRadio(ch) || !o.optBoolean("on")) return false
        val l = o.optJSONArray("chans") ?: return false
        for (i in 0 until l.length()) if (l.optString(i) == ch.url) return true
        return false
    }

    // Called when the channel changes and when the screen goes full or not.
    fun place(a: Activity, ch: Channel?, full: Boolean) {
        refresh(a, ch, full)
        // A screen made anew (a new look, say) has views of its own.
        if (shown && owner !== a) close()
        if (wanted(a, ch, full)) open(a) else close()
    }

    private fun refresh(a: Activity, ch: Channel?, full: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (asked != 0L && now - asked < 30 * 60_000L) return
        asked = now
        val api = a.getString(R.string.api_url).trimEnd('/')
        Thread {
            try {
                val c = URL("$api/shoulder").openConnection() as HttpURLConnection
                c.connectTimeout = 10000
                c.readTimeout = 10000
                val t = c.inputStream.bufferedReader().use { it.readText() }
                c.disconnect()
                JSONObject(t)
                prefs(a).edit().putString("sh_cfg", t).apply()
                a.runOnUiThread { if (!a.isFinishing) { if (wanted(a, ch, full)) { close(); open(a) } else close() } }
            } catch (_: Exception) {
                // No answer: what was kept stays, and the server is asked again next time.
                asked = 0L
            }
        }.start()
    }

    // The panel's notices now, for the running line: their titles and words, one after another.
    private fun askNotes(a: Activity) {
        val now = SystemClock.elapsedRealtime()
        if (notesAt != 0L && now - notesAt < 10 * 60_000L) return
        notesAt = now
        val api = a.getString(R.string.api_url).trimEnd('/')
        val code = prefs(a).getString("code", "") ?: ""
        val kind = Access.kind(a)
        Thread {
            try {
                val c = URL("$api/notes?code=" + URLEncoder.encode(code, "UTF-8") + "&kind=" + kind).openConnection() as HttpURLConnection
                c.connectTimeout = 10000
                c.readTimeout = 10000
                val got = try { readNotices(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
                notes = got.filter { !it.pm }.map { listOf(it.title, it.text).filter { s -> s.isNotEmpty() }.joinToString(": ") }
                    .filter { it.isNotEmpty() }.joinToString("   ◆   ")
            } catch (_: Exception) { notesAt = 0L }
        }.start()
    }

    private fun open(a: Activity) {
        if (shown) return
        val vb = a.findViewById<FrameLayout>(R.id.videoBox) ?: return
        val parent = vb.parent as? ViewGroup ?: return
        val sw = a.resources.displayMetrics.widthPixels.coerceAtLeast(1)
        u = sw / 960f
        fun px(v: Float) = (v * u).toInt()
        fun sz(v: Float) = v * u

        val root = FrameLayout(a)
        root.isClickable = false
        root.background = StarBack(px(60f))

        // ---- the glass card on the left: the times, the crescent, Telegram
        val side = LinearLayout(a)
        side.orientation = LinearLayout.VERTICAL
        side.layoutDirection = View.LAYOUT_DIRECTION_RTL
        side.background = ShoulderLook.glass(sz(20f), px(1.5f).coerceAtLeast(1))
        side.setPadding(px(11f), px(11f), px(11f), px(11f))
        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        head.addView(text(a, sz(20f), GOLD).also { it.text = "☪" })
        head.addView(text(a, sz(17f), Color.WHITE).also { it.text = "کاتەکانی بانگ" }, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(8f) })
        side.addView(head)
        date = text(a, sz(12f), GOLD)
        side.addView(date, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(3f); it.bottomMargin = px(6f) })
        rows = NAMES.map { n ->
            val r = LinearLayout(a)
            r.layoutDirection = View.LAYOUT_DIRECTION_RTL
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(px(11f), px(6f), px(11f), px(6f))
            val name = text(a, sz(15f), Color.WHITE)
            name.text = n
            val time = text(a, sz(15f), Color.WHITE, true)
            r.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(time)
            side.addView(r, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(2f) })
            Pair(name, time)
        }
        val ring = FrameLayout(a)
        moon = Crescent(a)
        ring.addView(moon, FrameLayout.LayoutParams(-1, -1))
        val mid = LinearLayout(a)
        mid.orientation = LinearLayout.VERTICAL
        mid.gravity = Gravity.CENTER_HORIZONTAL
        left = text(a, sz(27f), Color.WHITE, true)
        leftFor = text(a, sz(12f), GOLD)
        mid.addView(left)
        mid.addView(leftFor, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(3f) })
        ring.addView(mid, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        ring.addView(text(a, sz(15f), 0xFFF2D27A.toInt()).also { it.text = "☪" }, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM))
        side.addView(ring, LinearLayout.LayoutParams(-1, 0, 1f).also { it.topMargin = px(6f) })
        tg = LinearLayout(a)
        tg.layoutDirection = View.LAYOUT_DIRECTION_LTR
        tg.gravity = Gravity.CENTER
        tg.background = ShoulderLook.round(0x242AABEE, sz(12f), 0x732AABEE, px(1f).coerceAtLeast(1))
        tg.setPadding(px(10f), px(6f), px(10f), px(6f))
        tg.addView(TgMark(a), LinearLayout.LayoutParams(px(18f), px(18f)))
        tgName = text(a, sz(14f), 0xFFE8F1EC.toInt(), true)
        tg.addView(tgName, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(7f) })
        side.addView(tg, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(8f) })

        // ---- under the picture: the card of the line, and the running line of notices
        val cg = LinearLayout(a)
        cg.layoutDirection = View.LAYOUT_DIRECTION_RTL
        cg.gravity = Gravity.CENTER_VERTICAL
        cg.background = ShoulderLook.card(sz(16f), px(1f).coerceAtLeast(1))
        cg.setPadding(px(16f), 0, px(16f), 0)
        kind = text(a, sz(13f), GREEN)
        kind.background = ShoulderLook.goldBar(sz(12f))
        kind.setPadding(px(12f), px(3f), px(12f), px(3f))
        main = text(a, sz(28f), Color.WHITE, true)
        cg.addView(kind, LinearLayout.LayoutParams(-2, -2))
        cg.addView(main, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(12f) })

        val bar = LinearLayout(a)
        bar.layoutDirection = View.LAYOUT_DIRECTION_RTL
        bar.background = ShoulderLook.round(ShoulderLook.DEEP, sz(12f), 0x73C9A44C, px(1f).coerceAtLeast(1))
        bar.clipToOutline = true
        bar.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, sz(12f)) }
        }
        val tag = text(a, sz(15f), GREEN)
        tag.text = "📢 ئاگاداری"
        tag.gravity = Gravity.CENTER
        tag.background = ShoulderLook.goldBar(0f)
        tag.setPadding(px(14f), 0, px(14f), 0)
        run = RunLine(a, 70 * u)
        run.words.setTextSize(TypedValue.COMPLEX_UNIT_PX, sz(16f))
        run.words.setTextColor(ShoulderLook.CREAM)
        clock = text(a, sz(17f), GOLD, true)
        clock.gravity = Gravity.CENTER
        clock.setPadding(px(14f), 0, px(14f), 0)
        bar.addView(tag, LinearLayout.LayoutParams(-2, -1))
        bar.addView(run, LinearLayout.LayoutParams(0, -1, 1f).also { it.marginStart = px(12f); it.marginEnd = px(12f) })
        bar.addView(clock, LinearLayout.LayoutParams(-2, -1))

        root.addView(side)
        root.addView(cg)
        root.addView(bar)
        // Placed by the screen's size, 2% inside its edges.
        root.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ -> lay(vb, side, cg, bar, r - l, b - t) }
        // Behind the picture's box, which is made see-through: the info bar in it stays over everything.
        parent.addView(root, parent.indexOfChild(vb), FrameLayout.LayoutParams(-1, -1))
        boxBack = vb.background
        vb.background = null
        view = root
        box = vb
        shown = true
        owner = a
        line = 0
        lineAt = 0L
        said = ""
        for (t in listOf(date, leftFor, kind, tag) + rows.map { it.first }) Fonts.watch(t)
        for (v in listOf(head)) Fonts.watch(v)
        askNotes(a)
        tick(a)
    }

    // In units of 960 × 540, inside a box of 96% in the middle.
    private fun lay(vb: ViewGroup, side: View, cg: View, bar: View, w: Int, hh: Int) {
        if (w <= 0 || hh <= 0) return
        val ux = w * 0.96f / 960f
        val uy = hh * 0.96f / 540f
        val ix = w * 0.02f
        val iy = hh * 0.02f
        fun x(v: Float) = (ix + v * ux).toInt()
        fun y(v: Float) = (iy + v * uy).toInt()
        ShoulderLook.place(side, x(10f), y(10f), (196 * ux).toInt(), (520 * uy).toInt())
        ShoulderLook.place(cg, x(216f), y(431f), (734 * ux).toInt(), (55 * uy).toInt())
        ShoulderLook.place(bar, x(216f), y(494f), (734 * ux).toInt(), (36 * uy).toInt())
        // The picture: every part of its box but the info bar, smaller.
        val tw = 734 * ux
        val th = 415 * uy
        val s = minOf(tw / w, th / hh)
        val tx = x(216f) + (tw - w * s) / 2
        val ty = y(10f).toFloat()
        for (i in 0 until vb.childCount) {
            val c = vb.getChildAt(i)
            if (c.id == R.id.infoBar) continue
            c.pivotX = 0f
            c.pivotY = 0f
            c.scaleX = s
            c.scaleY = s
            c.translationX = tx + s * c.left - c.left
            c.translationY = ty + s * c.top - c.top
        }
    }

    fun close() {
        h.removeCallbacksAndMessages(null)
        if (!shown) return
        shown = false
        if (::run.isInitialized) run.stop()
        view?.let { (it.parent as? ViewGroup)?.removeView(it) }
        view = null
        owner = null
        box?.let { vb ->
            for (i in 0 until vb.childCount) vb.getChildAt(i).let { it.scaleX = 1f; it.scaleY = 1f; it.translationX = 0f; it.translationY = 0f }
            vb.background = boxBack
        }
        box = null
    }

    // A new line in the card: the old one goes up and away, the new one comes up from under it.
    private fun show(k: String, x: String) {
        if (said == k + "\n" + x) return
        val first = said.isEmpty()
        said = k + "\n" + x
        val put = {
            kind.text = k
            kind.visibility = if (k.isEmpty()) View.GONE else View.VISIBLE
            main.text = x
            main.typeface = if (ShoulderLook.marked(x)) ShoulderLook.arabic(main.context) else android.graphics.Typeface.DEFAULT_BOLD
            if (!ShoulderLook.marked(x)) Fonts.fit(main)
            // A long line is made smaller so that it stays on one line.
            var px = 28 * u
            main.setTextSize(TypedValue.COMPLEX_UNIT_PX, px)
            val room = (main.parent as View).width - kind.width - 40 * u
            while (room > 0 && px > 14 * u && main.paint.measureText(x) > room) { px -= u; main.setTextSize(TypedValue.COMPLEX_UNIT_PX, px) }
        }
        if (first) { put(); main.post { if (shown) put() }; return }
        val d = 18 * u
        for (v in listOf(kind, main)) v.animate().cancel()
        main.animate().translationY(-d).alpha(0f).setDuration(220).withEndAction {
            put()
            for (v in listOf(kind, main)) { v.translationY = d; v.alpha = 0f; v.animate().translationY(0f).alpha(1f).setDuration(320).start() }
        }.start()
        kind.animate().alpha(0f).setDuration(220).start()
    }

    // Every second: the clock, the times and how long to the next, the line, and the call at its time.
    private fun tick(a: Activity) {
        if (!shown) return
        val o = cfg(a) ?: return
        val cal = Calendar.getInstance()
        val tz = TimeZone.getDefault().getOffset(cal.timeInMillis) / 3_600_000.0
        val city = o.optJSONObject("city")
        val adj = o.optJSONArray("adj")
        val t = Pray.times(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH),
            city?.optDouble("lat", 36.19) ?: 36.19, city?.optDouble("lon", 44.01) ?: 44.01, tz)
        for (i in 0 until 6) t[i] += (adj?.optInt(i) ?: 0) / 60.0
        val nowH = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60.0 + cal.get(Calendar.SECOND) / 3600.0
        // The next call (sunrise is not one); after isha, tomorrow's fajr.
        val calls = listOf(0, 2, 3, 4, 5)
        val next = calls.firstOrNull { t[it] > nowH } ?: 0
        val until = if (t[next] > nowH) t[next] - nowH else t[0] + 24 - nowH
        for ((i, r) in rows.withIndex()) {
            r.second.text = ShoulderLook.hm(t[i])
            val on = i == next
            val row = r.first.parent as View
            if (on && row.tag != true) { row.background = ShoulderLook.goldBar(11 * u); row.elevation = 4 * u }
            if (!on && row.tag == true) { row.background = null; row.elevation = 0f }
            row.tag = on
            val c = if (on) GREEN else Color.WHITE
            r.first.setTextColor(c)
            r.second.setTextColor(c)
            row.alpha = if (i == 1 && !on) 0.5f else 1f
        }
        val mins = Math.ceil(until * 60).toInt()
        left.text = String.format(java.util.Locale.US, "%02d:%02d", mins / 60, mins % 60)
        leftFor.text = "بۆ بانگی " + NAMES[next]
        // How much of the way from the last call to the next is gone.
        val prev = calls.lastOrNull { t[it] <= nowH }?.let { t[it] } ?: (t[5] - 24)
        val span = (nowH + until) - prev
        moon.set(if (span > 0) ((nowH - prev) / span).toFloat() else 0f)
        val day = Calendar.getInstance()
        day.add(Calendar.DAY_OF_MONTH, o.optInt("hijri"))
        val hj = Pray.hijri(day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH))
        date.text = (city?.optString("name") ?: "") + " · " + kurdishDigits(hj[2].toString()) + " " + Pray.MONTHS[(hj[1] - 1).coerceIn(0, 11)] + " " + kurdishDigits(hj[0].toString())
        clock.text = String.format(java.util.Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        // The Telegram channel of the panel's settings ("" takes it away).
        val name = o.optString("tg", "hawezhd").trim().removePrefix("@")
        tg.visibility = if (name.isEmpty()) View.GONE else View.VISIBLE
        tgName.text = "@$name"

        val items = o.optJSONArray("items")
        val n = items?.length() ?: 0
        // A call that came less than a minute ago.
        val call = calls.firstOrNull { nowH >= t[it] && nowH - t[it] < 1 / 60.0 }
        if (o.optBoolean("adhan", true) && call != null) {
            show("🕌 بانگ", "اللَّهُ أَكْبَرُ · ئێستا کاتی بانگی " + NAMES[call] + "ە")
            // After the minute, the lines come back at once.
            lineAt = 0L
        } else if (n > 0) {
            val now = SystemClock.elapsedRealtime()
            if (lineAt == 0L || now - lineAt >= o.optInt("every", 12) * 1000L) {
                if (lineAt != 0L) line = (line + 1) % n
                lineAt = now
                val it = items!!.optJSONObject(line % n)
                // The kind follows the line: «زیکر», «ئایەت», «فەرموودە»… as the panel set it, with its source.
                val k = KINDS[it?.optString("k")] ?: ""
                val s = it?.optString("s") ?: ""
                show(listOf(k, s).filter { x -> x.isNotEmpty() }.joinToString(" · "), it?.optString("x") ?: "")
            }
        } else show("", "")
        // The running line: the panel's notices; with none, all the lines one after another.
        askNotes(a)
        val all = if (notes.isNotEmpty()) notes else (0 until n).joinToString("   ✦   ") { items!!.optJSONObject(it)?.optString("x") ?: "" }
        if (run.words.text.toString() != all) {
            run.words.typeface = if (ShoulderLook.marked(all)) ShoulderLook.arabic(a) else android.graphics.Typeface.DEFAULT
            run.say(all)
            if (!ShoulderLook.marked(all)) Fonts.fit(run.words)
        }
        h.postDelayed({ tick(a) }, 1000)
    }
}
