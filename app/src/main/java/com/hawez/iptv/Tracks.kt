package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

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

// The window of the sound and the subtitles of the channel on air (the sound key or MENU of the remote): at the side, the
// picture stays seen. It opens also when there is one sound and no subtitle, and says so; under the subtitles is the way to
// their look (SubsPage.kt).
// "only" keeps one of the two: C.TRACK_TYPE_AUDIO or C.TRACK_TYPE_TEXT (OK held, OkHold.kt); 0 shows both.
object TrackMenu {
    // The languages that sounds told of themselves while they were heard: the channel's link and the sound's number.
    private val heard = HashMap<String, String>()

    private class Row(val name: String, val on: Boolean, val chips: List<String>, val pick: () -> Unit)

    private fun chips(f: Format, sound: Boolean): List<String> {
        val m = f.sampleMimeType ?: ""
        if (!sound) return listOfNotNull(when {
            "dvbsub" in m -> "DVB"; "pgs" in m -> "PGS"; "vtt" in m -> "VTT"; "subrip" in m -> "SRT"; "cea" in m -> "CC"; else -> null
        })
        val kind = when {
            "eac3" in m -> "Dolby+"; "ac3" in m || "ac4" in m -> "Dolby"; "mp4a" in m -> "AAC"; "mpeg" in m -> "MPEG"; "opus" in m -> "Opus"; "dts" in m -> "DTS"; else -> null
        }
        val many = when (f.channelCount) { 1 -> "Mono"; 2 -> "Stereo"; 6 -> "5.1"; 8 -> "7.1"; else -> null }
        return listOfNotNull(kind, many)
    }

