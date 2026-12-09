package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// The welcome page, once, when a new device has just got its code by itself (Join.kt): "your code is active,
// two years free", and the Telegram channel to join for news of the app. Black, with the number of years
// large on the left. How long, and which channel, come from the panel (the server's /join); with no channel
// there is no Telegram button. On a television, or where nothing opens Telegram, the button shows a QR code
// to read with a phone instead.
class Gift(private val a: Activity, private val months: Int, private val tg: String) {
    private val dp = a.resources.displayMetrics.density
    private val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480
    private val lang = Lang.code(a)
    private val dialog = Dialog(a)

    private fun px(v: Int) = (v * dp).toInt()

    // The same words in the language of the app.
    private fun say(ku: String, ar: String, en: String) = when (lang) { "ar" -> ar; "en" -> en; else -> ku }

    private val years = if (months % 12 == 0) months / 12 else 0

    // "two years", in each language: in years when it is whole years, else in months.
    private fun period(): String = if (years > 0) say(
        when (years) { 1 -> "ساڵێکت"; 2 -> "دوو ساڵت"; 3 -> "سێ ساڵت"; 4 -> "چوار ساڵت"; 5 -> "پێنج ساڵت"; else -> "$years ساڵت" },
        when (years) { 1 -> "سنة"; 2 -> "سنتين"; in 3..10 -> "$years سنوات"; else -> "$years سنة" },
        if (years == 1) "1 year" else "$years years")
    else say(if (months == 1) "مانگێکت" else "$months مانگت",
        when (months) { 1 -> "شهر"; 2 -> "شهرين"; in 3..10 -> "$months أشهر"; else -> "$months شهرًا" },
        if (months == 1) "1 month" else "$months months")

    private fun text(s: String, sp: Float, color: String, bold: Boolean = false): TextView {
        val t = TextView(a)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (big) sp else sp * 0.8f)
        t.setTextColor(Color.parseColor(color))
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        t.setLineSpacing(0f, 1.25f)
        Fonts.fit(t)
        return t
    }

    // A button: white with black words, or black with a grey edge. With the remote on it, a thick white edge.
    private fun button(label: String, white: Boolean, onClick: () -> Unit): TextView {
        val b = text(label, 17f, if (white) "#000000" else "#FFFFFF", true)
        fun shape(on: Boolean) = GradientDrawable().also {
            it.setColor(Color.parseColor(if (white) "#FFFFFF" else "#000000"))
            it.cornerRadius = 10 * dp
            it.setStroke(px(if (on) 3 else 1), Color.parseColor(if (on) (if (white) "#19D3FF" else "#FFFFFF") else "#444444"))
        }
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), shape(true))
        s.addState(intArrayOf(android.R.attr.state_pressed), shape(true))
        s.addState(intArrayOf(), shape(false))
        b.background = s
        b.gravity = Gravity.CENTER
        b.setPadding(px(18), px(10), px(18), px(10))
        b.isFocusable = true
        b.isClickable = true
        b.setOnClickListener { onClick() }
        return b
    }

    private lateinit var side: LinearLayout

    fun show() {
        if (a.isFinishing || a.isDestroyed) return
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(a)
        root.orientation = LinearLayout.HORIZONTAL
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.setBackgroundColor(Color.BLACK)

        // The words, on the right.
        val words = LinearLayout(a)
        words.orientation = LinearLayout.VERTICAL
        words.gravity = Gravity.CENTER_VERTICAL or Gravity.START
        words.layoutDirection = if (lang == "en") View.LAYOUT_DIRECTION_LTR else View.LAYOUT_DIRECTION_RTL
        words.setPadding(px(if (big) 48 else 22), px(20), px(if (big) 48 else 22), px(20))
        words.addView(text(say("بەخێربێیت بۆ Hawez HD", "أهلاً بك في Hawez HD", "Welcome to Hawez HD"), 16f, "#888888"))
        words.addView(text(say("پیرۆزە 🎉", "مبروك 🎉", "Congratulations 🎉"), 34f, "#FFFFFF", true), gap(6))
        words.addView(text(say("کۆدەکەت چالاککرا", "تم تفعيل رمزك", "Your code is active") + "\n" +
            say("${period()} بەخۆڕایی وەرگرت", "حصلت على ${period()} مجانًا", "You got ${period()} free"), 20f, "#FFFFFF"), gap(8))

        val row = LinearLayout(a)
        row.orientation = LinearLayout.HORIZONTAL
        val start = button(say("دەستپێکردن ←", "ابدأ ←", "Start →"), true) { close() }
        row.addView(start)
        if (tg.isNotEmpty()) {
            row.addView(button("✈  @$tg", false) { telegram() },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.marginStart = px(10) })
        }
        words.addView(row, gap(22))
        if (tg.isNotEmpty()) words.addView(text(say("بۆ ئاگاداربوون لە گۆڕانکارییەکان جۆینی تەلەگرام بن",
            "للاطلاع على التحديثات انضم إلى تيليجرام", "Join our Telegram to hear about what's new"), 15f, "#888888"), gap(12))
        root.addView(words, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))

        // The number of years (or months), large, on the left.
        side = LinearLayout(a)
        side.orientation = LinearLayout.VERTICAL
        side.gravity = Gravity.CENTER
        side.setBackgroundColor(Color.parseColor("#111111"))
        number()
        root.addView(side, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.52f))

        dialog.setContentView(root)
        dialog.setCancelable(true)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        dialog.show()
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        start.requestFocus()
    }

    private fun gap(top: Int) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = px(top) }

    private fun number() {
        side.removeAllViews()
        val n = if (years > 0) years else months
        val num = text(n.toString(), 110f, "#FFFFFF", true)
        num.includeFontPadding = false
        side.addView(num)
        val unit = if (years > 0) (if (years == 1) "YEAR FREE" else "YEARS FREE") else (if (months == 1) "MONTH FREE" else "MONTHS FREE")
        val u = text(unit, 18f, "#AAAAAA")
        u.letterSpacing = 0.1f
        side.addView(u, gap(4))
    }

    // Opens the channel in Telegram on a phone; on a television, or where nothing opens it, its QR code instead.
    private fun telegram() {
        val link = "https://t.me/$tg"
        if (Access.kind(a) != "tv") {
            try { a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))); return } catch (_: Exception) {}
        }
        val m = Qr.make(link) ?: return
        side.removeAllViews()
        val q = ImageView(a)
        q.setImageDrawable(QrDrawable(m))
        val s = px(if (big) 200 else 120)
        side.addView(q, LinearLayout.LayoutParams(s, s))
        side.addView(text("@$tg", 18f, "#FFFFFF", true), gap(10))
        side.addView(text(say("بە کامێرای مۆبایل بیخوێنەرەوە", "امسحه بكاميرا الهاتف", "Scan with your phone"), 14f, "#AAAAAA"), gap(4))
    }

    private fun close() { try { dialog.dismiss() } catch (_: Exception) {} }
}
