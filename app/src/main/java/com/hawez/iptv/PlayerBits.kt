package com.hawez.iptv

import android.view.View
import android.view.ViewGroup
import android.widget.ImageView

// Small parts of the player's screen (PlayerScreen.kt), kept apart so that each file stays short enough to paste
// whole: the space beside a picture, the Hawez mark, a channel's own logo, the name of a picture's size, and which
// of a channel's links to play.

// The empty space beside (first) and above (second) a picture fitted, centred, into a box (pixels).
fun pictureGap(boxW: Int, boxH: Int, picW: Float, picH: Float): Pair<Int, Int> {
    if (boxW <= 0 || boxH <= 0 || picW <= 0f || picH <= 0f) return Pair(0, 0)
    val scale = minOf(boxW / picW, boxH / picH)
    return Pair(((boxW - picW * scale) / 2).toInt(), ((boxH - picH * scale) / 2).toInt())
}

// Puts the Hawez mark (logo_h) small, in the top right corner of the screen, close to its edge. It is not seen until a
// channel starts to play (flashMark).
// "own" is a picture named my_logo, when the app has one.
fun showWatermark(image: ImageView, own: Int, dp: Float) {
    image.setImageResource(if (own != 0) own else R.drawable.logo_h)
    (image.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
        it.topMargin = (7 * dp).toInt()
        it.rightMargin = (14 * dp).toInt()
        image.layoutParams = it
    }
    image.visibility = View.INVISIBLE
}

// A channel has begun to play: the Hawez mark comes softly, stays as long as the channel card does (Settings) and goes.
fun flashMark(mark: View) {
    (mark.tag as? Runnable)?.let { mark.removeCallbacks(it) }
    val go = Runnable { mark.animate().alpha(0f).setDuration(600).withEndAction { mark.visibility = View.INVISIBLE }.start() }
    mark.tag = go
    mark.animate().cancel()
    if (mark.visibility != View.VISIBLE) mark.alpha = 0f
    mark.visibility = View.VISIBLE
    mark.animate().alpha(0.85f).setDuration(400).withEndAction(null).start()
    mark.postDelayed(go, SettingsScreen.infoMs(mark.context))
}

// How far a channel's own logo stays from the top or the bottom of the screen (pixels); "gap" is the space
// beside and above the picture. A logo that would touch the Hawez mark (top right corner) goes below it.
fun markEdge(pos: String, gap: Pair<Int, Int>, dp: Float): Int {
    val edge = gap.second + (12 * dp).toInt()
    val touches = pos == "tr" && gap.first < 28 * dp && gap.second < 20 * dp
    return if (touches) maxOf(edge, (32 * dp).toInt()) else edge
}

// How the size of a picture is written in the info bar: "1080p" (style "p"), or a name such as FHD.
fun resolutionLabel(width: Int, height: Int, style: String): String {
    if (width <= 0 || height <= 0) return ""
    if (style == "p") return height.toString() + "p"
    return when {
        width >= 3800 || height >= 2000 -> "4K"
        width >= 2500 || height >= 1400 -> "2K"
        width >= 1900 || height >= 1000 -> "FHD"
        width >= 1200 || height >= 700 -> "HD"
        else -> "SD"
    }
}

// Which link of a channel to play: its own link first, then its backups in turn,
// and round to the first again after the last.
class LinkTurn(private val links: List<String>) {
    private var at = 0
    private var failed = 0

    val current: String get() = links[at]

    // The link in use has failed after playing for "playedMs" (0 when it never played).
    // Moves on to the next link, or returns false when every link has failed in a row.
    fun next(playedMs: Long): Boolean {
        // A link that played well for a while starts the count again.
        if (playedMs > 10_000) failed = 0
        failed++
        if (failed >= links.size) {
            failed = 0
            return false
        }
        at = (at + 1) % links.size
        return true
    }
}
