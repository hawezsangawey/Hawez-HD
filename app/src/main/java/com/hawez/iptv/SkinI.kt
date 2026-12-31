package com.hawez.iptv

import java.util.Locale

// «iStar» (i1), as the receiver of that name draws it: glossy black, bold silver words and yellow. The list: a black panel at the
// left with ten channels, each with its small signs at the end, S in rose and Q in green side by side under them, and the colour
// keys as shining balls. The bar: a long black pill low on the screen, the number large in yellow at its end, the name in
// yellow, a row of small signs, and what the picture and the sound are.
class SkinI : SkinLook() {
    override val rows = 10
    private val silver = 0xFFD9DADC.toInt()
    private val yellow = 0xFFE2E030.toInt()
    private val rose = 0xFFC93B66.toInt()
    private val green = 0xFF22C522.toInt()
    private val line = 0xFF16295C.toInt()

    // The drawing counted from the corner of the screen itself.
    private fun whole(p: Pen, draw: () -> Unit) {
        p.c.save()
        p.c.scale(1 / .96f, 1 / .96f)
        p.c.translate(-32f, -18f)
        draw()
        p.c.restore()
    }

    private fun black(p: Pen, l: Float, t: Float, r: Float, b: Float, rad: Float) {
        p.box(l, t, r, b, rad, 0xFA030406.toInt(), 0xFC000000.toInt(), edge = 0xFF2B3A44.toInt(), ew = 4f)
        p.box(l + 5, t + 5, r - 5, b - 5, rad - 5, 0, edge = 0xFF0C1318.toInt(), ew = 3f)
    }

    // A round bar in a silver line, with the light on it.
    private fun meter(p: Pen, x0: Float, x1: Float, y: Float, h: Float, part: Int, col: Int) {
        p.box(x0, y - h / 2, x1, y + h / 2, h / 2, 0xFF0B0B0D.toInt(), edge = 0xFFC9CCD0.toInt(), ew = 2f)
        val to = x0 + 4 + (x1 - x0 - 8) * part.coerceIn(0, 100) / 100f
        if (part > 4) {
            p.box(x0 + 4, y - h / 2 + 4, to, y + h / 2 - 4, h / 2 - 4, col)
            p.gloss(x0 + 6, y - h / 2 + 3, to - 2, y + h / 2 - 4, h / 4, 90)
        }
    }

    private fun ball(p: Pen, x: Float, y: Float, r: Float, col: Int) {
        p.box(x - r, y - r, x + r, y + r, r, col, edge = 0x66000000, ew = 2f)
        p.box(x - r * .6f, y - r * .8f, x + r * .6f, y, r * .5f, 0x8CFFFFFF.toInt(), 0x00FFFFFF)
    }

    override fun list(p: Pen, d: SkinData) = whole(p) {
        black(p, 27f, 45f, 702f, 858f, 24f)
        p.text(d.group, 330f, 86f, 31f, silver, true, 0, 420f)
        p.text("${d.sel + 1}/${d.list.size}", 670f, 88f, 22f, yellow, true, 1)
        // The page the chosen one is on.
        val page = d.sel / rows
        for (i in 0 until rows) {
            val n = page * rows + i
            val c = d.list.getOrNull(n) ?: break
            val y = 136f + i * 51.2f
            val on = n == d.sel
            if (on) p.box(64f, y - 24, 680f, y + 24, 3f, 0xFF0D1C63.toInt(), 0xFF070F3A.toInt(), edge = 0xFF1D3390.toInt(), ew = 1.5f)
            val ink = if (on) 0xFFFFFFFF.toInt() else silver
            p.text(String.format(Locale.US, "%04d", n + 1), 82f, y, 28f, ink, true)
            p.text(payText(c), 174f, y, 28f, ink, true, -1, 370f)
            // Its signs: a favourite, «$», and the picture's quality in a blue ball.
            if (c.url in d.favs) p.text("♥", 574f, y, 25f, 0xFFFF5C7A.toInt(), true, 0)
            p.text("$", 608f, y, 27f, 0xFFE8B820.toInt(), true, 0)
            val q = (if (on) d.label else "").ifEmpty { Style2.quality(c) }
            if (q.isNotEmpty()) {
                p.box(624f, y - 17, 664f, y + 17, 17f, 0xFF122A86.toInt(), 0xFF081446.toInt())
                p.text(q, 644f, y, if (q.length > 2) 15f else 18f, yellow, true, 0)
            }
        }
        val all = d.list.size
        if (all > rows) (112f + 440f * d.sel / (all - 1)).let { p.box(684f, it, 689f, it + 50, 2f, 0xFF2C4FD0.toInt()) }
        p.text("S", 68f, 647f, 27f, silver, true)
        meter(p, 98f, 304f, 647f, 26f, d.s, rose)
        p.text("${d.s}%", 314f, 647f, 26f, silver, true)
        p.text("Q", 386f, 647f, 27f, silver, true)
        meter(p, 416f, 614f, 647f, 26f, d.q, green)
        p.text("${d.q}%", 622f, 647f, 26f, silver, true)
        p.text(d.group, 67f, 699f, 25f, silver, true, -1, 260f)
        p.text(listOf(d.label, d.coding, d.audio).filter { it.isNotEmpty() }.joinToString("/"), 664f, 699f, 25f, silver, true, 1, 320f)
        p.line(60f, 726f, 670f, 726f, line, 2.5f)
        for ((i, k) in p.words().withIndex()) {
            val x = 82f + i * 154
            ball(p, x, 766f, 17f, k.first)
            p.text(k.second, x + 27, 766f, 25f, silver, true, -1, 106f)
        }
        p.text("Hawez HD", 67f, 820f, 25f, yellow, true)
        p.text(d.date.split("/").reversed().joinToString("/") + "   " + d.clock, 664f, 820f, 25f, silver, true, 1)
    }

