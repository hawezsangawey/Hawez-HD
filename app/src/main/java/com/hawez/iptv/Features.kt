package com.hawez.iptv

import android.content.Context

// The extra things the app can do, each turned on or off by the person watching in Settings → Features.
// "key" is where the choice is kept, "on" what it is until it is changed.
object Features {
    class One(val key: String, val name: String, val on: Boolean)

    val PREVIEW = One("f_preview", "پێشبینی کەناڵ لە لیستدا", true)
    val FAST = One("f_fast", "گۆڕینی خێرای کەناڵ", true)

    // In the order Settings shows them.
    val all = listOf(PREVIEW, FAST)

    fun on(c: Context, f: One) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getBoolean(f.key, f.on)
}

// Settings → Features: a yes or no for each, and a line on what it does.
internal fun SettingsScreen.features() {
    val says = mapOf(
        Features.PREVIEW.key to "کاتێک لە لیستدا لەسەر کەناڵێک دەوەستیت، وێنەیەکی بچووکی ڕاستەوخۆی (بێ دەنگ) لە لای وێنەکەوە دەردەکەوێت. ئینتەرنێتی زیاتر بەکاردەهێنێت.",
        Features.FAST.key to "ئەپەکە پەیوەندی بە کەناڵی پێشوو و دواترەوە ئامادە دەکات، و کەناڵ زووتر دەست پێدەکات (ئەمەی دووەم دوای داخستن و کردنەوەی ئەپ). ئەگەر Buffer «زۆر» بێت، ئەوە دەمێنێتەوە."
    )
    for (f in Features.all) {
        add(option(f.name, listOf("نەخێر", "بەڵێ"), if (Features.on(a, f)) 1 else 0) {
            prefs.edit().putBoolean(f.key, it == 1).apply()
            onLook()
        }, 8f)
        says[f.key]?.let { add(text(it, 13f, "#AAB6D3"), 4f) }
    }
}
