package com.hawez.iptv

import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout

// Where a channel's own logo goes on the picture, as the panel says (hz-pos): in a corner ("tl", "tr", "bl",
// "br"), or placed by hand: "x,y", where its top left corner is, in hundredths of the picture's width and height.
// "width" is the logo's width, "gap" the bars beside and above the picture, "boxW" and "boxH" the size of the
// place the picture is shown in.
fun markPlace(pos: String, width: Int, gap: Pair<Int, Int>, boxW: Int, boxH: Int, dp: Float): FrameLayout.LayoutParams {
    val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    val hand = markAt(pos)
    if (hand != null) {
        val lp = FrameLayout.LayoutParams(width, wrap, Gravity.TOP or Gravity.LEFT)
        val across = maxOf(0, boxW - 2 * gap.first)
        val down = maxOf(0, boxH - 2 * gap.second)
        lp.setMargins(gap.first + (hand.first * across).toInt(), gap.second + (hand.second * down).toInt(), 0, 0)
        return lp
    }
    val corner = if (pos.length == 2) pos else "tl"
    val gravity = (if (corner[0] == 'b') Gravity.BOTTOM else Gravity.TOP) or
        (if (corner[1] == 'r') Gravity.RIGHT else Gravity.LEFT)
    val side = gap.first + (14 * dp).toInt()
    val edge = markEdge(corner, gap, dp)
    val lp = FrameLayout.LayoutParams(width, wrap, gravity)
    lp.setMargins(side, edge, side, edge)
    return lp
}

// A place by hand ("x,y" in hundredths) as two parts of one, each from 0 to 1; null for a corner or nonsense.
fun markAt(pos: String): Pair<Float, Float>? {
    val p = pos.split(",")
    if (p.size != 2) return null
    val x = p[0].trim().toFloatOrNull() ?: return null
    val y = p[1].trim().toFloatOrNull() ?: return null
    if (x.isNaN() || y.isNaN()) return null
    return Pair(x.coerceIn(0f, 100f) / 100f, y.coerceIn(0f, 100f) / 100f)
}
