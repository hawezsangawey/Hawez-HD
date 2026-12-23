package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.widget.EditText
import android.widget.TextView
import org.json.JSONObject
import java.util.WeakHashMap

// The words the owner changed in the panel («✏ ناو و نووسینەکانی ئەپ», words.js): the app's own, and what is written
// in their place, wherever they are shown. They come with /status (Live.kt) and are kept on the TV.
object Words {
    private const val KEY = "words"
    @Volatile private var map: Map<String, String>? = null
    // What was last written on each text by this, so that it is not changed again.
    private val done = WeakHashMap<TextView, String>()
    // The signs round a word («🎨 », «✓ », «:»).
    private val EDGE = Regex("^([^\\p{L}\\p{N}]*)(.*?)([^\\p{L}\\p{N}]*)$", RegexOption.DOT_MATCHES_ALL)

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private fun read(o: JSONObject): Map<String, String> {
        val m = HashMap<String, String>()
        for (k in o.keys()) { val v = o.optString(k); if (k.isNotBlank() && v.isNotBlank() && v != k) m[k] = v }
        return m
    }

    // The words as the server has them now; kept when they are others than before.
    fun keep(c: Context, o: JSONObject?) {
        val m = read(o ?: return)
        if (m == map) return
        map = m
        prefs(c).edit().putString(KEY, o.toString()).apply()
    }

    fun load(c: Context): Map<String, String> = map ?: (try { read(JSONObject(prefs(c).getString(KEY, "{}") ?: "{}")) } catch (_: Exception) { emptyMap() }).also { map = it }

    // What stands in place of "s", or null: the whole of it, or the word within its signs.
    fun of(s: String): String? {
        val m = map ?: return null
        if (m.isEmpty() || s.length > 300) return null
        m[s]?.let { return it }
        val g = EDGE.matchEntire(s)?.groupValues ?: return null
        if (g[2].isEmpty()) return null
        m[g[2]]?.let { return g[1] + it + g[3] }
        return m[g[2] + g[3]]?.let { g[1] + it }
    }

    // Puts it on a text; true when the text is the owner's, and nothing more is to be done to it.
    fun put(t: TextView, s: String): Boolean {
        if (load(t.context).isEmpty()) return false
        if (done[t] == s) return true
        val n = of(s)
        if (n == null) { done.remove(t); return false }
        done[t] = n
        if (n != s) t.text = n
        return true
    }
}

// The language of the app, chosen in Settings → Look: Kurdish (as the app is written), Arabic or English.
// Each text the app shows goes through Fonts.fit (Fonts.kt), and there its Kurdish is put into the language
// chosen: the whole text when it is one of the app's own (LangAr.kt, LangEn.kt), or by the patterns below when
// it is made of the app's words and a name or a number. What the person types, and the names of channels,
// categories and teams from the list and the panel, stay as they are.
object Lang {
    private const val KEY = "lang_ui"

    fun code(c: Context): String = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString(KEY, "ku") ?: "ku"

