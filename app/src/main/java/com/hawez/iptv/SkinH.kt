package com.hawez.iptv

import java.util.Locale

// «HDBox» (h1), as the receiver of that name draws it: all in deep black. The list: ten channels to a page in a tall panel at
// the left, the category between two arrows above them, the chosen one on a silver bar in purple; under a line the colour keys,
// S and Q, and one line of facts. The bar: a black card low at the left with the number, the name, S and Q and the facts, and
// above it a black pill of round signs, silver when the channel has the thing.
class SkinH : SkinLook() {
    override val rows = 10
    private val white = 0xFFF2F0F2.toInt()
    private val soft = 0xFFD2CFD2.toInt()
    private val plum = 0xFF93408A.toInt()
    private val black = 0xFB0B0A0D.toInt()
    private val silver = 0xFFD3CBC8.toInt()

    private fun arrow(p: Pen, x: Float, y: Float, d: Int) {
        val q = floatArrayOf(-22f, -4f, 10f, -4f, -1f, -14f, 5f, -20f, 24f, 0f, 5f, 20f, -1f, 14f, 10f, 4f, -22f, 4f)
        for (i in q.indices step 2) { q[i] = x + q[i] * d; q[i + 1] += y }
        p.shape(q, white)
    }

    // A letter, a thin bar that grows paler to its end, and its number.
    private fun meter(p: Pen, s: String, x: Float, x0: Float, x1: Float, y: Float, part: Int, c1: Int, c2: Int, size: Float) {
        p.text(s, x, y, size, white)
        p.box(x0 + 6, y - 5, x1, y + 5, 5f, 0xFFB5B0B4.toInt())
        val to = x0 + (x1 - x0) * part.coerceIn(0, 100) / 100f
        if (part > 2) p.box(x0, y - 7, to, y + 7, 7f, c1, c2, across = true)
        p.text("$part%", x1 + 17, y, size, white)
    }

    override fun list(p: Pen, d: SkinData) {
        p.box(0f, 5f, 601f, 876f, 40f, black)
        arrow(p, 56f, 57f, -1)
        arrow(p, 538f, 57f, 1)
        p.text(d.group, 297f, 57f, 27f, white, false, 0, 390f)
        // The page the chosen one is on.
        val page = d.sel / rows
        for (i in 0 until rows) {
            val n = page * rows + i
            val c = d.list.getOrNull(n) ?: break
            val y = 129f + i * 58.6f
            val on = n == d.sel
            if (on) {
                p.box(22f, y - 29, 570f, y + 29, 10f, 0xFFF6EDE9.toInt(), 0xFFCDC1BC.toInt(), across = true, edge = 0xFFFFFFFF.toInt(), ew = 2.5f)
                p.gloss(22f, y - 29, 570f, y + 29, 10f, 60)
            }
            val ink = if (on) plum else white
            p.text(String.format(Locale.US, "%03d", n + 1), 43f, y, 26f, ink)
            p.text(payText(c), 158f, y, 27f, ink, false, -1, 350f)
            p.text(if (c.url in d.favs) "★" else "$", 543f, y, 26f, if (on) 0xFF7E7577.toInt() else white, false, 0)
        }
        // How far down the list it is.
        val all = d.list.size
        if (all > rows) p.box(581f, 105f + 505f * d.sel / (all - 1), 589f, 165f + 505f * d.sel / (all - 1), 3f, white)
        p.line(26f, 703f, 588f, 703f, 0x99B8B4B8.toInt(), 2f)
        // The app's own keys and words, spread over the line.
        for ((i, k) in p.words().withIndex()) {
            val x = 26f + i * 145
            p.box(x, 723f, x + 44, 749f, 13f, k.first)
            p.text(k.second, x + 54, 736f, 19f, white, false, -1, 86f)
        }
        meter(p, "S", 32f, 69f, 505f, 777f, d.s, 0xFFEBA22E.toInt(), 0xFFF0B550.toInt(), 25f)
        meter(p, "Q", 32f, 69f, 505f, 811f, d.q, 0xFF14C04C.toInt(), 0xFF30DC72.toInt(), 25f)
        p.text("Hawez HD", 28f, 848f, 23f, soft)
        p.text("|", 160f, 848f, 23f, soft, false, 0)
        p.text(d.group, 190f, 848f, 23f, soft, false, -1, 160f)
        p.text("|", 379f, 848f, 23f, soft, false, 0)
        p.text(listOf(d.label, d.coding, d.audio).filter { it.isNotEmpty() }.joinToString(" "), 587f, 848f, 23f, soft, false, 1, 190f)
    }

