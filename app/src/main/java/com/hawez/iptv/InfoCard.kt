package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import coil.load
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// The day of the week in Kurdish, for Calendar's numbering (1 = Sunday).
private val DAYS = arrayOf("یەکشەممە", "دووشەممە", "سێشەممە", "چوارشەممە", "پێنجشەممە", "هەینی", "شەممە")

// The channel card at the bottom of the picture (the info bar): on top the number, the logo, the name with
// LIVE, the facts of the picture and the sound, the clock and the date and the Hawez name; under it a row
// for the category, the network, the bitrate and the S and Q bars; and, when the guide knows the channel,
// a row for the programme on now and the next one. It is drawn in the colours of the channel list.
// It is built in code into the info bar of activity_main.xml, in place of what that file puts there.
class InfoCard(private val a: Activity, private val box: LinearLayout) {
    private val dp = a.resources.displayMetrics.density

    // A television has room for larger writing and more facts than a phone.
    private val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT

    private val num: TextView
    private val logo: ImageView
    private val name: TextView
    private val live: TextView
    private val res: TextView
    private val codec: TextView
    private val fps: TextView
    private val sound: TextView
    private val hdr: TextView
    private val clock: TextView
    private val date: TextView
    private val group: TextView
    private val netIcon = NetIcon()
    private val netText: TextView
    private val rateSep: View
    private val rate: TextView
    private val barS = Segments(dp)
    private val barQ = Segments(dp)
    private val tvS: TextView
    private val tvQ: TextView
    private val guideLine: View
    private val guide: LinearLayout
    private val nowTime: TextView
    private val nowTitle: TextView
    private val nowDone = Progress()
    private val nowLeft: TextView
    private val nextBox: LinearLayout
    private val nextTime: TextView
    private val nextTitle: TextView
    private var channel: Channel? = null

    private fun px(v: Float) = (v * dp).toInt()
    private fun sz(tv: Float, phone: Float) = if (big) tv else phone

    private fun text(sp: Float, color: String, bold: Boolean = false, s: String = ""): TextView {
        val t = TextView(a)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(Color.parseColor(color))
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        t.includeFontPadding = false
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        return t
    }

