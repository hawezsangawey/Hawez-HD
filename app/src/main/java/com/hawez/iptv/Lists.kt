package com.hawez.iptv

import android.content.Context
import android.view.KeyEvent

// While a channel fills the screen, which way a key of the remote steps through the list: as on a receiver,
// Up and CH+ go to the next channel (+1), Down and CH- to the one before (-1). Other keys do not step (0).
fun zapStep(key: Int): Int = when (key) {
    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> 1
    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> -1
    else -> 0
}

// Where a channel stands in a list (-1 when it is not there): by the very entry when the list holds it,
// else by its link. A channel may be listed twice, in two groups; the link alone would always find the first.
fun placeIn(list: List<Channel>, c: Channel?): Int {
    if (c == null) return -1
    val i = list.indexOfFirst { it === c }
    return if (i >= 0) i else list.indexOfFirst { it.url == c.url }
}

// The two groups the viewer makes himself: the favourite channels (a long press of OK on a channel)
// and the channels watched last. They stand right after "All" in the list of categories, and after them
// «✨ نوێ», the channels new this week (Fresh.kt).
object Lists {
    const val FAV = "★ دڵخوازەکان"
    const val RECENT = "🕘 دوایین سەیرکراوەکان"
    private const val MAX_RECENT = 10

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)

    // Each profile keeps its own (Profiles.kt).
    fun favs(c: Context): Set<String> = prefs(c).getStringSet(Profiles.key(c, "favs"), null)?.toSet() ?: emptySet()

    // Adds or takes away a favourite; true when it is a favourite now.
    fun toggleFav(c: Context, url: String): Boolean {
        val s = favs(c).toMutableSet()
        val now = if (s.remove(url)) false else { s.add(url); true }
        prefs(c).edit().putStringSet(Profiles.key(c, "favs"), s).apply()
        return now
    }

    fun recentOn(c: Context) = prefs(c).getBoolean("recent_on", true)

    fun recent(c: Context): List<String> =
        (prefs(c).getString(Profiles.key(c, "recent"), "") ?: "").split("\n").filter { it.isNotEmpty() }

    // The newest first, each link once, ten at most.
    fun pushRecent(old: List<String>, url: String): List<String> =
        (listOf(url) + old.filter { it != url }).take(MAX_RECENT)

    fun played(c: Context, url: String) {
        if (url.isEmpty()) return
        prefs(c).edit().putString(Profiles.key(c, "recent"), pushRecent(recent(c), url).joinToString("\n")).apply()
    }

    // The special groups that have something in them, for this list (TV or radio).
    fun extra(c: Context, all: List<Channel>): List<String> =
        extraFor(all, favs(c), if (recentOn(c)) recent(c) else emptyList()) + if (Fresh.ages(c, all).isEmpty()) emptyList() else listOf(Fresh.NEW)

    fun extraFor(all: List<Channel>, favs: Set<String>, recent: List<String>): List<String> {
        val out = ArrayList<String>()
        if (all.any { it.url in favs }) out.add(FAV)
        if (recent.any { u -> all.any { it.url == u } }) out.add(RECENT)
        return out
    }

    // The channels of a special group, or null when the group is an ordinary one.
    fun pick(c: Context, all: List<Channel>, g: String): List<Channel>? =
        if (g == Fresh.NEW) Fresh.pick(c, all) else pickFor(all, g, favs(c), recent(c))

    fun pickFor(all: List<Channel>, g: String, favs: Set<String>, recent: List<String>): List<Channel>? = when (g) {
        FAV -> all.filter { it.url in favs }
        RECENT -> recent.mapNotNull { u -> all.firstOrNull { it.url == u } }
        else -> null
    }
}
