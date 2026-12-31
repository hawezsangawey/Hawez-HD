package com.hawez.iptv

import android.graphics.Typeface
import java.util.Locale

// «FamilyBox» (f1), as the receiver of that name draws it: deep navy and a strong blue, square and plain. The list: a panel down
// the whole left side, ten channels in a thin frame, the chosen one in blue with yellow words, then the colour keys, the facts
// and wide S and Q. The bar: a navy band across the bottom, its head a blue shape cut aslant with the number and the name.
// All is drawn to the very edges of the screen.
class SkinF : SkinLook() {
    override val rows = 10
    private val white = 0xFFE9E8F0.toInt()
    private val navy = 0xF20D0B30.toInt()
    private val blue = 0xFF0B0BF5.toInt()
    private val gold = 0xFFE8B40C.toInt()
    private val green = 0xFF33C913.toInt()

    // The drawing counted from the corner of the screen itself, without the free edge of the other looks.
    private fun whole(p: Pen, draw: () -> Unit) {
        p.c.save()
        p.c.scale(1 / .96f, 1 / .96f)
        p.c.translate(-32f, -18f)
        draw()
        p.c.restore()
    }

    // A square bar, white where it is not full.
    private fun meter(p: Pen, x0: Float, x1: Float, y: Float, h: Float, part: Int, col: Int) {
        p.box(x0, y - h / 2, x1, y + h / 2, 0f, 0xFFF3EFF3.toInt())
        if (part > 0) p.box(x0, y - h / 2, x0 + (x1 - x0) * part.coerceAtMost(100) / 100f, y + h / 2, 0f, col)
    }

    override fun list(p: Pen, d: SkinData) = whole(p) {
        p.box(0f, 8f, 675f, 882f, 0f, navy)
        p.text(d.group, 335f, 36f, 32f, white, false, 0, 600f)
        p.box(12f, 78f, 661f, 671f, 0f, 0, edge = 0xFF8E8BE6.toInt(), ew = 2.5f)
        // The page the chosen one is on.
        val page = d.sel / rows
        for (i in 0 until rows) {
            val n = page * rows + i
            val c = d.list.getOrNull(n) ?: break
            val y = 107f + i * 59.1f
            val on = n == d.sel
            if (on) p.box(14f, y - 27, 638f, y + 27, 10f, blue)
            val ink = if (on) 0xFFFFDE86.toInt() else white
            p.text(String.format(Locale.US, "%03d", n + 1), 20f, y, 30f, ink)
            p.text((if (c.url in d.favs) "★ " else "") + payText(c), 112f, y, 31f, ink, false, -1, 375f)
            val q = if (on && d.label.isNotEmpty()) d.label else Style2.quality(c)
            val at = p.quality(q, 628f, y, 36f)
            p.text("$", at - 13, y, 30f, white, false, 1)
        }
        p.box(642f, 82f, 652f, 667f, 0f, 0xFF231F72.toInt())
        val all = d.list.size
        if (all > rows) (82f + 518f * d.sel / (all - 1)).let { p.box(642f, it, 652f, it + 67, 0f, blue) }
        for ((i, k) in p.words().withIndex()) {
            val x = 28f + i * 160
            p.box(x - 15, 683f, x + 15, 713f, 15f, k.first)
            p.text(k.second, x + 23, 698f, 24f, white, false, -1, 110f)
        }
        p.text(d.group, 28f, 743f, 22f, white, false, -1, 330f)
        p.text(listOf(d.label, d.coding, d.audio).filter { it.isNotEmpty() }.joinToString(" / "), 609f, 743f, 22f, white, false, 1, 280f)
        p.text("Hawez HD", 28f, 778f, 22f, white)
        p.text("S:", 23f, 815f, 23f, white)
        meter(p, 67f, 478f, 816f, 21f, d.s, gold)
        p.text("${d.s}%", 507f, 816f, 24f, white)
        p.text("Q:", 23f, 853f, 23f, white)
        meter(p, 67f, 478f, 855f, 21f, d.q, green)
        p.text("${d.q}%", 507f, 854f, 24f, white)
    }

