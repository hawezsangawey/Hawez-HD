package com.hawez.iptv

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout

// A small picture of a style for its card in Settings: the picture of a channel behind, and the list and the bar
// of that style over it ("" the usual one, "rich" the capsules, "band" the gold band).
class StyleMini(private val kind: String, private val dp: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun box(b: RectF, l: Float, t: Float, r: Float, bt: Float, fill: Int, rad: Float, edge: Int = 0) {
        val x = RectF(b.left + b.width() * l, b.top + b.height() * t, b.left + b.width() * r, b.top + b.height() * bt)
        p.style = Paint.Style.FILL
        p.color = fill
        canvas?.drawRoundRect(x, rad * dp, rad * dp, p)
        if (edge != 0) {
            p.style = Paint.Style.STROKE
            p.strokeWidth = 1.5f * dp
            p.color = edge
            canvas?.drawRoundRect(x, rad * dp, rad * dp, p)
        }
    }

    private var canvas: Canvas? = null

    override fun draw(c: Canvas) {
        canvas = c
        // A picture of a television screen: as wide as 16 to 9 at most inside the space it is given.
        val b = RectF(bounds)
        val h = minOf(b.height(), b.width() * 9f / 16f)
        b.inset(0f, (b.height() - h) / 2f)
        p.shader = LinearGradient(b.left, b.top, b.right, b.bottom, 0xFF2E7D32.toInt(), 0xFF0F3D17.toInt(), Shader.TileMode.CLAMP)
        c.drawRoundRect(b, 14 * dp, 14 * dp, p)
        p.shader = null
        when (kind) {
            "rich" -> {
                for (k in 0..4) {
                    val t = 0.08f + k * 0.11f
                    if (k == 2) box(b, 0.05f, t, 0.42f, t + 0.1f, 0xFFA04BC0.toInt(), 6f)
                    else box(b, 0.05f, t + 0.015f, 0.34f, t + 0.085f, 0xE6151B3C.toInt(), 5f)
                }
                box(b, 0.04f, 0.68f, 0.34f, 0.93f, 0xFF7A43B8.toInt(), 6f)
                box(b, 0.36f, 0.68f, 0.76f, 0.93f, 0xF0141A3A.toInt(), 6f)
                box(b, 0.78f, 0.68f, 0.96f, 0.93f, 0xF0141A3A.toInt(), 6f)
                box(b, 0.39f, 0.79f, 0.52f, 0.86f, 0xFFFFE066.toInt(), 2f)
            }
            "band" -> {
                box(b, 0.05f, 0.07f, 0.36f, 0.93f, 0xF20B0A08.toInt(), 7f, 0x99D4AF37.toInt())
                for (k in listOf(0.14f, 0.24f, 0.66f, 0.76f)) box(b, 0.08f, k, 0.33f, k + 0.04f, 0x55F5EBD0, 2f)
                box(b, 0.03f, 0.37f, 0.97f, 0.59f, 0xF7000000.toInt(), 14f, 0xFFD4AF37.toInt())
                box(b, 0.07f, 0.43f, 0.15f, 0.53f, 0xFFD4AF37.toInt(), 3f)
            }
            else -> {
                box(b, 0.05f, 0.08f, 0.32f, 0.62f, 0xFF0B2F7A.toInt(), 7f, 0x66FFFFFF)
                box(b, 0.05f, 0.69f, 0.95f, 0.9f, 0xFF1C3E96.toInt(), 7f, 0x66FFFFFF)
                box(b, 0.08f, 0.74f, 0.14f, 0.85f, 0xFFFFE066.toInt(), 2f)
            }
        }
        canvas = null
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// A round sample of a colour: two colours split corner to corner, with a soft shine; a white ring when chosen.
class Orb(private val a: Int, private val b: Int, private val dp: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    var chosen = false

    override fun draw(c: Canvas) {
        val r = RectF(bounds)
        val ring = if (chosen) 4 * dp else 0f
        val o = RectF(r.left + ring + dp, r.top + ring + dp, r.right - ring - dp, r.bottom - ring - dp)
        if (chosen) {
            p.color = Color.WHITE
            c.drawOval(RectF(r.left + dp, r.top + dp, r.right - dp, r.bottom - dp), p)
            p.color = 0xFF0A2268.toInt()
            c.drawOval(RectF(r.left + 3 * dp, r.top + 3 * dp, r.right - 3 * dp, r.bottom - 3 * dp), p)
        }
        c.save()
        val clip = Path()
        clip.addOval(o, Path.Direction.CW)
        c.clipPath(clip)
        p.color = a
        c.drawRect(o, p)
        val half = Path()
        half.moveTo(o.right, o.top)
        half.lineTo(o.right, o.bottom)
        half.lineTo(o.left, o.bottom)
        half.close()
        p.color = b
        c.drawPath(half, p)
        p.shader = RadialGradient(o.left + o.width() * 0.3f, o.top + o.height() * 0.25f, o.width() * 0.6f, 0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        c.drawRect(o, p)
        p.shader = null
        c.restore()
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// Settings → Look, as the gallery: «ستایلێک هەڵبژێرە» with a card for each style (the one in use framed in white,
// the one the remote is on bigger), «ڕەنگ» with a round sample for each colour of «ستایلی بنەڕەت», then the
// language and the other choices of the look.
internal fun SettingsScreen.lookGallery() {
    val style = Style2.of(a)
    fun centre(s: String, top: Float) {
        val t = text(s, 17f, "#D5DEF5")
        t.gravity = Gravity.CENTER
        add(t, top)
    }
    fun row(): LinearLayout {
        val r = LinearLayout(a)
        r.gravity = Gravity.CENTER
        r.clipChildren = false
        r.clipToPadding = false
        r.setPadding(0, px(10f), 0, px(10f))
        return r
    }
    // A choice the remote can stand on: bigger and framed in yellow while it does.
    fun lift(v: View) {
        v.isFocusable = true
        v.isClickable = true
        v.setOnFocusChangeListener { _, has -> v.animate().scaleX(if (has) 1.1f else 1f).scaleY(if (has) 1.1f else 1f).setDuration(150).start() }
    }

    // On a television the list's look and its colour are chosen in the receiver menu → ڕووکارەکان · Skins (RxExtras.kt);
    // a phone, with no such menu, chooses them here.
    if (!PhoneLook.phone(a)) {
        note("شێوە و ڕەنگی لیستی کەناڵەکان لە مێنیووی سەرەکی ← ڕووکارەکان · Skins ـە.")
    } else {
    centre("ستایلێک هەڵبژێرە", 4f)
    val cards = row()
    for ((key, name) in Style2.styles) {
        val on = key == style
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_HORIZONTAL
        val frame = FrameLayout(a)
        frame.setPadding(px(4f), px(4f), px(4f), px(4f))
        focusable(frame, shape(if (on) "#FFFFFF" else "#00000000", 18f), shape(if (on) "#FFFFFF" else "#00000000", 18f, "#FFE066", 3f))
        val pic = View(a)
        pic.background = StyleMini(key, dp)
        frame.addView(pic, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        lift(frame)
        frame.setOnClickListener {
            if (on) return@setOnClickListener
            prefs.edit().putString("style", key).apply()
            onLook()
            again()
        }
        // Every size is given here, so the card keeps its shape (wide, like a television) on every screen.
        val w = px(if (big) 188f else 128f)
        col.addView(frame, LinearLayout.LayoutParams(w, px(if (big) 112f else 78f)))
        val label = text(name, if (on) 17f else 15f, if (on) "#FFFFFF" else "#D5DEF5", on)
        label.gravity = Gravity.CENTER
        label.maxLines = 1
        col.addView(label, lp(w, wrap, 10f))
        cards.addView(col, LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = px(if (big) 18f else 8f); it.marginEnd = px(if (big) 18f else 8f) })
    }
    add(scrollable(cards), 0f)

    centre("ڕەنگ", 10f)
    val orbs = row()
    val now = Looks.now(a).key
    for ((key, name, two) in Looks.offered) {
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_HORIZONTAL
        val dot = View(a)
        val orb = Orb(Color.parseColor(two.first), Color.parseColor(two.second), dp)
        orb.chosen = key == now
        dot.background = orb
        col.addView(dot, LinearLayout.LayoutParams(px(58f), px(58f)))
        val label = text(name, 14f, if (orb.chosen) "#FFFFFF" else "#D5DEF5", orb.chosen)
        label.gravity = Gravity.CENTER
        col.addView(label, lp(wrap, wrap, 6f))
        col.setPadding(px(6f), px(6f), px(6f), px(6f))
        if (style.isEmpty()) {
            focusable(col, shape("#00000000", 16f), shape("#1AFFFFFF", 16f, "#FFE066", 2f))
            lift(col)
            col.setOnClickListener {
                prefs.edit().putString("look", key).apply()
                onLook()
                paint()
                again()
            }
        } else col.alpha = 0.35f
        orbs.addView(col, LinearLayout.LayoutParams(wrap, wrap).also { it.marginStart = px(10f); it.marginEnd = px(10f) })
    }
    add(scrollable(orbs), 0f)
    if (style.isNotEmpty()) {
        val t = text("ڕەنگ تەنها بۆ «ستایلی بنەڕەت»ە؛ ئەم ستایلە ڕەنگی خۆی هەیە.", 13f, "#9FB0D8")
        t.gravity = Gravity.CENTER
        add(t, 0f)
    }

    }

    // The language, and on a phone its own look (PhoneLook.kt), which makes the screen anew.
    langChoice()
    if (PhoneLook.phone(a)) {
        val ph = PhoneLook.STYLES
        val was = prefs.getString("phone_look", "") ?: ""
        val name = when (Lang.code(a)) { "ar" -> "واجهة الهاتف"; "en" -> "Phone look"; else -> "ڕووکاری مۆبایل" }
        add(option(name, ph.map { it.second }, ph.indexOfFirst { it.first == was }.coerceAtLeast(0)) {
            prefs.edit().putString("phone_look", ph[it].first).apply()
            dialog.dismiss()
            a.recreate()
        }, 8f)
    }
    lookRest()
}

// A row that rolls sideways when it is wider than the page (a phone).
private fun SettingsScreen.scrollable(r: LinearLayout): View {
    val roll = HorizontalScrollView(a)
    roll.isHorizontalScrollBarEnabled = false
    roll.isFillViewport = true
    roll.clipChildren = false
    roll.addView(r, android.view.ViewGroup.LayoutParams(fill, wrap))
    return roll
}

// A switch: green with a white knob when on, pale with a white knob when off.
class Toggle(private val dp: Float) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    var on = false

    override fun draw(c: Canvas) {
        val b = RectF(bounds)
        val r = b.height() / 2
        p.color = if (on) 0xFF22C55E.toInt() else 0x4DFFFFFF
        c.drawRoundRect(b, r, r, p)
        p.color = Color.WHITE
        val k = r - 3 * dp
        c.drawCircle(if (on) b.right - r else b.left + r, b.centerY(), k, p)
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// Settings → پلاگینەکان as tiles (sample N2), three to a row (two on a phone): a sign, the name and a switch,
// a short line under them. The tile the remote is on turns yellow; under the tiles, more on what it does.
// OK turns it on or off.
internal fun SettingsScreen.featureTiles(list: List<Features.One>, names: Map<String, Triple<String, String, String>>, says: Map<String, String>, done: (Features.One) -> Unit) {
    val per = if (big) 3 else 2
    val more = text("", 13f, "#D5DEF5")
    more.setPadding(px(12f), px(9f), px(12f), px(9f))
    more.background = shape("#4D000000", 10f)
    more.visibility = View.INVISIBLE
    var line: LinearLayout? = null
    for ((i, f) in list.withIndex()) {
        if (i % per == 0) {
            line = LinearLayout(a)
            add(line, if (i == 0) 4f else 9f)
        }
        val (sign, name, short) = names[f.key] ?: Triple("•", f.name, "")
        val tile = LinearLayout(a)
        tile.orientation = LinearLayout.VERTICAL
        tile.setPadding(px(12f), px(10f), px(12f), px(10f))
        tile.minimumHeight = px(78f)
        val top = LinearLayout(a)
        top.gravity = Gravity.CENTER_VERTICAL
        val icon = text(sign, 20f, "#FFD400", true)
        val t1 = text(name, 15f, "#FFFFFF", true)
        t1.maxLines = 1
        top.addView(icon)
        top.addView(t1, LinearLayout.LayoutParams(0, wrap, 1f).also { it.marginStart = px(8f) })
        val sw = View(a)
        val tg = Toggle(dp)
        tg.on = Features.on(a, f)
        sw.background = tg
        top.addView(sw, LinearLayout.LayoutParams(px(42f), px(22f)))
        tile.addView(top, lp())
        val t2 = text(short, 12f, "#C9D3EE")
        t2.maxLines = 2
        tile.addView(t2, lp(top = 8f))
        focusable(tile, shape("#0DFFFFFF", 12f, "#3878AAFF"), shape("#FFD400", 12f, "#FFFFFF", 2f))
        tile.setOnFocusChangeListener { _, has ->
            t1.setTextColor(Color.parseColor(if (has) "#0A1A44" else "#FFFFFF"))
            t2.setTextColor(Color.parseColor(if (has) "#33406A" else "#C9D3EE"))
            icon.setTextColor(Color.parseColor(if (has) "#0A1A44" else "#FFD400"))
            if (has) { more.text = "$name: " + (says[f.key] ?: ""); more.visibility = View.VISIBLE; Fonts.fit(more) }
        }
        tile.setOnClickListener {
            tg.on = !tg.on
            sw.invalidate()
            prefs.edit().putBoolean(f.key, tg.on).apply()
            onLook()
            done(f)
        }
        line?.addView(tile, LinearLayout.LayoutParams(0, wrap, 1f).also { if (i % per > 0) it.marginStart = px(9f) })
    }
    // Empty places at the end of the last row, so the tiles keep one size.
    val left = (per - list.size % per) % per
    repeat(left) { line?.addView(View(a), LinearLayout.LayoutParams(0, 0, 1f).also { it.marginStart = px(9f) }) }
    add(more, 12f)
}
