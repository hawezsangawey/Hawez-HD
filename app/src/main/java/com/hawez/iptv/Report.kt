package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

// «ڕاپۆرتی کێشە»: the red key held while a channel plays opens a card on the right: the channel with its picture
// and speed, and six problems to choose from. OK sends it to the server (POST /complain), which keeps it for the
// panel's «ڕاپۆرتی کێشەکان» and tells Telegram; the card then says thanks and goes. A short press of red does as
// before. In the first runs of the app, a small hint tells of it.
object Report {
    val WHY = listOf(Pair("❚❚", "وێنە دەوەستێت / بار دەکات"), Pair("🔇", "دەنگ نییە"), Pair("⛔", "کەناڵ هەر کار ناکات"),
        Pair("▦", "کوالیتی خراپە"), Pair("🕑", "خشتەی بەرنامە هەڵەیە"), Pair("…", "کێشەی تر"))
    private var held = false
    private var hinted = false
    private var opened = false
    private val main = Handler(Looper.getMainLooper())

    // The red key. Let go soon, it does "short"; held (a few repeats of the key), the card opens, once.
    fun key(a: MainActivity, e: KeyEvent, short: () -> Unit): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_PROG_RED) return false
        when (e.action) {
            KeyEvent.ACTION_DOWN -> {
                if (e.repeatCount == 0) { held = true; opened = false }
                else if (held && !opened && e.repeatCount >= 2) {
                    opened = true
                    if (a.onAir() != null) open(a) else short()
                }
            }
            KeyEvent.ACTION_UP -> {
                if (held && !opened) short()
                held = false
            }
        }
        return true
    }

    private fun dp(c: Context) = c.resources.displayMetrics.density

    private fun text(c: Context, s: String, sp: Float, color: Int, bold: Boolean = false): TextView {
        val t = TextView(c)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(color)
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(t)
        return t
    }

    private fun round(fill: Int, r: Float, d: Float, edge: Int? = null) = GradientDrawable().also {
        it.setColor(fill)
        it.cornerRadius = r * d
        if (edge != null) it.setStroke((1.5f * d).toInt(), edge)
    }

    // The picture and its speed, as the player has them now: "1080p · 8.4 Mbps".
    private fun quality(a: MainActivity): String {
        val v = a.exo()?.videoFormat ?: return ""
        val parts = ArrayList<String>()
        if (v.height > 0) parts.add("${v.height}p")
        if (v.bitrate > 0) parts.add(String.format(Locale.US, "%.1f Mbps", v.bitrate / 1e6))
        return parts.joinToString(" · ")
    }

    fun open(a: MainActivity) {
        val c = a.onAir() ?: return
        val d = dp(a)
        fun px(v: Float) = (v * d).toInt()
        val num = placeIn(a.shown, c) + 1
        val q = quality(a)
        val dialog = Dialog(a)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = FrameLayout(a)
        val card = LinearLayout(a)
        card.orientation = LinearLayout.VERTICAL
        card.layoutDirection = View.LAYOUT_DIRECTION_RTL
        card.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF50B1E5C.toInt(), 0xF5102A7A.toInt())).also {
            it.cornerRadius = 28 * d
            it.setStroke(px(1.5f), 0x4DFFFFFF)
        }
        card.setPadding(px(18f), px(16f), px(18f), px(14f))
        root.addView(card, FrameLayout.LayoutParams(px(360f), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.CENTER_VERTICAL).also { it.marginEnd = px(36f) })

        // The head: a red warning sign, the name and the question.
        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        val sign = text(a, "⚠", 22f, Color.WHITE, true)
        sign.gravity = Gravity.CENTER
        sign.background = round(0xFFE5484D.toInt(), 12f, d)
        head.addView(sign, LinearLayout.LayoutParams(px(44f), px(44f)))
        val words = LinearLayout(a)
        words.orientation = LinearLayout.VERTICAL
        words.addView(text(a, "ڕاپۆرتی کێشە", 20f, Color.WHITE, true))
        words.addView(text(a, "کێشەکە چییە؟", 13f, 0xFFB9C3E6.toInt()))
        head.addView(words, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(12f) })
        card.addView(head)

        // The channel.
        val ch = LinearLayout(a)
        ch.gravity = Gravity.CENTER_VERTICAL
        ch.layoutDirection = View.LAYOUT_DIRECTION_LTR
        ch.background = round(0x1FFFFFFF, 16f, d)
        ch.setPadding(px(10f), px(8f), px(12f), px(8f))
        val logo = LogoBox(a)
        logo.set(c, d * 0.7f, 10 * d)
        ch.addView(logo, LinearLayout.LayoutParams(px(46f), px(32f)))
        ch.addView(text(a, (if (num > 0) "$num · " else "") + c.name, 16f, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(10f) })
        if (q.isNotEmpty()) ch.addView(text(a, q, 12f, 0xFFB9C3E6.toInt()))
        card.addView(ch, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(12f) })

        // The six problems: the one the remote is on is yellow.
        val rows = ArrayList<TextView>()
        for ((i, w) in WHY.withIndex()) {
            val r = text(a, w.first + "   " + w.second, 15f, Color.WHITE, true)
            r.setPadding(px(16f), px(11f), px(16f), px(11f))
            r.isFocusable = true
            r.isClickable = true
            r.background = round(0x26FFFFFF, 14f, d)
            r.setOnFocusChangeListener { v, has ->
                v.background = round(if (has) 0xFFFFE066.toInt() else 0x26FFFFFF, 14f, d)
                (v as TextView).setTextColor(if (has) 0xFF0A1A44.toInt() else Color.WHITE)
            }
            r.setOnClickListener { send(a, dialog, card, c, num, i, q) }
            rows.add(r)
            card.addView(r, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(if (i == 0) 12f else 7f) })
        }
        val foot = LinearLayout(a)
        foot.addView(text(a, "▲▼ هەڵبژاردن · OK ناردن", 12f, 0xFF9FB0D8.toInt()), LinearLayout.LayoutParams(0, -2, 1f))
        foot.addView(text(a, "Back داخستن", 12f, 0xFF9FB0D8.toInt()))
        card.addView(foot, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(10f) })
        Fonts.watch(card)

        dialog.setContentView(root)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.window?.setDimAmount(0f)
        dialog.show()
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        rows[0].requestFocus()
    }

    // Sends the report, then thanks in the same card, which goes by itself.
    private fun send(a: MainActivity, dialog: Dialog, card: LinearLayout, c: Channel, num: Int, why: Int, q: String) {
        val d = dp(a)
        card.removeAllViews()
        card.gravity = Gravity.CENTER_HORIZONTAL
        val mark = text(a, "…", 34f, Color.WHITE, true)
        mark.gravity = Gravity.CENTER
        mark.background = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(0x33FFFFFF) }
        card.addView(mark, LinearLayout.LayoutParams((72 * d).toInt(), (72 * d).toInt()).also { it.topMargin = (8 * d).toInt() })
        val title = text(a, "دەنێردرێت…", 19f, Color.WHITE, true)
        title.gravity = Gravity.CENTER
        card.addView(title, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = (12 * d).toInt() })
        val sub = text(a, c.name + " · " + WHY[why].second, 13f, 0xFFB9C3E6.toInt())
        sub.gravity = Gravity.CENTER
        card.addView(sub, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = (4 * d).toInt(); it.bottomMargin = (10 * d).toInt() })
        val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        val body = JSONObject().put("code", p.getString("code", "") ?: "").put("device", Access.deviceKey(a)).put("ch", c.name.take(60))
            .put("num", num).put("why", why).put("q", q).put("model", Build.MODEL.take(40)).toString()
        val u = a.getString(R.string.api_url).trimEnd('/') + "/complain"
        Thread {
            val good = try {
                val k = URL(u).openConnection() as HttpURLConnection
                k.requestMethod = "POST"
                k.doOutput = true
                k.connectTimeout = 10000
                k.readTimeout = 10000
                k.setRequestProperty("content-type", "application/json")
                k.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                val r = k.responseCode
                k.disconnect()
                r == 200
            } catch (_: Exception) { false }
            main.post {
                if (!dialog.isShowing) return@post
                mark.text = if (good) "✓" else "!"
                mark.background = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(if (good) 0xFF2EB872.toInt() else 0xFFE5484D.toInt()) }
                title.text = if (good) "سوپاس، ڕاپۆرتەکەت گەیشت" else "نەنێردرا، دواتر هەوڵ بدەرەوە"
                sub.text = if (good) "بەم زووانە سەیری دەکەین" else sub.text
                for (t in listOf(mark, title, sub)) Fonts.fit(t)
                main.postDelayed({ if (dialog.isShowing) dialog.dismiss() }, 2500)
            }
        }.start()
    }

    // The hint, in the top corner for a few seconds, the first time a channel fills the screen in each of the first
    // three runs of the app.
    fun hint(a: Activity) {
        val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        val n = p.getInt("rp_hint", 0)
        if (hinted || n >= 3 || PhoneLook.phone(a)) return
        hinted = true
        p.edit().putInt("rp_hint", n + 1).apply()
        val root = a.findViewById<ViewGroup?>(android.R.id.content) ?: return
        val d = dp(a)
        val pill = LinearLayout(a)
        pill.gravity = Gravity.CENTER_VERTICAL
        pill.layoutDirection = View.LAYOUT_DIRECTION_RTL
        pill.background = round(0xF20B1E5C.toInt(), 99f, d, 0x4DFFFFFF)
        pill.setPadding((16 * d).toInt(), (10 * d).toInt(), (16 * d).toInt(), (10 * d).toInt())
        val dot = View(a)
        dot.background = round(0xFFE5484D.toInt(), 5f, d)
        pill.addView(dot, LinearLayout.LayoutParams((26 * d).toInt(), (16 * d).toInt()))
        pill.addView(text(a, "دوگمەی سوور بۆ ماوەیەک دابگرە = ڕاپۆرتی کێشە", 14f, Color.WHITE), LinearLayout.LayoutParams(-2, -2).also { it.marginStart = (10 * d).toInt() })
        pill.alpha = 0f
        root.addView(pill, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.LEFT).also { it.setMargins((28 * d).toInt(), (24 * d).toInt(), 0, 0) })
        pill.animate().alpha(1f).setStartDelay(1500).setDuration(300).start()
        main.postDelayed({ pill.animate().alpha(0f).setDuration(400).withEndAction { root.removeView(pill) }.start() }, 7000)
    }
}
