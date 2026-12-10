package com.hawez.iptv

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.load
import java.util.Locale

// The colours of a channel's box when it has no logo, picked by its name (as on the iCone list).
private val TILES = intArrayOf(0xFF963C96.toInt(), 0xFF1C3E96.toInt(), 0xFF0E64A0.toInt(), 0xFF1E8C3A.toInt(),
    0xFFB0331D.toInt(), 0xFF8A6A1D.toInt(), 0xFF534AB7.toInt(), 0xFFC8102E.toInt())

// The channels of the phone look (PhoneLook.kt): rows in a glass card (Classic Glass, sample 1), or cards
// of glass two by two (Liquid Glass, sample 5). Each has the channel's number, its logo, its name and the
// programme on now; the one on air is lit, a favourite has a heart. A touch plays the channel ("tap"),
// a long touch, or the heart, makes it a favourite or not ("heart").
class PhoneAdapter(
    private val a: Activity,
    private val glass: Boolean,
    private val dir: Int,
    private val tap: (Channel) -> Unit,
    private val heart: (Channel) -> Unit
) : RecyclerView.Adapter<PhoneAdapter.Holder>() {
    private val d = a.resources.displayMetrics.density
    private var items: List<Channel> = emptyList()
    private var nums: IntArray = IntArray(0)
    private var onAir = ""
    private var favs: Set<String> = emptySet()
    private var now = 0L
    private var epg = true

    private fun px(v: Float) = (v * d + 0.5f).toInt()

    // "nums" are the channels' numbers in their category (1 for the first).
    fun set(list: List<Channel>, nums: IntArray, onAir: String, favs: Set<String>, now: Long) {
        items = list
        this.nums = nums
        this.onAir = onAir
        this.favs = favs
        this.now = now
        epg = a.getSharedPreferences("kurdtv", 0).getBoolean("epg_on", true)
        notifyDataSetChanged()
    }

    inner class Holder(v: View) : RecyclerView.ViewHolder(v) {
        val back = GradientDrawable()
        val num = text(if (glass) 12f else 15f, if (glass) 0xBFFFFFFF.toInt() else 0xFFFFE066.toInt(), true)
        val tile = FrameLayout(a)
        val tileBack = GradientDrawable()
        val logo = ImageView(a)
        val word = text(10f, Color.WHITE, true)
        val name = text(if (glass) 14f else 15f, Color.WHITE, true)
        val prog = text(if (glass) 11.5f else 12.5f, 0xBDFFFFFF.toInt(), false)
        val bar = Thin(a, 0xFF19D3FF.toInt(), 0x29FFFFFF)
        val fav = Glyph(a, Glyph.HEART)
        val eq = Glyph(a, Glyph.EQ)
    }

    private fun text(sp: Float, color: Int, bold: Boolean): TextView {
        val t = TextView(a)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(color)
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        t.isSingleLine = true
        t.ellipsize = TextUtils.TruncateAt.END
        t.includeFontPadding = false
        t.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        return t
    }

    override fun getItemCount() = items.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val root = if (glass) FrameLayout(a) else LinearLayout(a)
        val h = Holder(root)
        root.layoutDirection = dir
        root.background = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), h.back, null)
        h.back.cornerRadius = px(if (glass) 22f else 18f).toFloat()
        h.tileBack.cornerRadius = px(13f).toFloat()
        h.tileBack.orientation = GradientDrawable.Orientation.TL_BR
        h.tileBack.setStroke(maxOf(1, px(1f)), 0x40FFFFFF)
        h.tile.background = h.tileBack
        h.logo.scaleType = ImageView.ScaleType.FIT_CENTER
        h.logo.setPadding(px(5f), px(5f), px(5f), px(5f))
        h.tile.addView(h.logo, FrameLayout.LayoutParams(-1, -1))
        h.word.gravity = Gravity.CENTER
        h.word.ellipsize = null
        h.tile.addView(h.word, FrameLayout.LayoutParams(-1, -1))
        h.eq.color = 0xFFFFE066.toInt()
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.addView(h.name, LinearLayout.LayoutParams(-1, -2))
        col.addView(h.prog, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(4f) })
        if (glass) {
            root.layoutParams = RecyclerView.LayoutParams(-1, px(116f)).also { it.setMargins(px(5f), px(5f), px(5f), px(5f)) }
            root.setPadding(px(12f), px(12f), px(12f), px(12f))
            val top = LinearLayout(a)
            top.gravity = Gravity.TOP
            top.addView(h.tile, LinearLayout.LayoutParams(px(42f), px(42f)))
            top.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
            top.addView(h.fav, LinearLayout.LayoutParams(px(18f), px(18f)).also { it.marginEnd = px(6f); it.topMargin = px(1f) })
            top.addView(h.eq, LinearLayout.LayoutParams(px(18f), px(18f)).also { it.marginEnd = px(6f) })
            top.addView(h.num)
            root.addView(top, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
            root.addView(col, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
            h.word.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f)
        } else {
            val row = root as LinearLayout
            row.layoutParams = RecyclerView.LayoutParams(-1, px(62f)).also { it.bottomMargin = px(6f) }
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(px(10f), 0, px(10f), 0)
            h.num.gravity = Gravity.CENTER
            row.addView(h.num, LinearLayout.LayoutParams(px(30f), -2))
            row.addView(h.tile, LinearLayout.LayoutParams(px(46f), px(46f)).also { it.marginStart = px(8f) })
            col.addView(h.bar, LinearLayout.LayoutParams(-1, px(3f)).also { it.topMargin = px(6f) })
            row.addView(col, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(12f); it.marginEnd = px(8f) })
            val end = FrameLayout(a)
            end.addView(h.fav, FrameLayout.LayoutParams(px(22f), px(22f), Gravity.CENTER))
            end.addView(h.eq, FrameLayout.LayoutParams(px(22f), px(22f), Gravity.CENTER))
            row.addView(end, LinearLayout.LayoutParams(px(40f), px(44f)))
            end.setOnClickListener { items.getOrNull(h.bindingAdapterPosition)?.let(heart) }
        }
        root.setOnClickListener { items.getOrNull(h.bindingAdapterPosition)?.let(tap) }
        root.setOnLongClickListener { items.getOrNull(h.bindingAdapterPosition)?.let(heart); true }
        return h
    }

    override fun onBindViewHolder(h: Holder, pos: Int) {
        val c = items[pos]
        val air = c.url == onAir
        val fav = c.url in favs
        h.num.text = (nums.getOrNull(pos) ?: (pos + 1)).toString()
        h.name.text = c.name
        val p = if (epg) Epg.of(c, now).first else null
        h.prog.text = p?.title ?: ""
        h.prog.visibility = if (h.prog.text.isEmpty()) View.GONE else View.VISIBLE
        h.bar.visibility = if (p == null || glass) View.GONE else View.VISIBLE
        if (p != null && p.stop > p.start) h.bar.part = (now - p.start).toFloat() / (p.stop - p.start)
        if (glass) {
            h.back.setColor(if (air) 0x4DFFFFFF else 0x21FFFFFF)
            h.back.setStroke(maxOf(1, px(1f)), if (air) 0xE6FFFFFF.toInt() else 0x52FFFFFF)
            h.fav.visibility = if (fav && !air) View.VISIBLE else View.GONE
            h.fav.color = 0xFFFF6FB0.toInt()
            h.fav.filled = true
        } else {
            h.back.orientation = GradientDrawable.Orientation.TOP_BOTTOM
            h.back.colors = if (air) intArrayOf(0x5789C4FF, 0x2EFFFFFF) else intArrayOf(0x1FFFFFFF, 0x0DFFFFFF)
            h.back.setStroke(maxOf(1, px(1f)), if (air) 0xD9FFFFFF.toInt() else 0x26FFFFFF)
            h.fav.visibility = if (air) View.GONE else View.VISIBLE
            h.fav.color = if (fav) 0xFFFF6FB0.toInt() else 0x8CFFFFFF.toInt()
            h.fav.filled = fav
        }
        h.eq.visibility = if (air) View.VISIBLE else View.GONE
        val shade = TILES[Math.abs(c.name.hashCode()) % TILES.size]
        h.tileBack.colors = intArrayOf(shade, 0xFF0B1430.toInt())
        if (c.logo.isNotEmpty()) {
            h.word.visibility = View.GONE
            h.logo.visibility = View.VISIBLE
            h.logo.load(c.logo)
        } else {
            h.logo.setImageDrawable(null)
            h.logo.visibility = View.GONE
            h.word.visibility = View.VISIBLE
            h.word.text = c.name.trim().split(" ").firstOrNull { it.isNotEmpty() }?.take(7)?.uppercase(Locale.ROOT) ?: ""
        }
    }
}
