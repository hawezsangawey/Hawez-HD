package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// Opens the app when the TV or box is switched on, if Settings says so and a code is set.
class BootStart : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val p = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        if (!p.getBoolean("autostart", true)) return
        if ((p.getString("code", "") ?: "").isEmpty() && (p.getString("url", "") ?: "").isEmpty()) return
        try {
            c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }
}

// Android 10 and later lets an app open by itself at start only when it may draw over other apps.
// The app asks for that once (or again when the viewer turns the choice on in Settings).
object AutoStart {
    fun allowed(c: Context) = Build.VERSION.SDK_INT < 29 || Settings.canDrawOverlays(c)

    fun offer(a: Activity, force: Boolean = false) {
        val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        if (!p.getBoolean("autostart", true) || allowed(a)) return
        if (!force && p.getBoolean("boot_asked", false)) return
        p.edit().putBoolean("boot_asked", true).apply()
        Ask.box(a, "کردنەوەی خۆکار",
            "بۆ ئەوەی ئەپەکە لە کاتی هەڵکردنی تەلەفیزیۆن خۆی بکرێتەوە، لە پەڕەی داهاتوو Hawez HD چالاک بکە.", null, "باشە") {
            try {
                a.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + a.packageName)))
            } catch (_: Exception) {
                try { a.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) } catch (_: Exception) {}
            }
        }
    }
}

// Seven days before the code ends, once a day: how many days are left, with the seller's QR code.
object Expiry {
    fun due(left: Int?, shownDay: String, today: String) = left != null && left in 0..7 && shownDay != today

    fun words(left: Int) = if (left == 0) "کۆدەکەت ئەمڕۆ کۆتایی دێت." else "کۆدەکەت $left ڕۆژی ماوە."

    // The way to reach the seller: WhatsApp first, else the first one the panel has set.
    fun reach(contact: Map<String, String>): Pair<String, String>? {
        for (k in listOf("wa") + CONTACTS.map { it.key }) {
            val raw = contact[k] ?: continue
            val link = contactLink(k, raw) ?: continue
            return link to contactShown(k, raw)
        }
        return null
    }

    fun check(a: Activity) {
        val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val left = daysLeft(p.getString("expires", "") ?: "", now)
        val today = (now / 86_400_000L).toString()
        if (!due(left, p.getString("exp_shown", "") ?: "", today)) return
        p.edit().putString("exp_shown", today).apply()
        val r = reach(M3u.contact)
        Ask.box(a, "⏳ " + words(left!!), "بۆ نوێکردنەوە پەیوەندی بکە" + (if (r != null) ":" else "."), r, "باشە") {}
    }
}

// A small glass window with a title, words, a QR code when given, and one button.
object Ask {
    fun box(a: Activity, title: String, body: String, qr: Pair<String, String>?, button: String, ok: () -> Unit) {
        if (a.isFinishing || a.isDestroyed) return
        val d = a.resources.displayMetrics.density
        fun px(v: Float) = (v * d).toInt()
        fun text(s: String, sp: Float, col: String, bold: Boolean = false) = TextView(a).also {
            it.text = s
            it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            it.setTextColor(Color.parseColor(col))
            it.gravity = Gravity.CENTER
            if (bold) it.typeface = Typeface.DEFAULT_BOLD
            Fonts.fit(it)
        }
        val dialog = Dialog(a)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val card = LinearLayout(a)
        card.orientation = LinearLayout.VERTICAL
        card.gravity = Gravity.CENTER_HORIZONTAL
        val g = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#F0963C96"), Color.parseColor("#F01C3E96"), Color.parseColor("#F00E64A0")))
        g.cornerRadius = 24 * d
        g.setStroke(px(2f), Color.parseColor("#FFD400"))
        card.background = g
        card.setPadding(px(22f), px(20f), px(22f), px(18f))
        card.addView(text(title, 23f, "#FFD400", true))
        card.addView(text(body, 18f, "#FFFFFF"), LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(6f) })
        if (qr != null) {
            val m = Qr.make(qr.first)
            if (m != null) {
                val q = ImageView(a)
                q.setImageDrawable(QrDrawable(m))
                card.addView(q, LinearLayout.LayoutParams(px(150f), px(150f)).also { it.topMargin = px(10f) })
            }
            val t = text(qr.second, 16f, "#FFD400", true)
            t.textDirection = View.TEXT_DIRECTION_LTR
            card.addView(t, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(6f) })
        }
        val b = text(button, 19f, "#0A1A44", true)
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#FFD400"))
        bg.cornerRadius = 16 * d
        bg.setStroke(px(3f), Color.WHITE)
        b.background = bg
        b.setPadding(0, px(11f), 0, px(11f))
        b.isFocusable = true
        b.isClickable = true
        b.setOnClickListener { dialog.dismiss(); ok() }
        card.addView(b, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(16f) })
        dialog.setContentView(card)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / d >= 480
        dialog.window?.setLayout(minOf(a.resources.displayMetrics.widthPixels - px(32f), px(if (big) 520f else 400f)), ViewGroup.LayoutParams.WRAP_CONTENT)
        b.requestFocus()
    }
}
