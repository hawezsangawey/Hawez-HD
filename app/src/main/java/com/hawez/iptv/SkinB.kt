package com.hawez.iptv

import android.graphics.Paint
import android.graphics.Path

// «شینی ڕیسیڤەر» (b1; sample "receiver-blue"): a blue satellite receiver. The bar: the number, the logo, the name and
// the clock on a strip with a wave of light; under it the programme now and next, S / Q and six tags, yellow for what
// the channel has and blue for what it has not; then the stream and the colour keys. The list: nine channels in a
// blue window, the chosen one yellow, S / Q, the clock and the next prayer at its foot. The bar and the list are
// never up together. Drawn in units of a screen 960 wide.
class SkinBlue : SkinLook() {
    private val white = 0xFFFFFFFF.toInt()
    private val soft = 0xE0FFFFFF.toInt()
    private val cyan = 0xFF22E0D8.toInt()
    private val orange = 0xFFFF5A1F.toInt()
    private val sky = 0xFF4FC3FF.toInt()
    private val yellow = 0xFFFFD23C.toInt()
    private val gold = 0xFFF4B400.toInt()
    private val track = 0xFF1D55D6.toInt()
    private val dark = 0xFF1C1C1C.toInt()

    // The strip: blue, with a line that runs on its top edge, falls at x and runs on along its foot.
    private fun wave(p: Pen, l: Float, t: Float, r: Float, b: Float, x: Float) {
        p.box(l, t, r, b, 0f, 0xFF1B62F2.toInt(), 0xFF0B3FC0.toInt())
        val g = Path()
        g.moveTo(l, t + 1.5f)
        g.lineTo(x, t + 1.5f)
        g.cubicTo(x + 38, t + 1.5f, x + 38, b - 1.5f, x + 78, b - 1.5f)
        g.lineTo(r, b - 1.5f)
        p.p.style = Paint.Style.STROKE
        p.p.strokeWidth = 3f
        p.p.color = sky
        p.c.drawPath(g, p.p)
        p.p.style = Paint.Style.FILL
    }

    private fun meter(p: Pen, name: String, x: Float, y: Float, w: Float, h: Float, part: Int, col: Int, size: Float) {
        p.text(name, x, y, size, white, true)
        val x0 = x + size * 1.4f
        p.box(x0, y - h / 2, x0 + w, y + h / 2, 0f, track)
        if (part > 0) p.box(x0, y - h / 2, x0 + w * part.coerceAtMost(100) / 100f, y + h / 2, 0f, col)
        p.text("$part%", x0 + w + size * 2.9f, y, size, white, align = 1)
    }

    private fun tag(p: Pen, i: Int, has: Boolean, word: String) {
        val x = 799f + (i % 3) * 49
        val y = 427f + (i / 3) * 32
        if (has) p.box(x, y, x + 43, y + 27, 0f, yellow, gold, edge = 0xFFB98500.toInt(), ew = 1f)
        else p.box(x, y, x + 43, y + 27, 0f, 0xFF5B93FF.toInt(), 0xFF2F62E0.toInt(), edge = 0xFF1C47B8.toInt(), ew = 1f)
        p.text(word, x + 21.5f, y + 13.5f, 13f, if (has) dark else white, true, 0, 41f)
    }

    // A padlock and the waves of a Wi-Fi, on the tag at place i.
    private fun lock(p: Pen, i: Int, col: Int) {
        val x = 799f + (i % 3) * 49 + 21.5f
        val y = 427f + (i / 3) * 32 + 13.5f
        p.box(x - 4.5f, y - 9, x + 4.5f, y + 4, 4.5f, 0, edge = col, ew = 2f)
        p.box(x - 7, y - 1, x + 7, y + 9, 1.6f, col)
    }

    private fun wifi(p: Pen, i: Int, col: Int) {
        val x = 799f + (i % 3) * 49 + 21.5f
        val y = 427f + (i / 3) * 32 + 20f
        p.p.style = Paint.Style.STROKE
        p.p.strokeWidth = 2.4f
        p.p.color = col
        for (r in listOf(8f, 14f)) p.c.drawArc(android.graphics.RectF(x - r, y - r, x + r, y + r), -140f, 100f, false, p.p)
        p.p.style = Paint.Style.FILL
        p.c.drawCircle(x, y - 1, 1.8f, p.p)
    }

    // The colour keys, side by side round the middle of l and r.
    private fun keys(p: Pen, l: Float, r: Float, y: Float, size: Float) {
        val step = (r - l) / 4
        for ((i, k) in p.words().withIndex()) {
            val end = r - i * step
            p.box(end - 24, y - 5, end, y + 5, 0f, k.first)
            p.text(k.second, end - 31, y, size, white, align = 1, max = step - 36)
        }
    }

