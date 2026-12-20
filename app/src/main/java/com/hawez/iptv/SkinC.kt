package com.hawez.iptv

// C1 «ڕیسیڤەری کلاسیک» (sample of 20 Dec): a receiver's dark list of eight channels on the left, each with its
// logo, number, green name, a yellow bar of the programme and «$» for Premium; under them the stream and the S / Q
// bars, then the colour keys. Its info bar: a dark band framed in yellow, the number in yellow, small yellow tags,
// the logo, the programme now and next with its minutes, the weather, the date and clock, S / Q and the keys.
// Drawn in units of a 1280 × 720 screen (the size of the sample), scaled to the skin's 1600 × 900 drawing.
class SkinClassic : SkinLook() {
    override val rows = 8
    private val white = 0xFFFFFFFF.toInt()
    private val yellow = 0xFFF2C21C.toInt()
    private val green = 0xFF6EF06E.toInt()
    private val soft = 0xFFDDDDDD.toInt()
    private val track = 0xFF333C4A.toInt()

    private fun <T> at1280(p: Pen, draw: () -> T): T {
        p.c.save()
        p.c.scale(1.25f, 1.25f)
        val r = draw()
        p.c.restore()
        return r
    }

    // The kind of stream, from its address.
    private fun kind(url: String): String {
        val u = url.substringBefore('?').substringBefore('|').lowercase()
        return when {
            u.startsWith("rtmp") -> "RTMP"
            u.startsWith("rtsp") -> "RTSP"
            u.endsWith(".m3u8") || "m3u8" in u -> "HLS"
            u.endsWith(".mpd") -> "DASH"
            u.endsWith(".mp4") || u.endsWith(".mkv") -> "MP4"
            u.endsWith(".ts") -> "TS"
            u.startsWith("http") && !u.contains(".") -> "WEB"
            else -> "HLS"
        }
    }

    private fun meter(p: Pen, x0: Float, x1: Float, y: Float, part: Int, c1: Int, c2: Int, pctX: Float, size: Float) {
        p.box(x0, y - 3.5f, x1, y + 3.5f, 3.5f, track)
        if (part > 0) p.box(x0, y - 3.5f, x0 + (x1 - x0) * part.coerceAtMost(100) / 100f, y + 3.5f, 3.5f, c1, c2, across = true)
        p.text("$part%", pctX, y, size, white, align = 1)
    }

    // The colour keys, from the right: a short line or a frame of each colour, then what it does.
    private fun keys(p: Pen, right: Float, y: Float, words: List<String>, size: Float, framed: Boolean) {
        val cols = listOf(0xFFE8414A.toInt(), 0xFF22C55E.toInt(), 0xFFF2C21C.toInt(), 0xFF3B82F6.toInt())
        var x = right
        for ((i, w) in words.withIndex()) {
            if (framed) p.box(x - 14, y - 6, x, y + 6, 2f, 0, edge = cols[i], ew = 1.5f) else p.box(x - 16, y - 2.5f, x, y + 2.5f, 2.5f, cols[i])
            x -= 22
            p.p.textSize = size
            x -= p.text(w, x, y, size, 0xFFE8E8E8.toInt(), align = 1) + 26
        }
    }

    private fun chip(p: Pen, x: Float, y: Float, t: String, on: Boolean): Float {
        p.p.typeface = android.graphics.Typeface.DEFAULT_BOLD
        p.p.textSize = 10f
        val w = p.p.measureText(t) + 10
        p.box(x, y - 8, x + w, y + 8, 3f, if (on) 0xFFE9B21C.toInt() else 0xFF3A4252.toInt())
        p.text(t, x + w / 2, y, 10f, if (on) 0xFF111111.toInt() else 0xFFBBBBBB.toInt(), true, 0)
        return x + w + 4
    }

