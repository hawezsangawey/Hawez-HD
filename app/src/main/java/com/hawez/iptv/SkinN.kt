
package com.hawez.iptv

// N7 - Neon Glass: a modern broadcast receiver channel list.
class SkinNeon : SkinLook() {

    override val rows = 7

    private val white = 0xFFFFFFFF.toInt()
    private val muted = 0xFF9EB4D5.toInt()
    private val cyan = 0xFF16CFFF.toInt()
    private val blue = 0xFF1265F5.toInt()
    private val violet = 0xFF762DFF.toInt()
    private val yellow = 0xFFFFD52E.toInt()
    private val green = 0xFF20D98A.toInt()
    private val panel = 0xEE07152E.toInt()
    private val row = 0xD91A3155.toInt()
    private val track = 0xFF233D65.toInt()

    override fun bar(p: Pen, d: SkinData) {
        val (on, next) = d.epg(d.ch)

        p.box(32f, 638f, 1568f, 866f, 28f,
            0xF20A1D3D.toInt(), 0xF9061028.toInt(),
            edge = cyan, ew = 2f)

        p.box(32f, 638f, 48f, 866f, 7f,
            violet, cyan, across = true)

        p.logo(d.ch, 115f, 748f, 112f, 76f, 12f)

        p.text("%04d".format(d.num), 205f, 710f,
            34f, yellow, true)

        p.text(d.ch?.name ?: "", 205f, 758f,
            34f, white, true, max = 670f)

        p.text(
            listOf(d.group, d.label, d.coding, d.audio)
                .filter { it.isNotEmpty() }
                .joinToString("  ·  "),
            205f, 800f, 19f, muted, max = 700f
        )

        p.text(on?.title ?: "No Information",
            900f, 700f, 27f, white, true, max = 570f)

        p.text(d.span(on, p.twelve),
            900f, 738f, 19f, muted)

        p.bar(900f, 770f, 1460f, 7f,
            d.done(on), track, cyan)

        if (next != null) {
            p.text("دواتر", 900f, 812f, 19f, cyan, true)
            p.text(next.title, 980f, 812f,
                19f, muted, max = 460f)
        }

        p.text(d.clock, 1535f, 695f, 34f, white, true, 1)
        p.text(d.date, 1535f, 730f, 17f, muted, false, 1)

        p.text("S", 205f, 844f, 17f, white, true)
        p.bar(235f, 844f, 485f, 9f,
            d.s, track, yellow)
        p.text("${d.s}%", 510f, 844f, 17f, white, true)

        p.text("Q", 570f, 844f, 17f, white, true)
        p.bar(600f, 844f, 850f, 9f,
            d.q, track, green)
        p.text("${d.q}%", 875f, 844f, 17f, white, true)

        p.chips(1160f, 844f, d.facts(),
            0xFF173A68.toInt(), white, cyan)
    }

