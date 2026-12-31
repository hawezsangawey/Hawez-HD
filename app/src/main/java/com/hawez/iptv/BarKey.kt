package com.hawez.iptv

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

// Two parts of the card with the keys (InfoKeys.kt), kept here so that its file stays short enough to paste whole.

// "S", its bar and the number after it, a line of its own in "col", as under the channel list.
internal fun meterRow(a: Activity, col: LinearLayout, s: String, bar: Segments, big: Boolean): TextView {
    val d = a.resources.displayMetrics.density
    fun px(tv: Float, phone: Float) = ((if (big) tv else phone) * d).toInt()
    fun text(t: String) = TextView(a).also {
        it.text = t
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (big) 14f else 11f)
        it.setTextColor(Color.WHITE)
        it.includeFontPadding = false
        it.maxLines = 1
    }
    val r = LinearLayout(a)
    r.gravity = Gravity.CENTER_VERTICAL
    r.addView(text(s).also { it.typeface = Typeface.DEFAULT_BOLD }, LinearLayout.LayoutParams(px(18f, 14f), -2))
    r.addView(View(a).also { it.background = bar }, LinearLayout.LayoutParams(0, px(8f, 6f), 1f))
    val t = text("")
    t.gravity = Gravity.END
    r.addView(t, LinearLayout.LayoutParams(px(46f, 34f), -2))
    col.addView(r, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, -2).also { if (col.childCount > 0) it.topMargin = px(5f, 4f) })
    return t
}

// The keys this card (and InfoGold) names, while a channel fills the screen with it: green makes the channel a favourite or
// not, yellow opens Multi-View (or the sound and the subtitles, when Multi-View is off in Settings → Features).
// With any other card, in the list, in Edit mode, and for every other key, the keys do as before (MainActivity).
fun MainActivity.barKey(e: KeyEvent): Boolean {
    val k = e.keyCode
    if (k != KeyEvent.KEYCODE_PROG_GREEN && k != KeyEvent.KEYCODE_PROG_YELLOW) return false
    // In Edit mode the keys are its own (Editor.kt), though its screen hides the list.
    if (editMode) return false
    if (Looks.barOf(this) !in listOf("keys", "gold")) return false
    if (findViewById<View?>(R.id.panel)?.visibility == View.VISIBLE) return false
    val c = onAir() ?: return false
    if (k == KeyEvent.KEYCODE_PROG_GREEN) {
        val i = placeIn(shown, c)
        if (i < 0) return false
        fav(i)
        InfoKeys.now?.get()?.marks()
        InfoGold.now?.get()?.marks()
    } else if (Features.on(this, Features.MULTI)) MultiView.show(this, shown) { playChannel(it) }
    else TrackMenu.show(this, exo())
    return true
}
