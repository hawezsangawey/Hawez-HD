package com.hawez.iptv

import android.graphics.Typeface
import android.os.Build
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout

// Settings → ئەژمێر: the days left on the code in a ring, the code and its end, this device, and the buttons to
// load the list again, change the code and put the channels back in their first order. (Moved out of
// SettingsScreen.kt so each file stays small.)
internal fun SettingsScreen.account() {
    val code = prefs.getString("code", "") ?: ""
    val expires = (if (code.isEmpty()) null else prefs.getString("expires", null)) ?: ""
    val days = daysLeft(expires, System.currentTimeMillis())
    val color = when {
        expires == "none" -> "#2EE59D"
        days == null -> "#CFD8EE"
        days <= 7 -> "#FF4D6D"
        days <= 30 -> "#FFD400"
        else -> "#2EE59D"
    }
    val left = card()
    left.orientation = LinearLayout.HORIZONTAL
    left.gravity = Gravity.CENTER_VERTICAL
    val ring = FrameLayout(a)
    val rd = Ring(dp, color)
    rd.part = if (expires == "none") 1f else ((days ?: 0) / 365f)
    ring.background = rd
    val inner = LinearLayout(a)
    inner.orientation = LinearLayout.VERTICAL
    inner.gravity = Gravity.CENTER
    val big1 = when {
        expires == "none" -> "∞"
        days == null -> "—"
        days < 0 -> "٠"
        else -> kurdishDigits(days.toString())
    }
    inner.addView(text(big1, 32f, color, true))
    inner.addView(text(if (days != null && days < 0) "بەسەرچووە" else "ڕۆژ ماوە", 13f, "#CFD8EE"))
    ring.addView(inner, FrameLayout.LayoutParams(wrap, wrap, Gravity.CENTER))
    left.addView(ring, LinearLayout.LayoutParams(px(130f), px(130f)))
    val kv = LinearLayout(a)
    kv.orientation = LinearLayout.VERTICAL
    fun pairKv(k: String, v: String, mono: Boolean) {
        kv.addView(text(k, 13f, "#AAB6D3"), lp(top = 6f))
        val t = text(v, if (mono) 19f else 17f, if (mono) "#FFD400" else "#FFFFFF", true)
        if (mono) t.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        t.textDirection = View.TEXT_DIRECTION_LTR
        kv.addView(t)
    }
    pairKv("کۆد", code.ifEmpty { "—" }, true)
    val until = if (expires.length == 10) expires.substring(8, 10) + "/" + expires.substring(5, 7) + "/" + expires.substring(0, 4)
    else if (expires == "none") "بێ بەسەرچوون" else "—"
    pairKv("بەسەرچوون", until, false)
    left.addView(kv, LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = px(18f) })

    val right = LinearLayout(a)
    right.orientation = LinearLayout.VERTICAL
    val dev = card()
    dev.addView(text("ئەم ئامێرە", 13f, "#AAB6D3"))
    val tag = text(Access.deviceTag(a), 17f, "#FFD400", true)
    tag.typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    dev.addView(tag)
    dev.addView(text(Build.MANUFACTURER + " " + Build.MODEL + " · Android " + Build.VERSION.RELEASE, 13f, "#CFD8EE"))
    right.addView(dev, lp())
    right.addView(button("نوێکردنەوەی لیستی کەناڵەکان", 'y') { dialog.dismiss(); onRefresh() }, lp(top = 8f))
    right.addView(button("گۆڕینی کۆدی چالاککردن") { dialog.dismiss(); onCode() }, lp(top = 8f))
    right.addView(button("گەڕاندنەوەی ڕیزبەندی کەناڵەکان") { dialog.dismiss(); onResetOrder() }, lp(top = 8f))
    add(pair(left, right), 12f)
}
