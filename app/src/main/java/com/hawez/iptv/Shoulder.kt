package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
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
// a small gold crescent counting down to the next call, the panel's adverts (AdBox) and the Telegram channel; under
// the picture three running lines: the dhikr, verses and hadith of the panel (a kind other than dhikr is named in
// gold before its words), its prayers («دوعا», a line of their own, however long), and its notices («ئاگاداری»)
// with the clock. With no prayers, their line goes and the picture is taller. At a prayer's time, for a minute, the
// dhikr line says it is the time of that call. Only the picture is made smaller: the info bar keeps its size, over
// everything. It stays while the channel list is open over the picture (OK), not only on the whole screen.
// The panel's settings are asked for every half hour, its notices every ten minutes.
object Shoulder {
    private val NAMES = listOf("بەیانی", "خۆرهەڵاتن", "نیوەڕۆ", "عەسر", "ئێوارە", "خەوتنان")
    private const val STAR = "   ✦   "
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
    private var u = 1f
    private var duaOn = true
    private lateinit var rows: List<Pair<TextView, TextView>>
    private lateinit var date: TextView
    private lateinit var moon: Crescent
    private lateinit var left: TextView
    private lateinit var leftFor: TextView
    private lateinit var ad: AdBox
    private lateinit var gap: View
    private lateinit var tg: LinearLayout
    private lateinit var tgName: TextView
    private lateinit var zTag: TextView
    private lateinit var zRun: RunLine
    private lateinit var dLane: View
    private lateinit var dRun: RunLine
    private lateinit var nRun: RunLine
    private lateinit var clock: TextView
    private lateinit var lanes: List<View>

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

    // The panel's notices now, for their running line: their titles and words, one after another.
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

