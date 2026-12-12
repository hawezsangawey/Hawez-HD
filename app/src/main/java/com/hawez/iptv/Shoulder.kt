package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.TimeZone
import org.json.JSONObject

// «شانی ئاینی»: on the channels the panel chose (shoulder.js), while a channel fills the screen, its picture is made
// smaller into the top right, and black and gold go round it as an L: on the left the prayer times of the
// panel's city (the next one in gold, and under them a gold ring filling up to it), with the Hijri date; under the picture, the panel's
// lines one after another (dhikr, verses, hadith…) with their kind above them, a line of all of them running
// under that, and the clock with the day. At a prayer's time, for a minute, the line says it is the time of that call.
// What the panel says is kept here, and asked for again every half hour.
object Shoulder {
    private const val GOLD = 0xFFD4AF37.toInt()
    private const val INK = 0xFF0A0A0A.toInt()
    private const val PART = 0.78f
    private val NAMES = listOf("بەیانی", "خۆرهەڵاتن", "نیوەڕۆ", "عەسر", "ئێوارە", "خەوتنان")
    private val KINDS = mapOf("zikr" to "زیکر", "ayah" to "ئایەت", "hadith" to "فەرموودە", "dua" to "دوعا", "name" to "ناوەکانی خوا", "other" to "")
    private val h = Handler(Looper.getMainLooper())
    private var asked = 0L
    private var view: FrameLayout? = null
    private var box: View? = null
    private var shown = false
    private var owner: Activity? = null
    private var line = 0
    private var lineAt = 0L
    private var mainSp = 26f
    private lateinit var rows: List<Pair<TextView, TextView>>
    private lateinit var date: TextView
    private lateinit var left: TextView
    private lateinit var ring: Ring
    private lateinit var ringNum: TextView
    private lateinit var ringUnit: TextView
    private lateinit var kind: TextView
    private lateinit var main: TextView
    private lateinit var run: TextView
    private lateinit var clock: TextView
    private lateinit var today: TextView
    private val DAYS = listOf("یەکشەممە", "دووشەممە", "سێشەممە", "چوارشەممە", "پێنجشەممە", "هەینی", "شەممە")

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private fun cfg(c: Context): JSONObject? = try { JSONObject(prefs(c).getString("sh_cfg", "") ?: "") } catch (_: Exception) { null }

    // Whether this channel gets the shoulder now: the panel turned it on and chose it, and it fills the screen.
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

    private fun text(a: Activity, sp: Float, color: Int, bold: Boolean = false): TextView {
        val t = TextView(a)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(color)
        t.includeFontPadding = false
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        return t
    }

