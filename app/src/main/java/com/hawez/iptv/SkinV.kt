package com.hawez.iptv

import android.graphics.Paint

// «مۆری شاهانە» (v1; sample "royal"): dark panels with a purple corner, edges lit from purple to blue and thin gold
// lines. The bar: the logo on purple, the number, the name and the clock, the programme now and next, the stream and
// the next prayer, S / Q and the tags; under it a strip with the four colour keys. The list: the app's name and the
// category on top, nine channels, the chosen one bright purple, and the same strip. The bar and the list are never
// up together. Drawn in units of a screen 960 wide.
class SkinViolet : SkinLook() {
    private val white = 0xFFFFFFFF.toInt()
    private val gold = 0xFFFFD21F.toInt()
    private val pale = 0xFFFFE48A.toInt()
    private val soft = 0xD1FFFFFF.toInt()
    private val lilac = 0xFFB14BFF.toInt()
    private val blue = 0xFF2FB4FF.toInt()
    private val night = 0xFF17122E.toInt()
    private val coal = 0xFF070611.toInt()
    private val violet = 0xFF8F2BFF.toInt()
    private val deep = 0xFF2A0A6B.toInt()

    // A dark panel with a glow round it and an edge that goes from purple to blue.
    private fun panel(p: Pen, l: Float, t: Float, r: Float, b: Float, rad: Float) {
        for (i in 3 downTo 1) p.box(l - i * 2, t - i * 2, r + i * 2, b + i * 2, rad + i * 2, 0x188C50FF)
        p.box(l, t, r, b, rad, lilac, blue, true)
        p.box(l + 2, t + 2, r - 2, b - 2, rad - 2, night)
        p.box(l + 2, t + (b - t) / 2, r - 2, b - 2, rad - 2, night, coal)
    }

    // The purple corner of a panel, cut aslant from x (top) to x2 (foot).
    private fun corner(p: Pen, l: Float, t: Float, b: Float, x: Float, x2: Float) =
        p.shape(floatArrayOf(l + 6, t, x, t, x2, b, l + 6, b, l, b - 6, l, t + 6), violet, deep)

    // The strip of the keys along the foot of the screen, a purple corner at each end.
    private fun strip(p: Pen) {
        p.box(-60f, 500f, 1020f, 600f, 0f, night, 0xFF050409.toInt())
        for (i in 3 downTo 1) p.line(-60f, 500f - i, 1020f, 500f - i, 0x228C50FF, 2f)
        p.line(-60f, 500f, 1020f, 500f, 0xFF8A4BFF.toInt(), 2f)
        p.shape(floatArrayOf(-60f, 501f, 38f, 501f, 6f, 556f, -60f, 556f), violet, deep)
        p.shape(floatArrayOf(1020f, 501f, 922f, 501f, 954f, 556f, 1020f, 556f), violet, deep)
        for (x in listOf(48f, 56f)) { p.line(x, 501f, x - 32, 556f, lilac, 2.5f); p.line(960f - x, 501f, 992f - x, 556f, lilac, 2.5f) }
        for ((i, k) in p.words().withIndex()) {
            val x = 850f - i * 205
            p.p.style = Paint.Style.FILL
            p.p.color = (k.first and 0xFFFFFF) or 0x40000000
            p.c.drawCircle(x, 521f, 13f, p.p)
            p.p.color = k.first
            p.c.drawCircle(x, 521f, 10f, p.p)
            p.p.color = 0x8CFFFFFF.toInt()
            p.c.drawCircle(x - 3, 517.5f, 3.4f, p.p)
            p.text(k.second, x - 20, 521f, 18f, white, align = 1, max = 140f)
        }
    }

    private fun meter(p: Pen, name: String, y: Float, part: Int, c1: Int, c2: Int) {
        p.text("$name:", 776f, y, 17f, white, true)
        p.box(800f, y - 5, 890f, y + 5, 5f, 0x24FFFFFF)
        if (part > 8) p.box(800f, y - 5, 800f + 90f * part.coerceAtMost(100) / 100f, y + 5, 5f, c1, c2, true)
        p.text("$part%", 936f, y, 16f, white, true, 1)
    }

    private fun tag(p: Pen, x: Float, y: Float, t: String, has: Boolean): Float {
        if (t.isEmpty()) return x
        p.p.typeface = android.graphics.Typeface.DEFAULT_BOLD
        p.p.textSize = 11f
        val w = p.p.measureText(t) + 11
        p.box(x, y - 9, x + w, y + 9, 5f, 0, edge = if (has) 0xB3FFFFFF.toInt() else 0x47FFFFFF, ew = 1.3f)
        p.text(t, x + w / 2, y, 11f, if (has) white else 0x59FFFFFF, true, 0)
        return x + w + 5
    }

