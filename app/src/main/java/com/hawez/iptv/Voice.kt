package com.hawez.iptv

import android.Manifest
import android.app.Dialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

// How a name is compared with what was heard: small letters and digits only, the numbers said as words written
// as digits ("one" -> 1, "واحد" -> 1), and Arabic or Persian digits as 0-9.
private val SAID = mapOf("zero" to "0", "one" to "1", "two" to "2", "three" to "3", "four" to "4", "five" to "5", "six" to "6",
    "seven" to "7", "eight" to "8", "nine" to "9", "ten" to "10", "صفر" to "0", "واحد" to "1", "اثنين" to "2", "ثلاثة" to "3",
    "اربعة" to "4", "خمسة" to "5", "یەک" to "1", "دوو" to "2", "سێ" to "3", "چوار" to "4", "پێنج" to "5")

fun voiceWords(s: String): List<String> = s.lowercase().map { ch ->
    when (ch) {
        in '٠'..'٩' -> '0' + (ch - '٠')
        in '۰'..'۹' -> '0' + (ch - '۰')
        else -> ch
    }
}.joinToString("").split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }.map { SAID[it] ?: it }

private fun squash(s: String) = voiceWords(s).joinToString("")

// How many letters must change to turn one word into the other.
private fun distance(a: String, b: String): Int {
    var prev = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val cur = IntArray(b.length + 1)
        cur[0] = i
        for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        prev = cur
    }
    return prev[b.length]
}

// How well a channel's name answers what was heard, 0 to 1: the whole of it inside the name (or the name inside it)
// is best; else how near the letters are, and how many of the words heard are in the name.
fun voiceScore(name: String, heard: String): Double {
    val n = squash(name)
    val h = squash(heard)
    if (n.isEmpty() || h.isEmpty()) return 0.0
    if (n == h) return 1.0
    if (n.contains(h) || h.contains(n)) return 0.9 - 0.2 * Math.abs(n.length - h.length) / maxOf(n.length, h.length)
    val near = 1.0 - distance(n, h).toDouble() / maxOf(n.length, h.length)
    val hw = voiceWords(heard)
    val nw = voiceWords(name)
    val words = hw.count { w -> nw.any { it == w || (w.length > 2 && (it.startsWith(w) || distance(it, w) <= w.length / 4)) } }.toDouble() / hw.size
    return maxOf(near, words * 0.85)
}

// The channels that answer best, at most five, best first; any of the things the recogniser thought it heard counts.
fun voiceFind(all: List<Channel>, heard: List<String>): List<Channel> =
    all.map { c -> Pair(c, heard.maxOfOrNull { voiceScore(c.name, it) } ?: 0.0) }
        .filter { it.second >= 0.55 }.sortedByDescending { it.second }.take(5).map { it.first }

// «گەڕانی دەنگی»: the remote's microphone (or search) key, or 🎤 by the search input, opens a card in the middle:
// a glowing microphone, bars that move with the voice, the words heard and, under them, the channels that answer
// them; OK on one plays it. OK on the microphone listens again. The first time, Android asks for the microphone.
// Channel names are mostly written in Latin letters, so it listens in English, or in Arabic when the app is.
object Voice {
    private const val ASK = 7301

