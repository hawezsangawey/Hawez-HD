package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// What the player tells the channel card at the bottom of the picture, whichever kind of card it is.
interface InfoView {
    fun channel(c: Channel, index: Int)
    fun facts(size: String, coding: String, frames: String, audio: String, isHdr: Boolean, isLive: Boolean)
    fun rate(bps: Long)
    fun meters(s: Int, q: Int)
}

// The Hawez name of the cards, as activity_main.xml writes it; kept, since a card built again finds it no more.
internal var brandName = ""

// The card chosen in Settings ("bar"; «کارت بە دوگمەکان», InfoKeys.kt, when none was chosen), built into the
// info bar of activity_main.xml. The info bar is first put back where that file puts it, since some kinds of card
// take the whole width or the whole screen.
fun infoFor(a: Activity, box: LinearLayout): InfoView {
    box.findViewById<TextView>(R.id.infoBrand)?.text?.toString()?.let { brandName = it }
    val d = a.resources.displayMetrics.density
    (box.layoutParams as? FrameLayout.LayoutParams)?.let {
        it.width = ViewGroup.LayoutParams.MATCH_PARENT
        it.height = ViewGroup.LayoutParams.WRAP_CONTENT
        it.gravity = Gravity.BOTTOM
        it.setMargins((16 * d).toInt(), 0, (16 * d).toInt(), (16 * d).toInt())
        box.layoutParams = it
    }
    // The skins (Skin.kt), iCone (Icone.kt) and the second kind of style (Style2Bar.kt) bring their own bar.
    val style = Style2.of(a)
    // Or the bar of another look than the list's, put together in the plugins (PlugMix.kt).
    val mix = PlugMix.bar(a)
    val own = mix == PlugMix.MAIN
    val skin = if (own) null else mix ?: Skins.of(a)
    val card: InfoView = if (skin != null) SkinBar(a, box, skin) else if (!own && IconeList.on(a)) IconeBar(a, box) else if (!own && style.isNotEmpty()) Style2Bar(a, box, style) else when (val kind = Looks.barOf(a)) {
        "keys" -> InfoKeys(a, box)
        "card" -> InfoCard(a, box)
        "gold" -> InfoGold(a, box)
        else -> InfoLine(a, box, kind)
    }
    // Then where it was chosen to stand, «OSD Position» (Osd.kt).
    Osd.forget(box)
    Osd.place(a, box)
    return card
}

// The smaller kinds of card, in the colours of the look chosen:
//   "recv"  as a satellite receiver: the number in a box at the top corner, the rest over a shade at the bottom;
//   "glass" a bar of clear glass with the number, the logo, the name and its labels;
//   "thin"  one thin line along the whole bottom, under a line of the look's colour;
//   "thinh" the same line with rounded ends, the Hawez H and the number at its start.
class InfoLine(private val a: Activity, private val box: LinearLayout, private val kind: String) : InfoView {
    private val dp = a.resources.displayMetrics.density
    private val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val prefs = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private val look = Looks.now(a)
    private val hex = String.format("#%08X", look.accent)
    private val num = text(if (kind == "recv") 30f else 20f, look.accent, true)
    private val name = text(if (kind == "recv") 28f else 19f, Color.WHITE, true)
    private val now = text(if (kind == "recv") 17f else 16f, Color.parseColor("#DDE6F7"))
    private val res = chip(false)
    private val live = chip(true)
    private val logo = ImageView(a)
    private val clock = text(if (kind == "recv") 26f else 19f, Color.WHITE, true)
    private val barS = Segments(dp)
    private val barQ = Segments(dp)
    private val done = Progress()
    private var channel: Channel? = null

    private fun px(v: Float) = (v * dp).toInt()
    private fun sz(v: Float) = if (big) v else v * 0.75f

