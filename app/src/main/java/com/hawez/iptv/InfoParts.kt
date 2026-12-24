package com.hawez.iptv

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

// The small parts the channel card (InfoKeys.kt) is built of: its texts, frames, labels and the keys of the remote.
abstract class InfoParts(protected val a: Activity) {
    protected val dp = a.resources.displayMetrics.density
    protected val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480
    protected val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    protected val skin = Looks.now(a)

    protected fun px(v: Float) = (v * dp).toInt()
    protected fun sz(tv: Float, phone: Float) = if (big) tv else phone

    protected fun text(sp: Float, color: Int, bold: Boolean = false, s: String = ""): TextView {
        val t = TextView(a)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(color)
        t.maxLines = 1
        t.ellipsize = TextUtils.TruncateAt.END
        t.includeFontPadding = false
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(t)
        return t
    }

    protected fun round(fill: Int, r: Float, stroke: Int? = null) = GradientDrawable().also {
        it.setColor(fill)
        it.cornerRadius = r * dp
        if (stroke != null) it.setStroke(px(1f), stroke)
    }

    protected fun row(): LinearLayout {
        val r = LinearLayout(a)
        r.orientation = LinearLayout.HORIZONTAL
        r.gravity = Gravity.CENTER_VERTICAL
        return r
    }

    protected fun at(start: Float) = LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = px(start) }
    protected fun add(r: LinearLayout, v: View, start: Float) = r.addView(v, at(start))
    protected fun grow() = LinearLayout.LayoutParams(0, wrap, 1f)

    // A label of the picture or the sound: lit (the channel has it) or pale.
    protected fun label(s: String): TextView {
        val t = text(sz(11f, 9f), Color.WHITE, true, s)
        t.setPadding(px(5f), px(2f), px(5f), px(2f))
        light(t, false)
        return t
    }

    protected fun light(t: TextView, on: Boolean, gold: Boolean = false) {
        t.background = if (on) round(if (gold) skin.accent else 0xEBFFFFFF.toInt(), 6f)
        else round(Color.TRANSPARENT, 6f, 0x38FFFFFF)
        t.setTextColor(if (on) skin.ink else 0x61FFFFFF)
    }

    // A word in a thin frame, beside the name.
    protected fun chip() = text(sz(13f, 10f), Color.WHITE).also {
        it.background = round(Color.TRANSPARENT, 7f, 0x66FFFFFF)
        it.setPadding(px(8f), px(3f), px(8f), px(3f))
        it.visibility = View.GONE
    }

    // A key of the remote as it looks: framed, with its name on it.
    protected fun cap(s: String, color: Int = Color.WHITE): TextView {
        val t = text(11f, color, true, s)
        t.gravity = Gravity.CENTER
        t.minWidth = px(22f)
        t.background = round(0x1FFFFFFF, 5f, color and 0x00FFFFFF or (0x99 shl 24))
        t.setPadding(px(5f), px(2f), px(5f), px(2f))
        return t
    }

    protected fun hint(r: LinearLayout, key: TextView, what: String, start: Float): LinearLayout {
        val h = row()
        h.addView(key)
        add(h, text(13f, 0xE0FFFFFF.toInt(), false, what), 6f)
        add(r, h, start)
        return h
    }
}
