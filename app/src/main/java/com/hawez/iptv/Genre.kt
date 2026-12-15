package com.hawez.iptv

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.widget.TextView
import java.util.Locale

// The kind of a programme, read from the guide's <category> (Epg.kt), with its colour, as on a receiver whose
// progress line is green for sport, red for news and so on. The guide's own words are matched in English,
// Arabic and Kurdish; a kind not known, or a guide with no categories, keeps the usual colours.
object Genre {
    class Kind(val name: String, val color: Int)

    private val kinds = listOf(
        Kind("وەرزش", Color.parseColor("#22C55E")) to listOf("sport", "football", "soccer", "رياض", "كرة", "وەرزش", "تۆپ"),
        Kind("هەواڵ", Color.parseColor("#EF4444")) to listOf("news", "اخبار", "أخبار", "نشرة", "هەواڵ", "هه‌واڵ"),
        Kind("فیلم", Color.parseColor("#A855F7")) to listOf("movie", "film", "cinema", "فيلم", "افلام", "أفلام", "فیلم"),
        Kind("زنجیرە", Color.parseColor("#3B82F6")) to listOf("series", "drama", "episode", "مسلسل", "دراما", "زنجیرە"),
        Kind("منداڵان", Color.parseColor("#F97316")) to listOf("kids", "children", "cartoon", "animation", "اطفال", "أطفال", "كرتون", "منداڵ"),
        Kind("مۆسیقا", Color.parseColor("#EC4899")) to listOf("music", "song", "concert", "موسيقى", "اغاني", "أغاني", "مۆسیقا", "گۆرانی"),
        Kind("دۆکیومێنتاری", Color.parseColor("#14B8A6")) to listOf("documentary", "nature", "history", "science", "وثائقي", "دۆکیومێنت"),
        Kind("ئایینی", Color.parseColor("#EAB308")) to listOf("relig", "islam", "quran", "ديني", "قرآن", "ئایین"))

    // The kind of a programme, or null when its guide says nothing known.
    fun of(p: Prog?): Kind? {
        val g = p?.genre?.lowercase(Locale.ROOT)?.trim() ?: return null
        if (g.isEmpty()) return null
        return kinds.firstOrNull { (_, words) -> words.any { g.contains(it) } }?.first
    }

    // A small label in the kind's colour ("وەرزش"), or null.
    fun chip(c: Context, p: Prog?): TextView? {
        val k = of(p) ?: return null
        val dp = c.resources.displayMetrics.density
        val t = TextView(c)
        t.text = k.name
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        t.setTextColor(Color.WHITE)
        t.typeface = Typeface.DEFAULT_BOLD
        t.setPadding((7 * dp).toInt(), (1 * dp).toInt(), (7 * dp).toInt(), (1 * dp).toInt())
        t.background = GradientDrawable().also { it.setColor(k.color); it.cornerRadius = 6 * dp }
        Fonts.fit(t)
        return t
    }
}
