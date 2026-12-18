package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.os.SystemClock

// Settings → Features → match alerts: ten minutes before a match of the panel's list starts, a window says so,
// and OK plays its channel. Each match is told once. The list of matches is asked again every hour.
// Nothing is said of a match whose channel is not in the list, or that is already on air.
object MatchAlert {
    private var asked = 0L

    fun check(a: Activity, all: List<Channel>, playing: Channel?, play: (Channel) -> Unit) {
        // What the viewer asked to be told of in «خشتەی ئەم هەفتەیە» of Hawez VOD (VodWeek.kt), with or without this switch.
        VodWeek.check(a)
        if (!Features.on(a, Features.ALERTS)) return
        if (SystemClock.elapsedRealtime() - asked > 60 * 60_000L) {
            asked = SystemClock.elapsedRealtime()
            Games.fetch(a) {}
        }
        val now = System.currentTimeMillis()
        val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        val told = (p.getString("alerted", "") ?: "").split("\n").filter { it.isNotEmpty() }
        for (g in Games.last) {
            val left = g.at - now
            if (left <= 0 || left > 10 * 60_000L) continue
            val id = g.a + "|" + g.b + "|" + g.at
            if (id in told) continue
            p.edit().putString("alerted", (told.takeLast(30) + id).joinToString("\n")).apply()
            val ch = channelFor(g.ch, all) ?: continue
            if (ch.url == playing?.url) continue
            val mins = ((left + 59_999) / 60_000).toInt()
            Ask.box(a, "⚽ " + g.a + " - " + g.b, "لە " + kurdishDigits(mins.toString()) + " خولەکی تردا لەسەر " + ch.name + " دەست پێدەکات." +
                (if (g.lg.isNotEmpty()) "\n" + g.lg else ""), null, "بڕۆ بۆ کەناڵ") { play(ch) }
            return
        }
    }
}
