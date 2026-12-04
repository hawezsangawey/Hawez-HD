package com.hawez.iptv

data class Channel(
    val name: String,
    val url: String,
    val logo: String,
    val group: String,
    val radio: Boolean = false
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
    private const val BG = "#HAWEZ-RADIO-BG:"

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
            } else if (!s.startsWith("#") && name != null) {
                out.add(Channel(name, s, logo, group.ifEmpty { defaultGroup }, radio))
                name = null
            }
        }
        radioBg = bg
        return out
    }
}
