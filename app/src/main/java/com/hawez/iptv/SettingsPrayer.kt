package com.hawez.iptv

import java.util.Calendar

// Settings → «کاتی بانگ»: the city (City.kt), the way the times are counted, and each of the five prayers a few
// minutes earlier or later, for a viewer whose mosque calls at another minute (Prayer.kt). ◀ ▶ change a row;
// every time shown here is today's.
internal fun SettingsScreen.prayerPage() {
    title("کاتی بانگ")
    add(button("📍 شار: ${City.now(a)} · گۆڕین (کەشوهەوا و کاتی بانگ)") { City.show(a) { again() } }, 6f)
    val ways = Prayer.WAYS
    add(option("شێوەی ژماردن", ways.map { it.name }, ways.indexOf(Prayer.way(a)).coerceAtLeast(0)) {
        prefs.edit().putString("prayer_way", ways[it].key).apply()
        again()
    }, 6f)

    add(text("ڕێکخستنی هەر بانگێک", 15f, "#FFD400", true), 14f)
    note("ئەگەر کاتەکان لەگەڵ مزگەوتی ناوچەکەت جیاوازن، هەر بانگێک بە جیا چەند خولەکێک پێش یان دوا بخە.")
    val counted = Prayer.counted(a, Calendar.getInstance())
    val steps = (-30..30).toList()
    for (i in Prayer.NAMES.indices) {
        val names = steps.map { m -> (if (m > 0) "+$m" else "$m") + " خولەک · " + Prayer.hm(counted[i] + m) }
        add(option(Prayer.NAMES[i] + "   ·   ژمێردراو " + Prayer.hm(counted[i]), names, steps.indexOf(Prayer.shift(a, i)).let { if (it < 0) 30 else it }) {
            Prayer.setShift(a, i, steps[it])
        }, 6f)
    }
    add(button("↺ گەڕانەوە بۆ کاتی ژمێردراو") { Prayer.resetShifts(a); again() }, 10f)
    add(button("🔔 ئاگادارکردنەوەی بانگ و ڕەمەزان  ›") { PrayerAlert.settings(a) { again() } }, 6f)
}
