package com.hawez.iptv

import android.content.pm.ActivityInfo
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.TextWatcher
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

// The parts of the phone look (PhoneLook.kt), as in samples 1 (Classic Glass) and 5 (Liquid Glass): the bar at the
// top, the search field, the channel on air, the list and the buttons at the bottom.

internal fun PhoneLook.text(s: String, sp: Float, color: Int, bold: Boolean = false): TextView {
    val t = TextView(a)
    t.text = s
    t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
    t.setTextColor(color)
    if (bold) t.typeface = Typeface.DEFAULT_BOLD
    t.isSingleLine = true
    t.ellipsize = TextUtils.TruncateAt.END
    t.includeFontPadding = false
    t.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
    return t
}

internal fun PhoneLook.shape(fill: Int, r: Float, edge: Int = 0, w: Float = 1f) = GradientDrawable().also {
    it.setColor(fill)
    it.cornerRadius = px(r).toFloat()
    if (edge != 0) it.setStroke(maxOf(1, px(w)), edge)
}

internal fun PhoneLook.at(w: Int, h: Int, x: Int, y: Int) = FrameLayout.LayoutParams(w, h, Gravity.TOP or Gravity.LEFT).also {
    it.leftMargin = x
    it.topMargin = y
}

// A round button with a drawing in it.
internal fun PhoneLook.button(kind: Int, size: Float, back: Int, edge: Int, act: () -> Unit): FrameLayout {
    val b = FrameLayout(a)
    b.background = shape(back, size / 2, edge)
    b.addView(Glyph(a, kind), FrameLayout.LayoutParams(px(20f), px(20f), Gravity.CENTER))
    b.setOnClickListener { act() }
    return b
}

// Over the picture: "live" in its corner; on Classic Glass also the programme and the channel at the
// bottom for a few seconds after each change, and how far the programme has gone.
internal fun PhoneLook.cardOver(cw: Int, ch: Int, cx: Int, cy: Int) {
    val over = FrameLayout(a)
    ui.addView(over, at(cw, ch, cx, cy))
    live.background = shape(0xFFE0263B.toInt(), 11f)
    live.setPadding(px(10f), px(4f), px(10f), px(4f))
    live.visibility = View.GONE
    over.addView(live, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.LEFT).also { it.setMargins(px(12f), px(12f), 0, 0) })
    if (glass) return
    val shade = View(a)
    shade.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x00040A22, 0xEB040A22.toInt()))
    info.addView(shade, FrameLayout.LayoutParams(-1, ch * 55 / 100, Gravity.BOTTOM))
    val col = LinearLayout(a)
    col.orientation = LinearLayout.VERTICAL
    col.layoutDirection = dir
    col.addView(title, LinearLayout.LayoutParams(-1, -2))
    col.addView(sub, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(4f) })
    info.addView(col, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).also { it.setMargins(px(16f), 0, px(16f), px(14f)) })
    over.addView(info, FrameLayout.LayoutParams(-1, -1))
    bar.layoutDirection = dir
    over.addView(bar, FrameLayout.LayoutParams(-1, px(3f), Gravity.BOTTOM))
}

// Classic Glass: the Hawez mark and name, and the buttons for searching and for the categories.
internal fun PhoneLook.header(): View {
    val box = FrameLayout(a)
    val row = LinearLayout(a)
    row.layoutDirection = dir
    row.gravity = Gravity.CENTER_VERTICAL
    val mark = ImageView(a)
    mark.setImageResource(R.drawable.logo_h)
    mark.scaleType = ImageView.ScaleType.FIT_CENTER
    row.addView(mark, LinearLayout.LayoutParams(px(30f), px(28f)))
    val name = SpannableString("Hawez HD")
    name.setSpan(ForegroundColorSpan(0xFFFFD400.toInt()), 6, 8, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    val t = text("", 21f, Color.WHITE, true)
    t.text = name
    row.addView(t, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(10f) })
    row.addView(button(Glyph.SEARCH, 42f, 0x24FFFFFF, 0x47FFFFFF) { openSearch() }, LinearLayout.LayoutParams(px(42f), px(42f)))
    row.addView(button(Glyph.GRID, 42f, 0x24FFFFFF, 0x47FFFFFF) { closeSearch(); a.showPackages() },
        LinearLayout.LayoutParams(px(42f), px(42f)).also { it.marginStart = px(10f) })
    box.addView(row, FrameLayout.LayoutParams(-1, -1))
    val find = findBox(0x29FFFFFF, 0x59FFFFFF)
    find.visibility = View.GONE
    box.addView(find, FrameLayout.LayoutParams(-1, -1))
    logoRow = row
    findRow = find
    return box
}

// The search field: what is typed is looked for among all the channels.
internal fun PhoneLook.findBox(back: Int, edge: Int): View {
    val row = LinearLayout(a)
    row.layoutDirection = dir
    row.gravity = Gravity.CENTER_VERTICAL
    row.background = shape(back, 23f, edge)
    row.setPaddingRelative(px(16f), 0, px(8f), 0)
    row.addView(Glyph(a, Glyph.SEARCH).also { it.color = 0xD9FFFFFF.toInt() }, LinearLayout.LayoutParams(px(19f), px(19f)))
    search.hint = say("گەڕان بۆ کەناڵ...", "ابحث عن قناة...", "Search channels...")
    search.setHintTextColor(0x99FFFFFF.toInt())
    search.setTextColor(Color.WHITE)
    search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
    search.background = null
    search.isSingleLine = true
    search.setPadding(px(10f), 0, px(10f), 0)
    search.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, af: Int) {}
        override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
        override fun afterTextChanged(s: Editable?) = typed(s?.toString()?.trim() ?: "")
    })
    row.addView(search, LinearLayout.LayoutParams(0, -1, 1f))
    val x = FrameLayout(a)
    x.addView(Glyph(a, Glyph.CLOSE).also { it.color = 0xD9FFFFFF.toInt() }, FrameLayout.LayoutParams(px(18f), px(18f), Gravity.CENTER))
    x.setOnClickListener { closeSearch() }
    row.addView(x, LinearLayout.LayoutParams(px(36f), px(36f)))
    return row
}

