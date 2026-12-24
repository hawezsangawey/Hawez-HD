package com.hawez.iptv

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

// Rows of Settings kept out of SettingsScreen.kt so that each file stays short enough to paste whole:
// the days left on a code, a choice and a yes/no row, the player's page and the rest of the look page.

// Days from today to the day a code ends (a date like 2027-12-05), counted in UTC as the server does.
// 0 = it ends today, below 0 = it has ended. Null when the text is not such a date.
fun daysLeft(expires: String, nowMs: Long): Int? {
    if (expires.length != 10) return null
    val f = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    f.timeZone = TimeZone.getTimeZone("UTC")
    f.isLenient = false
    val end = try { f.parse(expires) } catch (_: Exception) { null }
    if (end == null) return null
    val today = nowMs - nowMs % 86_400_000L
    return ((end.time - today) / 86_400_000L).toInt()
}

// A choice kept as a word in Settings: "keys" are the words kept, "names" what is shown.
internal fun SettingsScreen.choice(label: String, key: String, keys: List<String>, names: List<String>, start: String) =
    add(option(label, names, keys.indexOf(prefs.getString(key, start) ?: start).coerceAtLeast(0)) {
        prefs.edit().putString(key, keys[it]).apply()
        onLook()
    }, 6f)

internal fun SettingsScreen.yesNo(label: String, key: String, start: Boolean, then: (Boolean) -> Unit = {}) =
    add(option(label, listOf("نەخێر", "بەڵێ"), if (prefs.getBoolean(key, start)) 1 else 0) {
        prefs.edit().putBoolean(key, it == 1).apply()
        onLook()
        then(it == 1)
    }, 6f)

internal fun SettingsScreen.player() {
    choice("قەبارەی وێنە", "zoom", listOf("fit", "fill", "zoom"), listOf("Fit", "Fill", "Zoom"), "fit")
    choice("Buffer (بۆ ئینتەرنێتی لاواز گەورەتری بکە)", "buffer", listOf("low", "normal", "high"), listOf("کەم", "ئاسایی", "زۆر"), "normal")
    yesNo("کردنەوەی دوایین کەناڵ لە کاتی کردنەوەی ئەپ", "resume", true)
    yesNo("ژێرنووس (Subtitles) خۆی دەربکەوێت", "subs_auto", false)
    choice("دەنگی بنەڕەت (بۆ کەناڵی چەند دەنگ)", "lang", listOf("", "ku", "ar", "en"), listOf("خۆکار", "کوردی", "عەرەبی", "ئینگلیزی"), "")
    note("گۆڕینی Buffer دوای داخستن و کردنەوەی ئەپەکە کار دەکات.")
}

// The rest of the look page, under the styles and the colours (SettingsLook.kt).
internal fun SettingsScreen.lookRest() {
    // On a screen that is touched: what this device is, and for a car, what its screen shows (CarLook.kt).
    if (a.packageManager.hasSystemFeature("android.hardware.touchscreen")) {
        val was = DeviceForm.picked(a)
        add(option("جۆری ئامێر", DeviceForm.names.map { it.second }, DeviceForm.names.indexOfFirst { it.first == was }.coerceAtLeast(0)) {
            dialog.dismiss()
            (a as? MainActivity)?.let { m -> DeviceForm.put(m, DeviceForm.names[it].first) }
        }, 8f)
        if (was == "car") {
            yesNo("خێراییپێو (GPS)", "car_speed", true)
            yesNo("کارتی زیکر", "car_zikr", true)
            yesNo("دۆخی شەو: دوای خۆرئاوابوون شاشە کز دەبێت", "car_night", true)
            yesNo("دۆخی سووک (بۆ شاشەی کۆن)", "car_light", false)
        }
    }
    // On a television the looks (the Resolution words, the sound, the update page) are in the receiver menu →
    // ڕووکارەکان · Skins (RxExtras.kt); a phone, with no such menu, keeps them here.
    if (PhoneLook.phone(a)) {
        choice("شێوەی Resolution لەسەر کارتی کەناڵ", "res_style", listOf("p", "name"), listOf("1080p", "FHD 1080p"), "p")
        choice("شێوەی دەنگ (Volume)", "vol_style", listOf("capsule", "bar", "v3", "v4", "v5", "v6"),
                listOf("کەپسوول", "شریت", "V3 ڕیسیڤەری کلاسیک", "V4 ئەڵقە", "V5 ستوونی لای ڕاست", "V6 مینی لە سەرەوە"), "capsule")
        choice("پەڕەی نوێکردنەوەی ئەپ", "upd_look", listOf("steps", "card"), listOf("هەنگاوەکان", "کارتی شووشەیی"), "steps")
    }
    choice("ماوەی دەرکەوتنی کارتی کەناڵ", "info_s", listOf("3", "5", "8"), listOf("٣ چرکە", "٥ چرکە", "٨ چرکە"), "5")
    yesNo("کاتژمێری ١٢ کاتژمێری", "clock12", false)
    yesNo("بەرنامەکان (EPG) لەسەر کارتی کەناڵ", "epg_on", true)
    yesNo("کردنەوەی خۆکار لە کاتی هەڵکردنی تەلەفیزیۆن", "autostart", true) { if (it) AutoStart.offer(a, true) }
    yesNo("دوو جار Back بۆ دەرچوون لە ئەپ", "dback", true)
    yesNo("یارییەکانی ئەمڕۆ لە کاتی کردنەوەی ئەپ", "games_start", false)
    yesNo("بیرخستنەوەی بەرنامەکان (لە خشتەی بەرنامەکان)", "remind_on", true)
    note("دڵخواز: لەسەر کەناڵێک OK دابگرە و بەری مەدە. ژمارەی کەناڵ بە دوگمەی ژمارەکان، 0 بۆ کەناڵی پێشوو.")
}
