package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import coil.load
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale

// One match, as the panel set it: the two teams and their logos, the league, the channel and when it starts;
// and, while it is played, the goals of each and the minute, as the panel writes them ("" when not given).
class Game(val a: String, val b: String, val al: String, val bl: String, val lg: String, val ch: String, val at: Long,
           val sa: String = "", val sb: String = "", val min: String = "")

// The panel's answer (/matches) read; a match without both teams or a time is left out.
fun readGames(answer: String): List<Game> = try {
    val arr = JSONObject(answer).optJSONArray("matches")
    val f = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).also { it.timeZone = java.util.TimeZone.getTimeZone("UTC") }
    (0 until (arr?.length() ?: 0)).mapNotNull { i ->
        val o = arr!!.getJSONObject(i)
        val at = try { f.parse(o.optString("at"))?.time ?: 0L } catch (_: Exception) { 0L }
        if (o.optString("a").isEmpty() || o.optString("b").isEmpty() || at == 0L) null
        else Game(o.optString("a"), o.optString("b"), o.optString("al"), o.optString("bl"), o.optString("lg"), o.optString("ch"), at,
            o.optString("sa"), o.optString("sb"), o.optString("min"))
    }.sortedBy { it.at }
} catch (_: Exception) {
    emptyList()
}

// 0 = still to come, 1 = being played (two hours from its start), 2 = over.
fun gameState(at: Long, now: Long): Int = when {
    now < at -> 0
    now < at + 2 * 3600_000L -> 1
    else -> 2
}

// The channel of the list that a match is on: the same name, or the same name made plain (Epg.kt).
fun channelFor(name: String, all: List<Channel>): Channel? {
    if (name.isBlank()) return null
    all.firstOrNull { it.name.equals(name.trim(), true) }?.let { return it }
    val p = plainName(name)
    if (p.isEmpty()) return null
    return all.firstOrNull { plainName(it.name) == p } ?: all.firstOrNull { plainName(it.name).startsWith(p) }
}

// What the new screens share: words in the app's font, the glass of the app, a row the remote can stand on.
object Look {
    fun dp(c: Context) = c.resources.displayMetrics.density
    fun px(c: Context, v: Float) = (v * dp(c)).toInt()

    fun text(c: Context, s: String, sp: Float, col: String, bold: Boolean = false) = TextView(c).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(Color.parseColor(col))
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(it)
    }

    fun shape(c: Context, fill: String, r: Float, edge: String? = null, w: Float = 1f) = GradientDrawable().also {
        it.setColor(Color.parseColor(fill))
        it.cornerRadius = r * dp(c)
        if (edge != null) it.setStroke(px(c, w), Color.parseColor(edge))
    }

    // A row: clear, and framed in white with a light glass while the remote stands on it.
    fun focusable(v: View) {
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), shape(v.context, "#33FFFFFF", 14f, "#FFFFFF", 2.5f))
        s.addState(intArrayOf(), shape(v.context, "#0FFFFFFF", 14f, "#1AFFFFFF"))
        v.background = s
        v.isFocusable = true
        v.isClickable = true
    }

    // A window over the whole screen in the app's colours, with a title; "body" is where its rows go.
    fun screen(a: Activity, title: String, body: View): Dialog {
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(a)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#F2101848"), Color.parseColor("#F20B2A6B"), Color.parseColor("#F20E4A80")))
        val m = px(a, 20f)
        root.setPadding(m, px(a, 14f), m, m)
        root.addView(text(a, title, 24f, "#FFE066", true))
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f).also { it.topMargin = px(a, 10f) })
        d.setContentView(root)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        return d
    }
}

// Today's matches, as the panel set them: OK on one plays its channel.
object Games {
    @Volatile
    var last: List<Game> = emptyList()
        private set

