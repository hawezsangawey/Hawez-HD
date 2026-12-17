package com.hawez.iptv

// R1 (purple and gold: a panel with a round gold number, sample "R1 Royal") and R2 (emerald and lime: a slanted
// tab for the name and a lime block for the number, sample "R2 Emerald"), with their lists of nine channels.
class SkinR(private val green: Boolean) : SkinLook() {
    private val accent = if (green) 0xFFAAE628.toInt() else 0xFFFFD65A.toInt()
    private val sub = if (green) 0xFFAAD7C8.toInt() else 0xFFC8B9EB.toInt()
    private val track = if (green) 0xFF14503E.toInt() else 0xFF502D73.toInt()
    private val ink = if (green) 0xFF082814.toInt() else 0xFF280A46.toInt()
    private val white = 0xFFFFFFFF.toInt()

    override fun bar(p: Pen, d: SkinData) = if (green) emerald(p, d) else royal(p, d)

    private fun royal(p: Pen, d: SkinData) {
        val (on, next) = d.epg(d.ch)
        p.box(40f, 640f, 1560f, 858f, 28f, 0xF046166E.toInt(), 0xFA120428.toInt(), edge = 0xFFD4AF37.toInt(), ew = 2.5f)
        p.gloss(40f, 640f, 1560f, 858f, 28f, 50)
        p.box(40f, 640f, 330f, 858f, 28f, 0xFF6E28A0.toInt(), 0xFF320E5A.toInt())
        p.c.drawCircle(130f, 728f, 60f, p.p.also { it.color = 0xFFD4AF37.toInt() })
        p.c.drawCircle(130f, 728f, 54f, p.p.also { it.color = 0xFF280A46.toInt() })
        p.text(d.num.toString(), 130f, 728f, if (d.num > 999) 34f else 44f, accent, true, 0)
        p.logo(d.ch, 260f, 728f, 110f, 76f, 12f)
        p.text(listOf(d.label, "LIVE").filter { it.isNotEmpty() }.joinToString(" · "), 185f, 818f, 18f, accent, true, 0)
        val nw = p.text(d.ch?.name ?: "", 365f, 688f, 44f, white, true, max = 620f)
        p.chips(minOf(365f + nw + 24f, 1000f), 690f, d.facts(), 0xFFD4AF37.toInt(), ink)
        p.text("ئێستا", 365f, 740f, 22f, accent)
        p.text(on?.title ?: "No Information", 430f, 740f, 26f, white, max = 470f)
        p.text(d.span(on, p.twelve), 1060f, 740f, 22f, 0xFFE1D2FF.toInt(), align = 1)
        p.bar(365f, 772f, 1060f, 8f, d.done(on), track, accent)
        p.text("دواتر", 365f, 808f, 20f, sub)
        if (next != null) p.text(next.title + "   " + d.hm(next.start, p.twelve), 430f, 808f, 22f, sub, max = 620f)
        p.text(d.clock, 1530f, 690f, 46f, white, true, 1)
        p.text(d.date, 1530f, 730f, 20f, 0xFFE1D2FF.toInt(), align = 1)
        meters(p, d, 1120f, 1148f, 772f, 30f, 0xFFBE78FF.toInt())
        p.keys(1060f, 880f, 18f)
    }

    private fun emerald(p: Pen, d: SkinData) {
        val (on, next) = d.epg(d.ch)
        p.box(-60f, 700f, 1660f, 860f, 0f, 0xEB06463A.toInt(), 0xF5021C18.toInt())
        p.shape(floatArrayOf(-60f, 640f, 520f, 640f, 480f, 700f, -60f, 700f), 0xFF16AA78.toInt(), 0xFF086E50.toInt())
        p.shape(floatArrayOf(-60f, 700f, 300f, 700f, 250f, 860f, -60f, 860f), 0xFFAAE628.toInt(), 0xFF6EAA0A.toInt())
        p.line(-60f, 700f, 1660f, 700f, accent, 3f)
        p.text(d.ch?.name ?: "", 60f, 670f, 36f, white, true, max = 400f)
        p.text(String.format(java.util.Locale.US, "%04d", d.num), 40f, 758f, 56f, ink, true)
        p.logo(d.ch, 120f, 820f, 160f, 50f, 8f)
        p.text(on?.title ?: "No Information", 330f, 738f, 30f, white, true, max = 500f)
        p.text(d.span(on, p.twelve), 1000f, 738f, 22f, accent, align = 1)
        p.bar(330f, 772f, 1000f, 10f, d.done(on), track, accent)
        if (next != null) p.text("Next  ·  " + next.title + "  " + d.hm(next.start, p.twelve), 330f, 806f, 22f, sub, max = 670f)
        p.chips(330f, 842f, d.facts() + listOf(d.rate).filter { it.isNotEmpty() }, 0xFF0E4A3A.toInt(), 0xFFDCFFE6.toInt(), 0xFF78C8A0.toInt())
        p.text(d.clock, 1540f, 670f, 40f, white, true, 1)
        for ((i, pair) in listOf("S" to d.s, "Q" to d.q).withIndex()) {
            val y = 745f + i * 36
            p.text(pair.first, 1070f, y, 20f, accent, true)
            p.bar(1100f, y, 1470f, 12f, pair.second, track, accent)
            p.text("${pair.second}%", 1540f, y, 20f, white, true, 1)
        }
        p.keys(1070f, 836f, 18f)
    }

