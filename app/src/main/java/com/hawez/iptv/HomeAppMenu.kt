package com.hawez.iptv

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// The order and the hidden apps of the launcher's rail (Home.kt), kept on the TV only.
object HomeOrder {
    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    fun hidden(c: Context): Set<String> = prefs(c).getStringSet("home_hidden", null)?.toSet() ?: emptySet()
    fun order(c: Context): List<String> = (prefs(c).getString("home_order", "") ?: "").split(",").filter { it.isNotEmpty() }

    fun hide(c: Context, pkg: String, yes: Boolean) {
        val s = hidden(c).toMutableSet()
        if (yes) s.add(pkg) else s.remove(pkg)
        prefs(c).edit().putStringSet("home_hidden", s).apply()
    }

    // Moves an app one place up (-1) or down (+1) among the apps shown; returns its new place.
    fun move(c: Context, pkg: String, d: Int): Int {
        val now = HomeApps.list(c).map { it.activityInfo.packageName }.toMutableList()
        val i = now.indexOf(pkg)
        val j = i + d
        if (i < 0 || j !in now.indices) return i
        now[i] = now[j]; now[j] = pkg
        val rest = order(c).filter { it !in now }
        prefs(c).edit().putString("home_order", (now + rest).joinToString(",")).apply()
        return j
    }
}

// The options of one app (sample S2): open, move, hide or show again, and Android's own page of the app,
// where it can also be removed. A receiver window with a yellow bar on the row the remote is on.
object HomeAppMenu {
    fun show(a: HomeActivity, r: ResolveInfo, done: () -> Unit) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val y = Color.parseColor("#FFD400")
        val ink = Color.parseColor("#0A1A44")
        val pm = a.packageManager
        val pkg = r.activityInfo.packageName
        val off = pkg in HomeOrder.hidden(a)
        fun word(s: String, sp: Float, col: Int = Color.WHITE) = TextView(a).also {
            it.text = s; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); it.setTextColor(col); it.maxLines = 1
            it.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(it)
        }
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val w = LinearLayout(a)
        w.orientation = LinearLayout.VERTICAL
        w.layoutDirection = View.LAYOUT_DIRECTION_RTL
        w.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFA122860.toInt(), 0xFC081230.toInt())).also {
            it.cornerRadius = 14 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        w.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(px(14f), 0, px(14f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(ImageView(a).also { it.setImageDrawable(r.loadIcon(pm)) }, LinearLayout.LayoutParams(px(28f), px(28f)))
        bar.addView(word(r.loadLabel(pm).toString(), 16f), LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(10f) })
        bar.addView(word("OPTIONS", 11f, 0xCCFFFFFF.toInt()))
        w.addView(bar, LinearLayout.LayoutParams(-1, px(46f)))
        w.addView(View(a).also { it.setBackgroundColor(y) }, LinearLayout.LayoutParams(-1, px(2f)))
        val body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(px(10f), px(8f), px(10f), px(10f))
        w.addView(body)

        var first: View? = null
        fun row(dot: Int, name: String, go: () -> Unit) {
            val v = LinearLayout(a)
            v.gravity = Gravity.CENTER_VERTICAL
            v.setPadding(px(14f), 0, px(14f), 0)
            val n = word(name, 15f)
            if (dot != 0) v.addView(View(a).also { it.background = GradientDrawable().also { g -> g.shape = GradientDrawable.OVAL; g.setColor(dot) } },
                LinearLayout.LayoutParams(px(12f), px(12f)).also { it.marginEnd = px(12f) })
            v.addView(n)
            val s = StateListDrawable()
            s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(y, Color.parseColor("#F5B800"))).also { it.cornerRadius = 10 * dp })
            s.addState(intArrayOf(), GradientDrawable().also { it.cornerRadius = 10 * dp; it.setColor(0x10FFFFFF) })
            v.background = s
            v.isFocusable = true; v.isClickable = true
            v.setOnFocusChangeListener { _, has -> n.setTextColor(if (has) ink else Color.WHITE) }
            v.setOnClickListener { d.dismiss(); go() }
            body.addView(v, LinearLayout.LayoutParams(-1, px(46f)).also { it.topMargin = px(4f) })
            if (first == null) first = v
        }
        row(0, "کردنەوە") { a.launchApp(r) }
        if (!off) {
            row(Color.parseColor("#22C55E"), "بۆ سەرەوە ▲") { HomeOrder.move(a, pkg, -1); done() }
            row(Color.parseColor("#FFD400"), "بۆ خوارەوە ▼") { HomeOrder.move(a, pkg, 1); done() }
            row(Color.parseColor("#E11D48"), "شاردنەوە لە شاشەی سەرەکی") { HomeOrder.hide(a, pkg, true); done() }
        } else row(Color.parseColor("#E11D48"), "پیشاندانەوە لە شاشەی سەرەکی") { HomeOrder.hide(a, pkg, false); done() }
        row(0, "زانیاری ئەپ (Android)") {
            try { a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            catch (_: Exception) { Toastish.say(a, "ئەم تی‌ڤییە ئەو پەڕەیەی نییە") }
        }

        d.setContentView(w)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.window?.setDimAmount(0.6f)
        d.show()
        d.window?.setLayout(px(380f), android.view.ViewGroup.LayoutParams.WRAP_CONTENT)
        first?.requestFocus()
    }
}
