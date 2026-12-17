package com.hawez.iptv

// U1 (samples "U1 Mini guide" and "U1 Guide"), in the spirit of a premium satellite box: a dark glass fade at the
// bottom, the channel before, this one and the one after on the left, the programme big in the middle with its
// time and progress, the next one under it, and the colour keys on a glass strip. Its list is a full guide: the
// categories as tabs on top, and for each channel the programme on now with its progress and the next one.
class SkinGuide : SkinLook() {
    private val blue = 0xFF5AAAFF.toInt()
    private val grey = 0xFF96A5BE.toInt()
    private val soft = 0xFFBEC8DC.toInt()
    private val track = 0xFF283246.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val ink = 0xFF0A1428.toInt()

    override val rows = 8

    override fun bar(p: Pen, d: SkinData) {
        val (on, next) = d.epg(d.ch)
        p.box(-100f, 360f, 1700f, 500f, 0f, 0x00000614, 0xD7000614.toInt())
        p.box(-100f, 500f, 1700f, 1000f, 0f, 0xD7000614.toInt(), 0xF500040E.toInt())
        // The channel before, this one and the one after (in the list: the ones round the chosen one).
        for (k in -1..1) {
            val c = if (k == 0) d.ch else if (d.list.isEmpty()) null else d.at(k).first
            val n = if (k == 0) d.num else d.at(k).second + 1
            if (c == null) continue
            val y = 560f + k * 110
            val foc = k == 0
            if (foc) p.box(60f, y - 40, 520f, y + 40, 12f, 0xFF1E6EFF.toInt(), 0xFF783CFF.toInt(), true)
            p.text(n.toString(), 90f, y, if (foc) 30f else 24f, if (foc) white else grey, true)
            p.logo(c, 240f, y, if (foc) 110f else 90f, if (foc) 56f else 46f, 8f)
            p.text(payText(c), 310f, y, if (foc) 26f else 22f, if (foc) white else grey, foc, max = 200f)
        }
        if (d.list.isNotEmpty()) {
            p.text("▲", 240f, 498f, 20f, grey, align = 0)
            p.text("▼", 240f, 624f, 20f, grey, align = 0)
        }
        p.text("ئێستا", 600f, 500f, 24f, blue)
        p.text(on?.title ?: "No Information", 600f, 548f, 46f, white, true, max = 920f)
        p.text(listOf(d.span(on, p.twelve), "Live", d.label).filter { it.isNotEmpty() }.joinToString("   ·   "), 600f, 598f, 24f, soft)
        p.bar(600f, 632f, 1540f, 5f, d.done(on), track, blue)
        if (next != null) {
            p.text("دواتر", 600f, 684f, 22f, grey)
            p.text(d.hm(next.start, p.twelve) + "   " + next.title, 680f, 684f, 24f, 0xFFC8D2E1.toInt(), max = 600f)
        }
        p.text(d.clock, 1540f, 500f, 28f, white, true, 1)
        p.chips(1300f, 684f, d.facts(), white, ink)
        p.text("S ${d.s}%   ·   Q ${d.q}%", 1540f, 730f, 18f, grey, true, 1)
        p.box(60f, 780f, 1540f, 846f, 33f, 0x1AFFFFFF)
        p.keys(110f, 813f, 22f, white, 60f)
    }

    override fun list(p: Pen, d: SkinData) {
        p.box(-100f, -100f, 1700f, 1000f, 0f, 0xEB000614.toInt(), 0xF500040E.toInt())
        p.text(d.group, 1540f, 60f, 40f, white, align = 1, max = 700f)
        p.text(d.clock, 60f, 62f, 32f, white, true)
        // The categories round the open one, as tabs read from the right.
        var x = 1540f
        val from = (d.gi - 2).coerceAtLeast(0)
        for (g in from until minOf(d.groups.size, from + 7)) {
            val name = d.groups[g]
            val foc = g == d.gi
            p.p.textSize = 24f
            val w = minOf(p.p.measureText(name) + 36, 260f)
            if (x - w < 600) break
            p.text(name, x - w / 2, 118f, 24f, if (foc) white else 0xFF8C9BB4.toInt(), foc, 0, 240f)
            if (foc) p.box(x - w + 8, 138f, x - 8, 142f, 2f, blue)
            x -= w + 10
        }
        p.text("NOW", 560f, 180f, 16f, 0xFF8C9BB4.toInt(), true)
        p.text("NEXT", 1120f, 180f, 16f, 0xFF8C9BB4.toInt(), true)
        val start = d.sel - d.sel % rows
        for (i in 0 until rows) {
            val k = start + i
            val c = d.list.getOrNull(k) ?: break
            val y = 200f + i * 80
            val foc = k == d.sel
            if (foc) p.box(50f, y, 1550f, y + 72, 12f, 0xFF1E6EFF.toInt(), 0xFF783CFF.toInt(), true)
            val (on, next) = d.epg(c)
            p.text((k + 1).toString(), 80f, y + 36, 24f, if (foc) white else grey, true)
            p.logo(c, 220f, y + 36, 100f, 52f, 8f)
            p.text((if (c.url in d.favs) "★ " else "") + payText(c), 290f, y + 36, 22f, white, true, max = 250f)
            p.text(on?.title ?: "No Information", 560f, y + 26, 22f, white, true, max = 510f)
            p.bar(560f, y + 54, 1080f, 4f, d.done(on), if (foc) white else track, if (foc) 0xFF0A143C.toInt() else blue)
            p.text(next?.title ?: "", 1120f, y + 36, 22f, if (foc) white else 0xFFA0AFC8.toInt(), max = 410f)
        }
        p.keys(60f, 862f, 17f)
    }
}
