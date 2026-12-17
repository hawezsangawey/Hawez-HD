package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// Whether this code is «💎 Premium» (chosen in the panel; the server says so with the list, Access.kt). Everything
// paid in the app asks here: the looks below, paid channels, and what comes later.
object Premium {
    fun on(c: Context) = Trial.paid(c)
}

// The paid looks of the channel list (Settings → ڕووکار → «لیستی کەناڵەکان»: every one but «ئاسایی»). A Premium
// code has them always. A Free one has five minutes a day of them, counted while the screen is up, with a small pill in the top corner (sample SK1).
// When they are over the list goes back to «ئاسایی» and a window says so (sample SK2): enter a code, the contacts
// as a QR, or back. Told by App (UpdateNotice.kt) when a screen comes up or goes.
object Trial {
    private const val FREE = 5 * 60_000L
    private val yellow = Color.parseColor("#FFD400")
    private val ink = Color.parseColor("#0A1A44")
    private val h = Handler(Looper.getMainLooper())
    private var screen: WeakReference<Activity>? = null
    private var pill: LinearLayout? = null
    private var clock: TextView? = null

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)

    fun paid(c: Context): Boolean {
        Access.paid?.let { if (it != prefs(c).getBoolean("paid", false)) prefs(c).edit().putBoolean("paid", it).apply() }
        return prefs(c).getBoolean("paid", false)
    }

    // A paid look in use: the receiver's list, iCone, or a skin.
    fun premium(c: Context) = !PhoneLook.phone(c) && (RxList.on(c) || IconeList.on(c) || Skins.on(c))

    private fun today() = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date())

    private fun used(c: Context) = if (prefs(c).getString("trial_day", "") == today()) prefs(c).getLong("trial_used", 0L) else 0L

    fun left(c: Context) = maxOf(0L, FREE - used(c))

    fun watch(a: Activity) {
        if (a !is MainActivity) return
        screen = WeakReference(a)
        h.removeCallbacks(tick)
        h.post(tick)
    }

    fun leave(a: Activity) {
        if (screen?.get() !== a) return
        h.removeCallbacks(tick)
        hidePill()
    }

    private val tick = object : Runnable {
        override fun run() {
            val a = screen?.get() ?: return
            if (a.isFinishing || a.isDestroyed) return
            if (prefs(a).getBoolean("trial_notice", false)) {
                prefs(a).edit().putBoolean("trial_notice", false).apply()
                notice(a)
            }
            if (premium(a) && !Premium.on(a)) {
                if (left(a) <= 0) return over(a)
                prefs(a).edit().putString("trial_day", today()).putLong("trial_used", used(a) + 1000).apply()
                showPill(a)
            } else hidePill()
            h.postDelayed(this, 1000)
        }
    }

    // The five minutes are over: the usual list, and after the screen is made again, the window.
    private fun over(a: Activity) {
        hidePill()
        prefs(a).edit().putString("list_style", "").putBoolean("trial_notice", true).apply()
        a.recreate()
    }

    private fun dp(a: Activity, v: Float) = (v * a.resources.displayMetrics.density).toInt()

    private fun text(a: Activity, s: String, sp: Float, col: Int, bold: Boolean = false) = TextView(a).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(col)
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        it.gravity = Gravity.CENTER
        Fonts.fit(it)
    }

    private fun coin(a: Activity, size: Float, sp: Float) = text(a, "$", sp, ink, true).also {
        it.background = GradientDrawable().also { g -> g.shape = GradientDrawable.OVAL; g.setColor(yellow) }
        it.layoutParams = LinearLayout.LayoutParams(dp(a, size), dp(a, size))
    }

    // Sample SK1: «$ تاقیکردنەوەی خۆڕایی 3:12» at the top right.
    private fun showPill(a: Activity) {
        val content = a.findViewById<FrameLayout>(android.R.id.content) ?: return
        var p = pill
        if (p == null || p.parent !== content) {
            hidePill()
            p = LinearLayout(a)
            p.gravity = Gravity.CENTER_VERTICAL
            p.layoutDirection = View.LAYOUT_DIRECTION_LTR
            p.setPadding(dp(a, 8f), dp(a, 5f), dp(a, 14f), dp(a, 5f))
            p.background = GradientDrawable().also { it.cornerRadius = dp(a, 22f).toFloat(); it.setColor(0xEB0A1A44.toInt()); it.setStroke(dp(a, 1.5f), yellow) }
            p.addView(coin(a, 24f, 14f))
            p.addView(text(a, "تاقیکردنەوەی خۆڕایی", 14f, Color.WHITE), LinearLayout.LayoutParams(-2, -2).also { it.marginStart = dp(a, 8f) })
            val t = text(a, "", 16f, yellow, true)
            p.addView(t, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = dp(a, 12f) })
            val m = a.resources.displayMetrics
            content.addView(p, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).also {
                it.topMargin = (m.heightPixels * 0.04f).toInt(); it.rightMargin = (m.widthPixels * 0.03f).toInt()
            })
            pill = p
            clock = t
        }
        val s = left(a) / 1000
        clock?.text = String.format(Locale.US, "%d:%02d", s / 60, s % 60)
        p.bringToFront()
    }

    private fun hidePill() {
        pill?.let { (it.parent as? FrameLayout)?.removeView(it) }
        pill = null
        clock = null
    }

    private fun button(a: Activity, s: String, main: Boolean, go: () -> Unit) = text(a, s, 15f, if (main) ink else Color.WHITE, main).also { t ->
        t.setPadding(dp(a, 14f), dp(a, 10f), dp(a, 14f), dp(a, 10f))
        val lit = GradientDrawable().also { it.cornerRadius = dp(a, 10f).toFloat(); it.setColor(yellow); it.setStroke(dp(a, 2f), Color.WHITE) }
        val off = GradientDrawable().also {
            it.cornerRadius = dp(a, 10f).toFloat()
            if (main) it.setColor(yellow) else { it.setColor(0x14FFFFFF); it.setStroke(dp(a, 1f), 0x7878AAFF) }
        }
        t.background = StateListDrawable().also { it.addState(intArrayOf(android.R.attr.state_focused), lit); it.addState(intArrayOf(), off) }
        t.isFocusable = true
        t.isClickable = true
        t.setOnFocusChangeListener { _, has -> t.setTextColor(if (has || main) ink else Color.WHITE) }
        t.setOnClickListener { go() }
    }

    // Sample SK2: the window when the five minutes are over.
    private fun notice(a: Activity) {
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val w = LinearLayout(a)
        w.orientation = LinearLayout.VERTICAL
        w.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF5122860.toInt(), 0xF7081230.toInt())).also {
            it.cornerRadius = dp(a, 14f).toFloat(); it.setStroke(dp(a, 1f), 0x5978AAFF)
        }
        w.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.layoutDirection = View.LAYOUT_DIRECTION_RTL
        bar.setPadding(dp(a, 14f), 0, dp(a, 14f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(text(a, "ستایلی Premium", 16f, Color.WHITE, true))
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(text(a, "PREMIUM SKIN", 11f, 0xD9FFFFFF.toInt()))
        w.addView(bar, LinearLayout.LayoutParams(-1, dp(a, 38f)))
        w.addView(View(a).also { it.setBackgroundColor(yellow) }, LinearLayout.LayoutParams(-1, dp(a, 2f)))
        val body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        body.gravity = Gravity.CENTER_HORIZONTAL
        body.setPadding(dp(a, 20f), dp(a, 16f), dp(a, 20f), dp(a, 16f))
        val top = FrameLayout(a)
        top.addView(coin(a, 64f, 34f), FrameLayout.LayoutParams(dp(a, 64f), dp(a, 64f), Gravity.CENTER))
        body.addView(top, LinearLayout.LayoutParams(-2, -2))
        body.addView(text(a, "٥ خولەکی تاقیکردنەوەی ئەمڕۆت تەواو بوو", 18f, Color.WHITE, true), LinearLayout.LayoutParams(-2, -2).also { it.topMargin = dp(a, 12f) })
        body.addView(text(a, "ئەم ستایلانە تەنها بۆ بەشداربووانی 💎 Premiumـن", 15f, Color.parseColor("#D5DEF5")), LinearLayout.LayoutParams(-2, -2).also { it.topMargin = dp(a, 6f) })
        body.addView(text(a, "سبەی دووبارە ٥ خولەک تاقی دەکەیتەوە", 13f, Color.parseColor("#A0B2DC")), LinearLayout.LayoutParams(-2, -2).also { it.topMargin = dp(a, 4f) })
        val row = LinearLayout(a)
        row.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val code = button(a, "نووسینی کۆد", true) {
            d.dismiss()
            ActivationScreen(a, prefs(a).getString("code", "") ?: "", "", true) { v ->
                val e = prefs(a).edit()
                if (v.startsWith("http", ignoreCase = true)) e.putString("url", v).putString("code", "") else e.putString("code", v).putString("url", "")
                e.apply()
                a.recreate()
            }.show()
        }
        row.addView(code, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(button(a, "پەیوەندی (QR)", false) { qr(a, top) }, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = dp(a, 10f) })
        row.addView(button(a, "گەڕانەوە بۆ ئاسایی", false) { d.dismiss() }, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = dp(a, 10f) })
        body.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = dp(a, 18f) })
        w.addView(body)
        d.setContentView(w)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.show()
        d.window?.setLayout((a.resources.displayMetrics.widthPixels * 0.55f).toInt().coerceAtLeast(dp(a, 320f)), -2)
        code.requestFocus()
    }

    // The first contact the list gives (M3u.kt), as a QR in place of the coin.
    private fun qr(a: Activity, top: FrameLayout) {
        val link = CONTACTS.firstNotNullOfOrNull { k -> M3u.contact[k.key]?.trim()?.takeIf { it.isNotEmpty() }?.let { contactLink(k.key, it) } } ?: return
        val m = Qr.make(link) ?: return
        top.removeAllViews()
        val v = ImageView(a)
        v.setImageDrawable(QrDrawable(m))
        v.setBackgroundColor(Color.WHITE)
        v.setPadding(dp(a, 6f), dp(a, 6f), dp(a, 6f), dp(a, 6f))
        top.addView(v, FrameLayout.LayoutParams(dp(a, 140f), dp(a, 140f), Gravity.CENTER))
    }
}