    private fun round(fill: String, r: Float, stroke: String? = null): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(Color.parseColor(fill))
        g.cornerRadius = r * dp
        if (stroke != null) g.setStroke(px(1f), Color.parseColor(stroke))
        return g
    }

    // A small label with a frame: plain ("p"), yellow ("y"), green ("g") or red ("r").
    private fun chip(kind: Char): TextView {
        val t = text(sz(13f, 11f), "#FFFFFF", true)
        t.background = when (kind) {
            'y' -> round("#FFD400", 6f)
            'g' -> round("#2E2EE59D", 6f, "#2EE59D")
            'r' -> round("#E11D48", 6f)
            else -> round("#1AFFFFFF", 6f, "#73FFFFFF")
        }
        if (kind == 'y') t.setTextColor(Color.parseColor("#0A1A44"))
        if (kind == 'g') t.setTextColor(Color.parseColor("#8AF5C8"))
        t.setPadding(px(7f), px(3f), px(7f), px(3f))
        return t
    }

    private fun row(): LinearLayout {
        val r = LinearLayout(a)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        return r
    }

    private fun gap(start: Float) = LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = px(start) }

    private fun line(): View {
        val v = View(a)
        v.setBackgroundColor(Color.parseColor("#33FFFFFF"))
        return v
    }

    private fun sep(): View {
        val v = View(a)
        v.setBackgroundColor(Color.parseColor("#4DFFFFFF"))
        return v
    }

    private fun add(r: LinearLayout, v: View, start: Float) = r.addView(v, gap(start))
    private fun addSep(r: LinearLayout, v: View) =
        r.addView(v, LinearLayout.LayoutParams(px(1f), px(16f)).also { it.marginStart = px(12f) })

    init {
        // The Hawez name, as activity_main.xml writes it, in its own font when the app has one.
        val brandText = box.findViewById<TextView>(R.id.infoBrand)?.text?.toString() ?: ""
        box.removeAllViews()
        box.orientation = LinearLayout.VERTICAL
        box.layoutDirection = View.LAYOUT_DIRECTION_LTR
        val bg = GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor("#D1963C96"), Color.parseColor("#DB1C3E96"), Color.parseColor("#D60E64A0"))
        )
        bg.cornerRadius = 24 * dp
        bg.setStroke(px(1.5f), Color.parseColor("#61FFFFFF"))
        box.background = bg
        box.setPadding(px(sz(24f, 14f)), px(sz(14f, 10f)), px(sz(24f, 14f)), px(sz(14f, 10f)))

        // The top row.
        val top = row()
        num = text(sz(30f, 22f), "#FFE066", true)
        num.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        top.addView(num)
        logo = ImageView(a)
        logo.scaleType = ImageView.ScaleType.FIT_CENTER
        logo.background = round("#26FFFFFF", 10f, "#66FFFFFF")
        logo.setPadding(px(4f), px(4f), px(4f), px(4f))
        top.addView(logo, LinearLayout.LayoutParams(px(sz(88f, 62f)), px(sz(60f, 42f))).also { it.marginStart = px(sz(18f, 12f)) })

        val mid = LinearLayout(a)
        mid.orientation = LinearLayout.VERTICAL
        val nameRow = row()
        name = text(sz(30f, 21f), "#FFFFFF", true)
        name.maxWidth = px(sz(520f, 300f))
        nameRow.addView(name)
        live = chip('r')
        live.text = "● LIVE"
        add(nameRow, live, 12f)
        mid.addView(nameRow)
        val facts = row()
        res = chip('y')
        codec = chip('p')
        fps = chip('p')
        sound = chip('p')
        hdr = chip('g')
        hdr.text = "HDR"
        facts.addView(res)
        for (t in listOf(codec, fps, sound, hdr)) add(facts, t, 7f)
        mid.addView(facts, LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = px(8f) })
        top.addView(mid, LinearLayout.LayoutParams(0, wrap, 1f).also { it.marginStart = px(sz(18f, 12f)) })

        val end = LinearLayout(a)
        end.orientation = LinearLayout.VERTICAL
        end.gravity = Gravity.END
        clock = text(sz(26f, 20f), "#FFFFFF", true)
        date = text(sz(14f, 12f), "#CFD8EE")
        end.addView(clock)
        end.addView(date, LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = px(4f) })
        top.addView(end, gap(16f))

        // The Hawez name, on a television only: a phone has no room for it.
        if (big) {
            top.addView(sep(), LinearLayout.LayoutParams(px(1f), px(48f)).also { it.marginStart = px(18f) })
            val brand = LinearLayout(a)
            brand.orientation = LinearLayout.VERTICAL
            brand.gravity = Gravity.CENTER_HORIZONTAL
            val mark = ImageView(a)
            mark.setImageResource(R.drawable.logo_h)
            brand.addView(mark, LinearLayout.LayoutParams(px(30f), px(28f)))
            val word = text(18f, "#FFE066", true, brandText)
            val fontId = a.resources.getIdentifier("my_font", "font", a.packageName)
            val own = if (fontId == 0) null else try { ResourcesCompat.getFont(a, fontId) } catch (_: Exception) { null }
            if (own != null) word.setTypeface(own, Typeface.BOLD) else Fonts.fit(word)
            brand.addView(word, LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = px(4f) })
            top.addView(brand, gap(18f))
        }
        box.addView(top)

        // The row under it.
        box.addView(line(), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(1f)).also { it.topMargin = px(12f) })
        val foot = row()
        group = text(sz(15f, 13f), "#CFD8EE")
        group.maxWidth = px(sz(260f, 150f))
        foot.addView(group)
        addSep(foot, sep())
        val icon = ImageView(a)
        icon.setImageDrawable(netIcon)
        foot.addView(icon, LinearLayout.LayoutParams(px(18f), px(18f)).also { it.marginStart = px(12f) })
        netText = text(sz(15f, 13f), "#DFE7F7")
        add(foot, netText, 6f)
        rateSep = sep()
        addSep(foot, rateSep)
        rate = text(sz(15f, 13f), "#DFE7F7")
        add(foot, rate, 12f)
        foot.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        tvS = meter(foot, "S", barS, 12f)
        tvQ = meter(foot, "Q", barQ, 18f)
        box.addView(foot, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap).also { it.topMargin = px(10f) })

        // The guide's row: now and next.
        guideLine = line()
        box.addView(guideLine, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(1f)).also { it.topMargin = px(10f) })
        guide = row()
        val nowTag = chip('y')
        nowTag.text = a.getString(R.string.epg_now)
        Fonts.fit(nowTag)
        guide.addView(nowTag)
        nowTime = text(sz(15f, 13f), "#FFFFFF", true)
        add(guide, nowTime, 10f)
        nowTitle = text(sz(16f, 14f), "#FFFFFF")
        nowTitle.maxWidth = px(sz(340f, 200f))
        add(guide, nowTitle, 10f)
        val bar = View(a)
        bar.background = nowDone
        guide.addView(bar, LinearLayout.LayoutParams(px(sz(90f, 60f)), px(5f)).also { it.marginStart = px(12f) })
        nowLeft = text(sz(13f, 12f), "#FFE066")
        add(guide, nowLeft, 10f)
        guide.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        nextBox = row()
        val nextTag = chip('p')
        nextTag.text = a.getString(R.string.epg_next)
        Fonts.fit(nextTag)
        nextBox.addView(nextTag)
        nextTime = text(sz(15f, 13f), "#FFFFFF", true)
        add(nextBox, nextTime, 10f)
        nextTitle = text(sz(16f, 14f), "#CFD8EE")
        nextTitle.maxWidth = px(sz(300f, 170f))
        add(nextBox, nextTitle, 10f)
        guide.addView(nextBox, gap(12f))
        box.addView(guide, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap).also { it.topMargin = px(10f) })
        showGuide(false)
    }

    // "S" or "Q", ten small squares, and the number.
    private fun meter(r: LinearLayout, label: String, bar: Segments, start: Float): TextView {
        add(r, text(sz(15f, 13f), "#FFFFFF", true, label), start)
        val v = View(a)
        v.background = bar
        r.addView(v, LinearLayout.LayoutParams(px(sz(100f, 70f)), px(sz(9f, 7f))).also { it.marginStart = px(8f) })
        val t = text(sz(15f, 13f), "#FFFFFF")
        t.gravity = Gravity.END
        r.addView(t, LinearLayout.LayoutParams(px(sz(46f, 40f)), wrap).also { it.marginStart = px(6f) })
        return t
    }

    private fun showGuide(on: Boolean) {
        val v = if (on) View.VISIBLE else View.GONE
        guideLine.visibility = v
        guide.visibility = v
    }

    private fun set(t: TextView, s: String) {
        t.text = s
        t.visibility = if (s.isEmpty()) View.GONE else View.VISIBLE
        Fonts.fit(t)
    }

    // A new channel: its number on the list, logo, name and category.
    fun channel(c: Channel, index: Int) {
        channel = c
        num.text = String.format(Locale.US, "%04d", index + 1)
        if (c.logo.isEmpty()) logo.setImageDrawable(null) else logo.load(c.logo)
        name.text = c.name
        set(group, c.group)
        facts("", "", "", "", false, false)
        rate(0)
        tick()
    }

    // What the player says of the picture and the sound; "" for what it does not know yet.
    fun facts(size: String, coding: String, frames: String, audio: String, isHdr: Boolean, isLive: Boolean) {
        set(res, size)
        set(codec, coding)
        set(fps, frames)
        set(sound, audio)
        hdr.visibility = if (isHdr) View.VISIBLE else View.GONE
        live.visibility = if (isLive) View.VISIBLE else View.GONE
    }

    // The bitrate of the stream (bits a second; 0 = unknown).
    fun rate(bps: Long) {
        val v = rateText(bps)
        if (v.isEmpty()) {
            rate.visibility = View.GONE
            rateSep.visibility = View.GONE
            return
        }
        val n = v.substringBefore(" ")
        val s = SpannableString("Bitrate $v")
        s.setSpan(StyleSpan(Typeface.BOLD), 8, 8 + n.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        rate.text = s
        rate.visibility = View.VISIBLE
        rateSep.visibility = View.VISIBLE
    }

    // The S and Q bars, every two seconds; the clock, the network and the guide go with them.
    fun meters(s: Int, q: Int) {
        barS.set(s, "#FFD400")
        barQ.set(q, "#2EE59D")
        tvS.text = "$s%"
        tvQ.text = "$q%"
        tick()
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        clock.text = SimpleDateFormat("HH:mm", Locale.US).format(Date(now))
        val cal = Calendar.getInstance()
        set(date, if (big) DAYS[cal.get(Calendar.DAY_OF_WEEK) - 1] + " " + kurdishDigits(SimpleDateFormat("d/M", Locale.US).format(Date(now))) else "")
        network()
        val c = channel
        val (on, next) = if (c == null) Pair(null, null) else Epg.of(c, now)
        if (on == null && next == null) {
            showGuide(false)
            return
        }
        showGuide(true)
        val hm = SimpleDateFormat("HH:mm", Locale.US)
        if (on != null) {
            nowTime.text = hm.format(Date(on.start))
            set(nowTitle, on.title)
            nowDone.set(((now - on.start) * 100 / (on.stop - on.start)).toInt())
            set(nowLeft, a.getString(R.string.epg_left, kurdishDigits(((on.stop - now + 59_999) / 60_000).toString())))
        } else {
            nowTime.text = ""
            set(nowTitle, "—")
            nowDone.set(0)
            set(nowLeft, "")
        }
        if (next != null) {
            nextBox.visibility = View.VISIBLE
            nextTime.text = hm.format(Date(next.start))
            set(nextTitle, next.title)
        } else {
            nextBox.visibility = View.GONE
        }
    }

    // Which network the device is on, its sign, and how strong the signal is.
    @Suppress("DEPRECATION")
    private fun network() {
        val app = a.applicationContext
        var kind = 0
        try {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            if (Build.VERSION.SDK_INT >= 23) {
                val caps = cm.getNetworkCapabilities(cm.activeNetwork)
                kind = when {
                    caps == null -> 0
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 2
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 1
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> 3
                    else -> 2
                }
            } else {
                kind = when (cm.activeNetworkInfo?.type) {
                    null -> 0
                    ConnectivityManager.TYPE_WIFI -> 1
                    ConnectivityManager.TYPE_MOBILE -> 3
                    else -> 2
                }
            }
        } catch (_: Exception) {}
        netIcon.kind = kind
        val pct = Meters.signal(a)
        netText.text = when (kind) {
            1 -> {
                val f = try { (app.getSystemService(Context.WIFI_SERVICE) as WifiManager).connectionInfo.frequency } catch (_: Exception) { 0 }
                val band = if (!big) "" else if (f > 4900) " 5GHz" else if (f > 2000) " 2.4GHz" else ""
                "Wi-Fi$band · $pct%"
            }
            2 -> "Ethernet"
            3 -> "Mobile · $pct%"
            else -> "—"
        }
    }
}
