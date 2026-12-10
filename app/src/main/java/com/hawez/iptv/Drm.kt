package com.hawez.iptv

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DefaultDrmSessionManagerProvider
import androidx.media3.exoplayer.drm.DrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback

// A channel's DRM, as a list writes it (the way Kodi and other players know it):
//   #KODIPROP:inputstream.adaptive.license_type=clearkey | com.widevine.alpha
//   #KODIPROP:inputstream.adaptive.license_key=KID:KEY  (ClearKey)  or  https://license...  (a license server)
// or after the link itself: link|drmScheme=clearkey&drmLicense=KID:KEY. The admin panel writes the first way.

// The kind of DRM named in a list: "clearkey", "widevine" or "" (none, or one the app cannot play).
fun drmKind(s: String): String {
    val t = s.trim().lowercase()
    return when {
        t.isEmpty() -> ""
        "clearkey" in t || "org.w3.clearkey" in t -> "clearkey"
        "widevine" in t || t == "wv" -> "widevine"
        else -> ""
    }
}

// A key written as hex (32 letters, with or without dashes) or already in base64: as ClearKey wants it
// (base64url, without "="). Null when it is neither.
fun keyB64(s: String): String? {
    val h = s.trim().replace("-", "")
    if (h.length == 32 && h.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
        val b = ByteArray(16) { i -> h.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        return b64url(b)
    }
    val t = s.trim().replace('+', '-').replace('/', '_').trimEnd('=')
    return if (t.length == 22 && t.all { it.isLetterOrDigit() || it == '-' || it == '_' }) t else null
}

// Bytes in base64url, without "=" at the end.
fun b64url(b: ByteArray): String {
    val abc = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    val sb = StringBuilder()
    var i = 0
    while (i < b.size) {
        val n = (b[i].toInt() and 255 shl 16) or ((if (i + 1 < b.size) b[i + 1].toInt() and 255 else 0) shl 8) or (if (i + 2 < b.size) b[i + 2].toInt() and 255 else 0)
        val k = minOf(3, b.size - i) + 1
        for (j in 0 until k) sb.append(abc[(n shr (18 - 6 * j)) and 63])
        i += 3
    }
    return sb.toString()
}

// The KID:KEY pairs of a ClearKey channel: "kid:key", several split by commas or spaces, or {"kid":"key",...}.
fun clearKeyPairs(lic: String): List<Pair<String, String>> {
    val t = lic.trim()
    val raw = if (t.startsWith("{")) {
        Regex("\"([0-9A-Za-z_+/=-]+)\"\\s*:\\s*\"([0-9A-Za-z_+/=-]+)\"").findAll(t).map { Pair(it.groupValues[1], it.groupValues[2]) }.toList()
    } else {
        t.split(Regex("[,;\\s]+")).mapNotNull { p -> val i = p.indexOf(':'); if (i <= 0) null else Pair(p.substring(0, i), p.substring(i + 1)) }
    }
    return raw.mapNotNull { (k, v) -> val a = keyB64(k); val b = keyB64(v); if (a == null || b == null) null else Pair(a, b) }
}

// The answer a ClearKey licence server would give, made here from the keys.
fun clearKeyAnswer(pairs: List<Pair<String, String>>): String =
    "{\"keys\":[" + pairs.joinToString(",") { "{\"kty\":\"oct\",\"kid\":\"" + it.first + "\",\"k\":\"" + it.second + "\"}" } + "],\"type\":\"temporary\"}"

// A licence server's address and the headers it wants: "https://...|Header=value&Other=value".
fun licenceServer(lic: String): Pair<String, Map<String, String>> {
    val url = lic.substringBefore('|').trim()
    val heads = lic.substringAfter('|', "").split('&').mapNotNull { p ->
        val k = p.substringBefore('=').trim()
        if (k.isEmpty() || !p.contains('=')) null else Pair(k, p.substringAfter('=').trim())
    }.toMap()
    return Pair(url, heads)
}

// What the player is given for a link of a channel: the link alone, or with its DRM. A link that does not say what
// it is in its address goes with what it was found to be (Kinds.kt).
@OptIn(UnstableApi::class)
fun mediaItem(link: String, c: Channel?): MediaItem {
    val b = MediaItem.Builder().setUri(link)
    Kinds.mime(link)?.let { b.setMimeType(it) }
    if (c == null || c.drm.isEmpty() || c.lic.isBlank()) return b.build()
    val server = c.lic.trim().startsWith("http", true)
    if (c.drm == "clearkey" && !server) {
        val pairs = clearKeyPairs(c.lic)
        // The keys travel with the item to the DRM picker below; the licence comes from here, not from a server.
        if (pairs.isNotEmpty()) b.setDrmConfiguration(MediaItem.DrmConfiguration.Builder(C.CLEARKEY_UUID).build()).setTag(clearKeyAnswer(pairs))
        return b.build()
    }
    if (!server) return b.build()
    val (url, heads) = licenceServer(c.lic)
    val d = MediaItem.DrmConfiguration.Builder(if (c.drm == "clearkey") C.CLEARKEY_UUID else C.WIDEVINE_UUID).setLicenseUri(url)
    if (heads.isNotEmpty()) d.setLicenseRequestHeaders(heads)
    return b.setDrmConfiguration(d.build()).build()
}

// Chooses the DRM for each item: ClearKey keys written in the list are answered here; a licence server is asked
// through the same connections as the channel (its User-Agent and Referer).
@OptIn(UnstableApi::class)
class DrmPicker(http: DataSource.Factory) : DrmSessionManagerProvider {
    private val usual = DefaultDrmSessionManagerProvider().also { it.setDrmHttpDataSourceFactory(http) }

    override fun get(item: MediaItem): DrmSessionManager {
        val keys = item.localConfiguration?.tag as? String
        if (keys != null && keys.startsWith("{\"keys\"")) {
            return DefaultDrmSessionManager.Builder()
                .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                .build(LocalMediaDrmCallback(keys.toByteArray(Charsets.UTF_8)))
        }
        return usual.get(item)
    }
}
