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

internal fun SettingsScreen.zoom() = choice("قەبارەی وێنە", "zoom", listOf("fit", "fill", "zoom"), listOf("Fit", "Fill", "Zoom"), "fit")
internal fun SettingsScreen.buffer() =
    choice("Buffer (بۆ ئینتەرنێتی لاواز گەورەتری بکە)", "buffer", listOf("low", "normal", "high"), listOf("کەم", "ئاسایی", "زۆر"), "normal")

// What this device is (DeviceForm.kt); the screen is made anew when it changes.
internal fun SettingsScreen.form() = add(option("جۆری ئامێر", DeviceForm.names.map { it.second }, DeviceForm.names.indexOfFirst { it.first == DeviceForm.picked(a) }.coerceAtLeast(0)) {
    dialog.dismiss()
    (a as? MainActivity)?.let { m -> DeviceForm.put(m, DeviceForm.names[it].first) }
}, 8f)

internal fun SettingsScreen.player() {
    // In a car these two are on its own page (SettingsGlass.kt).
    if (!car) { zoom(); buffer() }
    // A phone on its side (PhoneFull.kt).
    if (DeviceForm.of(a) == "phone") yesNo(say("ڤیدیۆ پڕ بە شاشە لە Full Screen", "الفيديو يملأ الشاشة في وضع ملء الشاشة", "Picture fills the whole screen when full"), "ph_fill", true)
    yesNo("کردنەوەی دوایین کەناڵ لە کاتی کردنەوەی ئەپ", "resume", true)
    // Whether they show by themselves, and their look (SubsPage.kt).
    add(button(say("ژێرنووس: شێوە، ڕەنگ و قەبارە", "الترجمة: الشكل واللون والحجم", "Subtitles: look, colour and size")) { SubsPage(a).show() }, 6f)
    choice("دەنگی بنەڕەت (بۆ کەناڵی چەند دەنگ)", "lang", listOf("", "ku", "ar", "en"), listOf("خۆکار", "کوردی", "عەرەبی", "ئینگلیزی"), "")
    if (!car) note("گۆڕینی Buffer دوای داخستن و کردنەوەی ئەپەکە کار دەکات.")
}

// The rest of the look page, under the styles and the colours (SettingsLook.kt).
internal fun SettingsScreen.lookRest() {
    // On a screen that is touched: what this device is. A car has it on its own page (SettingsGlass.kt).
    if (!car && a.packageManager.hasSystemFeature("android.hardware.touchscreen")) form()
    // On a television the looks (the Resolution words, the sound, the update page) are in the receiver menu →
    // ڕووکارەکان · Skins (RxExtras.kt); a phone, with no such menu, keeps them here.
    if (PhoneLook.phone(a)) {
        choice("شێوەی Resolution لەسەر کارتی کەناڵ", "res_style", listOf("p", "name"), listOf("1080p", "FHD 1080p"), "p")
        choice("شێوەی دەنگ (Volume)", "vol_style", listOf("pill", "capsule", "bar", "v3", "v4", "v5", "v6"),
                listOf("سەرەکی", "کەپسوول", "شریت", "V3 ڕیسیڤەری کلاسیک", "V4 ئەڵقە", "V5 ستوونی لای ڕاست", "V6 مینی لە سەرەوە"), "pill")
        choice("پەڕەی نوێکردنەوەی ئەپ", "upd_look", listOf("steps", "card"), listOf("هەنگاوەکان", "کارتی شووشەیی"), "steps")
    }
    choice("ماوەی دەرکەوتنی کارتی کەناڵ", "info_s", listOf("3", "5", "8"), listOf("٣ چرکە", "٥ چرکە", "٨ چرکە"), "5")
    yesNo("کاتژمێری ١٢ کاتژمێری", "clock12", false)
    yesNo("بەرنامەکان (EPG) لەسەر کارتی کەناڵ", "epg_on", true)
    if (!touch || car) yesNo(if (car) say("کردنەوەی خۆکار لە کاتی هەڵکردنی شاشە", "فتح تلقائي عند تشغيل الشاشة", "Open by itself when the screen starts") else "کردنەوەی خۆکار لە کاتی هەڵکردنی تەلەفیزیۆن", "autostart", true) { if (it) AutoStart.offer(a, true) }
    yesNo("دوو جار Back بۆ دەرچوون لە ئەپ", "dback", true)
    yesNo("یارییەکانی ئەمڕۆ لە کاتی کردنەوەی ئەپ", "games_start", false)
    yesNo("بیرخستنەوەی بەرنامەکان (لە خشتەی بەرنامەکان)", "remind_on", true)
    if (touch) note(say("دڵخواز: پەنجە لەسەر کەناڵێک ڕابگرە.", "المفضلة: اضغط مطولاً على قناة.", "Favourites: press and hold a channel."))
    else note("دڵخواز: لەسەر کەناڵێک OK دابگرە و بەری مەدە. ژمارەی کەناڵ بە دوگمەی ژمارەکان، 0 بۆ کەناڵی پێشوو.")
}