    override fun bar(p: Pen, d: SkinData) = p.at960 {
        val c = d.ch
        val (on, next) = d.epg(c)
        p.box(-60f, 368f, 1020f, 600f, 0f, 0xFF041A5E.toInt())
        p.box(-60f, 414f, 1020f, 498f, 0f, 0xFF06297F.toInt(), 0xFF041A5E.toInt())
        wave(p, -60f, 368f, 1020f, 414f, 476f)
        val nw = p.text(String.format(java.util.Locale.US, "%04d", d.num), 14f, 391f, 26f, white)
        p.logo(c, 14f + nw + 42, 391f, 56f, 36f, 0f, 0)
        p.text(c?.name ?: "", 14f + nw + 80, 391f, 26f, white, max = 380f)
        p.text("هاوێز سەنگاوی", 850f, 391f, 16f, soft, align = 1)
        p.text(d.clock, 946f, 391f, 28f, white, align = 1)
        // The programme now, how far it has gone, and the next.
        if (on != null) p.text(d.span(on, p.twelve), 14f, 434f, 17f, white)
        p.text(on?.title ?: "No EPG Information", if (on == null) 14f else 142f, 434f, 18f, white, max = 330f)
        p.box(14f, 452f, 476f, 457f, 0f, track)
        val part = d.done(on)
        if (part > 0) p.box(14f, 452f, 14f + 462f * part / 100f, 457f, 0f, cyan)
        if (next != null) {
            p.text(d.span(next, p.twelve), 14f, 477f, 17f, soft)
            p.text(next.title, 142f, 477f, 18f, soft, max = 330f)
        }
        meter(p, "S", 512f, 440f, 186f, 11f, d.s, cyan, 17f)
        meter(p, "Q", 512f, 472f, 186f, 11f, d.q, orange, 17f)
        tag(p, 0, d.audio.isNotEmpty(), d.audio.ifEmpty { "AUD" }.substringBefore(' '))
        tag(p, 1, d.label.isNotEmpty(), d.label.ifEmpty { "HD" })
        tag(p, 2, d.sub, "SUB")
        tag(p, 3, on != null, "EPG")
        val locked = !c?.drm.isNullOrEmpty()
        tag(p, 4, locked, "")
        lock(p, 4, if (locked) dark else white)
        // The network: the waves of a Wi-Fi, or LAN for a cable.
        tag(p, 5, d.net > 0, if (d.net == 2) "LAN" else "")
        if (d.net != 2) wifi(p, 5, if (d.net > 0) dark else white)
        p.box(-60f, 498f, 1020f, 600f, 0f, 0xFF1450DC.toInt(), 0xFF0C3CB8.toInt())
        p.text(listOf(streamKind(c?.url ?: ""), d.size, d.coding, d.fps, d.rate).filter { it.isNotEmpty() }.joinToString("  ·  "), 14f, 519f, 15f, white, max = 430f)
        keys(p, 470f, 946f, 519f, 15f)
    }

    override fun list(p: Pen, d: SkinData) = p.at960 {
        p.box(14f, 10f, 450f, 530f, 0f, 0xF2041A5E.toInt(), edge = 0xFF2F6BF5.toInt(), ew = 1.5f)
        wave(p, 15f, 11f, 449f, 55f, 165f)
        p.text("◀", 28f, 33f, 17f, white)
        p.text(d.group, 56f, 33f, 21f, white, max = 200f)
        p.text("${d.sel + 1} / ${d.list.size}", 408f, 33f, 15f, white, align = 1)
        p.text("▶", 436f, 33f, 17f, white, align = 1)
        val start = d.sel - d.sel % rows
        for (i in 0 until rows) {
            val k = start + i
            val c = d.list.getOrNull(k) ?: break
            val y = 56f + i * 41
            val foc = k == d.sel
            if (foc) p.box(15f, y, 441f, y + 41, 0f, yellow, gold) else if (i % 2 == 0) p.box(15f, y, 441f, y + 41, 0f, 0x0DFFFFFF)
            val ink = if (foc) 0xFF13204A.toInt() else white
            p.text(String.format(java.util.Locale.US, "%04d", k + 1), 28f, y + 20.5f, 18f, ink)
            p.logo(c, 106f, y + 20.5f, 52f, 34f, 0f, 0)
            p.text(c.name, 142f, y + 20.5f, 18f, ink, foc, max = 220f)
            if (c.url in d.favs) p.text("★", 388f, y + 20.5f, 14f, if (foc) ink else yellow, align = 1)
            p.text(Style2.quality(c), 430f, y + 20.5f, 12f, ink, true, 1)
        }
        // Where the list stands.
        p.box(443f, 58f, 448f, 423f, 0f, 0xFF0D3AA8.toInt())
        val part = minOf(1f, rows.toFloat() / d.list.size.coerceAtLeast(1))
        val top = 58f + 365f * (1 - part) * (if (d.list.size > rows) start.toFloat() / (d.list.size - 1) else 0f)
        p.box(443f, top, 448f, top + 365f * part, 0f, cyan)
        p.box(15f, 426f, 449f, 490f, 0f, 0xFF06297F.toInt(), 0xFF041A5E.toInt())
        p.line(15f, 426f, 449f, 426f, sky, 2f)
        meter(p, "S", 28f, 446f, 170f, 9f, d.s, cyan, 15f)
        meter(p, "Q", 28f, 470f, 170f, 9f, d.q, orange, 15f)
        p.text(d.clock, 436f, 445f, 21f, white, align = 1)
        p.text(d.pray, 436f, 471f, 14f, yellow, align = 1)
        p.box(15f, 490f, 449f, 529f, 0f, 0xFF1450DC.toInt(), 0xFF0C3CB8.toInt())
        keys(p, 22f, 440f, 509f, 14f)
    }
}
