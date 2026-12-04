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

    fun parse(text: String, defaultGroup: String): List<Channel> {
        val out = ArrayList<Channel>()
        var name: String? = null
        var logo = ""
        var group = ""
        var radio = false
        for (raw in text.lineSequence()) {
            val s = raw.trim()
            if (s.isEmpty()) continue
            if (s.startsWith("#EXTINF")) {
                name = s.substringAfterLast(",").trim()
                logo = logoRe.find(s)?.groupValues?.get(1) ?: ""
                group = groupRe.find(s)?.groupValues?.get(1) ?: ""
                radio = radioRe.containsMatchIn(s)
            } else if (!s.startsWith("#") && name != null) {
                out.add(Channel(name, s, logo, group.ifEmpty { defaultGroup }, radio))
                name = null
            }
        }
        return out
    }
}