    // Asks the server (in the background); "done" is told on the screen's thread.
    fun fetch(a: Activity, done: (List<Game>) -> Unit) {
        val u = a.getString(R.string.api_url).trimEnd('/') + "/matches"
        Thread {
            val got = try {
                val c = URL(u).openConnection() as HttpURLConnection
                c.connectTimeout = 10000
                c.readTimeout = 15000
                try { readGames(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
            } catch (_: Exception) { null }
            if (got != null) last = got
            a.runOnUiThread { if (!a.isFinishing && !a.isDestroyed) done(got ?: last) }
        }.start()
    }

    fun show(a: Activity, list: List<Game>, all: List<Channel>, play: (Channel) -> Unit) {
        val rows = LinearLayout(a)
        rows.orientation = LinearLayout.VERTICAL
        val scroll = ScrollView(a)
        scroll.addView(rows)
        val d = Look.screen(a, "⚽ یارییەکانی ئەمڕۆ", scroll)
        val now = System.currentTimeMillis()
        val clock = SimpleDateFormat("HH:mm", Locale.US)
        val dayName = SimpleDateFormat("EEE", Locale("ckb"))
        if (list.isEmpty()) rows.addView(Look.text(a, "ئەمڕۆ هیچ یارییەک دانەنراوە.", 18f, "#CFD8EE"))
        var first: View? = null
        for (g in list) {
            val st = gameState(g.at, now)
            val ch = channelFor(g.ch, all)
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(Look.px(a, 14f), Look.px(a, 10f), Look.px(a, 14f), Look.px(a, 10f))
            Look.focusable(r)
            val time = Look.text(a, clock.format(g.at), 22f, if (st == 1) "#FF5C5C" else "#FFD400", true)
            time.textDirection = View.TEXT_DIRECTION_LTR
            r.addView(time, LinearLayout.LayoutParams(Look.px(a, 76f), -2))
            r.addView(team(a, g.a, g.al), LinearLayout.LayoutParams(0, -2, 1f))
            val score = if (g.sa.isEmpty() && g.sb.isEmpty()) "×" else g.sa.ifEmpty { "0" } + " - " + g.sb.ifEmpty { "0" }
            r.addView(Look.text(a, score, 22f, if (score == "×") "#FFFFFF" else "#FFD400", true).also { it.gravity = Gravity.CENTER; it.textDirection = View.TEXT_DIRECTION_LTR }, LinearLayout.LayoutParams(Look.px(a, 76f), -2))
            r.addView(team(a, g.b, g.bl), LinearLayout.LayoutParams(0, -2, 1f))
            val side = LinearLayout(a)
            side.orientation = LinearLayout.VERTICAL
            side.addView(Look.text(a, when (st) { 1 -> "🔴 ڕاستەوخۆ" + if (g.min.isNotEmpty()) " · " + g.min else ""; 2 -> "کۆتایی هات"; else -> if (sameDay(g.at, now)) "ئەمڕۆ" else dayName.format(g.at) }, 14f,
                if (st == 1) "#FF8A8A" else "#AAB6D3", st == 1))
            side.addView(Look.text(a, (if (g.ch.isNotEmpty()) "📺 " + g.ch else "") + (if (g.lg.isNotEmpty()) "  ·  " + g.lg else ""), 14f, "#CFD8EE"))
            r.addView(side, LinearLayout.LayoutParams(Look.px(a, 220f), -2).also { it.marginStart = Look.px(a, 10f) })
            r.setOnClickListener {
                if (ch == null) Toastish.say(a, if (g.ch.isEmpty()) "کەناڵی ئەم یارییە دانەنراوە" else "«" + g.ch + "» لە لیستەکەدا نییە")
                else { d.dismiss(); play(ch) }
            }
            rows.addView(r, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = Look.px(a, 6f) })
            if (first == null && st < 2) first = r
        }
        (first ?: rows.getChildAt(0))?.requestFocus()
    }

    private fun team(a: Activity, name: String, logo: String): View {
        val box = LinearLayout(a)
        box.gravity = Gravity.CENTER_VERTICAL
        if (logo.isNotEmpty()) {
            val im = ImageView(a)
            im.load(logo)
            box.addView(im, LinearLayout.LayoutParams(Look.px(a, 34f), Look.px(a, 34f)).also { it.marginEnd = Look.px(a, 8f) })
        }
        box.addView(Look.text(a, name, 19f, "#FFFFFF", true).also { it.maxLines = 1 })
        return box
    }

    private fun sameDay(x: Long, y: Long): Boolean {
        val f = SimpleDateFormat("yyyyMMdd", Locale.US)
        return f.format(x) == f.format(y)
    }
}L -> 1
    else -> 2
}

// The channel of the list that a match is on: the same name, or the same name made plain (Epg.kt).
fun channelFor(name: String, all: List<Channel>): Channel? {
    if (name.isBlank()) return null
    all.firstOrNull { it.name.equals(name.trim(), true) }?.let { return it }
    val p = plainName(name)
    if (p.isEmpty()) return null
    return all.firstOrNull { plainName(it.name) == p } ?: all.firstOrNull { plainName(it.name).startsWith(p) }
}

// What the new screens share: words in the app's font, the glass of the app, a row the remote can stand on.
object Look {
    fun dp(c: Context) = c.resources.displayMetrics.density
    fun px(c: Context, v: Float) = (v * dp(c)).toInt()

    fun text(c: Context, s: String, sp: Float, col: String, bold: Boolean = false) = TextView(c).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(Color.parseColor(col))
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(it)
    }

    fun shape(c: Context, fill: String, r: Float, edge: String? = null, w: Float = 1f) = GradientDrawable().also {
        it.setColor(Color.parseColor(fill))
        it.cornerRadius = r * dp(c)
        if (edge != null) it.setStroke(px(c, w), Color.parseColor(edge))
    }

    // A row: clear, and framed in white with a light glass while the remote stands on it.
    fun focusable(v: View) {
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), shape(v.context, "#33FFFFFF", 14f, "#FFFFFF", 2.5f))
        s.addState(intArrayOf(), shape(v.context, "#0FFFFFFF", 14f, "#1AFFFFFF"))
        v.background = s
        v.isFocusable = true
        v.isClickable = true
    }

    // A window over the whole screen in the app's colours, with a title; "body" is where its rows go.
    fun screen(a: Activity, title: String, body: View): Dialog {
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(a)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#F2101848"), Color.parseColor("#F20B2A6B"), Color.parseColor("#F20E4A80")))
        val m = px(a, 20f)
        root.setPadding(m, px(a, 14f), m, m)
        root.addView(text(a, title, 24f, "#FFE066", true))
        root.addView(body, LinearLayout.LayoutParams(-1, 0, 1f).also { it.topMargin = px(a, 10f) })
        d.setContentView(root)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        return d
    }
}

