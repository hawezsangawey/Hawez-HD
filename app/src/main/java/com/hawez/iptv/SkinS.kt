package com.hawez.iptv

import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

private const val WHITE = 0xFFFFFFFF.toInt()

// S4 (sample "S4 Wheel"): the channels round an arc on the right, the chosen one big at its middle; a tall card
// on the left with the logo, the programme and round meters of the signal and the quality. Its bar is the card.
class SkinWheel : SkinLook() {
    private val cyan = 0xFF00DCFF.toInt()
    private val violet = 0xFFBE6EFF.toInt()
    private val track = 0xFF32286E.toInt()
    private val pale = 0xFFAAB4FF.toInt()

    override fun bar(p: Pen, d: SkinData) = card(p, d)

    private fun card(p: Pen, d: SkinData) {
        val (on, next) = d.epg(d.ch)
        p.box(40f, 420f, 560f, 860f, 30f, 0xEB1E1450.toInt(), 0xF50A0624.toInt(), edge = 0xC800DCFF.toInt())
        p.gloss(40f, 420f, 560f, 860f, 30f, 40)
        p.logo(d.ch, 140f, 500f, 150f, 96f, 12f)
        p.text(d.num.toString(), 240f, 480f, 26f, cyan, true)
        p.text(d.ch?.name ?: "", 240f, 520f, 30f, WHITE, true, max = 290f)
        p.text(d.clock, 530f, 470f, 26f, WHITE, true, 1)
        p.text(on?.title ?: "No Information", 70f, 590f, 24f, WHITE, true, max = 460f)
        p.text(d.span(on, p.twelve), 70f, 622f, 20f, pale)
        p.bar(70f, 650f, 530f, 7f, d.done(on), track, cyan)
        if (next != null) p.text("Next  ·  " + next.title + "  " + d.hm(next.start, p.twelve), 70f, 690f, 20f, pale, max = 460f)
        for ((i, m) in listOf(Triple("SIGNAL", d.s, cyan), Triple("QUALITY", d.q, violet)).withIndex()) {
            val cx = 130f + i * 160
            val r = RectF(cx - 46, 714f, cx + 46, 806f)
            p.p.style = Paint.Style.STROKE
            p.p.strokeWidth = 9f
            p.p.color = track
            p.c.drawOval(r, p.p)
            p.p.color = m.third
            p.c.drawArc(r, -90f, 360f * m.second / 100f, false, p.p)
            p.p.style = Paint.Style.FILL
            p.text("${m.second}%", cx, 760f, 20f, WHITE, true, 0)
            p.text(m.first, cx, 830f, 13f, pale, true, 0)
        }
        val f = d.facts()
        if (f.isNotEmpty()) p.chips(400f, 745f, listOf(f[0]), cyan, 0xFF0A0A28.toInt())
        if (f.size > 1) p.chips(400f, 780f, listOf(f[1]), violet, WHITE)
    }

    override fun list(p: Pen, d: SkinData) {
        p.box(900f, -60f, 1700f, 960f, 0f, 0x000A0A28, 0xF50A0424.toInt(), across = true)
        val cx = 1900.0
        val cy = 450.0
        // Furthest first, so that the nearer ones lie over them.
        for (k in listOf(-4, 4, -3, 3, -2, 2, -1, 1, 0)) {
            val (c, i) = d.at(k)
            if (c == null) continue
            val a = Math.toRadians(180.0 + k * 13)
            val x = (cx + 620 * Math.cos(a)).toFloat()
            val y = (cy + 620 * Math.sin(a)).toFloat()
            val sc = if (k == 0) 1f else maxOf(0.55f, 0.85f - 0.08f * Math.abs(k))
            val w = 330 * sc
            val h = 82 * sc
            if (k == 0) p.box(x - w / 2 - 6, y - h / 2 - 6, x + w / 2 + 6, y + h / 2 + 6, h / 2 + 6, cyan, 0xFFA050FF.toInt(), true)
            p.box(x - w / 2, y - h / 2, x + w / 2, y + h / 2, h / 2, 0xF5281E64.toInt(), 0xFA120A32.toInt())
            p.logo(c, x - w / 2 + h * 0.75f, y, h, h * 0.66f, 8f)
            p.text(payText(c), x - w / 2 + h * 1.4f, y - h * 0.14f, 24 * sc, WHITE, true, max = w - h * 1.6f)
            p.text((i + 1).toString() + if (c.url in d.favs) "  ★" else "", x - w / 2 + h * 1.4f, y + h * 0.24f, 17 * sc, cyan, true)
        }
        card(p, d)
        // The category over the card and the keys beside it, on dark strips, clear of the channels of the arc.
        p.box(40f, 356f, 560f, 408f, 26f, 0xE61E1450.toInt(), edge = 0x9600DCFF.toInt())
        p.text(d.group, 300f, 382f, 28f, WHITE, align = 0, max = 480f)
        p.box(590f, 820f, 1110f, 860f, 20f, 0xE61E1450.toInt())
        p.keys(612f, 840f, 17f, gap = 14f)
    }
}