    @OptIn(UnstableApi::class)
    fun show(a: Activity, p: Player?, only: Int = 0) {
        if (p == null) return
        val audio = ArrayList<Row>()
        val text = ArrayList<Row>()
        var textOn = false
        var na = 0
        var nt = 0
        val link = (a as? PlayerScreen)?.onAir()?.url ?: ""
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
                if (type == C.TRACK_TYPE_AUDIO) {
                    na++
                    // Many channels leave the language out of the list of their sounds, and tell it only in the sound itself: then
                    // from there, as in the channel card.
                    val own = (p as? ExoPlayer)?.audioFormat?.language
                    if (sel && languageName(own).isNotEmpty()) heard["$link $na"] = own!!
                    val lang = if (languageName(f.language).isNotEmpty()) f.language else heard["$link $na"]
                    audio.add(Row(trackName(lang, f.label, 0, na), sel, chips(f, true), pick))
                }
                else { if (sel) textOn = true; text.add(Row(trackName(f.language, f.label, 0, ++nt).replace("دەنگی", "ژێرنووس"), sel, chips(f, false), pick)) }
            }
        }
        // Stopping and going back in a live channel, when Settings → Features has it (Shift.kt).
        val shift = if (only != 0) emptyList() else Shift.rows(a, p).map { Row(it.first.dropWhile { c -> !c.isLetterOrDigit() }, false, emptyList(), it.second) }
        if (text.isNotEmpty()) text.add(0, Row("کوژاوە", !textOn, emptyList()) {
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
        })

        val ui = AvUi(a)
        val dialog = Dialog(a)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        body.layoutDirection = ui.dir
        var first: View? = null

        fun put(v: View) { body.addView(v, LinearLayout.LayoutParams(-1, ui.u(46f)).also { it.topMargin = ui.u(8f) }) }
        fun head(sign: String, name: String, end: String = "") {
            val r = ui.line()
            r.addView(ui.icon(sign, ui.look.accent), ui.box(19f, 19f, 3f))
            r.addView(ui.word(name, 15f, ui.look.accent), LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = ui.u(9f) })
            r.addView(ui.word(end, 13f, AvUi.PALE), LinearLayout.LayoutParams(-2, -2).also { it.marginEnd = ui.u(3f) })
            body.addView(r, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = ui.u(18f) })
        }
        fun rows(l: List<Row>, marks: Boolean = true) = l.forEach { r ->
            val v = ui.row(if (marks) ui.mark(r.on) else ui.icon("clock"), r.name, r.chips.map { ui.chip(it) }) { try { r.pick() } catch (_: Exception) {}; dialog.dismiss() }
            put(v)
            if (first == null || r.on && l === (if (only == C.TRACK_TYPE_TEXT) text else audio)) first = v
        }
        fun none(s: String) = put(ui.row(ui.icon("none"), s, emptyList(), 15f))

        if (only != C.TRACK_TYPE_TEXT) {
            head("sound", ui.say("دەنگ", "الصوت", "Sound"), when (audio.size) { 0 -> ""; 1 -> ui.say("تەنها یەک دەنگ", "صوت واحد فقط", "Only one sound"); else -> "${audio.size} " + ui.say("دەنگ", "أصوات", "sounds") })
            if (audio.isEmpty()) none(ui.say("دەنگەکە هێشتا نەناسراوەتەوە", "لم يُعرف الصوت بعد", "The sound is not known yet")) else rows(audio)
            // The sound of a radio over this picture (PlugAudio.kt).
            if (a is MainActivity && Plug.has(a, "audio") && a.onAir()?.let { isRadio(it) } == false) {
                val v = ui.row(ui.icon("sound"), "IP Audio" + (PlugAudio.now?.let { " · " + it.name } ?: ""), emptyList(), 16f) { dialog.dismiss(); PlugAudio.show(a) }
                v.addView(ui.icon(if (ui.rtl) "left" else "right"), ui.box(18f, 18f))
                put(v)
                if (first == null) first = v
            }
        }
        if (only != C.TRACK_TYPE_AUDIO) {
            head("subs", ui.say("ژێرنووس", "الترجمة", "Subtitles"))
            if (text.isEmpty()) none(ui.say("ئەم کەناڵە ژێرنووسی نییە", "لا توجد ترجمة لهذه القناة", "This channel has no subtitles")) else rows(text)
            val v = ui.row(ui.icon("set"), ui.say("شێوە و ڕەنگی ژێرنووس", "شكل ولون الترجمة", "Look and colour of subtitles"), listOf(), 16f) { dialog.dismiss(); SubsPage(a).show() }
            v.addView(ui.icon(if (ui.rtl) "left" else "right"), ui.box(18f, 18f))
            put(v)
            if (first == null) first = v
        }
        if (shift.isNotEmpty()) { head("clock", "Timeshift"); rows(shift, false) }

        val card = LinearLayout(a)
        card.orientation = LinearLayout.VERTICAL
        card.layoutDirection = ui.dir
        card.background = ui.panel(22f)
        card.isClickable = true
        card.setPadding(ui.u(17f), ui.u(18f), ui.u(17f), ui.u(14f))
        card.addView(ui.word(ui.say("دەنگ و ژێرنووس", "الصوت والترجمة", "Sound and subtitles"), 22f))
        val name = (a as? PlayerScreen)?.onAir()?.name ?: ""
        if (name.isNotEmpty()) card.addView(ui.word(name, 13.5f, AvUi.PALE), LinearLayout.LayoutParams(-1, -2).also { it.topMargin = ui.u(4f) })
        val roll = ScrollView(a)
        roll.isVerticalScrollBarEnabled = false
        roll.addView(body)
        card.addView(roll, LinearLayout.LayoutParams(-1, if (ui.tall) -2 else 0, if (ui.tall) 0f else 1f))
        card.addView(ui.keys("OK" to ui.say("هەڵبژاردن", "اختيار", "Choose"), "BACK" to ui.say("گەڕانەوە", "رجوع", "Back")), LinearLayout.LayoutParams(-1, -2).also { it.topMargin = ui.u(10f) })
        // A touch beside it closes it.
        val root = FrameLayout(a)
        root.setOnClickListener { dialog.dismiss() }
        val m = ui.u(if (ui.touch) 14f else 26f)
        // At the right; at the bottom on a phone held upright.
        root.addView(card, (if (ui.tall) FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM) else FrameLayout.LayoutParams(ui.u(348f), -1, Gravity.RIGHT)).also { it.setMargins(m, m, m, m) })
        dialog.setContentView(root)
        dialog.window?.let {
            it.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            it.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
        dialog.show()
        dialog.window?.setLayout(-1, -1)
        first?.requestFocus()
    }
}

// A short line on screen, for where there is no Activity toast at hand.
object Toastish {
    fun say(a: Activity, s: String) = android.widget.Toast.makeText(a, Lang.tr(a, s), android.widget.Toast.LENGTH_SHORT).show()
}
