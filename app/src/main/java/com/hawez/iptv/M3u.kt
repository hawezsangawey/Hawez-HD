package com.hawez.iptv

data class Channel(val name: String, val url: String, val logo: String, val group: String)

object Store {
    var list: List<Channel> = emptyList()
    var index: Int = 0
}

object M3u {
    private val logoRe = Regex("tvg-logo=\"([^\"]*)\"")
    private val groupRe = Regex("group-title=\"([^\"]*)\"")

    fun parse(text: String, defaultGroup: String): List<Channel> {
        val out = ArrayList<Channel>()
        var name: String? = null
        var logo = ""
        var group = ""
        for (raw in text.lineSequence()) {
            val s = raw.trim()
            if (s.isEmpty()) continue
            if (s.startsWith("#EXTINF")) {
                name = s.substringAfterLast(",").trim()
                logo = logoRe.find(s)?.groupValues?.get(1) ?: ""
                group = groupRe.find(s)?.groupValues?.get(1) ?: ""
            } else if (!s.startsWith("#") && name != null) {
                out.add(Channel(name, s, logo, group.ifEmpty { defaultGroup }))
                name = null
            }
        }
        return out
    }
}