    // A running line under the picture: its tag on the right («📿 زیکر»…), the words, and the clock for the notices.
    private fun lane(a: Activity, tag: TextView, run: RunLine, deep: Boolean, end: View? = null): LinearLayout {
        fun px(v: Float) = (v * u).toInt()
        val l = LinearLayout(a)
        l.layoutDirection = View.LAYOUT_DIRECTION_RTL
        l.background = if (deep) ShoulderLook.round(ShoulderLook.DEEP, 12 * u, 0x73C9A44C, px(1f).coerceAtLeast(1))
        else ShoulderLook.round(0xFF0A3A2C.toInt(), 12 * u, 0x8CC9A44C.toInt(), px(1f).coerceAtLeast(1))
        ShoulderLook.clip(l, 12 * u)
        tag.gravity = Gravity.CENTER
        l.addView(tag, LinearLayout.LayoutParams(px(104f), -1))
        l.addView(run, LinearLayout.LayoutParams(0, -1, 1f).also { it.marginStart = px(12f); it.marginEnd = px(12f) })
        if (end != null) l.addView(end, LinearLayout.LayoutParams(-2, -1))
        Fonts.watch(tag)
        return l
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

        // ---- the glass card on the left: the times, the countdown, the adverts, Telegram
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
        // With no adverts, this empty space keeps the countdown and Telegram at the bottom.
        gap = View(a)
        side.addView(gap, LinearLayout.LayoutParams(-1, 0, 1f))
        // The countdown: the small crescent, then how long and to which call.
        val cd = LinearLayout(a)
        cd.layoutDirection = View.LAYOUT_DIRECTION_RTL
        cd.gravity = Gravity.CENTER_VERTICAL
        cd.background = ShoulderLook.round(0x1AE9C76A, sz(12f), 0x73C9A44C, px(1f).coerceAtLeast(1))
        cd.setPadding(px(10f), px(6f), px(10f), px(6f))
        val mid = LinearLayout(a)
        mid.orientation = LinearLayout.VERTICAL
        left = text(a, sz(21f), Color.WHITE, true)
        leftFor = text(a, sz(11f), GOLD)
        mid.addView(left)
        mid.addView(leftFor, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(2f) })
        cd.addView(mid, LinearLayout.LayoutParams(0, -2, 1f))
        val ring = FrameLayout(a)
        moon = Crescent(a)
        ring.addView(moon, FrameLayout.LayoutParams(-1, -1))
        ring.addView(text(a, sz(12f), 0xFFF2D27A.toInt()).also { it.text = "☪" }, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        cd.addView(ring, LinearLayout.LayoutParams(px(36f), px(36f)))
        side.addView(cd, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(6f) })
        ad = AdBox(a, u)
        side.addView(ad, LinearLayout.LayoutParams(-1, 0, 1f).also { it.topMargin = px(8f) })
        tg = LinearLayout(a)
        tg.layoutDirection = View.LAYOUT_DIRECTION_LTR
        tg.gravity = Gravity.CENTER
        tg.background = ShoulderLook.round(0x242AABEE, sz(12f), 0x732AABEE, px(1f).coerceAtLeast(1))
        tg.setPadding(px(10f), px(6f), px(10f), px(6f))
        tg.addView(TgMark(a), LinearLayout.LayoutParams(px(18f), px(18f)))
        tgName = text(a, sz(14f), 0xFFE8F1EC.toInt(), true)
        tg.addView(tgName, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(7f) })
        side.addView(tg, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(8f) })

        // ---- under the picture: dhikr, prayers, notices
        zTag = text(a, sz(15f), GREEN)
        zTag.background = ShoulderLook.goldBar(0f)
        zRun = RunLine(a, 60 * u)
        zRun.words.setTextSize(TypedValue.COMPLEX_UNIT_PX, sz(22f))
        zRun.words.setTextColor(ShoulderLook.CREAM)
        val dTag = text(a, sz(15f), 0xFFF2D27A.toInt())
        dTag.text = "🤲 دوعا"
        dTag.background = ShoulderLook.greenBar()
        dRun = RunLine(a, 55 * u)
        dRun.words.setTextSize(TypedValue.COMPLEX_UNIT_PX, sz(22f))
        dRun.words.setTextColor(ShoulderLook.CREAM)
        dRun.words.typeface = ShoulderLook.arabic(a)
        val nTag = text(a, sz(15f), GREEN)
        nTag.text = "📢 ئاگاداری"
        nTag.background = ShoulderLook.goldBar(0f)
        nRun = RunLine(a, 70 * u)
        nRun.words.setTextSize(TypedValue.COMPLEX_UNIT_PX, sz(16f))
        nRun.words.setTextColor(ShoulderLook.CREAM)
        clock = text(a, sz(17f), GOLD, true)
        clock.gravity = Gravity.CENTER
        clock.setPadding(px(14f), 0, px(14f), 0)
        dLane = lane(a, dTag, dRun, false)
        lanes = listOf(lane(a, zTag, zRun, false), dLane, lane(a, nTag, nRun, true, clock))

        root.addView(side)
        for (l in lanes) root.addView(l)
        // Placed by the screen's size, 2% inside its edges.
        root.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ -> lay(vb, side, r - l, b - t) }
        // Behind the picture's box, which is made see-through: the info bar in it stays over everything.
        parent.addView(root, parent.indexOfChild(vb), FrameLayout.LayoutParams(-1, -1))
        boxBack = vb.background
        vb.background = null
        view = root
        box = vb
        shown = true
        owner = a
        duaOn = true
        for (t in listOf(date, leftFor) + rows.map { it.first }) Fonts.watch(t)
        Fonts.watch(head)
        askNotes(a)
        tick(a)
    }

    // In units of 960 × 540, inside a box of 96% in the middle. Without prayers, their line goes and the picture
    // takes its room.
    private fun lay(vb: ViewGroup, side: View, w: Int, hh: Int) {
        if (w <= 0 || hh <= 0) return
        val ux = w * 0.96f / 960f
        val uy = hh * 0.96f / 540f
        val ix = w * 0.02f
        val iy = hh * 0.02f
        fun x(v: Float) = (ix + v * ux).toInt()
        fun y(v: Float) = (iy + v * uy).toInt()
        ShoulderLook.place(side, x(10f), y(10f), (196 * ux).toInt(), (520 * uy).toInt())
        val tops = if (duaOn) listOf(398f, 446f, 494f) else listOf(446f, 0f, 494f)
        for ((i, l) in lanes.withIndex()) {
            if (i == 1) l.visibility = if (duaOn) View.VISIBLE else View.GONE
            if (i != 1 || duaOn) ShoulderLook.place(l, x(216f), y(tops[i]), (734 * ux).toInt(), ((if (i == 2) 36 else 40) * uy).toInt())
        }
        // The picture: every part of its box but the info bar, smaller.
        val tw = 734 * ux
        val th = (if (duaOn) 382 else 430) * uy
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
        if (::zRun.isInitialized) for (r in listOf(zRun, dRun, nRun)) r.stop()
        view?.let { (it.parent as? ViewGroup)?.removeView(it) }
        view = null
        owner = null
        box?.let { vb ->
            for (i in 0 until vb.childCount) vb.getChildAt(i).let { it.scaleX = 1f; it.scaleY = 1f; it.translationX = 0f; it.translationY = 0f }
            vb.background = boxBack
        }
        box = null
    }

    // New words for a running line, only when they changed: the Arabic font for words with vowel marks.
    private fun say(r: RunLine, s: CharSequence) {
        if (r.words.text.toString() == s.toString()) return
        val ar = ShoulderLook.marked(s)
        r.words.typeface = if (ar) ShoulderLook.arabic(r.context) else android.graphics.Typeface.DEFAULT
        r.say(s)
        if (!ar) Fonts.fit(r.words)
    }

    // Every second: the clock, the times and how long to the next, the lines, the adverts, and the call at its time.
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
        // The adverts; without them, the empty space instead.
        ad.set(o.optJSONArray("ads"))
        gap.visibility = if (ad.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        ad.tick(SystemClock.elapsedRealtime())

        // The dhikr line; at a call, for a minute, the call instead.
        val call = calls.firstOrNull { nowH >= t[it] && nowH - t[it] < 1 / 60.0 }
        if (o.optBoolean("adhan", true) && call != null) {
            zTag.text = "🕌 بانگ"
            say(zRun, "اللَّهُ أَكْبَرُ" + STAR + "ئێستا کاتی بانگی " + NAMES[call] + "ە" + STAR + "اللَّهُ أَكْبَرُ")
        } else {
            zTag.text = "📿 زیکر"
            say(zRun, ShoulderLook.zikr(o, STAR))
        }
        // The prayers; with none, their line goes.
        val items = o.optJSONArray("items")
        val duas = (0 until (items?.length() ?: 0)).mapNotNull { items!!.optJSONObject(it) }.filter { it.optString("k") == "dua" }
            .map { it.optString("x") }.filter { it.isNotEmpty() }
        if (duas.isNotEmpty() != duaOn) {
            duaOn = duas.isNotEmpty()
            view?.let { v -> box?.let { b -> lay(b, (v as ViewGroup).getChildAt(0), v.width, v.height) } }
        }
        if (duaOn) say(dRun, duas.joinToString(STAR))
        // The notices; with none, a word of the app's own.
        askNotes(a)
        say(nRun, notes.ifEmpty { "بەخێربێن بۆ Hawez HD" })
        h.postDelayed({ tick(a) }, 1000)
    }
}
