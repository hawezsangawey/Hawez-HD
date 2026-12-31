package com.hawez.iptv

import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import java.util.Locale

// What the Edit screen shows (EditScreen.kt fills it).
class EditData {
    var list: List<Channel> = emptyList()
    // The chosen row, and the first of the seven in view.
    var sel = 0
    var top = 0
    // 0: choosing a channel and what to do; 1: carrying it («جوڵاندن»); 2: ticking several.
    var mode = 0
    var act = 0
    var ticked: Set<String> = emptySet()
    var favs: Set<String> = emptySet()
    var locked: Set<String> = emptySet()
    var hidden: Set<String> = emptySet()
    // What is on air, in the small picture.
    var name = ""
    var group = ""
    var facts = ""
    var s = 0
    var q = 0
    // The remote has colour keys; else 1–4 stand for them. The number being typed.
    var colors = true
    var typed = ""
}

// The Edit screen in the style of a satellite receiver's «TV Channels» (sample 2: the app's blue and yellow): a blue window with the list at the left,
// the picture, its facts and S / Q at the right, what can be done to the channel along the foot, and the remote's keys
// under the window. Drawn on 1600 × 900 (IcFrame, Icone.kt) with the pen of the skins (Skin.kt).
object EditLook {
    const val ROWS = 7
    private const val ROW = 66f
    private const val ROW0 = 180f
    private const val ACTS = 5
    private const val CELL = 222f
    // The small picture.
    val hole = RectF(1041f, 199f, 1381f, 390f)

    private val white = 0xFFFFFFFF.toInt()
    private val navy = 0xFF060E26.toInt()
    // The words and signs on yellow and on white.
    private val dark = 0xFF0A1A44.toInt()
    private val amber = 0xFFF5B800.toInt()
    private val lime = 0xFF35F23C.toInt()
    private val red = 0xFFE33333.toInt()
    private val green = 0xFF22BB22.toInt()
    private val yellow = 0xFFFFD400.toInt()
    private val blue = 0xFF2A6FDB.toInt()

    val acts = listOf("move", "fav", "lock", "hide", "multi", "num", "reset")
    private fun word(k: String, c: Channel?, d: EditData) = when (k) {
        "move" -> "جوڵاندن"
        "fav" -> "دڵخواز"
        "lock" -> if (c != null && c.url in d.locked) "کردنەوە" else "قوفڵ"
        "hide" -> if (c != null && c.url in d.hidden) "دەرخستنەوە" else "شاردنەوە"
        "multi" -> "چەند کەناڵ"
        "num" -> "بۆ ژمارە"
        else -> "ڕیزی سەرەتا"
    }

    // The first of the five deeds in view.
    private fun first(act: Int) = (act - ACTS + 1).coerceAtLeast(0)

    // What a finger at x, y touched: a row from 0, or a deed from 100 (a colour while ticking), or nothing.
    fun at(x: Float, y: Float, d: EditData): Int = when {
        x in 205f..977f && y in ROW0..ROW0 + ROWS * ROW -> ((y - ROW0) / ROW).toInt().coerceIn(0, ROWS - 1)
        y !in 670f..765f || d.mode == 1 -> -1
        d.mode == 2 -> if (x in 205f..1405f) 100 + ((x - 205f) / 300f).toInt().coerceIn(0, 3) else -1
        x in 250f..250f + ACTS * CELL -> 100 + first(d.act) + ((x - 250f) / CELL).toInt().coerceIn(0, ACTS - 1)
        x in 190f..250f -> 100 + (d.act - 1).coerceAtLeast(0)
        x in 1360f..1420f -> 100 + (d.act + 1).coerceAtMost(acts.size - 1)
        else -> -1
    }

