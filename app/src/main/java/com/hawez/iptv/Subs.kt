package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.ViewGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import androidx.media3.ui.SubtitleView

// The look of the subtitles: their size, colour, what is behind them, their edge and their place, chosen on their page
// (SubsPage.kt) and kept in "kurdtv": sub_size, sub_color, sub_back, sub_edge, sub_pos (each the place in its list here).
// While nothing was chosen they stay as the player draws them: white on black, at the bottom, with a channel's own colours.
// Subtitles that come as pictures (DVB, PGS), or are in the picture itself, cannot be changed.
@OptIn(UnstableApi::class)
object Subs {
    val KEYS = listOf("sub_size", "sub_color", "sub_back", "sub_edge", "sub_pos")
    // The first of each when nothing was chosen.
    private val START = listOf(1, 0, 2, 0, 0)
    private val SIZES = listOf(.042f, .0533f, .068f, .085f)
    val COLORS = listOf(Color.WHITE, 0xFFFFE066.toInt(), 0xFF19D3FF.toInt(), 0xFF2EE59D.toInt(), 0xFFFF9DCB.toInt())
    private val BACKS = listOf(Color.TRANSPARENT, 0x8C000000.toInt(), Color.BLACK)
    private val EDGES = listOf(CaptionStyleCompat.EDGE_TYPE_NONE, CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW, CaptionStyleCompat.EDGE_TYPE_OUTLINE)
    // How far above the bottom, as a part of the picture's height.
    private val PLACES = listOf(.08f, .2f, .78f)

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    fun now(c: Context, i: Int) = prefs(c).getInt(KEYS[i], START[i])
    fun set(c: Context, i: Int, v: Int) = prefs(c).edit().putInt(KEYS[i], v).apply()
    fun forget(c: Context) = prefs(c).edit().also { e -> KEYS.forEach { e.remove(it) } }.apply()

    fun put(view: PlayerView) { view.subtitleView?.let { put(it) } }

    fun put(s: SubtitleView) {
        val c = s.context
        val own = KEYS.any { prefs(c).contains(it) }
        s.setApplyEmbeddedStyles(!own)
        s.setApplyEmbeddedFontSizes(!own)
        if (!own) {
            s.setUserDefaultStyle()
            s.setUserDefaultTextSize()
            s.setBottomPaddingFraction(PLACES[0])
            return
        }
        s.setStyle(CaptionStyleCompat(COLORS[now(c, 1).coerceIn(COLORS.indices)], BACKS[now(c, 2).coerceIn(BACKS.indices)], Color.TRANSPARENT,
            EDGES[now(c, 3).coerceIn(EDGES.indices)], Color.BLACK, null))
        s.setFractionalTextSize(SIZES[now(c, 0).coerceIn(SIZES.indices)])
        s.setBottomPaddingFraction(PLACES[now(c, 4).coerceIn(PLACES.indices)])
    }

    // On every picture of this screen, at once.
    fun apply(a: Activity) = look(a.window.decorView)
    private fun look(v: View) {
        if (v is PlayerView) put(v)
        else if (v is ViewGroup) for (i in 0 until v.childCount) look(v.getChildAt(i))
    }
}