    override fun bar(p: Pen, d: SkinData) = p.at960 {
        val c = d.ch
        val (on, next) = d.epg(c)
        panel(p, 10f, 396f, 950f, 490f, 14f)
        corner(p, 12f, 398f, 488f, 192f, 164f)
        p.line(200f, 398f, 172f, 488f, gold, 2.4f)
        p.logo(c, 92f, 443f, 120f, 66f, 0f, 0)
        val nw = p.text(String.format(java.util.Locale.US, "%03d", d.num), 212f, 414f, 23f, gold, true)
        p.text(c?.name ?: "", 212f + nw + 12, 414f, 23f, white, true, max = 290f - nw)
        p.text(d.clock, 584f, 414f, 20f, white, true, 1)
        if (on != null) p.text(d.span(on, p.twelve), 212f, 438f, 15f, white)
        p.text(on?.title ?: "No EPG Information", if (on == null) 212f else 320f, 438f, 17f, white, max = 260f)
        p.box(212f, 452f, 500f, 459f, 3.5f, 0x2BFFFFFF)
        val part = d.done(on)
        if (part > 2) p.box(212f, 452f, 212f + 288f * part / 100f, 459f, 3.5f, 0xFF6A20E6.toInt(), 0xFFD08BFF.toInt(), true)
        if (on != null) p.text("+" + ((on.stop - d.now) / 60_000).coerceAtLeast(0) + " min", 510f, 455.5f, 13f, white)
        if (next != null) {
            p.text(d.span(next, p.twelve), 212f, 474f, 15f, soft)
            p.text(next.title, 320f, 474f, 16f, soft, max = 260f)
        }
        p.line(600f, 398f, 614f, 443f, gold, 1.8f)
        p.line(614f, 443f, 600f, 488f, gold, 1.8f)
        p.text(listOf(streamKind(c?.url ?: ""), d.coding).filter { it.isNotEmpty() }.joinToString(" · "), 628f, 412f, 14f, white, true, max = 128f)
        p.text(listOf(d.size, d.fps).filter { it.isNotEmpty() }.joinToString(" · "), 628f, 432f, 14f, white, max = 128f)
        p.text(d.rate, 628f, 452f, 14f, white, max = 128f)
        p.text(d.pray, 628f, 473f, 14f, pale, max = 130f)
        p.line(764f, 410f, 764f, 476f, gold, 1.8f)
        meter(p, "S", 413f, d.s, 0xFF0F9D3A.toInt(), 0xFF4FF07A.toInt())
        meter(p, "Q", 436f, d.q, 0xFF1267E8.toInt(), 0xFF54C0FF.toInt())
        var x = 776f
        if (d.label.isNotEmpty()) {
            p.box(x, 457f, x + 34, 475f, 5f, 0xFFFFE14D.toInt(), 0xFFF2AE00.toInt())
            p.text(d.label, x + 17, 466f, 12f, 0xFF221500.toInt(), true, 0)
            x += 39
        }
        x = tag(p, x, 466f, d.shape, true)
        x = tag(p, x, 466f, "EPG", on != null)
        tag(p, x, 466f, "SUB", d.sub)
        strip(p)
    }

    override fun list(p: Pen, d: SkinData) = p.at960 {
        p.box(14f, 50f, 420f, 490f, 14f, 0xF2100B24.toInt(), 0xF2070611.toInt(), edge = 0xFF7A4BFF.toInt(), ew = 1.4f)
        panel(p, 8f, 6f, 426f, 56f, 10f)
        corner(p, 10f, 8f, 54f, 250f, 220f)
        p.line(258f, 8f, 228f, 54f, lilac, 2.4f)
        p.line(268f, 8f, 238f, 54f, blue, 2.4f)
        // The app's H, its name and the brand.
        p.box(26f, 17f, 33f, 45f, 2.5f, white)
        p.box(46f, 17f, 53f, 45f, 2.5f, white)
        p.shape(floatArrayOf(36f, 25.5f, 44f, 31f, 36f, 36.5f), gold)
        val hw = p.text("HAWEZ ", 64f, 24f, 21f, white, true)
        val end = 64f + hw + p.text("HD", 64f + hw, 24f, 21f, gold, true)
        p.text("هاوێز سەنگاوی", end, 43f, 12f, pale, align = 1)
        p.text("«", 266f, 31f, 24f, gold, true)
        p.text("»", 416f, 31f, 24f, gold, true, 1)
        p.text(d.group, 341f, 23f, 17f, white, align = 0, max = 116f)
        p.text("${d.sel + 1} / ${d.list.size}", 341f, 43f, 14f, 0xE6FFFFFF.toInt(), align = 0)
        val start = d.sel - d.sel % rows
        for (i in 0 until rows) {
            val k = start + i
            val c = d.list.getOrNull(k) ?: break
            val y = 61f + i * 47
            val cy = y + 23
            val foc = k == d.sel
            if (foc) {
                p.box(18f, y - 2, 408f, y + 48, 10f, 0x50A050FF)
                p.box(20f, y, 406f, y + 46, 8f, 0xFF4A11AD.toInt(), 0xFF8F33FF.toInt(), true, 0xFFD3A8FF.toInt(), 1.6f)
                p.gloss(20f, y, 406f, y + 46, 8f, 40)
            } else if (k + 1 != d.sel) p.line(20f, y + 46, 406f, y + 46, 0x26A082FF, 1f)
            p.text(String.format(java.util.Locale.US, "%03d", k + 1), 34f, cy, 18f, if (foc) gold else 0xFFCFC8E8.toInt(), foc)
            p.logo(c, 107f, cy, 60f, 36f, 0f, 0)
            p.text((if (c.url in d.favs) "★ " else "") + c.name, 146f, cy, 18f, white, foc, max = 205f)
            val t = Style2.quality(c)
            if (t.isNotEmpty()) {
                p.box(362f, cy - 9, 396f, cy + 9, 5f, white, 0xFFD9CCFF.toInt())
                p.text(t, 379f, cy, 11.5f, 0xFF3A158F.toInt(), true, 0)
            }
        }
        p.box(411f, 66f, 416f, 480f, 2.5f, 0x1FFFFFFF)
        val part = minOf(1f, rows.toFloat() / d.list.size.coerceAtLeast(1))
        val top = 66f + 414f * (1 - part) * (if (d.list.size > rows) start.toFloat() / (d.list.size - 1) else 0f)
        p.box(411f, top, 416f, top + 414f * part, 2.5f, 0xFFC06BFF.toInt(), 0xFF3D8BFF.toInt())
        strip(p)
    }
}
