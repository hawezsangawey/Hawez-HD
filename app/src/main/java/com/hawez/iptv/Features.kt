package com.hawez.iptv

import android.content.Context

// The extra things the app can do, each turned on or off by the person watching in Settings → Features.
// "key" is where the choice is kept, "on" what it is until it is changed.
object Features {
    class One(val key: String, val name: String, val on: Boolean)

    // Off until the person turns it on: it plays a second channel and uses more of the internet.
    val PREVIEW = One("f_preview", "پێشبینی کەناڵ لە لیستدا", false)
    val FAST = One("f_fast", "گۆڕینی خێرای کەناڵ", true)
    val ALERTS = One("f_alerts", "ئاگاداری یاری", true)
    val HOME = One("f_home", "ڕیز لە شاشەی سەرەکی تیڤی", true)
    val PROFILES = One("f_profiles", "پرۆفایل بۆ ئەندامانی خێزان", false)
    val MULTI = One("f_multi", "Multi-View (چەند کەناڵ پێکەوە)", true)
    val SHIFT = One("f_shift", "Timeshift (وەستاندن و گەڕانەوە)", false)
    val SCORES = One("f_scores", "شریتی ئەنجامە ڕاستەوخۆکان", false)
    val STILL = One("f_still", "هێشتا سەیر دەکەیت؟", true)

    // In the order Settings shows them.
    val all = listOf(PREVIEW, FAST, ALERTS, MULTI, SHIFT, SCORES, HOME, STILL, PROFILES)

    fun on(c: Context, f: One) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getBoolean(f.key, f.on)
}

// Settings → Features: a tile with a switch for each (SettingsLook.kt), and more on the one the remote is on.
internal fun SettingsScreen.features() {
    val says = mapOf(
        Features.PREVIEW.key to "کاتێک لە لیستدا لەسەر کەناڵێک دەوەستیت، وێنەیەکی بچووکی ڕاستەوخۆی (بێ دەنگ) لە لای وێنەکەوە دەردەکەوێت. ئینتەرنێتی زیاتر بەکاردەهێنێت.",
        Features.FAST.key to "ئەپەکە پەیوەندی بە کەناڵی پێشوو و دواترەوە ئامادە دەکات، و کەناڵ زووتر دەست پێدەکات (ئەمەی دووەم دوای داخستن و کردنەوەی ئەپ). ئەگەر Buffer «زۆر» بێت، ئەوە دەمێنێتەوە.",
        Features.ALERTS.key to "١٠ خولەک پێش دەستپێکردنی یارییەکی خشتەی یارییەکان، پەنجەرەیەک دەردەکەوێت؛ OK بۆ ڕۆیشتن بۆ کەناڵەکەی.",
        Features.MULTI.key to "لە پەنجەرەی دوگمەی سوور «🔲 Multi-View» هەڵبژێرە: چوار کەناڵ پێکەوە (دوو لە ئامێری لاواز). دەنگ لەو کەناڵەیە کە لەسەری وەستاویت.",
        Features.SHIFT.key to "بە دوگمەکانی ⏯ ⏪ ⏩ یان لە MENU: وەستاندنی کەناڵی ڕاستەوخۆ و گەڕانەوە بۆ دواوە، تەنها لەو کەناڵانەی سێرڤەرەکەیان ڕێگە دەدات.",
        Features.SCORES.key to "کاتێک یاری هەیە، هێڵێکی ڕۆیشتوو لە سەرەوەی شاشە ئەنجامەکانی پانێڵ نیشان دەدات.",
        Features.HOME.key to "کەناڵە دڵخوازەکان وەک ڕیزێک لە شاشەی سەرەکی Android TV؛ لە Google TV دوایین کەناڵ لە «بەردەوامبوون لە سەیرکردن».",
        Features.STILL.key to "ئەگەر ٤ کاتژمێر کەناڵێک لێبدرێت و هیچ دوگمەیەک نەگیرێت، ئەپەکە دەپرسێت هێشتا سەیر دەکەیت؛ ئەگەر لە ماوەی یەک خولەکدا وەڵام نەدرێتەوە، پەخش دەوەستێت تا ئینتەرنێت و کارەبا بەفیڕۆ نەچێت.",
        Features.PROFILES.key to "هەر ئەندامێک دڵخواز و دوایین کەناڵەکانی خۆی هەیە. کاتێک دوو پرۆفایل یان زیاتر هەبێت، ئەپەکە لە سەرەتادا دەپرسێت کێ سەیر دەکات."
    )
    // The sign, the name and a short line of each tile.
    val names = mapOf(
        Features.PREVIEW.key to Triple("◉", "پێشبینین لە لیست", "ڤیدیۆی بچووک لە لیستی کەناڵەکان"),
        Features.FAST.key to Triple("ϟ", "گۆڕینی خێرا", "کەناڵی دواتر ئامادە دەکات"),
        Features.ALERTS.key to Triple("◎", "ئاگاداری یاری", "پێش دەستپێکی یاری ئاگادارت دەکاتەوە"),
        Features.MULTI.key to Triple("▦", "Multi-View", "چوار کەناڵ پێکەوە · دوگمەی زەرد"),
        Features.SHIFT.key to Triple("«", "Timeshift", "ڕاگرتن و گەڕانەوە بۆ دواوە"),
        Features.SCORES.key to Triple("☰", "هێڵی ئەنجامەکان", "ئەنجامی ڕاستەوخۆ لە سەرەوە"),
        Features.HOME.key to Triple("⌂", "ڕیز لە شاشەی تیڤی", "کەناڵەکان لە سەرەتای تیڤی"),
        Features.STILL.key to Triple("☾", "هێشتا سەیر دەکەیت؟", "دوای ٤ کاتژمێر بێ دوگمە دەپرسێت"),
        Features.PROFILES.key to Triple("☺", "پرۆفایلی خێزان", "بۆ هەر ئەندامێکی خێزان")
    )
    // The family profiles: in a children's profile they cannot be changed, only another one chosen (with the PIN).
    val kids = Profiles.now(a).kids
    featureTiles(Features.all.filter { !kids || it !== Features.PROFILES }, names, says) { if (it === Features.PROFILES) again() }
    if (kids) add(button("گۆڕینی پرۆفایل", 'y') { dialog.dismiss(); Profiles.pick(a) }, 12f)
    else if (Features.on(a, Features.PROFILES)) profiles()
}