    // A small sign in a frame: blue with yellow when the channel has the thing, else grey. The place after it.
    private fun sign(p: Pen, x: Float, w: Float, s: String, on: Boolean): Float {
        p.box(x, 596f, x + w, 634f, 5f, if (on) 0xFF1B45B8.toInt() else 0xFF26282C.toInt(), if (on) 0xFF0B2370.toInt() else 0xFF17191C.toInt(), edge = if (on) 0xFF6F92F5.toInt() else 0xFF4A4D52.toInt(), ew = 1.5f)
        val ink = if (on) 0xFFF5E66A.toInt() else 0xFF84878C.toInt()
        if (s == "lock") {
            val m = x + w / 2
            p.box(m - 6, 602f, m + 6, 618f, 6f, 0, edge = ink, ew = 3f)
            p.box(m - 10, 613f, m + 10, 628f, 3f, ink)
        } else p.text(s, x + w / 2, 615f, if (s.length > 2) 19f else 23f, ink, true, 0)
        return x + w + 7
    }

    override fun bar(p: Pen, d: SkinData) {
        val c = d.ch ?: return
        whole(p) {
            black(p, 123f, 566f, 1477f, 838f, 135f)
            p.text(String.format(Locale.US, "%04d", d.num), 211f, 726f, 53f, yellow, true, 0)
            p.logo(c, 344f, 613f, 100f, 58f, 0f, 0)
            p.text(payText(c), 404f, 617f, 37f, yellow, true, -1, 330f)
            p.text(d.group, 750f, 622f, 22f, silver, true, -1, 200f)
            p.text("Hawez HD", 1068f, 622f, 22f, silver, true, 1)
            var x = 1094f
            x = sign(p, x, 48f, "EPG", d.epg(c).first != null)
            x = sign(p, x, 50f, "SUB", d.sub)
            x = sign(p, x, 32f, "$", true)
            x = sign(p, x, 34f, "♥", c.url in d.favs)
            x = sign(p, x, 32f, "lock", c.drm.isNotEmpty())
            sign(p, x, 48f, d.label.ifEmpty { "HD" }, d.label.isNotEmpty() && d.label != "SD")
            p.line(294f, 648f, 1372f, 648f, line, 2.5f)
            for ((i, k) in p.words().withIndex()) {
                val l = 311f + (i % 2) * 240
                val y = if (i < 2) 688f else 731f
                ball(p, l, y, 16f, k.first)
                p.text(k.second, l + 28, y, 25f, silver, true, -1, 190f)
            }
            p.text("Video:", 846f, 688f, 25f, silver, true)
            p.text(d.coding, 960f, 688f, 25f, silver, true, -1, 130f)
            p.text(d.date.split("/").reversed().joinToString("/"), 1100f, 688f, 25f, silver, true)
            p.text(d.clock, 1372f, 688f, 25f, silver, true, 1)
            p.text("Audio:", 846f, 731f, 25f, silver, true)
            p.text(d.audio, 960f, 731f, 25f, silver, true, -1, 130f)
            p.text(d.rate, 1100f, 731f, 25f, silver, true, -1, 160f)
            p.text(when (d.label) { "4K" -> "2160P"; "FHD" -> "1080P"; "HD" -> "720P"; "SD" -> "576P"; else -> "" }, 1372f, 731f, 23f, silver, true, 1)
            p.text("S", 294f, 785f, 27f, silver, true)
            meter(p, 330f, 667f, 785f, 28f, d.s, rose)
            p.text("${d.s}%", 682f, 785f, 27f, silver, true)
            p.text("Q", 846f, 785f, 27f, silver, true)
            meter(p, 882f, 1208f, 785f, 28f, d.q, green)
            p.text("${d.q}%", 1222f, 785f, 27f, silver, true)
        }
    }
}
