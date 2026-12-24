package com.hawez.iptv

import android.graphics.Color
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import coil.load
import java.util.Locale

// «بەردەوامبوون» of the TV's launcher (Home.kt): the four channels before the last one, two in a row.
internal fun HomeActivity.showRecent(list: List<Channel>, all: List<Channel>) {
    recent.removeAllViews()
    for (r in 0 until 2) {
        val row = LinearLayout(this)
        for (k in 0 until 2) {
            val c = list.getOrNull(r * 2 + k)
            val t = FrameLayout(this)
            if (c != null) {
                t.background = round(0x18FFFFFF, 10f, 0x3378AAFF)
                val logo = ImageView(this)
                logo.scaleType = ImageView.ScaleType.FIT_CENTER
                if (c.logo.isNotEmpty()) logo.load(c.logo)
                t.addView(logo, FrameLayout.LayoutParams(px(60f), px(36f), Gravity.TOP or Gravity.START).also { it.setMargins(px(8f), px(8f), 0, 0) })
                t.addView(word(String.format(Locale.US, "%03d", all.indexOf(c) + 1), 12f, y, true), FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).also { it.setMargins(0, px(6f), px(8f), 0) })
                val n = word(c.name, 13f, Color.WHITE, true)
                t.addView(n, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).also { it.setMargins(px(6f), 0, px(8f), px(6f)) })
                focusable(t, 10f, listOf(n)) { HomeActivity.play(this, c.url) }
            }
            row.addView(t, LinearLayout.LayoutParams(0, px(76f), 1f).also { if (k == 1) it.leftMargin = px(8f) })
        }
        recent.addView(row, LinearLayout.LayoutParams(-1, -2).also { if (r == 1) it.topMargin = px(8f) })
    }
}
