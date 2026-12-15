package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi

// The name of a language as the viewer reads it.
fun languageName(code: String?): String {
    val c = (code ?: "").lowercase().substringBefore('-').substringBefore('_')
    return when (c) {
        "", "und" -> ""
        "ku", "ckb", "kur", "kmr", "sdh" -> "کوردی"
        "ar", "ara" -> "العربية"
        "en", "eng" -> "English"
        "tr", "tur" -> "Türkçe"
        "fa", "fas", "per" -> "فارسی"
        "fr", "fra", "fre" -> "Français"
        "de", "deu", "ger" -> "Deutsch"
        "es", "spa" -> "Español"
        else -> c.uppercase()
    }
}

// How a sound track is named in the menu: its language and label, else its number.
fun trackName(lang: String?, label: String?, channels: Int, n: Int): String {
    val parts = ArrayList<String>()
    val l = languageName(lang)
    if (l.isNotEmpty()) parts.add(l)
    if (!label.isNullOrBlank() && label != l) parts.add(label)
    if (parts.isEmpty()) parts.add("دەنگی $n")
    if (channels >= 6) parts.add("5.1")
    return parts.joinToString(" · ")
}

// The menu of sound tracks and subtitles of the channel on air (the sound key or MENU of the remote).
// "only" keeps one of the two: C.TRACK_TYPE_AUDIO or C.TRACK_TYPE_TEXT (OK held, OkHold.kt); 0 shows both.
object TrackMenu {
    private class Row(val name: String, val on: Boolean, val pick: () -> Unit)

