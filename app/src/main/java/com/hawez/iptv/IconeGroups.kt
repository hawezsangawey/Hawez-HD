package com.hawez.iptv

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.util.Locale

// The grey block of the receiver behind the row the remote is on: slanted at its right end.
internal class IcBlock : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(c: Canvas) {
        val b = RectF(bounds)
        val path = Path()
        path.moveTo(b.left, b.top)
        path.lineTo(b.right, b.top)
        path.lineTo(b.right - b.height() * 0.42f, b.bottom)
        path.lineTo(b.left, b.bottom)
        path.close()
        p.shader = LinearGradient(0f, b.top, 0f, b.bottom, 0xFF3C3E3B.toInt(), 0xFF1E201D.toInt(), Shader.TileMode.CLAMP)
        c.drawPath(path, p)
        p.shader = null
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// A line drawing for a category, by its name: all, favourites, sport, news, films, children, music, radio, or TV.
internal class GroupIcon : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    var kind = "tv"
    var ink = 0xFF96AFCD.toInt()

    companion object {
        fun kindOf(name: String, first: Boolean): String {
            val n = name.lowercase(Locale.ROOT)
            fun has(vararg w: String) = w.any { it in n }
            return when {
                first -> "all"
                name == Lists.FAV || has("دڵخواز", "fav") -> "star"
                has("وەرزش", "sport", "رياض") -> "ball"
                has("هەواڵ", "news", "اخبار", "أخبار") -> "news"
                has("فیلم", "زنجیرە", "movie", "film", "drama", "cinema", "افلام") -> "film"
                has("منداڵ", "kid", "cartoon", "اطفال") -> "kid"
                has("مۆسیقا", "music", "اغاني") -> "music"
                has("ڕادیۆ", "radio") -> "radio"
                else -> "tv"
            }
        }
    }

