package com.hawez.iptv

// The sound of a channel with several languages: Kurdish first, then Arabic, then English, then the stream's own.
// A language chosen in Settings comes before all of them. Kurdish is written in streams under several codes.
object AudioOrder {
    private val KURDISH = listOf("ku", "ckb", "kmr", "sdh")
    private val USUAL = KURDISH + listOf("ar", "en")

    fun of(chosen: String): Array<String> {
        val first = when (chosen.trim().lowercase()) {
            "" -> emptyList()
            "ku", "ckb", "kmr", "sdh", "kur" -> KURDISH
            else -> listOf(chosen.trim().lowercase())
        }
        return (first + USUAL).distinct().toTypedArray()
    }
}
