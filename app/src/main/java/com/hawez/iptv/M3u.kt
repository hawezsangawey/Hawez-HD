package com.hawez.iptv

data class Channel(
    val name: String,
    val url: String,
    val logo: String,
    val group: String,
    val radio: Boolean = false,
    // The owner's own logo drawn over the picture: image link, corner (tl, tr, bl, br) and size (s, m, l).
    val mark: String = "",
    val markPos: String = "",
    val markSize: String = "",
    // Backup links for the same channel, tried in turn when the link before fails.
    val alts: List<String> = emptyList()
)

object Store {
    var list: List<Channel> = emptyList()
    var index: Int = 0
}

object M3u {
    private val logoRe = Regex("tvg-logo=\"([^\"]*)\"")
    private val groupRe = Regex("group-title=\"([^\"]*)\"")
    // radio="true" marks a radio station. The admin panel writes it.
    private val radioRe = Regex("radio=\"(true|1)\"", RegexOption.IGNORE_CASE)
    private val markRe = Regex("hz-mark=\"([^\"]*)\"")
    private val posRe = Regex("hz-pos=\"([^\"]*)\"")
    private val sizeRe = Regex("hz-size=\"([^\"]*)\"")
    private const val BG = "#HAWEZ-RADIO-BG:"
    // A backup link: a line between the channel's #EXTINF line and its own link. The admin panel writes it.
    private const val ALT = "#HAWEZ-ALT:"

    // The picture shown behind radio stations. It comes from the list's
    // "#HAWEZ-RADIO-BG:" line, which the admin panel writes. Empty = no picture.
    @Volatile
    var radioBg = ""
        private set

    fun parse(text: String, defaultGroup: String): List<Channel> {
        val out = ArrayList<Channel>()
        var name: String? = null
        var logo = ""
        var group = ""
        var radio = false
        var mark = ""
        var pos = ""
        var size = ""
        var alts = ArrayList<String>()
        var bg = ""
        for (raw in text.lineSequence()) {
            val s = raw.trim()
            if (s.isEmpty()) continue
            if (s.startsWith(BG)) {
                bg = s.substring(BG.length).trim()
            } else if (s.startsWith("#EXTINF")) {
                name = s.substringAfterLast(",").trim()
                logo = logoRe.find(s)?.groupValues?.get(1) ?: ""
                group = groupRe.find(s)?.groupValues?.get(1) ?: ""
                radio = radioRe.containsMatchIn(s)
                mark = markRe.find(s)?.groupValues?.get(1)?.trim() ?: ""
                pos = posRe.find(s)?.groupValues?.get(1) ?: ""
                size = sizeRe.find(s)?.groupValues?.get(1) ?: ""
                alts = ArrayList()
            } else if (s.startsWith(ALT)) {
                val u = s.substring(ALT.length).trim()
                if (name != null && u.isNotEmpty()) alts.add(u)
            } else if (!s.startsWith("#") && name != null) {
                out.add(Channel(name, s, logo, group.ifEmpty { defaultGroup }, radio, mark, pos, size, alts))
                name = null
            }
        }
        radioBg = bg
        return out
    }
}
