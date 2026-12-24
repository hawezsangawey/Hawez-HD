package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.view.View
import android.widget.LinearLayout
import org.json.JSONArray
import org.json.JSONObject

// «چی نوێیە» (Release Notes, sample 14): what came with each version of the app, newest first. The owner writes it in
// the panel (words.js, «📝 چی نوێیە لە ئەپەکە»); it comes with /status (Live.kt) and is kept on the device. Until something
// is written there, what is below is shown. It opens from «ئامرازەکان», and once by itself after the app was updated.
object WhatsNew {
    private const val KEY = "news"
    private const val SEEN = "news_ver"
    // The version that first had this page, and what was shown by itself last.
    private const val FIRST = "news_own"
    private const val SHOWN = "news_shown"

    class Note(val ver: String, val day: String, val lines: List<String>)

    private val own = listOf(Note("", "", listOf(
        "ڕێکخستنی وێنە: ڕووناکی، کۆنتراست و ڕەنگ بۆ هەر کەناڵێک",
        "دوگمە ڕەنگییەکان بە ئارەزووی خۆت بگۆڕە",
        "کەناڵی وەستاو دەچێتە کۆتایی لیست، تا چاک دەبێتەوە",
        "فیلم و زنجیرە لە مۆبایل تەواو بکە بە QR",
        "ڕووکاری تایبەت بۆ تابلێت و ئۆتۆمبێل")))

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    @Suppress("DEPRECATION")
    private fun build(c: Context) = try { c.packageManager.getPackageInfo(c.packageName, 0).versionCode } catch (_: Exception) { 0 }

    private fun notes(c: Context): List<Note> {
        val a = try { JSONArray(prefs(c).getString(KEY, "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        val l = (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { o: JSONObject ->
            Note(o.optString("v"), o.optString("d"), o.optString("t").split("\n").map { it.trim() }.filter { it.isNotEmpty() })
        }.filter { it.lines.isNotEmpty() }
        return l.ifEmpty { own.map { Note("1.${prefs(c).getInt(FIRST, build(c))}", it.day, it.lines) } }
    }

    // What the server has now; and after an update, the window once.
    fun keep(a: Activity, news: JSONArray?) {
        val p = prefs(a)
        if (news != null && news.toString() != p.getString(KEY, "[]")) p.edit().putString(KEY, news.toString()).apply()
        val now = build(a)
        if (p.getInt(SEEN, 0) == now) return
        if (!p.contains(FIRST)) p.edit().putInt(FIRST, now).commit()
        val all = notes(a).joinToString("|") { it.ver + it.lines }.hashCode()
        // An update with nothing new written says nothing.
        val same = p.contains(SHOWN) && p.getInt(SHOWN, 0) == all
        p.edit().putInt(SEEN, now).putInt(SHOWN, all).apply()
        if (same) return
        // Not on a device where the app is new, and not over the first setup.
        val fresh = try { a.packageManager.getPackageInfo(a.packageName, 0).let { it.firstInstallTime == it.lastUpdateTime } } catch (_: Exception) { true }
        if (!fresh && Setup.done(a) && !Setup.open) show(a)
    }

    fun show(a: Activity) {
        val w = RxWin(a, "📝 چی نوێیە", "Release Notes", .66f, listOf(RxWin.NONE to "▲ ▼ هاتوچۆ   ·   BACK گەڕانەوە"))
        var first: View? = null
        for ((i, n) in notes(a).withIndex()) {
            val r = LinearLayout(a)
            r.orientation = LinearLayout.VERTICAL
            r.setPadding(w.px(16f), w.px(10f), w.px(16f), w.px(12f))
            val top = w.line()
            top.addView(w.word("وەشانی " + n.ver.ifEmpty { "1.${build(a)}" }, 18f, RxWin.YELLOW, true))
            if (i == 0) {
                val t = w.word("نوێترین", 11f, bold = true)
                t.setPadding(w.px(8f), w.px(2f), w.px(8f), w.px(2f))
                t.background = w.box(0xFF22BB22.toInt(), 6f)
                top.addView(t, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = w.px(10f) })
            }
            top.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
            top.addView(w.word(n.day, 12f, 0xFFB9C7EA.toInt()))
            r.addView(top)
            for (s in n.lines) r.addView(w.word("•  $s", 15f), LinearLayout.LayoutParams(-1, -2).also { it.topMargin = w.px(6f) })
            // The remote stops on each, so that a long list rolls; its words stay as they are.
            val plain = w.box(0x12FFFFFF, 12f, 0x4078AAFF)
            r.background = plain
            r.isFocusable = true
            r.setOnFocusChangeListener { _, has -> r.background = if (has) w.box(0x2EFFFFFF, 12f, RxWin.YELLOW) else plain }
            if (first == null) first = r
            w.body.addView(r, LinearLayout.LayoutParams(-1, -2).also { if (i > 0) it.topMargin = w.px(8f) })
        }
        w.show(first)
    }
}
