package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import coil.load

// All about a film of Hawez VOD, in the look «تاجی زێڕین»: its poster in the golden frame under the crown, and beside it
// (under it, on a phone held upright) its name, what it is, its story, «سەیرکردن», its trailer, «لیستی من», and its
// actors; OK on one of them shows what else they are in (VodCast.kt). "play" plays it; "open" opens another film.
object VodInfo {
    // The year, how long a series is, its category and «نوێ», in one line.
    fun facts(g: VodGold, it: VodItem, middle: Boolean): LinearLayout {
        val l = LinearLayout(g.a)
        l.gravity = Gravity.CENTER_VERTICAL or (if (middle) Gravity.CENTER_HORIZONTAL else Gravity.START)
        fun add(v: View) = l.addView(v, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginEnd = g.dp(10f) })
        if (it.fresh) add(g.text("● نوێ", 13f, VodGold.Y, true))
        if (it.year > 0) add(g.text(kurdishDigits(it.year.toString()), 13f, VodGold.SOFT))
        if (it.series) {
            val s = it.eps.map { e -> e.s }.distinct().size
            add(g.text((if (s > 1) kurdishDigits(s.toString()) + " وەرز · " else "") + kurdishDigits(it.eps.size.toString()) + " ئەڵقە", 13f, VodGold.SOFT))
        }
        val c = VodData.catName(it.cat)
        if (c.isNotEmpty()) add(g.tag(c))
        return l
    }

    fun mineWord(a: Activity, id: String) = if (VodData.isMine(a, id)) "✓ لە لیستی مندایە" else "＋ لیستی من"

    fun show(a: Activity, it: VodItem, play: () -> Unit, open: (VodItem) -> Unit) {
        val g = VodGold(a)
        val d = Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val root = FrameLayout(a)
        val back = g.Back(root)
        back.paint(VodData.wide(it, 0))
        val scroll = ScrollView(a)
        scroll.isFillViewport = true
        scroll.isVerticalScrollBarEnabled = false
        root.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        val row = LinearLayout(a)
        row.orientation = if (g.tall) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        row.layoutDirection = View.LAYOUT_DIRECTION_RTL
        row.gravity = Gravity.CENTER
        row.setPadding(g.dp(if (g.tall) 22f else 40f), g.dp(26f), g.dp(if (g.tall) 22f else 56f), g.dp(26f))
        scroll.addView(row)

        // The poster in its frame.
        val pw = if (g.tall) 200f else 244f
        val stand = FrameLayout(a)
        stand.clipChildren = false
        val glow = View(a)
        glow.background = GradientDrawable().also { x -> x.gradientType = GradientDrawable.RADIAL_GRADIENT; x.colors = intArrayOf(0x55FFD400, 0x00FFD400); x.gradientRadius = g.dp(pw * .95f).toFloat() }
        stand.addView(glow, FrameLayout.LayoutParams(g.dp(pw * 1.4f), g.dp(pw * 1.5f + 60f), Gravity.CENTER))
        val frame = FrameLayout(a)
        frame.background = g.gold(14f)
        val pic = g.card(it.poster.ifEmpty { VodData.wide(it, 0) }, "", 1)
        (pic.tag as? View)?.visibility = View.GONE
        frame.addView(pic, FrameLayout.LayoutParams(-1, -1).also { m -> m.setMargins(g.dp(4f), g.dp(4f), g.dp(4f), g.dp(4f)) })
        stand.addView(frame, FrameLayout.LayoutParams(g.dp(pw + 8f), g.dp(pw * 1.5f + 8f), Gravity.CENTER).also { m -> m.topMargin = g.dp(16f) })
        stand.addView(g.crown(), FrameLayout.LayoutParams(g.dp(42f), g.dp(30f), Gravity.CENTER).also { m -> m.bottomMargin = g.dp(pw * 1.5f + 22f) })

        val txt = LinearLayout(a)
        txt.orientation = LinearLayout.VERTICAL
        txt.gravity = if (g.tall) Gravity.CENTER_HORIZONTAL else Gravity.START
        val cat = VodData.catName(it.cat)
        if (!g.tall) txt.addView(g.text((if (it.series) "زنجیرە" else "فیلم") + (if (cat.isNotEmpty()) " · $cat" else ""), 14f, VodGold.Y, true))
        val name = g.text(it.title, if (g.tall) 30f else 44f, bold = true)
        name.maxLines = 2
        name.ellipsize = TextUtils.TruncateAt.END
        txt.addView(name)
        txt.addView(facts(g, it, g.tall), LinearLayout.LayoutParams(-1, -2).also { m -> m.topMargin = g.dp(2f) })
        if (it.desc.isNotEmpty()) {
            val t = g.text(it.desc, 15f, 0xFFDCE4F7.toInt())
            t.maxLines = if (g.tall) 6 else 4
            t.ellipsize = TextUtils.TruncateAt.END
            t.setLineSpacing(0f, 1.25f)
            if (g.tall) t.gravity = Gravity.CENTER_HORIZONTAL
            txt.addView(t, LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = g.dp(10f) })
        }
        val keys = LinearLayout(a)
        keys.gravity = Gravity.CENTER_VERTICAL
        val left = VodData.left(a, it.key(0))
        val go = g.button("▶  " + if (VodData.part(a, it.key(0)) > 0f) "بەردەوام بە" + (if (left > 0) " · " + kurdishDigits(left.toString()) + " خولەک ماوە" else "") else "سەیرکردن", true) { d.dismiss(); play() }
        keys.addView(go)
        fun more(b: View) = keys.addView(b, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginStart = g.dp(10f) })
        if (it.trailer.isNotEmpty()) more(g.button("ترەیلەر") { _ -> VodPlayActivity.start(a, it.id, 0, true) })
        more(g.button(mineWord(a, it.id)) { t -> VodData.mine(a, it.id); g.put(t, mineWord(a, it.id)) })
        txt.addView(g.side(keys), LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = g.dp(16f) })

        if (it.cast.isNotEmpty()) {
            txt.addView(g.text("ئەکتەرەکان", 16f, bold = true), LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = g.dp(20f); m.bottomMargin = g.dp(8f) })
            val people = LinearLayout(a)
            it.cast.forEach { p ->
                val one = LinearLayout(a)
                one.orientation = LinearLayout.VERTICAL
                one.gravity = Gravity.CENTER_HORIZONTAL
                one.isFocusable = true
                val ring = FrameLayout(a)
                ring.background = g.gold(99f)
                val face = ImageView(a)
                face.scaleType = ImageView.ScaleType.CENTER_CROP
                face.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF2A5BD7.toInt(), 0xFF173A9A.toInt())).also { x -> x.shape = GradientDrawable.OVAL }
                face.clipToOutline = true
                ring.addView(face, FrameLayout.LayoutParams(-1, -1).also { m -> m.setMargins(g.dp(2.5f), g.dp(2.5f), g.dp(2.5f), g.dp(2.5f)) })
                if (p.p.isNotEmpty()) face.load(p.p) else ring.addView(g.text(p.n.trim().take(1), 26f, bold = true).also { t -> t.gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1))
                one.addView(ring, LinearLayout.LayoutParams(g.dp(68f), g.dp(68f)))
                val nm = g.text(p.n, 12f, bold = true)
                one.addView(nm, LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = g.dp(4f) })
                if (p.r.isNotEmpty()) one.addView(g.text(p.r, 11f, 0xFFA9B8E0.toInt()))
                one.setOnFocusChangeListener { _, has -> ring.scaleX = if (has) 1.12f else 1f; ring.scaleY = ring.scaleX; nm.setTextColor(if (has) VodGold.Y else Color.WHITE) }
                one.setOnClickListener { _ -> VodCast.show(a, it) { x -> d.dismiss(); open(x) } }
                people.addView(one, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginEnd = g.dp(20f); m.topMargin = g.dp(4f) })
            }
            txt.addView(g.side(people))
        }

        if (g.tall) {
            row.addView(stand, LinearLayout.LayoutParams(-2, -2))
            row.addView(txt, LinearLayout.LayoutParams(-1, -2).also { m -> m.topMargin = g.dp(14f) })
        } else {
            row.addView(txt, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(stand, LinearLayout.LayoutParams(-2, -2).also { m -> m.marginStart = g.dp(20f) })
        }
        d.setContentView(root)
        // The yellow key (or 3): its trailer.
        d.setOnKeyListener { _, c, e -> if ((c == KeyEvent.KEYCODE_PROG_YELLOW || c == KeyEvent.KEYCODE_3) && e.action == KeyEvent.ACTION_DOWN && it.trailer.isNotEmpty()) { VodPlayActivity.start(a, it.id, 0, true); true } else false }
        d.show()
        go.post { go.requestFocus() }
    }
}
