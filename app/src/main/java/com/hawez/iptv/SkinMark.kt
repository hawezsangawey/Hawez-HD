package com.hawez.iptv

// The sign of a picture's quality in the lists and the bars of the skins, the same in all of them, so it is read from across the
// room: a full capsule with bold words, gold for 4K and FHD, white for HD and grey for SD, its right end at "right" and its
// middle at y, "h" high. "dark": on a row that is itself bright. The place where it begins.
internal fun Pen.quality(t: String, right: Float, y: Float, h: Float, dark: Boolean = false): Float {
    if (t.isEmpty()) return right
    val w = h * 1.95f
    val l = right - w
    val top = t == "4K" || t == "FHD"
    val (a, b) = when {
        dark -> 0xFF1B2352.toInt() to 0xFF0A0F2C.toInt()
        top -> 0xFFFFE45C.toInt() to 0xFFF5AE00.toInt()
        t == "HD" -> 0xFFFFFFFF.toInt() to 0xFFCBD6EA.toInt()
        else -> 0xFF7C8598.toInt() to 0xFF555D70.toInt()
    }
    box(l, y - h / 2, right, y + h / 2, h * .28f, a, b, edge = 0x59000000, ew = h * .05f)
    text(t, l + w / 2, y, h * .68f, if (dark) (if (top) 0xFFFFE066.toInt() else 0xFFFFFFFF.toInt()) else if (top || t == "HD") 0xFF14142B.toInt() else 0xFFFFFFFF.toInt(), true, 0)
    return l
}