    private fun text(sp: Float, color: Int, bold: Boolean = false, s: String = ""): TextView {
        val t = TextView(a)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sz(sp))
        t.setTextColor(color)
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        t.includeFontPadding = false
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        return t
    }

    private fun round(fill: Int, r: Float, edge: Int? = null, w: Float = 1f) = GradientDrawable().also {
        it.setColor(fill)
        it.cornerRadius = r * dp
        if (edge != null) it.setStroke(px(w).coerceAtLeast(1), edge)
    }

    // A small label: the size of the picture (in the look's colour) or LIVE (red).
    private fun chip(red: Boolean): TextView {
        val t = text(13f, if (red) Color.WHITE else look.accent, true)
        t.background = if (red) round(Color.parseColor("#E11D48"), 6f) else round(Color.TRANSPARENT, 6f, look.accent)
        t.setPadding(px(6f), px(2f), px(6f), px(2f))
        if (red) t.text = "● LIVE"
        return t
    }

    private fun row() = LinearLayout(a).also { it.orientation = LinearLayout.HORIZONTAL; it.gravity = Gravity.CENTER_VERTICAL }
    private fun at(start: Float) = LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = px(start) }
    private fun add(r: LinearLayout, v: View, start: Float) = r.addView(v, at(start))
    private fun grow(r: LinearLayout, v: View, start: Float) = r.addView(v, LinearLayout.LayoutParams(0, wrap, 1f).also { it.marginStart = px(start) })

    // "S" and "Q" with their small squares.
    private fun meters(r: LinearLayout, start: Float) {
        for ((label, bar) in listOf(Pair("S", barS), Pair("Q", barQ))) {
            add(r, text(13f, Color.WHITE, true, label), if (bar === barS) start else 10f)
            val v = View(a)
            v.background = bar
            r.addView(v, LinearLayout.LayoutParams(px(sz(60f)), px(sz(7f))).also { it.marginStart = px(6f) })
        }
    }

    init {
        box.removeAllViews()
        box.layoutDirection = View.LAYOUT_DIRECTION_LTR
        box.setPadding(0, 0, 0, 0)
        num.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        logo.scaleType = ImageView.ScaleType.FIT_CENTER
        when (kind) {
            "recv" -> receiver()
            "glass" -> glass()
            else -> thin(kind == "thinh")
        }
        meters(0, 0)
    }

    private fun receiver() {
        (box.layoutParams as? FrameLayout.LayoutParams)?.let {
            it.height = ViewGroup.LayoutParams.MATCH_PARENT
            it.setMargins(0, 0, 0, 0)
            box.layoutParams = it
        }
        box.orientation = LinearLayout.VERTICAL
        box.background = null
        num.setTextColor(look.ink)
        num.background = round(look.accent, 12f)
        num.setPadding(px(14f), px(4f), px(14f), px(4f))
        box.addView(num, LinearLayout.LayoutParams(wrap, wrap).also {
            it.gravity = Gravity.END
            it.topMargin = px(sz(24f))
            it.marginEnd = px(sz(28f))
        })
        box.addView(View(a), LinearLayout.LayoutParams(1, 0, 1f))
        val foot = row()
        foot.gravity = Gravity.BOTTOM
        foot.background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf((look.screen[0] and 0xFFFFFF) or 0xF2000000.toInt(), Color.TRANSPARENT))
        foot.setPadding(px(sz(32f)), px(sz(60f)), px(sz(32f)), px(sz(22f)))
        foot.addView(logo, LinearLayout.LayoutParams(px(sz(88f)), px(sz(60f))))
        val mid = LinearLayout(a)
        mid.orientation = LinearLayout.VERTICAL
        mid.addView(name)
        val line = View(a)
        line.background = done
        mid.addView(line, LinearLayout.LayoutParams(px(sz(320f)), px(5f)).also { it.topMargin = px(8f) })
        val sub = row()
        sub.addView(now, LinearLayout.LayoutParams(0, wrap, 1f))
        add(sub, res, 10f)
        mid.addView(sub, LinearLayout.LayoutParams(px(sz(520f)), wrap).also { it.topMargin = px(8f) })
        grow(foot, mid, 18f)
        val end = LinearLayout(a)
        end.orientation = LinearLayout.VERTICAL
        end.gravity = Gravity.END
        end.addView(clock, LinearLayout.LayoutParams(wrap, wrap).also { it.gravity = Gravity.END })
        val m = row()
        meters(m, 0f)
        end.addView(m, LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = px(10f) })
        add(foot, end, 16f)
        box.addView(foot, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap))
    }

    private fun glass() {
        box.orientation = LinearLayout.HORIZONTAL
        box.gravity = Gravity.CENTER_VERTICAL
        val g = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#4DFFFFFF"), Color.parseColor("#26FFFFFF")))
        g.cornerRadius = 24 * dp
        g.setStroke(px(1.5f), Color.parseColor("#B3FFFFFF"))
        box.background = g
        box.setPadding(px(sz(16f)), px(sz(12f)), px(sz(20f)), px(sz(12f)))
        num.background = round(Color.parseColor("#40FFFFFF"), 12f)
        num.gravity = Gravity.CENTER
        box.addView(num, LinearLayout.LayoutParams(px(sz(64f)), px(sz(52f))))
        logo.background = round(Color.parseColor("#26FFFFFF"), 10f)
        logo.setPadding(px(4f), px(4f), px(4f), px(4f))
        box.addView(logo, LinearLayout.LayoutParams(px(sz(76f)), px(sz(52f))).also { it.marginStart = px(12f) })
        val mid = LinearLayout(a)
        mid.orientation = LinearLayout.VERTICAL
        mid.addView(name)
        val tags = row()
        tags.addView(live)
        add(tags, res, 6f)
        add(tags, now, 10f)
        mid.addView(tags, LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = px(7f) })
        grow(box, mid, 14f)
        val end = LinearLayout(a)
        end.orientation = LinearLayout.VERTICAL
        end.addView(clock, LinearLayout.LayoutParams(wrap, wrap).also { it.gravity = Gravity.END })
        val m = row()
        meters(m, 0f)
        end.addView(m, LinearLayout.LayoutParams(wrap, wrap).also { it.topMargin = px(8f) })
        add(box, end, 14f)
    }

    private fun thin(withH: Boolean) {
        box.orientation = LinearLayout.HORIZONTAL
        box.gravity = Gravity.CENTER_VERTICAL
        if (withH) {
            box.background = Looks.card(a, 22f)
            box.setPadding(px(6f), px(6f), px(sz(18f)), px(6f))
            val pill = row()
            pill.background = round((look.screen[0] and 0xFFFFFF) or 0xE6000000.toInt(), 16f)
            pill.setPadding(px(10f), px(4f), px(12f), px(4f))
            val mark = ImageView(a)
            mark.setImageResource(R.drawable.logo_h)
            pill.addView(mark, LinearLayout.LayoutParams(px(sz(26f)), px(sz(24f))))
            add(pill, num, 8f)
            box.addView(pill)
        } else {
            (box.layoutParams as? FrameLayout.LayoutParams)?.let { it.setMargins(0, 0, 0, 0); box.layoutParams = it }
            val fill = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, look.bar)
            val layers = LayerDrawable(arrayOf(ColorDrawable(look.accent), fill))
            layers.setLayerInset(1, 0, px(2.5f), 0, 0)
            box.background = layers
            box.setPadding(px(sz(24f)), px(sz(12f)), px(sz(24f)), px(sz(10f)))
            box.addView(num)
        }
        add(box, name, 14f)
        grow(box, now, 14f)
        add(box, res, 10f)
        val m = row()
        meters(m, 0f)
        add(box, m, 16f)
        add(box, clock, 16f)
    }

    private fun set(t: TextView, s: String) {
        t.text = s
        t.visibility = if (s.isEmpty()) View.GONE else View.VISIBLE
        Fonts.fit(t)
    }

    override fun channel(c: Channel, index: Int) {
        channel = c
        num.text = String.format(Locale.US, if (kind == "recv") "%03d" else "%d", index + 1)
        if (c.logo.isEmpty()) logo.setImageDrawable(null) else logo.load(c.logo)
        logo.visibility = if (c.logo.isEmpty() && kind == "recv") View.INVISIBLE else View.VISIBLE
        name.text = c.name
        facts("", "", "", "", false, false)
        tick()
    }

    override fun facts(size: String, coding: String, frames: String, audio: String, isHdr: Boolean, isLive: Boolean) {
        set(res, size)
        live.visibility = if (isLive) View.VISIBLE else View.GONE
    }

    // These kinds of card have no room for the bitrate.
    override fun rate(bps: Long) {}

    override fun meters(s: Int, q: Int) {
        barS.set(s, hex)
        barQ.set(q, hex)
        tick()
    }

    // The clock, and the programme on now (or else the channel's category) with how far along it is.
    private fun tick() {
        val t = System.currentTimeMillis()
        clock.text = SimpleDateFormat(if (prefs.getBoolean("clock12", false)) "h:mm" else "HH:mm", Locale.US).format(Date(t))
        val c = channel ?: return
        val on = if (prefs.getBoolean("epg_on", true)) Epg.of(c, t).first else null
        set(now, on?.title ?: c.group)
        done.set(if (on == null) 0 else ((t - on.start) * 100 / (on.stop - on.start)).toInt())
    }
}
