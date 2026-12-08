package com.hawez.iptv

// The ways to reach the seller that the panel can set (the list's "#HAWEZ-CONTACT:" line, M3u.kt), in the order
// the Contact page of Settings shows them: the key in that line, the name, a colour and a short mark.
class ContactKind(val key: String, val name: String, val color: String, val short: String)

val CONTACTS = listOf(
    ContactKind("wa", "WhatsApp", "#25D366", "WA"),
    ContactKind("tg", "Telegram", "#2AABEE", "TG"),
    ContactKind("vb", "Viber", "#7360F2", "VB"),
    ContactKind("ph", "تەلەفۆن", "#FF8A3D", "☎"),
    ContactKind("ig", "Instagram", "#DD2A7B", "IG"),
    ContactKind("fb", "Facebook", "#1877F2", "f"),
    ContactKind("tt", "TikTok", "#111111", "TT"),
    ContactKind("yt", "YouTube", "#FF0000", "YT"),
    ContactKind("sc", "Snapchat", "#E0C800", "SC"),
    ContactKind("web", "ماڵپەڕ", "#3B4A7A", "🌐"),
)

// A number written at home (0750…) becomes an Iraqi one (964750…).
fun intlNumber(raw: String): String {
    val d = raw.filter { it.isDigit() }
    return if (d.startsWith("00")) d.substring(2) else if (d.startsWith("0")) "964" + d.substring(1) else d
}

// A name on a site: what follows its address, or the name itself, without "@" and without a "/" at the end.
private fun handle(raw: String, site: String): String {
    var h = raw.trim().removePrefix("https://").removePrefix("http://").removePrefix("www.")
    val at = h.indexOf(site)
    if (at >= 0) h = h.substring(at + site.length).trimStart('/')
    return h.trimEnd('/').removePrefix("@").substringBefore("?")
}

// What the QR code opens for a way of reaching the seller; null when there is nothing to open.
fun contactLink(key: String, raw: String): String? {
    val r = raw.trim()
    if (r.isEmpty()) return null
    val n = intlNumber(r)
    val link = when (key) {
        "wa" -> if (n.isEmpty()) null else "https://wa.me/$n"
        "vb" -> if (n.isEmpty()) null else "viber://chat?number=%2B$n"
        "ph" -> if (n.isEmpty()) null else "tel:+$n"
        "tg" -> handle(r, "t.me").let { if (it.isEmpty()) null else "https://t.me/$it" }
        "ig" -> handle(r, "instagram.com").let { if (it.isEmpty()) null else "https://instagram.com/$it" }
        "fb" -> handle(r, "facebook.com").let { if (it.isEmpty()) null else "https://facebook.com/$it" }
        "tt" -> handle(r, "tiktok.com").let { if (it.isEmpty()) null else "https://tiktok.com/@" + it.removePrefix("@") }
        "yt" -> handle(r, "youtube.com").let { if (it.isEmpty()) null else "https://youtube.com/" + (if (it.startsWith("@") || it.contains("/")) it else "@$it") }
        "sc" -> handle(r, "snapchat.com/add").let { if (it.isEmpty()) null else "https://snapchat.com/add/$it" }
        "web" -> if (r.startsWith("http://") || r.startsWith("https://")) r else "https://$r"
        else -> null
    }
    // A QR code made here holds 106 letters at most (Qr.kt).
    return if (link == null || link.toByteArray(Charsets.UTF_8).size > 106) null else link
}

// How it is written under the QR code.
fun contactShown(key: String, raw: String): String = when (key) {
    "wa", "vb", "ph" -> "+" + intlNumber(raw)
    "tg", "tt", "sc" -> "@" + handle(raw, when (key) { "tg" -> "t.me"; "tt" -> "tiktok.com"; else -> "snapchat.com/add" }).removePrefix("@")
    else -> raw.trim().removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')
}
