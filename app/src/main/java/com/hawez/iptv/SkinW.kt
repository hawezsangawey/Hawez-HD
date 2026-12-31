package com.hawez.iptv

import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import java.util.Calendar

// «ڕۆلێکس» (w1; sample "watch"): a capsule of purple glass with a round gold watch at its left, whose hands go with the
// time, and the channel's logo in a round at its right; between them the number and the name, the programme with what
// is left of it and the next, the stream, the next prayer, the tags and the colour keys. The list: nine channels on
// the same glass, the chosen one in a bright capsule. The bar and the list are never up together. The watch carries
// only the app's own H and name. Drawn in units of a screen 960 wide.
class SkinWatch : SkinLook() {
    private val white = 0xFFFFFFFF.toInt()
    private val soft = 0xD9FFFFFF.toInt()
    private val amber = 0xFFFFCF8A.toInt()
    private val edge = 0xBFD6C8FF.toInt()

    override val ticks = true

    private fun glass(p: Pen, l: Float, t: Float, r: Float, b: Float, rad: Float) {
        p.box(l, t, r, b, rad, 0xE63E2878.toInt(), 0xED181242.toInt(), edge = edge, ew = 1.6f)
        p.box(l + 3, t + 3, r - 3, b - 3, rad - 3, 0, edge = 0x33966EFF, ew = 3f)
    }

    // Gold across a shape from l to r: dark at its sides, light in its middle.
    private fun gold(p: Pen, l: Float, r: Float, light: Boolean = false) {
        p.p.shader = LinearGradient(l, 0f, (l + r) / 2, 0f, if (light) 0xFFFFF3C4.toInt() else 0xFFA87A22.toInt(), 0xFFFFF0BD.toInt(), Shader.TileMode.MIRROR)
        p.p.color = white
    }

    private fun shape(p: Pen, vararg xy: Float) {
        val g = Path()
        g.moveTo(xy[0], xy[1])
        for (i in 2 until xy.size step 2) g.lineTo(xy[i], xy[i + 1])
        g.close()
        p.c.drawPath(g, p.p)
        p.p.shader = null
    }

    // The watch, round 0, 0 with a radius of 100: a fluted ring, the dial, its marks, the day of the month, the hands.
    private fun watch(p: Pen, now: Long) {
        val c = p.c
        val q = p.p
        val t = Calendar.getInstance().also { it.timeInMillis = now }
        val h = t.get(Calendar.HOUR)
        val m = t.get(Calendar.MINUTE)
        val s = t.get(Calendar.SECOND)
        q.style = Paint.Style.FILL
        q.color = 0xFFC79B3E.toInt()
        c.drawCircle(0f, 0f, 98f, q)
        q.strokeWidth = 2.6f
        for (i in 0 until 120) {
            c.save()
            c.rotate(i * 3f)
            p.line(0f, -97f, 0f, -83f, if (i % 2 == 1) 0xFFFFF3C4.toInt() else 0xFF9A7424.toInt(), 2.6f)
            c.restore()
        }
        q.style = Paint.Style.STROKE
        q.strokeWidth = 2f
        q.color = 0xFFF7DD94.toInt()
        c.drawCircle(0f, 0f, 97.5f, q)
        q.style = Paint.Style.FILL
        q.shader = RadialGradient(0f, -20f, 125f, intArrayOf(0xFF5A3FB8.toInt(), 0xFF2B1C70.toInt(), 0xFF120B38.toInt()), floatArrayOf(0f, .6f, 1f), Shader.TileMode.CLAMP)
        q.color = white
        c.drawCircle(0f, 0f, 83f, q)
        q.shader = null
        q.style = Paint.Style.STROKE
        q.strokeWidth = 2f
        q.color = 0xFF6F5317.toInt()
        c.drawCircle(0f, 0f, 83f, q)
        q.style = Paint.Style.FILL
        for (i in 0 until 60) {
            c.save()
            c.rotate(i * 6f)
            p.line(0f, -79f, 0f, -75f, 0xFFE9E2FF.toInt(), if (i % 5 == 0) 1.6f else .8f)
            if (i % 5 == 0 && i != 15) {
                val long = if (i == 30 || i == 45) 19f else if (i == 0) 17f else 15f
                for (x in if (i == 0) listOf(-4.5f, 4.5f) else listOf(0f)) {
                    gold(p, x - 3, x + 3)
                    shape(p, x - 3, -71f, x + 3, -71f, x + 3, -71f + long, x - 3, -71f + long)
                }
            }
            c.restore()
        }
        p.box(47f, -10f, 72f, 10f, 2.5f, 0xFFFDFBF3.toInt(), edge = 0xFFD9B659.toInt(), ew = 1.6f)
        p.text(t.get(Calendar.DAY_OF_MONTH).toString(), 59.5f, 0f, 15f, 0xFF191433.toInt(), true, 0)
        // The app's H and name.
        p.box(-9.6f, -45f, -4.4f, -27.5f, 1.6f, white)
        p.box(4.4f, -45f, 9.6f, -27.5f, 1.6f, white)
        q.color = 0xFFFFD400.toInt()
        shape(p, -2.4f, -39.8f, 3f, -36.3f, -2.4f, -32.8f)
        p.text("HAWEZ HD", 0f, 38f, 8.5f, 0xFFE8DFFF.toInt(), true, 0)
        // The hands: a soft shade under each, then the gold.
        for ((turn, long) in listOf((h + m / 60f) * 30f to 48f, (m + s / 60f) * 6f to 71f)) {
            val w = if (long < 60) 4.6f else 3.4f
            c.save()
            c.translate(1.2f, 2f)
            c.rotate(turn)
            q.color = 0x70000000
            shape(p, -w + .6f, 9f, -w, -long + 10, 0f, -long, w, -long + 10, w - .6f, 9f)
            c.restore()
            c.save()
            c.rotate(turn)
            gold(p, -w, w)
            shape(p, -w + .6f, 9f, -w, -long + 10, 0f, -long, w, -long + 10, w - .6f, 9f)
            p.box(-.9f, -long + 12, .9f, -4f, 0f, 0xFFFFFBE6.toInt())
            c.restore()
        }
        c.save()
        c.rotate(s * 6f)
        p.line(0f, 24f, 0f, -75f, 0xFFFFB35C.toInt(), 1.7f)
        q.color = 0xFFFFB35C.toInt()
        c.drawCircle(0f, -52f, 4f, q)
        c.restore()
        q.color = 0xFFE0B95A.toInt()
        c.drawCircle(0f, 0f, 5.5f, q)
    }