    fun open(a: MainActivity) {
        if (!SpeechRecognizer.isRecognitionAvailable(a)) {
            a.say("گەڕانی دەنگی لەم ئامێرەدا بەردەست نییە")
            return
        }
        if (Build.VERSION.SDK_INT >= 23 && a.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            a.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), ASK)
            return
        }
        Card(a).show()
    }

    // Android's answer about the microphone.
    fun answered(a: MainActivity, code: Int, granted: Boolean) {
        if (code != ASK) return
        if (granted) Card(a).show() else a.say("بۆ گەڕانی دەنگی، ڕێگە بە مایکرۆفۆن بدە")
    }

    private class Card(private val a: MainActivity) {
        private val d = a.resources.displayMetrics.density
        private val dialog = Dialog(a)
        private val heard = text("«…»", 22f, Color.WHITE, true)
        private val state = text("گوێ دەگرم…", 14f, 0xFFB9C3E6.toInt())
        private val bars = ArrayList<View>()
        private val list = LinearLayout(a)
        private val mic = text("🎤", 40f, Color.WHITE)
        private var rec: SpeechRecognizer? = null

        private fun px(v: Float) = (v * d).toInt()

        private fun text(s: String, sp: Float, color: Int, bold: Boolean = false): TextView {
            val t = TextView(a)
            t.text = s
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            t.setTextColor(color)
            t.maxLines = 1
            t.ellipsize = TextUtils.TruncateAt.END
            t.gravity = Gravity.CENTER
            if (bold) t.typeface = Typeface.DEFAULT_BOLD
            Fonts.fit(t)
            return t
        }

        private fun round(fill: Int, r: Float) = GradientDrawable().also { it.setColor(fill); it.cornerRadius = r * d }

        fun show() {
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
            val root = FrameLayout(a)
            val card = LinearLayout(a)
            card.orientation = LinearLayout.VERTICAL
            card.gravity = Gravity.CENTER_HORIZONTAL
            card.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF50B1E5C.toInt(), 0xF50D2A7E.toInt())).also {
                it.cornerRadius = 30 * d
                it.setStroke(px(1.5f), 0x4DFFFFFF)
            }
            card.setPadding(px(22f), px(20f), px(22f), px(18f))
            root.addView(card, FrameLayout.LayoutParams(px(360f), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))

            // The microphone in a pink-to-blue circle; OK on it listens again.
            mic.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFFFF2E93.toInt(), 0xFF19D3FF.toInt())).also {
                it.shape = GradientDrawable.OVAL
            }
            mic.isFocusable = true
            mic.isClickable = true
            mic.setOnClickListener { listen() }
            mic.setOnFocusChangeListener { v, has -> v.animate().scaleX(if (has) 1.08f else 1f).scaleY(if (has) 1.08f else 1f).setDuration(150).start() }
            card.addView(mic, LinearLayout.LayoutParams(px(88f), px(88f)))

            // Eleven bars, pink above and blue below, that grow with the voice.
            val wave = LinearLayout(a)
            wave.gravity = Gravity.CENTER
            for (i in 0 until 11) {
                val b = View(a)
                b.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFFFF2E93.toInt(), 0xFF19D3FF.toInt())).also { it.cornerRadius = 3 * d }
                wave.addView(b, LinearLayout.LayoutParams(px(6f), px(14f)).also { it.marginStart = px(if (i == 0) 0f else 6f); it.gravity = Gravity.CENTER_VERTICAL })
                bars.add(b)
            }
            card.addView(wave, LinearLayout.LayoutParams(-2, px(64f)).also { it.topMargin = px(12f) })
            card.addView(heard, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(10f) })
            card.addView(state, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(6f) })
            val line = View(a)
            line.setBackgroundColor(0x33FFFFFF)
            card.addView(line, LinearLayout.LayoutParams(-1, px(1f)).also { it.topMargin = px(14f) })
            list.orientation = LinearLayout.VERTICAL
            card.addView(list, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(6f) })
            Fonts.watch(card)

            dialog.setContentView(root)
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            dialog.window?.setDimAmount(0.35f)
            dialog.setOnKeyListener { _, k, e ->
                // The microphone key again listens again.
                if (e.action == KeyEvent.ACTION_DOWN && (k == KeyEvent.KEYCODE_SEARCH || k == KeyEvent.KEYCODE_VOICE_ASSIST)) { listen(); true } else false
            }
            dialog.setOnDismissListener { stop() }
            dialog.show()
            dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            mic.requestFocus()
            listen()
        }

        private fun stop() {
            rec?.let { try { it.cancel(); it.destroy() } catch (_: Exception) {} }
            rec = null
        }

        private fun wave(level: Float) {
            // The middle bars move most.
            for ((i, b) in bars.withIndex()) {
                val k = 1f - Math.abs(i - 5) / 6f
                val h = (8 + (level.coerceIn(0f, 10f) / 10f) * 54 * k * (0.7f + Math.random().toFloat() * 0.3f)) * d
                b.layoutParams = b.layoutParams.also { it.height = h.toInt() }
            }
        }

        private fun listen() {
            stop()
            heard.text = "«…»"
            state.text = "گوێ دەگرم…"
            Fonts.fit(state)
            list.removeAllViews()
            val r = SpeechRecognizer.createSpeechRecognizer(a)
            rec = r
            val lang = if (Lang.code(a) == "ar") "ar-IQ" else "en-US"
            val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
                .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            r.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) = wave(v)
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() { state.text = "دەگەڕێم…"; Fonts.fit(state); wave(0f) }
                override fun onEvent(t: Int, p: Bundle?) {}
                override fun onPartialResults(p: Bundle?) { got(p, false) }
                override fun onResults(p: Bundle?) { got(p, true) }
                override fun onError(e: Int) {
                    wave(0f)
                    state.text = when (e) {
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "هیچ نەبیسترا · OK لەسەر 🎤 بۆ دووبارە"
                        SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "ئینتەرنێت نییە · OK لەسەر 🎤 بۆ دووبارە"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "ڕێگە بە مایکرۆفۆن نەدراوە"
                        else -> "نەتوانرا گوێ بگیرێت · OK لەسەر 🎤 بۆ دووبارە"
                    }
                    Fonts.fit(state)
                    mic.requestFocus()
                }
            })
            try { r.startListening(i) } catch (_: Exception) { state.text = "نەتوانرا گوێ بگیرێت"; Fonts.fit(state) }
        }

        // What was heard so far (or at the end), and the channels that answer it.
        private fun got(p: Bundle?, last: Boolean) {
            val said = p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.filter { it.isNotBlank() } ?: emptyList()
            if (said.isEmpty()) {
                if (last) { state.text = "هیچ نەبیسترا · OK لەسەر 🎤 بۆ دووبارە"; Fonts.fit(state) }
                return
            }
            heard.text = "«" + said[0] + "»"
            Fonts.fit(heard)
            val found = voiceFind(a.all, said)
            show(found)
            if (last) {
                wave(0f)
                state.text = if (found.isEmpty()) "هیچ کەناڵێک نەدۆزرایەوە · OK لەسەر 🎤 بۆ دووبارە" else "OK بۆ سەیرکردن"
                Fonts.fit(state)
                (list.getChildAt(0) ?: mic).requestFocus()
            }
        }

        private fun show(found: List<Channel>) {
            list.removeAllViews()
            for (c in found) {
                val row = LinearLayout(a)
                row.gravity = Gravity.CENTER_VERTICAL
                row.layoutDirection = View.LAYOUT_DIRECTION_LTR
                row.setPadding(px(12f), px(8f), px(12f), px(8f))
                row.background = round(0x26FFFFFF, 16f)
                row.isFocusable = true
                row.isClickable = true
                val num = text((a.all.indexOf(c) + 1).toString(), 15f, Color.WHITE, true)
                num.minWidth = px(36f)
                row.addView(num)
                val logo = LogoBox(a)
                logo.set(c, d * 0.7f, 10 * d)
                row.addView(logo, LinearLayout.LayoutParams(px(44f), px(30f)).also { it.marginStart = px(8f) })
                val name = text(c.name, 17f, Color.WHITE, true)
                name.gravity = Gravity.START or Gravity.CENTER_VERTICAL
                row.addView(name, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(12f) })
                row.setOnFocusChangeListener { _, has ->
                    row.background = round(if (has) 0xFFFFE066.toInt() else 0x26FFFFFF, 16f)
                    val ink = if (has) 0xFF0A1A44.toInt() else Color.WHITE
                    num.setTextColor(ink)
                    name.setTextColor(ink)
                }
                row.setOnClickListener { dialog.dismiss(); a.playFound(c) }
                list.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(8f) })
            }
            Fonts.watch(list)
        }
    }
}