    // A sign in the middle of cx, cy, "u" its size of 24; "under": the colour behind it.
    private fun sign(p: Pen, k: String, cx: Float, cy: Float, u: Float, col: Int, under: Int) {
        fun tri(a: Float, b: Float, c: Float, d: Float, e: Float, f: Float) =
            p.shape(floatArrayOf(cx + a * u, cy + b * u, cx + c * u, cy + d * u, cx + e * u, cy + f * u), col)
        fun ink(style: Paint.Style, color: Int, w: Float = 1f) { p.p.shader = null; p.p.style = style; p.p.color = color; p.p.strokeWidth = w * u }
        when (k) {
            "move" -> {
                tri(0f, -11f, 4f, -6.5f, -4f, -6.5f); tri(0f, 11f, 4f, 6.5f, -4f, 6.5f)
                tri(-11f, 0f, -6.5f, -4f, -6.5f, 4f); tri(11f, 0f, 6.5f, -4f, 6.5f, 4f)
                p.box(cx - 1.2f * u, cy - 7 * u, cx + 1.2f * u, cy + 7 * u, 0f, col)
                p.box(cx - 7 * u, cy - 1.2f * u, cx + 7 * u, cy + 1.2f * u, 0f, col)
            }
            "fav" -> {
                val f = FloatArray(20)
                for (i in 0 until 10) {
                    val r = (if (i % 2 == 0) 11f else 4.6f) * u
                    val a = Math.toRadians(i * 36.0 - 90)
                    f[i * 2] = cx + r * Math.cos(a).toFloat()
                    f[i * 2 + 1] = cy + u + r * Math.sin(a).toFloat()
                }
                p.shape(f, col)
            }
            "lock" -> {
                p.box(cx - 4.5f * u, cy - 10 * u, cx + 4.5f * u, cy + 4 * u, 4.5f * u, 0, edge = col, ew = 2.4f * u)
                p.box(cx - 8 * u, cy - 2.5f * u, cx + 8 * u, cy + 10 * u, 2 * u, col)
                ink(Paint.Style.FILL, under)
                p.c.drawCircle(cx, cy + 3.6f * u, 2.1f * u, p.p)
            }
            "hide" -> {
                // The eye: two bows; then its middle, and a line across.
                val f = FloatArray(48)
                for (i in 0 until 24) {
                    val t = if (i < 12) i / 12f else (24 - i) / 12f
                    val h = 7.5f * Math.sin(Math.PI * t).toFloat()
                    f[i * 2] = cx + (-11 + 22 * t) * u
                    f[i * 2 + 1] = cy + (if (i < 12) -h else h) * u
                }
                p.shape(f, col)
                ink(Paint.Style.FILL, under)
                p.c.drawCircle(cx, cy, 4.6f * u, p.p)
                ink(Paint.Style.FILL, col)
                p.c.drawCircle(cx, cy, 2.2f * u, p.p)
                p.line(cx - 7.5f * u, cy + 10 * u, cx + 9.5f * u, cy - 8 * u, under, 5 * u)
                p.line(cx - 8.5f * u, cy + 9.5f * u, cx + 8.5f * u, cy - 9 * u, col, 2.3f * u)
            }
            "multi" -> {
                p.box(cx - 9.5f * u, cy - 9.5f * u, cx + 9.5f * u, cy + 9.5f * u, 2.5f * u, col)
                tick(p, cx, cy, u, under)
            }
            "num" -> p.text("#", cx, cy, 25 * u, col, true, 0)
            else -> {
                ink(Paint.Style.STROKE, col, 2.7f)
                p.c.drawArc(RectF(cx - 7.5f * u, cy - 6 * u, cx + 7.5f * u, cy + 9 * u), -90f, 270f, false, p.p)
                p.p.style = Paint.Style.FILL
                tri(-6.5f, -6f, 0.5f, -10.5f, 0.5f, -1.5f)
            }
        }
        p.p.style = Paint.Style.FILL
    }

    private fun tick(p: Pen, cx: Float, cy: Float, u: Float, col: Int) =
        p.shape(floatArrayOf(cx - 6 * u, cy + .5f * u, cx - 4 * u, cy - 1.6f * u, cx - 1.4f * u, cy + 1.2f * u, cx + 4.6f * u, cy - 5 * u,
            cx + 6.6f * u, cy - 3 * u, cx - 1.4f * u, cy + 5.2f * u), col)

    // A word in a white key.
    private fun key(p: Pen, t: String, right: Float, y: Float, h: Float, ink: Int, size: Float, least: Float): Float {
        p.p.typeface = android.graphics.Typeface.DEFAULT_BOLD
        p.p.textSize = size
        val w = maxOf(least, p.p.measureText(t) + 20)
        p.box(right - w, y - h / 2, right, y + h / 2, 10f, 0xFFF4F1FF.toInt())
        p.text(t, right - w / 2, y, size, ink, true, 0)
        return right - w
    }