    private fun pill(p: Pen, x: Float, y: Float, t: String, has: Boolean): Float {
        if (t.isEmpty()) return x
        p.p.typeface = android.graphics.Typeface.DEFAULT_BOLD
        p.p.textSize = 13.5f
        val w = p.p.measureText(t) + 17
        val col = if (has) white else 0x8CFFFFFF.toInt()
        p.box(x, y - 10, x + w, y + 10, 10f, if (has) 0xFF6A45D8.toInt() else 0x26000000, edge = if (has) white else 0x66FFFFFF, ew = 1.3f)
        p.text(t, x + w / 2, y, 13.5f, col, true, 0)
        return x + w + 6
    }

    // The colour keys from the right end.
    private fun keys(p: Pen, right: Float, y: Float, size: Float, gap: Float) {
        var x = right
        for ((col, word) in p.words()) {
            p.box(x - 18, y - 3.5f, x, y + 3.5f, 3.5f, col)
            x -= 25
            x -= p.text(word, x, y, size, white, align = 1) + gap
        }
    }

    override fun bar(p: Pen, d: SkinData) = p.at960 {
        val ch = d.ch
        val (on, next) = d.epg(ch)
        glass(p, 88f, 388f, 946f, 520f, 66f)
        p.p.color = 0x55A06EFF
        p.c.drawCircle(90f, 454f, 80f, p.p)
        p.c.save()
        p.c.translate(90f, 454f)
        p.c.scale(.75f, .75f)
        watch(p, d.now)
        p.c.restore()
        p.p.color = 0xFF120B38.toInt()
        p.c.drawCircle(880f, 454f, 56f, p.p)
        p.logo(ch, 880f, 454f, 86f, 60f, 0f, 0)
        val x0 = 188f
        val x1 = 812f
        p.p.typeface = android.graphics.Typeface.DEFAULT_BOLD
        p.p.textSize = 15f
        val nw = p.p.measureText(d.num.toString()) + 18
        p.box(x0, 396f, x0 + nw, 418f, 7f, 0xFFFFA63D.toInt())
        p.text(d.num.toString(), x0 + nw / 2, 407f, 15f, 0xFF1A1033.toInt(), true, 0)
        p.text(ch?.name ?: "", x0 + nw + 10, 407f, 20f, white, true, max = 400f)
        p.text("هاوێز سەنگاوی", x1, 407f, 15f, soft, align = 1)
        // The programme on the right; what is left of it and the next on the left.
        p.text(on?.title ?: "No EPG Information", x1, 434f, 20f, white, align = 1, max = 330f)
        val left = if (on == null) "" else kurdishDigits(((on.stop - d.now) / 60_000).coerceAtLeast(0).toString()) + " خولەک ماوە"
        p.text(listOf(left, if (next == null) "" else "دواتر: " + next.title).filter { it.isNotEmpty() }.joinToString(" · "), x0, 434f, 14f, soft, max = 280f)
        val a = if (on == null) "" else d.hm(on.start, p.twelve)
        val b = if (on == null) "" else d.hm(on.stop, p.twelve)
        p.text(a, x0, 456f, 13f, white, true)
        p.text(b, x1, 456f, 13f, white, true, 1)
        val l = if (on == null) x0 else x0 + 44
        val r = if (on == null) x1 else x1 - 44
        p.box(l, 453f, r, 459f, 3f, 0x38FFFFFF)
        val end = l + (r - l) * d.done(on) / 100f
        if (end > l + 6) p.box(l, 453f, end, 459f, 3f, 0xFF7A4DFF.toInt(), 0xFFFFB35C.toInt(), across = true)
        var x = x0
        for ((word, part) in listOf("هێما" to d.s, "کوالێتی" to d.q)) {
            x += p.text(word, x, 477f, 14f, white) + 6
            x += p.text("$part%", x, 477f, 13.5f, white, true) + 16
        }
        p.text(listOf(streamKind(ch?.url ?: ""), d.coding, d.fps, d.rate).filter { it.isNotEmpty() }.joinToString("  "), x, 477f, 13.5f, white, max = 660f - x)
        p.text(d.pray, x1, 477f, 14f, amber, align = 1)
        x = x0
        if (d.label.isNotEmpty()) { p.quality(d.label, x0 + 41f, 501f, 21f); x += 47 }
        x = pill(p, x, 501f, d.shape, true)
        x = pill(p, x, 501f, "EPG", on != null)
        x = pill(p, x, 501f, "SUB", d.sub)
        pill(p, x, 501f, d.audio.substringBefore(' '), true)
        keys(p, x1, 501f, 13f, 12f)
    }