// Today's matches, as the panel set them: OK on one plays its channel.
object Games {
    @Volatile
    var last: List<Game> = emptyList()
        private set

    // Asks the server (in the background); "done" is told on the screen's thread.
    fun fetch(a: Activity, done: (List<Game>) -> Unit) {
        val u = a.getString(R.string.api_url).trimEnd('/') + "/matches"
        Thread {
            val got = try {
                val c = URL(u).openConnection() as HttpURLConnection
                c.connectTimeout = 10000
                c.readTimeout = 15000
                try { readGames(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
            } catch (_: Exception) { null }
            if (got != null) last = got
            a.runOnUiThread { if (!a.isFinishing && !a.isDestroyed) done(got ?: last) }
        }.start()
    }

    fun show(a: Activity, list: List<Game>, all: List<Channel>, play: (Channel) -> Unit) {
        val rows = LinearLayout(a)
        rows.orientation = LinearLayout.VERTICAL
        val scroll = ScrollView(a)
        scroll.addView(rows)
        val d = Look.screen(a, "⚽ یارییەکانی ئەمڕۆ", scroll)
        val now = System.currentTimeMillis()
        val clock = SimpleDateFormat("HH:mm", Locale.US)
        val dayName = SimpleDateFormat("EEE", Locale("ckb"))
        if (list.isEmpty()) rows.addView(Look.text(a, "ئەمڕۆ هیچ یارییەک دانەنراوە.", 18f, "#CFD8EE"))
        var first: View? = null
        for (g in list) {
            val st = gameState(g.at, now)
            val ch = channelFor(g.ch, all)
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(Look.px(a, 14f), Look.px(a, 10f), Look.px(a, 14f), Look.px(a, 10f))
            Look.focusable(r)
            val time = Look.text(a, clock.format(g.at), 22f, if (st == 1) "#FF5C5C" else "#FFD400", true)
            time.textDirection = View.TEXT_DIRECTION_LTR
            r.addView(time, LinearLayout.LayoutParams(Look.px(a, 76f), -2))
            r.addView(team(a, g.a, g.al), LinearLayout.LayoutParams(0, -2, 1f))
            r.addView(Look.text(a, "×", 22f, "#FFFFFF", true).also { it.gravity = Gravity.CENTER }, LinearLayout.LayoutParams(Look.px(a, 40f), -2))
            r.addView(team(a, g.b, g.bl), LinearLayout.LayoutParams(0, -2, 1f))
            val side = LinearLayout(a)
            side.orientation = LinearLayout.VERTICAL
            side.addView(Look.text(a, when (st) { 1 -> "🔴 ڕاستەوخۆ"; 2 -> "کۆتایی هات"; else -> if (sameDay(g.at, now)) "ئەمڕۆ" else dayName.format(g.at) }, 14f,
                if (st == 1) "#FF8A8A" else "#AAB6D3", st == 1))
            side.addView(Look.text(a, (if (g.ch.isNotEmpty()) "📺 " + g.ch else "") + (if (g.lg.isNotEmpty()) "  ·  " + g.lg else ""), 14f, "#CFD8EE"))
            r.addView(side, LinearLayout.LayoutParams(Look.px(a, 220f), -2).also { it.marginStart = Look.px(a, 10f) })
            r.setOnClickListener {
                if (ch == null) Toastish.say(a, if (g.ch.isEmpty()) "کەناڵی ئەم یارییە دانەنراوە" else "«" + g.ch + "» لە لیستەکەدا نییە")
                else { d.dismiss(); play(ch) }
            }
            rows.addView(r, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = Look.px(a, 6f) })
            if (first == null && st < 2) first = r
        }
        (first ?: rows.getChildAt(0))?.requestFocus()
    }

    private fun team(a: Activity, name: String, logo: String): View {
        val box = LinearLayout(a)
        box.gravity = Gravity.CENTER_VERTICAL
        if (logo.isNotEmpty()) {
            val im = ImageView(a)
            im.load(logo)
            box.addView(im, LinearLayout.LayoutParams(Look.px(a, 34f), Look.px(a, 34f)).also { it.marginEnd = Look.px(a, 8f) })
        }
        box.addView(Look.text(a, name, 19f, "#FFFFFF", true).also { it.maxLines = 1 })
        return box
    }

    private fun sameDay(x: Long, y: Long): Boolean {
        val f = SimpleDateFormat("yyyyMMdd", Locale.US)
        return f.format(x) == f.format(y)
    }
}