    private fun meters(p: Pen, d: SkinData, lx: Float, x: Float, y: Float, gap: Float, second: Int) {
        for ((i, pair) in listOf("S" to d.s, "Q" to d.q).withIndex()) {
            val yy = y + i * gap
            p.text(pair.first, lx, yy, 20f, white, true)
            p.segs(x, yy, 18, 13f, 12f, 4f, pair.second, if (i == 0) accent else second, track)
            p.text("${pair.second}%", 1530f, yy, 20f, white, true, 1)
        }
    }

    // Nine channels to a page, the chosen one lit; the page and the category on top.
    override fun list(p: Pen, d: SkinData) {
        val start = d.sel - d.sel % 9
        val pages = (d.list.size + 8) / 9
        if (green) {
            p.box(40f, 30f, 640f, 870f, 0f, 0xF006463A.toInt(), 0xF8021A16.toInt())
            p.shape(floatArrayOf(40f, 30f, 640f, 30f, 610f, 96f, 40f, 96f), 0xFF16AA78.toInt(), 0xFF086E50.toInt())
            p.line(640f, 96f, 640f, 870f, accent, 2f)
        } else {
            p.box(40f, 30f, 640f, 870f, 26f, 0xF246166E.toInt(), 0xF814052C.toInt(), edge = 0xFFD4AF37.toInt(), ew = 2.5f)
            p.box(40f, 30f, 640f, 96f, 26f, 0xFF6E28A0.toInt(), 0xFF3C1264.toInt())
            p.box(40f, 70f, 640f, 96f, 0f, 0xFF3C1264.toInt())
        }
        p.line(40f, 96f, 640f, 96f, if (green) accent else 0xFFD4AF37.toInt(), 3f)
        p.text(d.group, 616f, 63f, 32f, white, align = 1, max = 360f)
        p.text("CHANNELS  ${d.sel / 9 + 1}/$pages", 64f, 63f, 20f, white, true)
        for (i in 0 until 9) {
            val k = start + i
            val c = d.list.getOrNull(k) ?: break
            val y = 110f + i * 80
            val cy = y + 36
            val foc = k == d.sel
            if (foc && green) p.shape(floatArrayOf(50f, y, 670f, y, 645f, y + 72, 50f, y + 72), 0xFFBEF03C.toInt(), 0xFF78B40A.toInt())
            else if (foc) { p.box(52f, y, 628f, y + 72, 14f, 0xFFFFE078.toInt(), 0xFFD4A028.toInt()); p.gloss(52f, y, 628f, y + 72, 14f, 60) }
            else p.box(52f, y, 628f, y + 72, 12f, 0x0FFFFFFF)
            val on = d.epg(c).first
            p.text((k + 1).toString(), 80f, cy, 28f, if (foc) ink else accent, true)
            p.logo(c, 197f, cy, 90f, 52f)
            p.text(payText(c), 262f, cy - 13, 26f, if (foc) ink else white, true, max = 220f)
            p.text(on?.title ?: "", 262f, cy + 16, 18f, if (foc) ink else sub, max = 220f)
            p.bar(490f, cy + 16, 600f, 5f, d.done(on), if (foc) white else track, if (foc) ink else accent)
            if (c.url in d.favs) p.text("★", 600f, cy - 14, 20f, if (foc) ink else accent, align = 1)
        }
        p.keys(70f, 846f, 17f, gap = 18f)
    }
}