    private fun wide(p: Pen, s: String, size: Float): Float { p.p.typeface = Typeface.DEFAULT_BOLD; p.p.textSize = size; return p.p.measureText(s) }

    private fun size(d: SkinData) = when (d.label) { "4K" -> "3840 x 2160"; "FHD" -> "1920 x 1080"; "HD" -> "1280 x 720"; "SD" -> "720 x 576"; else -> "" }

    override fun bar(p: Pen, d: SkinData) {
        val c = d.ch ?: return
        whole(p) {
            p.box(8f, 634f, 1586f, 738f, 0f, 0xF21B1852.toInt())
            p.box(8f, 738f, 1586f, 877f, 0f, navy)
            p.shape(floatArrayOf(8f, 634f, 873f, 634f, 774f, 738f, 8f, 738f), 0xFF0A1BFF.toInt(), 0xFF0404EE.toInt())
            p.text(String.format(Locale.US, "%04d", d.num), 35f, 678f, 34f, white)
            // The channel's own picture beside its name, with nothing behind it.
            p.logo(c, 186f, 674f, 112f, 66f, 0f, 0)
            p.text(payText(c), 256f, 679f, 34f, 0xFFFFFFFF.toInt(), false, -1, 520f)
            val x = 35f + p.text(d.group, 35f, 721f, 24f, white, false, -1, 360f)
            p.text("Hawez HD", x + 22, 721f, 24f, white)
            p.text(d.clock, 1570f, 676f, 35f, white, false, 1)
            p.text(d.date.split("/").reversed().joinToString("/"), 1566f, 720f, 25f, white, false, 1)
            p.text("S", 46f, 799f, 25f, white)
            meter(p, 68f, 406f, 799f, 23f, d.s, gold)
            p.text("${d.s}%", 450f, 801f, 25f, white)
            p.text("Q", 43f, 846f, 25f, white)
            meter(p, 68f, 406f, 846f, 23f, d.q, green)
            p.text("${d.q}%", 450f, 848f, 25f, white)
            // What the picture and the sound are, each in a small frame; then the app's own keys.
            var at = 566f
            fun chip(t: String, fill: Int, ink: Int) {
                if (t.isEmpty()) return
                val w = wide(p, t, 24f) + 26
                p.box(at, 776f, at + w, 818f, 7f, if (fill == 0) 0xFF2A2785.toInt() else fill, edge = if (fill == 0) 0xFFB9B7FF.toInt() else 0)
                p.text(t, at + w / 2, 797f, 24f, ink, true, 0)
                at += w + 12
            }
            if (d.label.isNotEmpty()) { p.quality(d.label, at + 82, 797f, 42f); at += 94 }
            chip(d.coding, 0, white)
            chip(d.audio, 0, white)
            chip(d.fps.filter { it.isDigit() }.let { if (it.isEmpty()) "" else "$it fps" }, 0, white)
            chip(d.shape, 0, white)
            chip(if (d.label.isEmpty()) "" else streamKind(c.url), 0, white)
            chip(if (d.sub) "SUB" else "", 0, white)
            chip(if (c.drm.isNotEmpty()) "DRM" else "", 0, white)
            chip(if (c.url in d.favs) "★" else "", 0, 0xFFFFD21F.toInt())
            for ((i, k) in p.words().withIndex()) {
                val l = 581f + i * 190
                p.box(l - 15, 831f, l + 15, 861f, 15f, k.first)
                p.text(k.second, l + 25, 846f, 25f, white, false, -1, 140f)
            }
            p.text(d.rate, 1567f, 787f, 25f, white, false, 1)
            p.text(size(d), 1567f, 848f, 25f, white, false, 1)
        }
    }
}