    // The colours behind it all, over the whole screen ("w" × "h" of its own points).
    fun page(p: Paint, w: Float, h: Float) {
        p.shader = LinearGradient(0f, 0f, w, h, intArrayOf(0xFF0B1A44.toInt(), 0xFF08132F.toInt(), 0xFF060E26.toInt()), floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
        p.color = white
    }

    fun draw(p: Pen, d: EditData) {
        // The window.
        val f = RectF(151f, 47f, 1449f, 781f)
        p.p.style = Paint.Style.FILL
        p.p.shader = LinearGradient(0f, f.top, 0f, f.bottom, intArrayOf(0xFF2A5BD7.toInt(), 0xFF173A9A.toInt(), 0xFF0E1E48.toInt()), floatArrayOf(0f, .16f, 1f), Shader.TileMode.CLAMP)
        p.p.color = white
        p.c.drawRoundRect(f, 38f, 38f, p.p)
        p.p.shader = null
        p.box(f.left, f.top, f.right, f.bottom, 38f, 0, edge = 0xFF4A74CC.toInt(), ew = 3f)
        val c = d.list.getOrNull(d.sel)
        p.text(when {
            d.typed.isNotEmpty() -> "کەناڵی ژمارە " + d.typed
            d.mode == 1 -> "جوڵاندنی کەناڵ"
            d.mode == 2 -> "${d.ticked.size} کەناڵ هەڵبژێردراوە"
            else -> "دەستکاری کەناڵەکان"
        }, 800f, 112f, 44f, white, false, 0, 1100f)
        rows(p, d)
        side(p, d)
        if (d.mode == 2) colours(p, d) else deeds(p, d, c)
        hints(p, d)
    }

    private fun rows(p: Pen, d: EditData) {
        p.box(205f, 171f, 977f, 655f, 22f, navy)
        // The names begin at one place, after the longest number.
        p.p.typeface = android.graphics.Typeface.DEFAULT
        p.p.textSize = 32f
        val nx = 249f + p.p.measureText(String.format(Locale.US, "%d", d.list.size.coerceAtLeast(10))) + 24
        val shift = if (d.mode == 2) 50f else 0f
        for (i in 0 until ROWS) {
            val n = d.top + i
            val c = d.list.getOrNull(n) ?: break
            val y = ROW0 + i * ROW + ROW / 2
            val on = n == d.sel
            val pale = c.url in d.hidden
            if (on) p.box(229f, y - 33, 953f, y + 33, 12f, yellow, amber, across = true)
            val back = if (on) 0xFFF8C200.toInt() else navy
            if (d.mode == 2) {
                val t = c.url in d.ticked
                p.box(249f, y - 17, 283f, y + 17, 8f, if (t) lime else 0, edge = if (on) dark else white, ew = 3f)
                if (t) tick(p, 266f, y, 1.6f, dark)
            }
            val ink = (if (on) dark else if (d.mode == 1 && c.url in d.ticked) yellow else white).let { if (pale && !on) (it and 0xFFFFFF) or 0x73000000 else it }
            p.text((n + 1).toString(), 249f + shift, y, 32f, ink)
            // From the right: the quality, «$», and what was done to it.
            var x = 933f
            val q = Style2.quality(c)
            if (q.isNotEmpty()) x = key(p, q, x, y, 36f, dark, 24f, 64f) - 10
            x = key(p, "$", x, y, 36f, 0xFFE0442A.toInt(), 24f, 42f) - 10
            for ((k, col, has) in listOf(Triple("fav", if (on) dark else yellow, c.url in d.favs), Triple("lock", if (on) dark else white, c.url in d.locked), Triple("hide", if (on) dark else white, pale)))
                if (has) { sign(p, k, x - 16, y, 1.2f, col, back); x -= 40 }
            if (c.pin) x -= p.text("📌", x, y, 24f, white, align = 1) + 8
            p.text(c.name, nx + shift, y, 32f, ink, max = x - nx - shift - 14)
            // Carried: it goes up and down.
            if (d.mode == 1 && on) {
                p.box(961f, y - 33, 1005f, y + 33, 12f, dark, edge = yellow, ew = 2f)
                p.shape(floatArrayOf(983f, y - 25, 996f, y - 7, 970f, y - 7), yellow)
                p.shape(floatArrayOf(983f, y + 25, 996f, y + 7, 970f, y + 7), yellow)
            }
        }
        // Where the list stands.
        if (d.mode == 1) return
        p.box(991f, 183f, 1003f, 645f, 6f, 0xFF081230.toInt())
        val all = d.list.size
        val part = minOf(1f, ROWS.toFloat() / all.coerceAtLeast(1))
        val h = maxOf(40f, 458 * part)
        val y = 185f + (458 - h) * (if (all > ROWS) d.top.toFloat() / (all - ROWS) else 0f)
        p.box(993f, y, 1001f, y + h, 4f, white)
    }

    // The box round the picture; the picture itself is behind the screen (EditScreen.kt leaves its place open).
    private fun side(p: Pen, d: EditData) {
        p.box(1017f, 171f, 1405f, 655f, 22f, navy)
        p.box(hole.left - 1, hole.top - 1, hole.right + 1, hole.bottom + 1, 0f, 0, edge = white, ew = 3f)
        p.text(d.name, 1211f, 429f, 28f, white, true, 0, 350f)
        p.text(d.group, 1211f, 470f, 26f, white, false, 0, 350f)
        p.text(d.facts, 1211f, 509f, 24f, white, false, 0, 350f)
        for ((i, m) in listOf(Triple("S", d.s, 0xFFFF2D1F.toInt()), Triple("Q", d.q, 0xFF1FE32A.toInt())).withIndex()) {
            val y = 566f + i * 42
            p.text(m.first, 1041f, y, 27f, white)
            p.bar(1074f, y, 1306f, 17f, m.second, 0xFFE9E9F2.toInt(), m.third)
            p.text("${m.second}%", 1383f, y, 26f, white, align = 1)
        }
    }

    // What can be done to the channel, the chosen one on a light ground.
    private fun deeds(p: Pen, d: EditData, c: Channel?) {
        val from = first(d.act)
        val dim = d.mode == 1
        val ink = if (dim) 0x59FFFFFF else white
        val y = 717f
        p.shape(floatArrayOf(208f, y, 238f, y - 21, 238f, y + 21), if (dim || d.act == 0) 0x59FFFFFF else white)
        p.shape(floatArrayOf(1402f, y, 1372f, y - 21, 1372f, y + 21), if (dim || d.act == acts.size - 1) 0x59FFFFFF else white)
        for (i in 0 until ACTS) {
            val k = acts[from + i]
            val l = 250f + i * CELL
            val on = from + i == d.act && !dim
            if (on) p.box(l + 2, y - 39, l + CELL - 2, y + 39, 26f, yellow, amber)
            val w = word(k, c, d)
            // The sign and the word together in the middle of their place.
            val tw = p.text(w, -4000f, 0f, 28f, 0, max = 152f)
            val x = l + (CELL - tw - 50) / 2
            sign(p, k, x + 18, y, 1.55f, if (on) dark else ink, if (on) 0xFFFAC600.toInt() else 0xFF10225A.toInt())
            p.text(w, x + 50, y, 28f, if (on) dark else ink, max = 152f)
        }
    }

    // While several are ticked: the four keys, done to all of them (with their numbers on a remote without colours).
    private fun colours(p: Pen, d: EditData) {
        val y = 717f
        for ((i, k) in listOf(Triple("hide", red, "شاردنەوە"), Triple("fav", green, "دڵخواز"), Triple("move", yellow, "جوڵاندن"), Triple("lock", blue, "قوفڵ")).withIndex()) {
            val tw = p.text(k.third, -4000f, 0f, 28f, 0)
            val x = 205f + i * 300 + (300 - tw - 100) / 2
            p.box(x, y - 16, x + 32, y + 16, 16f, k.second, edge = 0xCCFFFFFF.toInt(), ew = 3f)
            if (!d.colors) p.text("2341"[i].toString(), x + 16, y, 22f, if (i == 2) dark else white, true, 0)
            sign(p, k.first, x + 66, y, 1.5f, white, 0xFF10225A.toInt())
            p.text(k.third, x + 100, y, 28f, white)
        }
    }

    // The remote's keys, spread under the window; a colour is a box, or its number on a remote without colours.
    private fun hints(p: Pen, d: EditData) {
        val l = when (d.mode) {
            1 -> listOf("▲▼" to "جوڵاندن", "OK" to "دانان", "BACK" to "پاشگەزبوونەوە")
            2 -> listOf("▲▼" to "کەناڵ", "OK" to "هەڵبژاردن و لابردن", "BACK" to "گەڕانەوە")
            else -> listOf("▲▼" to "کەناڵ", "◀▶" to "کردار", "OK" to "جێبەجێکردن") + (if (d.colors) listOf("0-9" to "ژمارەی کەناڵ") else emptyList()) +
                listOf("BACK" to "دەرچوون", (if (d.colors) "" else "4") to "تەواو")
        }
        fun box(t: String): Float { if (t.isEmpty()) return 34f; p.p.typeface = android.graphics.Typeface.DEFAULT_BOLD; p.p.textSize = 22f; return maxOf(34f, p.p.measureText(t) + 20) }
        val wide = l.map { (k, w) -> p.text(w, -4000f, 0f, 27f, 0) + 12 + box(k) }
        val gap = (1300 - wide.sum()) / l.size
        var x = 150f + gap / 2
        for ((i, h) in l.withIndex()) {
            p.text(h.second, x, 838f, 27f, white)
            val r = x + wide[i]
            if (h.first.isEmpty()) p.box(r - 34, 820f, r, 856f, 10f, yellow) else key(p, h.first, r, 838f, 36f, 0xFF2B2F78.toInt(), 22f, 34f)
            x = r + gap
        }
    }
}