// S5 (sample "S5 Split"): the picture in a framed window on the right, nine channels on the left and the facts
// under the window. Its bar is the same facts on a panel at the bottom.
class SkinSplit : SkinLook() {
    private val orange = 0xFFFF9628.toInt()
    private val warm = 0xFFFFBE6E.toInt()
    private val pale = 0xFFD2AA82.toInt()
    private val track = 0xFF462814.toInt()
    private val ink = 0xFF1E0A00.toInt()

    override val window = RectF(680f, 70f, 1560f, 565f)

    private fun facts(p: Pen, d: SkinData, x: Float, y: Float, right: Float) {
        val (on, next) = d.epg(d.ch)
        p.text("${d.num}  " + (d.ch?.name ?: ""), x, y, 38f, WHITE, true, max = right - x - 160)
        p.text(d.clock, right, y, 38f, WHITE, true, 1)
        p.text(on?.title ?: "No Information", x, y + 48, 25f, warm, true, max = right - x - 200)
        p.text(d.span(on, p.twelve), right, y + 48, 21f, pale, align = 1)
        p.bar(x, y + 80, right, 8f, d.done(on), track, orange)
        if (next != null) p.text("Next  ·  " + next.title + "  " + d.hm(next.start, p.twelve), x, y + 116, 21f, pale, max = 460f)
        // The quality large, then the rest, as many as there is room for.
        var at = x
        if (d.label.isNotEmpty()) { p.quality(d.label, x + 72, y + 164, 37f); at += 82 }
        for (t in listOf(d.coding, d.audio, d.rate).filter { it.isNotEmpty() }) {
            p.p.typeface = android.graphics.Typeface.DEFAULT_BOLD
            p.p.textSize = 20f
            val w = p.p.measureText(t) + 20
            if (at + w > right - 430) break
            p.box(at, y + 147, at + w, y + 181, 7f, 0xFF2C180A.toInt(), edge = orange, ew = 2f)
            p.text(t, at + w / 2, y + 164, 20f, WHITE, true, 0)
            at += w + 8
        }
        for ((i, m) in listOf("S" to d.s, "Q" to d.q).withIndex()) {
            val yy = y + 150 + i * 34
            p.text(m.first, right - 418, yy, 19f, orange, true)
            p.bar(right - 390, yy, right - 68, 10f, m.second, track, orange)
            p.text("${m.second}%", right, yy, 19f, WHITE, true, 1)
        }
    }

    override fun bar(p: Pen, d: SkinData) {
        p.box(40f, 584f, 1560f, 872f, 20f, 0xF51E1006.toInt(), 0xFA080402.toInt(), edge = orange)
        p.logo(d.ch, 175f, 690f, 190f, 120f, 12f)
        facts(p, d, 320f, 622f, 1530f)
        p.keys(80f, 842f, 17f)
    }

    override fun list(p: Pen, d: SkinData) {
        // Dark all round, the window left clear for the picture.
        val hole = Path()
        hole.fillType = Path.FillType.EVEN_ODD
        hole.addRect(-100f, -100f, 1700f, 1000f, Path.Direction.CW)
        hole.addRect(window, Path.Direction.CW)
        p.p.color = 0xFF140A04.toInt()
        p.c.drawPath(hole, p.p)
        p.box(672f, 62f, 1568f, 573f, 18f, 0, edge = orange, ew = 4f)
        p.box(700f, 88f, 800f, 118f, 6f, 0xFFE11D48.toInt())
        p.text("● LIVE", 750f, 103f, 16f, WHITE, true, 0)
        val start = d.sel - d.sel % 9
        for (i in 0 until 9) {
            val k = start + i
            val c = d.list.getOrNull(k) ?: break
            val y = 70f + i * 84
            val foc = k == d.sel
            if (foc) p.box(32f, y, 640f, y + 76, 14f, 0xFFFFA028.toInt(), 0xFFEB6414.toInt(), true)
            else p.box(32f, y, 640f, y + 76, 14f, 0xFF2C180A.toInt())
            val on = d.epg(c).first
            p.text((k + 1).toString(), 56f, y + 38, 26f, if (foc) ink else orange, true)
            p.logo(c, 170f, y + 38, 84f, 56f, 8f)
            p.text((if (c.url in d.favs) "★ " else "") + payText(c), 232f, y + 26, 24f, if (foc) ink else WHITE, true, max = 308f)
            p.text(on?.title ?: "", 232f, y + 54, 17f, if (foc) 0xFF461E00.toInt() else pale, max = 308f)
            p.quality(Style2.quality(c), 624f, y + 38, 36f, foc)
        }
        facts(p, d, 680f, 620f, 1568f)
        p.keys(680f, 856f, 18f)
    }
}
