package com.hawez.iptv

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.style.ReplacementSpan
import java.io.File
import java.util.Locale

// The channels new to this device: the first day each name was seen in the list is kept (seen.txt). A channel seen
// first in the last seven days is new: it is marked with a green NEW in the list, and the category «✨ نوێ» holds
// them, newest first, with how long ago each came. The first time, every channel already in the list counts as old.
object Fresh {
    const val NEW = "✨ نوێ"
    private const val DAYS = 7
    private var seen: Map<String, Long>? = null

    private fun key(ch: Channel) = ch.name.trim().lowercase(Locale.ROOT).replace('\t', ' ')
    private fun today() = (System.currentTimeMillis() + 3 * 3_600_000L) / 86_400_000L
    private fun file(c: Context) = File(c.filesDir, "seen.txt")

    private fun load(c: Context): Map<String, Long> = seen ?: try {
        file(c).readLines().mapNotNull { l ->
            val i = l.lastIndexOf('\t')
            if (i <= 0) null else Pair(l.substring(0, i), l.substring(i + 1).toLongOrNull() ?: 0L)
        }.toMap().also { seen = it }
    } catch (_: Exception) { emptyMap() }

    // The list as it came: names not seen before are new from today (or old, the very first time). Names no
    // longer in the list are forgotten, so a channel that comes back is new again.
    fun learn(c: Context, list: List<Channel>) {
        if (list.isEmpty()) return
        val first = !file(c).exists()
        val old = load(c)
        val t = today()
        val out = LinkedHashMap<String, Long>()
        for (ch in list) {
            val k = key(ch)
            if (k.isNotEmpty() && k !in out) out[k] = old[k] ?: if (first) 0L else t
        }
        seen = out
        try { file(c).writeText(out.entries.joinToString("\n") { it.key + "\t" + it.value }) } catch (_: Exception) {}
    }

    // How many days ago a channel came (0 = today); null when it is not new.
    fun age(c: Context, ch: Channel): Int? {
        val d = load(c)[key(ch)] ?: return null
        if (d == 0L) return null
        val a = (today() - d).toInt()
        return if (a in 0 until DAYS) a else null
    }

    // The new channels of a list, by link, with their age.
    fun ages(c: Context, all: List<Channel>): Map<String, Int> {
        val out = HashMap<String, Int>()
        for (ch in all) age(c, ch)?.let { out[ch.url] = it }
        return out
    }

    fun pick(c: Context, all: List<Channel>): List<Channel> =
        all.mapNotNull { ch -> age(c, ch)?.let { Pair(ch, it) } }.sortedBy { it.second }.map { it.first }

    fun ageText(a: Int) = when (a) { 0 -> "ئەمڕۆ"; 1 -> "دوێنێ"; else -> "$a ڕۆژ" }
}

// A small green "NEW", rounded, inside the text of a row's badge.
class Pill(private val dp: Float) : ReplacementSpan() {
    private val back = Paint(Paint.ANTI_ALIAS_FLAG).also { it.color = 0xFF2EE6A0.toInt() }

    override fun getSize(p: Paint, t: CharSequence?, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int =
        (p.measureText(t, start, end) * 0.8f + 12 * dp).toInt()

    override fun draw(c: Canvas, t: CharSequence?, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, p: Paint) {
        val size = p.textSize
        val color = p.color
        p.textSize = size * 0.8f
        val w = p.measureText(t, start, end) + 12 * dp
        val h = p.textSize + 6 * dp
        val mid = (top + bottom) / 2f
        c.drawRoundRect(RectF(x, mid - h / 2, x + w, mid + h / 2), h / 2, h / 2, back)
        val bold = p.isFakeBoldText
        p.color = 0xFF0A1A44.toInt()
        p.isFakeBoldText = true
        c.drawText(t!!, start, end, x + 6 * dp, mid - (p.descent() + p.ascent()) / 2, p)
        p.textSize = size
        p.color = color
        p.isFakeBoldText = bold
    }
}