    @OptIn(UnstableApi::class)
    fun show(a: Activity, p: Player?, only: Int = 0) {
        if (p == null) return
        val audio = ArrayList<Row>()
        val text = ArrayList<Row>()
        var textOn = false
        var na = 0
        var nt = 0
        for (g in p.currentTracks.groups) {
            val type = g.type
            if (type != C.TRACK_TYPE_AUDIO && type != C.TRACK_TYPE_TEXT) continue
            for (i in 0 until g.length) {
                if (!g.isTrackSupported(i)) continue
                val f: Format = g.getTrackFormat(i)
                val sel = g.isTrackSelected(i)
                val over = TrackSelectionOverride(g.mediaTrackGroup, i)
                val pick = {
                    p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                        .setTrackTypeDisabled(type, false).setOverrideForType(over).build()
                }
                if (type == C.TRACK_TYPE_AUDIO) audio.add(Row(trackName(f.language, f.label, f.channelCount, ++na), sel, pick))
                else { if (sel) textOn = true; text.add(Row(trackName(f.language, f.label, 0, ++nt).replace("دەنگی", "ژێرنووس"), sel, pick)) }
            }
        }
        // Stopping and going back in a live channel, when Settings → Features has it (Shift.kt).
        val shift = if (only != 0) emptyList() else Shift.rows(a, p).map { Row(it.first, false, it.second) }
        if (only == C.TRACK_TYPE_AUDIO) text.clear()
        if (only == C.TRACK_TYPE_TEXT) audio.clear()
        if (only == C.TRACK_TYPE_TEXT && text.isEmpty()) { Toastish.say(a, "ئەم کەناڵە ژێرنووسی نییە"); return }
        if (only == C.TRACK_TYPE_AUDIO && audio.size < 2) { Toastish.say(a, "ئەم کەناڵە تەنها یەک دەنگی هەیە"); return }
        if (audio.size < 2 && text.isEmpty() && shift.isEmpty()) { Toastish.say(a, "ئەم کەناڵە تەنها یەک دەنگی هەیە"); return }
        if (text.isNotEmpty()) text.add(0, Row("کوژاوە", !textOn, {
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        }))

        val d = a.resources.displayMetrics.density
        fun px(v: Float) = (v * d).toInt()
        val dialog = Dialog(a)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        // The blue look (Looks.kt): a receiver window, a blue title bar over a yellow line, a yellow row in focus.
        val recv = Looks.now(a).key == "blue"
        val card = LinearLayout(a)
        card.orientation = LinearLayout.VERTICAL
        val g = if (recv) GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#F50E1E48"), Color.parseColor("#F5060E26"))).also { it.cornerRadius = 8 * d; it.setStroke(px(1f), Color.parseColor("#5978AAFF")) }
        else GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#F0963C96"), Color.parseColor("#F01C3E96"), Color.parseColor("#F00E64A0"))).also {
            it.cornerRadius = 22 * d; it.setStroke(px(1.5f), Color.parseColor("#66FFFFFF")) }
        card.background = g
        val body = if (recv) LinearLayout(a) else card
        if (recv) {
            val bar = word(a, "🔊  Audio / Subtitle  ·  دەنگ و ژێرنووس", 17f, "#FFFFFF", true)
            bar.setPadding(px(18f), px(12f), px(18f), px(12f))
            bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
                .also { it.cornerRadii = floatArrayOf(8 * d, 8 * d, 8 * d, 8 * d, 0f, 0f, 0f, 0f) }
            card.addView(bar, LinearLayout.LayoutParams(-1, -2))
            card.addView(android.view.View(a).also { it.setBackgroundColor(Color.parseColor("#FFD400")) }, LinearLayout.LayoutParams(-1, px(2f)))
            body.orientation = LinearLayout.VERTICAL
            body.setPadding(px(14f), px(6f), px(14f), px(10f))
            card.addView(body, LinearLayout.LayoutParams(-1, -2))
        } else card.setPadding(px(18f), px(16f), px(18f), px(16f))
        var first: TextView? = null
        fun head(s: String) = body.addView(word(a, s, 15f, if (recv) "#8FB0FF" else "#AAB6D3", true), LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(8f) })
        fun rows(l: List<Row>) = l.forEach { r ->
            val col = if (r.on) "#FFD400" else "#FFFFFF"
            val t = word(a, (if (r.on) "✓  " else "     ") + r.name, 18f, col, r.on)
            t.setPadding(px(14f), px(10f), px(14f), px(10f))
            t.isFocusable = true
            t.isClickable = true
            val off = GradientDrawable().also { it.cornerRadius = (if (recv) 4 else 12) * d; it.setColor(Color.TRANSPARENT) }
            val on = if (recv) GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#FFD400"), Color.parseColor("#F5B800"))).also { it.cornerRadius = 4 * d }
            else GradientDrawable().also { it.cornerRadius = 12 * d; it.setColor(Color.parseColor("#33FFFFFF")); it.setStroke(px(2f), Color.WHITE) }
            t.background = off
            t.setOnFocusChangeListener { v, has ->
                v.background = if (has) on else off
                if (recv) t.setTextColor(Color.parseColor(if (has) "#0A1A44" else col))
            }
            t.setOnClickListener { try { r.pick() } catch (_: Exception) {}; dialog.dismiss() }
            body.addView(t, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(4f) })
            if (first == null || r.on) first = t
        }
        if (shift.isNotEmpty()) { head("⏯ Timeshift"); rows(shift) }
        if (audio.isNotEmpty()) { head("🔊 دەنگ"); rows(audio) }
        if (text.isNotEmpty()) { head("💬 ژێرنووس"); rows(text) }
        if (recv) body.addView(word(a, "OK  هەڵبژاردن     ·     BACK  گەڕانەوە", 13f, "#8FA3CF", false).also { it.gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(10f) })
        val sc = ScrollView(a)
        sc.addView(card)
        dialog.setContentView(sc)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        dialog.window?.setLayout(minOf(a.resources.displayMetrics.widthPixels - px(32f), px(420f)), ViewGroup.LayoutParams.WRAP_CONTENT)
        first?.requestFocus()
    }

    private fun word(a: Activity, s: String, sp: Float, col: String, bold: Boolean) = TextView(a).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(Color.parseColor(col))
        it.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(it)
    }
}

// A short line on screen, for where there is no Activity toast at hand.
object Toastish {
    fun say(a: Activity, s: String) = android.widget.Toast.makeText(a, Lang.tr(a, s), android.widget.Toast.LENGTH_SHORT).show()
}