    override fun list(p: Pen, d: SkinData) = p.at960 {
        glass(p, 14f, 10f, 376f, 530f, 26f)
        p.text("◀", 34f, 35f, 13f, soft)
        val gw = p.text(d.group, 60f, 35f, 21f, white, max = 200f)
        p.text("▶", 72f + gw, 35f, 13f, soft)
        p.text("${d.sel + 1} / ${d.list.size}", 356f, 35f, 14f, soft, true, 1)
        val start = d.sel - d.sel % rows
        for (i in 0 until rows) {
            val k = start + i
            val c = d.list.getOrNull(k) ?: break
            val y = 58f + i * 47
            val cy = y + 22
            val foc = k == d.sel
            if (foc) {
                p.box(20f, y - 3, 368f, y + 47, 25f, 0x509664FF)
                p.box(23f, y, 365f, y + 44, 22f, 0xFF7547E0.toInt(), 0xFF9A6BFF.toInt(), true, 0xBFFFFFFF.toInt(), 1.4f)
            }
            p.text((k + 1).toString(), 38f, cy, 14f, if (foc) white else 0xCCFFFFFF.toInt(), true)
            p.logo(c, 92f, cy, 50f, 34f, 0f, 0)
            p.text((if (c.url in d.favs) "★ " else "") + c.name, 124f, cy, 16f, white, true, max = 184f)
            p.quality(Style2.quality(c), 354f, cy, 20f)
        }
        p.box(369f, 60f, 372f, 478f, 1.5f, 0x29FFFFFF)
        val part = minOf(1f, rows.toFloat() / d.list.size.coerceAtLeast(1))
        val top = 60f + 418f * (1 - part) * (if (d.list.size > rows) start.toFloat() / (d.list.size - 1) else 0f)
        p.box(369f, top, 372f, top + 418f * part, 1.5f, 0xFFA26BFF.toInt(), 0xFFFFB35C.toInt())
        keys(p, 354f, 504f, 13f, 10f)
    }
}