    private fun disc(p: Pen, x: Float, on: Boolean) = p.box(x - 23, 572f, x + 23, 618f, 23f, if (on) silver else 0xFF3A3D3D.toInt())
    private fun ring(p: Pen, x: Float, y: Float, r: Float, col: Int) = p.box(x - r, y - r, x + r, y + r, r, 0, edge = col, ew = 3f)

    override fun bar(p: Pen, d: SkinData) {
        val c = d.ch ?: return
        val pale = 0xFFB9B9B6.toInt()
        val full = 0xFFFFFFFF.toInt()
        val y = 595f
        p.box(95f, 560f, 580f, 630f, 35f, black)
        disc(p, 134f, true)
        ring(p, 134f, y, 15f, full)
        p.text("$", 134f, y, 23f, full, true, 0)
        // The guide has this channel.
        val epg = d.epg(c).first != null
        disc(p, 196f, epg)
        ring(p, 196f, y, 16f, if (epg) full else pale)
        p.text("EPG", 196f, y, 12f, if (epg) full else pale, true, 0)
        val hd = d.label.isNotEmpty() && d.label != "SD"
        disc(p, 257f, hd)
        p.box(241f, 585f, 273f, 605f, 5f, if (hd) full else pale)
        p.text(d.label.ifEmpty { "HD" }, 257f, y, 13f, 0xFF8D8583.toInt(), true, 0)
        // A favourite: the folder with a star, else with a cross.
        val fav = c.url in d.favs
        disc(p, 319f, fav)
        val f = if (fav) full else pale
        p.shape(floatArrayOf(306f, 588f, 312f, 582f, 332f, 582f, 332f, 608f, 306f, 608f), 0, edge = f)
        if (fav) p.text("★", 319f, 596f, 16f, f, false, 0) else { p.line(314f, 591f, 324f, 601f, f, 3f); p.line(324f, 591f, 314f, 601f, f, 3f) }
        // A protected channel: the lock.
        val key = c.drm.isNotEmpty()
        disc(p, 380f, key)
        val k = if (key) full else pale
        p.box(373f, 580f, 387f, 600f, 7f, 0, edge = k, ew = 3f)
        p.box(367f, 593f, 393f, 608f, 4f, if (key) silver else 0xFF3A3D3D.toInt(), edge = k, ew = 3f)
        disc(p, 440f, d.sub)
        p.text("SUB", 440f, y, 20f, if (d.sub) full else pale, false, 0)
        p.box(480f, 572f, 567f, 618f, 23f, 0xFFD9C9C4.toInt())
        p.text("Auto", 523f, y, 24f, full, true, 0)

        p.box(102f, 644f, 827f, 882f, 44f, black)
        p.box(136f, 681f, 228f, 725f, 12f, 0xFF363539.toInt())
        p.text(String.format(Locale.US, "%03d", d.num), 182f, 703f, 27f, white, false, 0)
        p.text(payText(c), 343f, 702f, 28f, full, false, -1, 440f)
        meter(p, "S", 143f, 181f, 711f, 763f, d.s, 0xFFFFDC1E.toInt(), 0xFFFFFBA6.toInt(), 26f)
        meter(p, "Q", 143f, 181f, 711f, 797f, d.q, 0xFF16EE34.toInt(), 0xFF74FFA4.toInt(), 26f)
        val size = when (d.label) { "4K" -> "3840*2160"; "FHD" -> "1920*1080"; "HD" -> "1280*720"; "SD" -> "720*576"; else -> "" }
        var x = 140f
        for (s in listOf(d.group, size, if (d.label.isEmpty()) "" else streamKind(c.url)))
            if (s.isNotEmpty()) x += p.text(s, x, 840f, 23f, soft, false, -1, 200f) + 16
        p.text(listOf(d.coding, d.audio, d.fps.filter { it.isDigit() }).filter { it.isNotEmpty() }.joinToString(" | "), 790f, 840f, 23f, white, false, 1, 300f)
    }
}