    override fun list(p: Pen, d: SkinData) = at1280(p) {
        p.box(17f, 10f, 521f, 710f, 8f, 0xED0E1624.toInt())
        p.text("<", 40f, 33f, 20f, yellow, true)
        p.text(">", 500f, 33f, 20f, yellow, true, 1)
        p.text(d.group.ifEmpty { "All channels" }, 269f, 33f, 22f, white, true, 0, 380f)
        val start = d.sel - d.sel % rows
        for (i in 0 until rows) {
            val k = start + i
            val c = d.list.getOrNull(k) ?: break
            val top = 57f + i * 57
            val cy = top + 28
            val foc = k == d.sel
            if (foc) p.box(25f, top + 1, 511f, top + 55, 7f, 0xFF2D4C6E.toInt(), edge = 0xFFE9C33A.toInt(), ew = 2f)
            p.logo(c, 67f, cy, 54f, 32f, 3f, 0xF2FFFFFF.toInt())
            val on = d.epg(c).first
            val nw = p.text((k + 1).toString(), 104f, cy - 10, 17f, white, true)
            p.text(c.name, 104f + nw + 10, cy - 10, 17f, if (foc) white else green, true, max = 330f - nw)
            p.box(104f, cy + 5, 204f, cy + 14, 4.5f, 0, edge = soft, ew = 1f)
            val part = d.done(on)
            if (part > 0) p.box(105f, cy + 6, 105f + 98f * part.coerceAtMost(100) / 100f, cy + 13, 3.5f, yellow)
            p.text(on?.title ?: "", 213f, cy + 9, 13f, 0xFFEEEEEE.toInt(), max = 250f)
            if (c.pay) {
                p.box(477f, cy - 10, 499f, cy + 10, 4f, 0, edge = soft, ew = 1.5f)
                p.text("$", 488f, cy, 13f, white, true, 0)
            }
            if (c.url in d.favs) p.text("★", 470f, cy, 15f, yellow, align = 1)
        }
        val c = d.ch
        p.text(if (c?.pay == true) "Premium / $" else "Free", 33f, 531f, 14f, yellow)
        if (d.rate.isNotEmpty()) p.text("Bitrate: ${d.rate}", 504f, 531f, 14f, yellow, align = 1)
        p.text(listOf(c?.group ?: "", kind(c?.url ?: ""), d.label, d.coding).filter { it.isNotEmpty() }.joinToString("  ·  "), 33f, 551f, 13f, yellow, max = 470f)
        p.text("S:", 33f, 578f, 14f, white)
        meter(p, 60f, 448f, 578f, d.s, 0xFF27D0F0.toInt(), 0xFF3E6CF0.toInt(), 504f, 14f)
        p.text("Q:", 33f, 603f, 14f, white)
        meter(p, 60f, 448f, 603f, d.q, 0xFFE83E8C.toInt(), 0xFF8A4FF0.toInt(), 504f, 14f)
        // As in the list (SkinList.kt): red the categories, green a favourite, yellow editing, blue the menu.
        keys(p, 500f, 643f, listOf("پۆلەکان", "دڵخواز", "دەستکاری", "مێنیو"), 15f, false)
        var x = 500f
        for ((k, w) in listOf("0" to "کەناڵی پێشوو", "OK" to "کردنەوە", "CH±" to "لاپەڕە", "1-9" to "ژمارە")) {
            p.p.typeface = android.graphics.Typeface.DEFAULT_BOLD; p.p.textSize = 11f
            val kw = p.p.measureText(k) + 10
            p.box(x - kw, 666f, x, 686f, 5f, 0, edge = 0xFFCCCCCC.toInt(), ew = 1.5f)
            p.text(k, x - kw / 2, 676f, 11f, white, true, 0)
            x -= kw + 6
            x -= p.text(w, x, 676f, 15f, 0xFFE8E8E8.toInt(), align = 1) + 20
        }
    }