    // The patterns: the Kurdish, then the Arabic and the English, with $1, $2 for what is put in.
    private val PATTERNS = listOf(
        Triple("""لە (.+) خولەکی تردا لەسەر (.+) دەست پێدەکات\.(.*)""", "تبدأ بعد $1 دقائق على $2.$3", "Starts in $1 min on $2.$3"),
        Triple("""ئێستا لەسەر (.+) دەست پێدەکات\.""", "يبدأ الآن على $1.", "Starting now on $1."),
        Triple("""«(.+)» لە لیستەکەدا نییە""", "«$1» غير موجودة في القائمة", "«$1» is not in the list"),
        Triple("""🔴 ڕاستەوخۆ · (.+)""", "🔴 مباشر · $1", "🔴 Live · $1"),
        Triple("""(.+) · منداڵان""", "$1 · أطفال", "$1 · Kids"),
        Triple("""(.*)  \(منداڵان\)""", "$1  (أطفال)", "$1  (Kids)"),
        Triple("""Hawez HD · وەشان (.+)""", "Hawez HD · الإصدار $1", "Hawez HD · version $1"),
        Triple("""ئامێر: (.+)  •  وەشان (.+)""", "الجهاز: $1  •  الإصدار $2", "Device: $1  •  Version $2"),
        Triple("""ئامێر: (.+)""", "الجهاز: $1", "Device: $1"),
        Triple("""وەشانی (.+) بەردەستە""", "الإصدار $1 متوفر", "Version $1 is available"),
        Triple("""وەشان (.+)""", "الإصدار $1", "Version $1"),
        Triple("""کاتی کار: (.+)""", "ساعات العمل: $1", "Working hours: $1"),
        Triple("""شوێن: (.+)""", "العنوان: $1", "Location: $1"),
        Triple("""کۆدەکەت (.+) ڕۆژی ماوە\.""", "باقٍ على رمزك $1 يوم.", "Your code has $1 days left."),
        Triple("""دەنگی (.+)""", "الصوت $1", "Audio $1"),
        Triple("""ژێرنووس (.+)""", "ترجمة $1", "Subtitles $1"),
        Triple("""-(.+)   ·   ⏩ یان «گەڕانەوە بۆ ڕاستەوخۆ» لە MENU""", "-$1   ·   ⏩ أو «العودة إلى المباشر» من MENU", "-$1   ·   ⏩ or «Back to live» in MENU"),
        Triple("""(.+) چەناڵ هات""", "وصلت $1 قناة", "$1 channels in"),
        Triple("""دیاریکراو: (.+)  •  سەرەوە ◀  •  خوارەوە ▶""", "المحدد: $1  •  أعلى ◀  •  أسفل ▶", "Selected: $1  •  Up ◀  •  Down ▶"),
        Triple("""(.+) ڕۆژ ماوە""", "باقٍ $1 يوم", "$1 days left"),
        Triple("""تا (.+)""", "حتى $1", "Until $1"),
        Triple("""داگرتن… (.+)""", "تنزيل… $1", "Downloading… $1"),
        Triple("""ئەپی (.+) لەسەر ئەم ئامێرە ڕێگە پێنەدراوە، تکایە بیسڕەوە""", "التطبيق $1 غير مسموح على هذا الجهاز، يرجى حذفه", "The app $1 isn't allowed on this device, please remove it"),
        Triple("""(.+) ئەنجام""", "$1 نتيجة", "$1 results"),
        Triple("""(.+) خولەک ماوە""", "باقٍ $1 دقيقة", "$1 min left"),
        Triple("""ئەم ژمارەیە بنێرە بۆ بەڕێوەبەر:\s+(.+?)\s+دوای چالاککردن «نوێکردنەوە» دابگرە\.""",
            "أرسل هذا الرقم إلى المسؤول:\n\n$1\n\nبعد التفعيل اضغط «تحديث».", "Send this number to the admin:\n\n$1\n\nAfter it is activated, press «Refresh».")
    ).map { Triple(Regex(it.first, RegexOption.DOT_MATCHES_ALL), it.second, it.third) }

    // The days of the week, written before a date in the channel card.
    private val DAYS = listOf("یەکشەممە", "دووشەممە", "سێشەممە", "چوارشەممە", "پێنجشەممە", "هەینی", "شەممە")

    // A Kurdish text of the app in the language chosen; the same text when there is nothing for it.
    // In English, the Kurdish digits become the usual ones.
    fun tr(c: Context, s: String): String {
        val t = put(c, s)
        return if (code(c) == "en") t.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("") else t
    }

    private fun put(c: Context, s: String): String {
        val l = code(c)
        if (l == "ku" || s.isBlank()) return s
        val map = if (l == "ar") AR else EN
        map[s]?.let { return it }
        for (d in DAYS) if (s.startsWith("$d ")) return (map[d] ?: d) + s.substring(d.length)
        for ((r, ar, en) in PATTERNS) {
            val m = r.matchEntire(s) ?: continue
            var out = if (l == "ar") ar else en
            for (i in m.groupValues.size - 1 downTo 1) out = out.replace("$$i", put(c, m.groupValues[i]))
            return out
        }
        return s
    }

    // Puts a text on the screen into the language chosen. What is typed is left as it is.
    fun apply(t: TextView) {
        if (t is EditText) return
        val s = t.text ?: return
        if (s.isEmpty()) return
        // The owner's own words first; in Arabic and English, only in place of what is not Kurdish.
        val kurdish = Fonts.isKurdish(s)
        val ku = code(t.context) == "ku"
        if ((ku || !kurdish) && Words.put(t, s.toString())) return
        if (!kurdish || ku) return
        val n = tr(t.context, s.toString())
        if (n != s.toString()) {
            t.text = n
            if (code(t.context) == "en") t.textDirection = android.view.View.TEXT_DIRECTION_LTR
        }
    }
}

// Settings → Look: the language of the app. The app starts again in it.
internal fun SettingsScreen.langChoice() {
    val keys = listOf("ku", "ar", "en")
    add(option("زمانی ئەپ", listOf("کوردی", "العربية", "English"), keys.indexOf(Lang.code(a)).coerceAtLeast(0)) {
        if (keys[it] == Lang.code(a)) return@option
        prefs.edit().putString("lang_ui", keys[it]).commit()
        dialog.dismiss()
        (a as Activity).recreate()
    }, 8f)
}