    override fun list(p: Pen, d: SkinData) {

        // Dark transparent background: keeps the live picture visible.
        p.box(0f, 0f, 1600f, 900f, 0f,
            0x52020A18, 0xA8051025.toInt())

        // Main glass panel.
        p.box(30f, 28f, 790f, 616f, 30f,
            panel, 0xF00B1D3B.toInt(),
            edge = 0x8057AFFF.toInt(), ew = 2f)

        p.gloss(30f, 28f, 790f, 616f, 30f, 28)

        // Header.
        p.box(30f, 28f, 790f, 148f, 30f,
            0xFF182F67.toInt(), 0xFF071C45.toInt(),
            across = true)

        p.text("‹", 72f, 83f, 48f, white, true)
        p.text("›", 748f, 83f, 48f, white, true, 1)

        p.text(
            d.group.ifEmpty { "All Channels" },
            410f, 78f, 37f, white, true, 0, 480f
        )

        p.text(
            "${d.sel + 1} / ${d.list.size}",
            410f, 119f, 18f, cyan, true, 0
        )

        // Colour key indicators.
        val buttons = listOf(
            Triple("پۆلەکان", 0xFFE54858.toInt(), 75f),
            Triple("دڵخواز", green, 255f),
            Triple("دەستکاری", yellow, 435f),
            Triple("مێنیو", blue, 615f)
        )

        for ((label, color, x) in buttons) {
            p.box(x, 158f, x + 150f, 196f, 19f,
                0xCC233B62.toInt(), 0xCC172B4A.toInt(),
                edge = 0x553F8BCF, ew = 1f)
            p.c.drawCircle(x + 20f, 177f, 5f,
                p.p.also { it.color = color })
            p.text(label, x + 42f, 177f,
                18f, white, true)
        }

        // Seven channel rows.
        val start = d.sel - d.sel % rows

        for (i in 0 until rows) {
            val k = start + i
            val c = d.list.getOrNull(k) ?: break
            val top = 210f + i * 56f
            val cy = top + 24f
            val focused = k == d.sel

            if (focused) {
                p.box(42f, top - 2f, 770f, top + 50f,
                    17f, blue, 0xFF103A9A.toInt(),
                    across = true, edge = cyan, ew = 3f)

                p.gloss(42f, top - 2f, 770f,
                    top + 50f, 17f, 25)

                p.box(42f, top + 7f, 48f,
                    top + 41f, 3f, yellow)
            } else {
                p.box(48f, top, 764f, top + 47f,
                    16f, row, 0xC90C2040.toInt(),
                    edge = 0x333F72A8, ew = 1f)
            }

            val number = String.format(
                java.util.Locale.US, "%04d", k + 1
            )

            p.text(number, 78f, cy, 25f,
                if (focused) white else muted, true)

            p.logo(c, 195f, cy, 76f, 39f,
                7f, 0xFFF2F5FC.toInt())

            p.text(
                payText(c),
                255f, cy, 24f,
                if (focused) white else 0xFFE0E9F8.toInt(),
                true, max = 390f
            )

            if (c.pay) {
                p.box(704f, cy - 13f, 750f, cy + 13f,
                    10f, violet)
                p.text("VIP", 727f, cy, 15f,
                    white, true, 0)
            } else if (c.url in d.favs) {
                p.text("★", 727f, cy, 23f,
                    yellow, true, 0)
            }

            val on = d.epg(c).first
            val part = d.done(on)

            if (focused) {
                p.box(255f, top + 38f, 660f,
                    top + 41f, 2f, track)

                if (part > 0) {
                    p.box(255f, top + 38f,
                        255f + 405f * part.coerceAtMost(100) / 100f,
                        top + 41f, 2f, yellow)
                }
            }
        }

        // Right-side channel information over the live picture.
        p.box(850f, 300f, 1550f, 570f, 26f,
            0xB9081A35.toInt(), 0xD9051028.toInt(),
            edge = 0x553A9EFF, ew = 2f)

        p.text("NOW PLAYING", 900f, 350f,
            19f, cyan, true)

        p.text(d.ch?.name ?: "", 900f, 410f,
            43f, white, true, max = 590f)

        p.text(
            listOf(d.label, d.coding, d.audio)
                .filter { it.isNotEmpty() }
                .joinToString("  ·  "),
            900f, 452f, 21f, muted
        )

        val (on, next) = d.epg(d.ch)

        p.text("ئێستا", 900f, 505f,
            19f, cyan, true)

        p.text(on?.title ?: "No Information",
            980f, 505f, 21f, white, max = 490f)

        p.bar(900f, 535f, 1480f, 6f,
            d.done(on), track, cyan)

        if (next != null) {
            p.text("دواتر: " + next.title,
                900f, 565f, 18f, muted, max = 570f)
        }

        // Bottom signal and quality information.
        p.box(32f, 646f, 790f, 866f, 25f,
            0xEE08182F.toInt(), 0xF5091128.toInt(),
            edge = 0x55468EFF, ew = 2f)

        p.text("SIGNAL", 75f, 700f,
            17f, muted, true)
        p.bar(190f, 700f, 690f, 10f,
            d.s, track, yellow)
        p.text("${d.s}%", 735f, 700f,
            19f, white, true, 1)

        p.text("QUALITY", 75f, 750f,
            17f, muted, true)
        p.bar(190f, 750f, 690f, 10f,
            d.q, track, green)
        p.text("${d.q}%", 735f, 750f,
            19f, white, true, 1)

        p.text("HAWEZ HD", 75f, 815f,
            27f, white, true)

        p.text("PREMIUM TV INTERFACE",
            75f, 843f, 15f, cyan, true)
    }
}