// Liquid Glass: the channel on air under the picture, with stop and go, the sound and the full picture.
internal fun PhoneLook.mini(): View {
    val row = LinearLayout(a)
    row.layoutDirection = dir
    row.gravity = Gravity.CENTER_VERTICAL
    row.background = shape(0x29FFFFFF, 22f, 0x6BFFFFFF)
    row.setPadding(px(8f), 0, px(8f), 0)
    val go = FrameLayout(a)
    go.background = shape(Color.WHITE, 20f)
    for (g in listOf(pause, play)) { g.color = 0xFF1C3E96.toInt(); go.addView(g, FrameLayout.LayoutParams(px(15f), px(15f), Gravity.CENTER)) }
    go.setOnClickListener { a.exo()?.let { it.playWhenReady = !it.playWhenReady }; states() }
    row.addView(go, LinearLayout.LayoutParams(px(40f), px(40f)))
    val col = LinearLayout(a)
    col.orientation = LinearLayout.VERTICAL
    col.addView(title, LinearLayout.LayoutParams(-1, -2))
    col.addView(sub, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(3f) })
    row.addView(col, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(12f); it.marginEnd = px(6f) })
    val vol = FrameLayout(a)
    for (g in listOf(sound, mute)) vol.addView(g, FrameLayout.LayoutParams(px(21f), px(21f), Gravity.CENTER))
    vol.setOnClickListener { a.exo()?.let { it.volume = if (it.volume > 0f) 0f else 1f }; states() }
    row.addView(vol, LinearLayout.LayoutParams(px(40f), px(40f)))
    val full = FrameLayout(a)
    full.addView(Glyph(a, Glyph.FULL), FrameLayout.LayoutParams(px(20f), px(20f), Gravity.CENTER))
    full.setOnClickListener { turn(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE) }
    row.addView(full, LinearLayout.LayoutParams(px(40f), px(40f)))
    return row
}

internal fun PhoneLook.listArea(w: Int, y: Int) {
    list.layoutDirection = dir
    list.itemAnimator = null
    list.adapter = adapter
    list.clipToPadding = false
    list.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
        override fun onChildViewAttachedToWindow(view: View) = Fonts.watch(view)
        override fun onChildViewDetachedFromWindow(view: View) {}
    })
    if (glass) {
        list.layoutManager = GridLayoutManager(a, 2)
        list.setPadding(px(11f), 0, px(11f), px(96f))
        ui.addView(list, at(w, -1, 0, y))
    } else {
        list.layoutManager = LinearLayoutManager(a)
        list.setPadding(px(8f), px(8f), px(8f), px(130f))
        val card = FrameLayout(a)
        card.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x29FFFFFF, 0x0DFFFFFF)).also {
            it.cornerRadius = px(28f).toFloat()
            it.setStroke(maxOf(1, px(1.5f)), 0x4DFFFFFF)
        }
        card.addView(list, FrameLayout.LayoutParams(-1, -1))
        ui.addView(card, at(w - px(24f), -1, px(12f), y).also { it.bottomMargin = -px(40f) })
    }
}

// The buttons at the bottom: the channels, sport, radio, favourites, Settings.
internal fun PhoneLook.navBar(): View {
    val bar = LinearLayout(a)
    bar.layoutDirection = dir
    bar.gravity = Gravity.CENTER_VERTICAL
    if (glass) bar.background = shape(0x2EFFFFFF, 31f, 0x73FFFFFF)
    else bar.background = shape(0xE0091436.toInt(), 26f, 0x3DFFFFFF)
    bar.elevation = px(10f).toFloat()
    val names = listOf(say("سەرەکی", "الرئيسية", "Home"), say("وەرزش", "رياضة", "Sport"), say("ڕادیۆ", "راديو", "Radio"),
        say("دڵخواز", "المفضلة", "Favourites"), say("ڕێکخستن", "الإعدادات", "Settings"))
    val kinds = intArrayOf(Glyph.HOME, Glyph.SPORT, Glyph.RADIO, Glyph.HEART, Glyph.SETTINGS)
    for (i in 0 until 5) {
        val g = Glyph(a, kinds[i])
        val item: View
        if (glass) {
            val f = FrameLayout(a)
            f.addView(g, FrameLayout.LayoutParams(px(22f), px(22f), Gravity.CENTER))
            val cell = FrameLayout(a)
            cell.addView(f, FrameLayout.LayoutParams(px(48f), px(48f), Gravity.CENTER))
            bar.addView(cell, LinearLayout.LayoutParams(0, -1, 1f))
            navs.add(Pair(g, f))
            item = cell
        } else {
            val col = LinearLayout(a)
            col.orientation = LinearLayout.VERTICAL
            col.gravity = Gravity.CENTER
            col.addView(g, LinearLayout.LayoutParams(px(22f), px(22f)))
            val t = text(names[i], 11f, Color.WHITE)
            t.textAlignment = View.TEXT_ALIGNMENT_CENTER
            col.addView(t, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(4f) })
            bar.addView(col, LinearLayout.LayoutParams(0, -1, 1f))
            navs.add(Pair(g, t))
            item = col
        }
        item.contentDescription = names[i]
        item.setOnClickListener { nav(i) }
    }
    return bar
}