    override fun draw(c: Canvas) {
        val b = bounds
        val u = b.width() / 40f
        c.save()
        c.translate(b.left.toFloat(), b.top.toFloat())
        c.scale(u, u)
        p.color = ink
        p.style = Paint.Style.STROKE
        p.strokeWidth = 2.6f
        p.strokeCap = Paint.Cap.ROUND
        when (kind) {
            "all" -> for (i in 0..1) for (j in 0..1) c.drawRoundRect(RectF(6f + i * 16, 6f + j * 16, 18f + i * 16, 18f + j * 16), 2f, 2f, p)
            "star" -> {
                val path = Path()
                for (k in 0 until 10) {
                    val r = if (k % 2 == 0) 16f else 7f
                    val t = Math.PI / 2 + k * Math.PI / 5
                    val x = 20f + (r * Math.cos(t)).toFloat()
                    val y = 21f - (r * Math.sin(t)).toFloat()
                    if (k == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                path.close()
                c.drawPath(path, p)
            }
            "ball" -> {
                c.drawCircle(20f, 20f, 15f, p)
                p.style = Paint.Style.FILL
                c.drawCircle(20f, 20f, 5f, p)
            }
            "news" -> {
                c.drawRoundRect(RectF(4f, 8f, 36f, 32f), 2f, 2f, p)
                for (j in 0..2) c.drawLine(10f, 15f + j * 5, 30f, 15f + j * 5, p)
            }
            "film" -> {
                c.drawRoundRect(RectF(4f, 8f, 36f, 32f), 2f, 2f, p)
                p.style = Paint.Style.FILL
                val t = Path()
                t.moveTo(15f, 13f); t.lineTo(28f, 20f); t.lineTo(15f, 27f); t.close()
                c.drawPath(t, p)
            }
            "kid" -> {
                c.drawCircle(20f, 20f, 15f, p)
                c.drawArc(RectF(12f, 16f, 28f, 29f), 20f, 140f, false, p)
                p.style = Paint.Style.FILL
                c.drawCircle(15f, 17f, 2f, p)
                c.drawCircle(25f, 17f, 2f, p)
            }
            "music" -> {
                c.drawLine(16f, 29f, 16f, 7f, p)
                c.drawLine(16f, 7f, 30f, 4f, p)
                c.drawLine(30f, 4f, 30f, 26f, p)
                p.style = Paint.Style.FILL
                c.drawCircle(13f, 29f, 4.5f, p)
                c.drawCircle(27f, 26f, 4.5f, p)
            }
            "radio" -> {
                c.drawRoundRect(RectF(4f, 12f, 36f, 33f), 3f, 3f, p)
                c.drawCircle(27f, 22f, 5f, p)
                c.drawLine(8f, 12f, 28f, 3f, p)
            }
            else -> {
                c.drawRoundRect(RectF(4f, 9f, 36f, 30f), 3f, 3f, p)
                c.drawLine(13f, 35f, 27f, 35f, p)
            }
        }
        c.restore()
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// iCone's categories (sample IB5c), over the iCone list (IconeList.kt) with the red key: the categories in the
// first column, each with how many channels it has, its sign and its name; the channels of the one the remote is on
// in the second. Up and Down move in a column, CH+ and CH- a column at a time; Right goes to the channels, Left back.
// OK on a category opens it; OK on a channel opens its category and plays it. Red or Back closes.
class IconeGroups(
    private val a: AppCompatActivity,
    parent: FrameLayout,
    private val f: IcFrame,
    private val names: List<String>,
    current: Int,
    private val open: (Int) -> Unit,
    private val play: (Int, Channel) -> Unit
) {
    private val root = FrameLayout(a)
    private val all = (a as? MainActivity)?.all ?: emptyList()
    private val lists = names.mapIndexed { i, g -> if (i == 0) all else Lists.pick(a, all, g) ?: all.filter { it.group == g } }
    private var gsel = current.coerceIn(0, maxOf(0, names.size - 1))
    private var csel = 0
    private var col = 0
    private val rows = 9
    private val gRows = ArrayList<Array<View>>()
    private val cRows = ArrayList<Array<View>>()
    private val gBlock = View(a)
    private val cBlock = View(a)
    private val head2 = text(30f, Color.WHITE, Gravity.RIGHT)

    private fun px(v: Float) = (v * f.s).toInt()
    private fun x(v: Float) = (f.ox + v * f.s).toInt()
    private fun y(v: Float) = (f.oy + v * f.s).toInt()

    private fun text(size: Float, color: Int, g: Int = Gravity.LEFT) = TextView(a).also {
        it.setTextSize(TypedValue.COMPLEX_UNIT_PX, size * f.s)
        it.setTextColor(color)
        it.isSingleLine = true
        it.ellipsize = TextUtils.TruncateAt.END
        it.includeFontPadding = false
        it.gravity = g or Gravity.CENTER_VERTICAL
    }

    // "v" with its middle line at "cy" of the drawing.
    private fun put(v: View, l: Float, cy: Float, w: Float, h: Float) =
        root.addView(v, FrameLayout.LayoutParams(px(w), px(h)).also { it.leftMargin = x(l); it.topMargin = y(cy - h / 2) })

    private fun centre(i: Int) = 110f + i * 88f

    init {
        root.layoutDirection = View.LAYOUT_DIRECTION_LTR
        root.isClickable = true
        val side = View(a)
        side.background = GradientDrawable().also { it.setColor(0xF5060B11.toInt()); it.setStroke(px(2f).coerceAtLeast(1), 0xFF252A2D.toInt()) }
        root.addView(side, FrameLayout.LayoutParams(x(800f) + px(2f), -1).also { it.leftMargin = -px(2f) })
        val mid = View(a)
        mid.setBackgroundColor(0xFF252A2D.toInt())
        put(mid, 399f, 480f, 2f, 840f)
        gBlock.background = IcBlock()
        cBlock.background = IcBlock()
        root.addView(gBlock, FrameLayout.LayoutParams(x(420f), px(96f)))
        root.addView(cBlock, FrameLayout.LayoutParams(px(420f), px(96f)))
        for ((x0, title, en) in listOf(Triple(0f, "پۆلەکان", "GROUPS"), Triple(400f, "", "CHANNELS"))) {
            val t = if (title.isEmpty()) head2 else text(30f, Color.WHITE, Gravity.RIGHT).also { it.text = title }
            Fonts.fit(t)
            put(t, x0 + 150f, 32f, 230f, 40f)
            put(text(17f, 0xFF78828F.toInt()).also { it.text = en; it.typeface = android.graphics.Typeface.DEFAULT_BOLD }, x0 + 24f, 32f, 130f, 26f)
            val l = View(a)
            l.setBackgroundColor(0xFF468CC0.toInt())
            put(l, x0 + 16f, 60f, 368f, 2f)
        }
        for (i in 0 until rows) {
            val cy = centre(i)
            gRows.add(arrayOf(text(22f, 0xFFC8CED6.toInt(), Gravity.RIGHT), line(), ImageView(a).also { it.setImageDrawable(GroupIcon()) },
                text(26f, Color.WHITE), text(18f, IC_BLUE)))
            val g = gRows[i]
            put(g[0], 0f, cy, 62f, 34f); put(g[1], 85f, cy, 2f, 48f); put(g[2], 104f, cy, 40f, 40f)
            put(g[3], 170f, cy - 13, 215f, 34f); put(g[4], 170f, cy + 16, 215f, 24f)
            cRows.add(arrayOf(text(22f, Color.WHITE, Gravity.RIGHT), line(), IcLogo(a), text(23f, Color.WHITE), text(17f, IC_BLUE)))
            val c = cRows[i]
            put(c[0], 400f, cy, 62f, 34f); put(c[1], 485f, cy, 2f, 48f); put(c[2], 494f, cy, 62f, 56f)
            put(c[3], 565f, cy - 13, 225f, 30f); put(c[4], 565f, cy + 14, 225f, 24f)
        }
        parent.addView(root, FrameLayout.LayoutParams(-1, -1))
        Fonts.watch(root)
        render()
    }

    private fun line() = View(a).also { it.setBackgroundColor(0xFF468CC0.toInt()) }

    fun close() {
        (root.parent as? ViewGroup)?.removeView(root)
    }

    private fun top(sel: Int, n: Int) = (sel - rows / 2).coerceIn(0, maxOf(0, n - rows))

    private fun render() {
        val gt = top(gsel, names.size)
        val now = System.currentTimeMillis()
        for (i in 0 until rows) {
            val k = gt + i
            val r = gRows[i]
            val on = k == gsel
            val vis = if (k < names.size) View.VISIBLE else View.INVISIBLE
            r.forEach { it.visibility = vis }
            if (k >= names.size) continue
            val n = lists[k].size
            (r[0] as TextView).also { it.text = n.toString(); it.setTextSize(TypedValue.COMPLEX_UNIT_PX, (if (on) 30f else 22f) * f.s) }
            (r[0] as TextView).typeface = if (on) android.graphics.Typeface.DEFAULT_BOLD else null
            val icon = (r[2] as ImageView).drawable as GroupIcon
            icon.kind = GroupIcon.kindOf(names[k], k == 0)
            icon.ink = if (on) 0xFFFFD400.toInt() else 0xFF96AFCD.toInt()
            icon.invalidateSelf()
            (r[3] as TextView).also { it.text = names[k]; it.setTextSize(TypedValue.COMPLEX_UNIT_PX, (if (on) 30f else 26f) * f.s); Fonts.fit(it) }
            (r[4] as TextView).also { it.text = "$n کەناڵ"; Fonts.fit(it) }
        }
        gBlock.visibility = View.VISIBLE
        (gBlock.layoutParams as FrameLayout.LayoutParams).topMargin = y(centre(gsel - gt) - 48f)
        gBlock.requestLayout()
        head2.text = names.getOrElse(gsel) { "" }
        Fonts.fit(head2)
        val ch = lists.getOrElse(gsel) { emptyList() }
        val ct = top(csel, ch.size)
        for (i in 0 until rows) {
            val k = ct + i
            val r = cRows[i]
            val c = ch.getOrNull(k)
            r.forEach { it.visibility = if (c == null) View.INVISIBLE else View.VISIBLE }
            if (c == null) continue
            (r[0] as TextView).text = String.format(Locale.US, "%03d", k + 1)
            (r[2] as IcLogo).set(c, 13 * f.s)
            (r[3] as TextView).also { it.text = c.name; Fonts.fit(it) }
            val t = if (a.getSharedPreferences("kurdtv", 0).getBoolean("epg_on", true)) Epg.of(c, now).first?.title ?: "" else ""
            (r[4] as TextView).also { it.text = t.ifEmpty { "No Information" }; Fonts.fit(it) }
        }
        cBlock.visibility = if (col == 1 && ch.isNotEmpty()) View.VISIBLE else View.GONE
        (cBlock.layoutParams as FrameLayout.LayoutParams).also { it.leftMargin = x(400f); it.topMargin = y(centre(csel - ct) - 48f) }
        cBlock.requestLayout()
    }

    // A key while the categories are up; false for those left to the list.
    fun key(e: KeyEvent): Boolean {
        val ch = lists.getOrElse(gsel) { emptyList() }
        fun move(d: Int) {
            if (col == 0) { gsel = (gsel + d).coerceIn(0, maxOf(0, names.size - 1)); csel = 0 }
            else csel = (csel + d).coerceIn(0, maxOf(0, ch.size - 1))
            render()
        }
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> move(-1)
            KeyEvent.KEYCODE_DPAD_DOWN -> move(1)
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> move(-rows)
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> move(rows)
            KeyEvent.KEYCODE_DPAD_RIGHT -> { if (ch.isNotEmpty()) col = 1; render() }
            KeyEvent.KEYCODE_DPAD_LEFT -> { col = 0; render() }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> if (e.repeatCount == 0) {
                if (col == 0) open(gsel) else ch.getOrNull(csel)?.let { play(gsel, it) }
            }
            else -> return false
        }
        return true
    }
}