    override fun bar(p: Pen, d: SkinData) = at1280(p) {
        val c = d.ch
        val (on, next) = d.epg(c)
        p.box(28f, 505f, 1250f, 693f, 10f, 0xEB0A0C10.toInt(), edge = 0xFFE9C33A.toInt(), ew = 2f)
        val nw = p.text(d.num.toString(), 50f, 527f, 23f, yellow, true)
        p.text(c?.name ?: "", 50f + nw + 12, 527f, 23f, white, true, max = 360f)
        p.text(listOf(c?.group ?: "", kind(c?.url ?: ""), d.coding).filter { it.isNotEmpty() }.joinToString("  ·  "), 50f, 551f, 13f, soft, max = 370f)
        var x = 432f
        val tags = listOf(kind(c?.url ?: "") to true, "LAN" to true, "TXT" to false, (if (d.audio.isNotEmpty()) d.audio else "DD") to d.audio.isNotEmpty(),
            "Free" to (c?.pay != true), "$" to (c?.pay == true), (d.label.ifEmpty { "SD" }) to d.label.isNotEmpty(),
            (d.coding.ifEmpty { "H264" }) to d.coding.isNotEmpty(), "SUB" to false, "EPG" to (on != null))
        for ((t, lit) in tags) x = chip(p, x, 551f, t, lit)
        p.logo(c, 89f, 615f, 134f, 84f, 6f, 0xFFEEF2F8.toInt())
        // The programme now: its bar, the minutes gone and how long it is; then the next.
        p.box(172f, 574f, 732f, 579f, 0f, 0xFF3A3F48.toInt())
        val part = d.done(on)
        if (part > 0) p.box(172f, 574f, 172f + 560f * part.coerceAtMost(100) / 100f, 579f, 0f, yellow, 0xFFE8543A.toInt(), across = true)
        if (on != null) {
            p.text("+" + ((d.now - on.start) / 60_000).coerceAtLeast(0) + "Min", 752f, 568f, 11f, 0xFFCCCCCC.toInt())
            p.text(((on.stop - on.start) / 60_000).toString() + "Min", 752f, 585f, 11f, 0xFFCCCCCC.toInt())
        }
        p.text(if (on == null) "No Information" else d.span(on, p.twelve) + "   " + on.title, 172f, 601f, 15f, white, true, max = 410f)
        if (next != null) p.text(d.span(next, p.twelve) + "   " + next.title, 172f, 629f, 14f, soft, max = 410f)
        // The weather of the city chosen (City.kt), when the home screen has read it.
        if (d.city.isNotEmpty()) {
            p.c.drawCircle(612f, 615f, 8f, p.p.also { it.color = yellow; it.style = android.graphics.Paint.Style.FILL })
            for (r in 0 until 8) {
                val a = Math.toRadians(r * 45.0)
                p.line(612f + 11 * Math.cos(a).toFloat(), 615f + 11 * Math.sin(a).toFloat(), 612f + 15 * Math.cos(a).toFloat(), 615f + 15 * Math.sin(a).toFloat(), yellow, 2.5f)
            }
            p.text(d.city, 640f, 606f, 15f, white, true, max = 150f)
            if (d.temp.isNotEmpty()) p.text(d.temp, 640f, 624f, 11f, 0xFFCCCCCC.toInt())
        }
        p.text(listOf(d.label, d.coding, d.audio, d.rate).filter { it.isNotEmpty() }.joinToString("  |  "), 172f, 669f, 12f, soft, max = 560f)
        // The right side: date, clock, the address on the network, S and Q, the keys and the kinds of stream.
        p.text(d.date, 852f, 529f, 13f, white)
        p.text(d.clock, 1192f, 527f, 24f, white, true, 1)
        if (d.ip.isNotEmpty()) p.text(d.ip, 852f, 547f, 11f, 0xFFBBBBBB.toInt())
        p.text("S:", 852f, 567f, 13f, white)
        meter(p, 878f, 1098f, 567f, d.s, 0xFF27D0F0.toInt(), 0xFF3E6CF0.toInt(), 1140f, 13f)
        p.text("Q:", 852f, 589f, 13f, white)
        meter(p, 878f, 1098f, 589f, d.q, 0xFFE83E8C.toInt(), 0xFF8A4FF0.toInt(), 1140f, 13f)
        // As on a channel (MainActivity): red the categories, green TV / Radio, yellow editing, blue the menu.
        keys(p, 1192f, 620f, listOf("پۆلەکان", "TV / Radio", "دەستکاری", "مێنیو"), 14f, true)
        var kx = 852f
        val now = kind(c?.url ?: "")
        for (t in listOf("HLS", "MP4", "TS", "RTMP", "RTSP", "DASH", "WEB")) kx += p.text(t, kx, 647f, 11f, if (t == now) yellow else 0xFFAAAAAA.toInt(), t == now) + 16
    }
}
