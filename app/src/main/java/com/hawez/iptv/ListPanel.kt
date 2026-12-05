package com.hawez.iptv

import android.graphics.Outline
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider

// The channel list's panel: only its rounded card is drawn, with the colours behind it.
// What lies outside the card's curve is cut away, so the picture shows there.
fun roundListPanel(panel: View) {
    val box = panel as? ViewGroup ?: return
    val card = box.getChildAt(box.childCount - 1) ?: return
    val edge = card.layoutParams as? ViewGroup.MarginLayoutParams ?: return
    // The corners of the card, as drawn by glass_panel.xml.
    val curve = 28 * panel.resources.displayMetrics.density
    box.outlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(
                edge.leftMargin, edge.topMargin,
                view.width - edge.rightMargin, view.height - edge.bottomMargin, curve
            )
        }
    }
    box.clipToOutline = true
}