    private fun open(a: Activity) {
        if (shown) return
        val vb = a.findViewById<View>(R.id.videoBox) ?: return
        val parent = vb.parent as? ViewGroup ?: return
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480
        fun sz(tv: Float) = if (big) tv else tv * 0.7f

        val root = FrameLayout(a)
        root.isClickable = false
        // The side: on the left, the whole height.
        val side = LinearLayout(a)
        side.orientation = LinearLayout.VERTICAL
        side.layoutDirection = View.LAYOUT_DIRECTION_RTL
        side.background = GradientDrawable().also { it.setColor(INK); it.setStroke(0, 0) }
        side.setPadding(px(12f), px(14f), px(12f), px(10f))
        val title = text(a, sz(19f), Color.WHITE, true)
        title.text = "🕌 کاتەکانی بانگ"
        side.addView(title)
        date = text(a, sz(13f), GOLD)
        side.addView(date, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(5f); it.bottomMargin = px(8f) })
        rows = NAMES.map { n ->
            val r = LinearLayout(a)
            r.layoutDirection = View.LAYOUT_DIRECTION_RTL
            r.setPadding(px(8f), px(6f), px(8f), px(6f))
            val name = text(a, sz(16f), Color.WHITE)
            name.text = n
            val time = text(a, sz(16f), Color.WHITE, true)
            r.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(time)
            side.addView(r, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(2f) })
            Pair(name, time)
        }
        // The space under the times: a ring that fills in gold from one call to the next, the time left inside it.
        val holder = FrameLayout(a)
        ring = Ring(a, px(150f))
        holder.addView(ring, FrameLayout.LayoutParams(-1, -1))
        val inner = LinearLayout(a)
        inner.orientation = LinearLayout.VERTICAL
        inner.gravity = Gravity.CENTER
        ringNum = text(a, sz(30f), Color.WHITE, true)
        ringUnit = text(a, sz(13f), GOLD)
        inner.addView(ringNum)
        inner.addView(ringUnit)
        holder.addView(inner, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        side.addView(holder, LinearLayout.LayoutParams(-1, 0, 1f).also { it.topMargin = px(10f) })
        left = text(a, sz(14f), GOLD)
        left.gravity = Gravity.CENTER
        side.addView(left, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(6f); it.bottomMargin = px(6f) })
        val edge = View(a)
        edge.setBackgroundColor(GOLD)

        // Under the picture: the kind, the line, and under them the running line and the clock.
        val foot = LinearLayout(a)
        foot.orientation = LinearLayout.VERTICAL
        foot.setBackgroundColor(INK)
        val top = View(a)
        top.setBackgroundColor(GOLD)
        foot.addView(top, LinearLayout.LayoutParams(-1, px(2f)))
        val words = LinearLayout(a)
        words.orientation = LinearLayout.VERTICAL
        words.layoutDirection = View.LAYOUT_DIRECTION_RTL
        words.gravity = Gravity.CENTER_VERTICAL
        words.setPadding(px(16f), px(4f), px(16f), px(4f))
        kind = text(a, sz(13f), GOLD, true)
        mainSp = sz(26f)
        main = text(a, mainSp, Color.WHITE, true)
        main.maxLines = 1
        main.ellipsize = TextUtils.TruncateAt.END
        words.addView(kind)
        words.addView(main, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(3f) })
        foot.addView(words, LinearLayout.LayoutParams(-1, 0, 1f))
        val bar = LinearLayout(a)
        bar.setBackgroundColor(0xFF141414.toInt())
        bar.gravity = Gravity.CENTER_VERTICAL
        run = text(a, sz(17f), 0xFFF1E6C4.toInt())
        run.isSingleLine = true
        run.ellipsize = TextUtils.TruncateAt.MARQUEE
        run.marqueeRepeatLimit = -1
        run.setHorizontallyScrolling(true)
        run.setPadding(px(12f), 0, px(12f), 0)
        // The clock, with the day under it, in gold.
        val time = LinearLayout(a)
        time.orientation = LinearLayout.VERTICAL
        time.gravity = Gravity.CENTER
        time.setBackgroundColor(GOLD)
        time.setPadding(px(16f), 0, px(16f), 0)
        clock = text(a, sz(22f), INK, true)
        today = text(a, sz(11f), INK)
        time.addView(clock)
        time.addView(today)
        bar.addView(run, LinearLayout.LayoutParams(0, -1, 1f))
        bar.addView(time, LinearLayout.LayoutParams(-2, -1))
        foot.addView(bar, LinearLayout.LayoutParams(-1, 0, 0.8f))

        root.addView(side)
        root.addView(edge)
        root.addView(foot)
        // The parts are measured by the screen, so the picture's corner and theirs meet.
        root.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            val w = r - l
            val hh = b - t
            val sw = (w * (1 - PART)).toInt()
            val fh = (hh * (1 - PART)).toInt()
            set(side, 0, 0, sw - px(2f), hh)
            set(edge, sw - px(2f), 0, px(2f), hh)
            set(foot, sw, hh - fh, w - sw, fh)
        }
        parent.addView(root, parent.indexOfChild(vb) + 1, FrameLayout.LayoutParams(-1, -1))
        view = root
        box = vb
        vb.pivotX = vb.width.toFloat()
        vb.pivotY = 0f
        vb.post { vb.pivotX = vb.width.toFloat(); vb.pivotY = 0f }
        vb.scaleX = PART
        vb.scaleY = PART
        shown = true
        owner = a
        line = 0
        lineAt = 0L
        Fonts.watch(root)
        tick(a)
    }

    private fun set(v: View, x: Int, y: Int, w: Int, hh: Int) {
        val lp = v.layoutParams as? FrameLayout.LayoutParams ?: FrameLayout.LayoutParams(w, hh)
        if (lp.width == w && lp.height == hh && lp.leftMargin == x && lp.topMargin == y) return
        lp.width = w
        lp.height = hh
        lp.leftMargin = x
        lp.topMargin = y
        lp.gravity = Gravity.TOP or Gravity.LEFT
        v.post { v.layoutParams = lp }
    }

    fun close() {
        h.removeCallbacksAndMessages(null)
        if (!shown) return
        shown = false
        view?.let { (it.parent as? ViewGroup)?.removeView(it) }
        view = null
        owner = null
        box?.let { it.scaleX = 1f; it.scaleY = 1f }
        box = null
    }

    private fun hm(x: Double): String {
        val m = Math.round(((x % 24) + 24) % 24 * 60).toInt() % (24 * 60)
        return String.format(java.util.Locale.US, "%02d:%02d", m / 60, m % 60)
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
        val dp = a.resources.displayMetrics.density
        for ((i, r) in rows.withIndex()) {
            r.second.text = hm(t[i])
            val on = i == next
            r.first.parent.let { p -> (p as View).background = if (on) GradientDrawable().also { it.setColor(GOLD); it.cornerRadius = 8 * dp } else null }
            val c = if (on) INK else if (i == 1) 0x99FFFFFF.toInt() else Color.WHITE
            r.first.setTextColor(c)
            r.second.setTextColor(c)
        }
        val mins = Math.ceil(until * 60).toInt()
        ringNum.text = if (mins >= 60) kurdishDigits("${mins / 60}:${String.format(java.util.Locale.US, "%02d", mins % 60)}") else kurdishDigits(mins.toString())
        ringUnit.text = if (mins >= 60) "کاتژمێر" else "خولەک"
        left.text = "بۆ بانگی " + NAMES[next]
        // How much of the way from the last call (yesterday's isha before fajr) to the next is gone.
        val prev = calls.lastOrNull { t[it] <= nowH }?.let { t[it] } ?: (t[5] - 24)
        val span = (nowH + until) - prev
        ring.set(if (span > 0) ((nowH - prev) / span).toFloat() else 0f)
        val day = Calendar.getInstance()
        day.add(Calendar.DAY_OF_MONTH, o.optInt("hijri"))
        val hj = Pray.hijri(day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH))
        date.text = (city?.optString("name") ?: "") + " · " + kurdishDigits(hj[2].toString()) + " " + Pray.MONTHS[(hj[1] - 1).coerceIn(0, 11)] + " " + kurdishDigits(hj[0].toString())
        clock.text = String.format(java.util.Locale.US, "%02d:%02d", cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        today.text = DAYS[cal.get(Calendar.DAY_OF_WEEK) - 1] + " " + kurdishDigits("${cal.get(Calendar.DAY_OF_MONTH)}/${cal.get(Calendar.MONTH) + 1}")

        val items = o.optJSONArray("items")
        val n = items?.length() ?: 0
        // A call that came less than a minute ago.
        val call = calls.firstOrNull { nowH >= t[it] && nowH - t[it] < 1 / 60.0 }
        if (o.optBoolean("adhan", true) && call != null) {
            kind.text = "🕌 بانگ"
            main.setTextSize(TypedValue.COMPLEX_UNIT_SP, mainSp)
            main.text = "اللَّهُ أَكْبَرُ · ئێستا کاتی بانگی " + NAMES[call] + "ە"
            // After the minute, the lines come back at once.
            lineAt = 0L
        } else if (n > 0) {
            val now = SystemClock.elapsedRealtime()
            if (lineAt == 0L || now - lineAt >= o.optInt("every", 12) * 1000L) {
                if (lineAt != 0L) line = (line + 1) % n
                lineAt = now
                val it = items!!.optJSONObject(line % n)
                val k = KINDS[it?.optString("k")] ?: ""
                val s = it?.optString("s") ?: ""
                kind.text = listOf(k, s).filter { x -> x.isNotEmpty() }.joinToString(" · ")
                main.text = it?.optString("x") ?: ""
                // A long line is made smaller so it stays on one line under the picture.
                main.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (main.text.length > 45) mainSp * 0.75f else mainSp)
            }
        } else {
            kind.text = ""
            main.text = ""
        }
        if (n > 0 && run.tag != n) {
            run.tag = n
            run.text = (0 until n).joinToString("   ✦   ") { items!!.optJSONObject(it)?.optString("x") ?: "" }
            run.isSelected = true
        }
        for (v in listOf(date, left, ringUnit, kind, main, today)) Fonts.fit(v)
        h.postDelayed({ tick(a) }, 1000)
    }

    // A gold ring on a dark one, as big as its place lets it be (no more than most).
    private class Ring(c: Context, private val most: Int) : View(c) {
        private var part = 0f
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        private val box = RectF()

        fun set(f: Float) {
            val v = f.coerceIn(0f, 1f)
            if (Math.abs(v - part) < 0.001f) return
            part = v
            invalidate()
        }

        override fun onDraw(cv: Canvas) {
            val s = minOf(width, height, most).toFloat()
            if (s <= 0f) return
            val st = s * 0.07f
            val l = (width - s) / 2 + st / 2
            val t = (height - s) / 2 + st / 2
            box.set(l, t, l + s - st, t + s - st)
            p.style = Paint.Style.STROKE
            p.strokeWidth = st
            p.strokeCap = Paint.Cap.ROUND
            p.color = 0xFF2A2A2A.toInt()
            cv.drawArc(box, 0f, 360f, false, p)
            p.color = GOLD
            if (part > 0f) cv.drawArc(box, -90f, 360f * part, false, p)
        }
    }
}
