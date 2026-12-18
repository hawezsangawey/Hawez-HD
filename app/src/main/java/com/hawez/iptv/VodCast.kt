package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load

// «ئەکتەرەکان و دەستەی کار» (N12, sample «ڕێگای کوێستان»): the people of a film or series, from the panel, each
// in a round picture with their part under it; the one the remote is on shows «کارەکانی تری» — the other films and
// series of Hawez VOD they are in — and OK on one of those opens it. Opened by the blue key (or 4) on a poster.
object VodCast {
    private const val Y = 0xFFFFD400.toInt()
    private val GR = intArrayOf(0xFFB45309.toInt(), 0xFF2563EB.toInt(), 0xFF7C3AED.toInt(), 0xFF059669.toInt(), 0xFFDC2626.toInt(), 0xFF475569.toInt())

    fun show(a: Activity, it: VodItem, open: (VodItem) -> Unit) {
        val d = Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val m = a.resources.displayMetrics.density
        fun dp(v: Float) = (v * m).toInt()
        fun text(s: String, sp: Float, c: Int, bold: Boolean = false) = TextView(a).also { t -> t.text = s; t.setTextColor(c); t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); if (bold) t.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(t) }
        val root = FrameLayout(a)
        root.setBackgroundColor(0xFF050A1C.toInt())
        // The poster, faint, on the far side, as in the sample.
        val back = ImageView(a)
        back.scaleType = ImageView.ScaleType.CENTER_CROP
        back.alpha = .45f
        if (it.poster.isNotEmpty()) back.load(it.poster) else back.setImageDrawable(GradientDrawable(GradientDrawable.Orientation.BL_TR, intArrayOf(0xFF9A3412.toInt(), 0xFF3B1D12.toInt())))
        root.addView(back, FrameLayout.LayoutParams((a.resources.displayMetrics.widthPixels * .55f).toInt(), -1, Gravity.LEFT))
        val fade = View(a)
        fade.background = GradientDrawable(GradientDrawable.Orientation.RIGHT_LEFT, intArrayOf(0xFF050A1C.toInt(), 0xFF050A1C.toInt(), 0x00050A1C))
        root.addView(fade, FrameLayout.LayoutParams(-1, -1))
        val body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        body.layoutDirection = View.LAYOUT_DIRECTION_RTL
        body.setPadding(dp(40f), dp(30f), dp(40f), dp(24f))
        root.addView(body, FrameLayout.LayoutParams(-1, -1))
        body.addView(text(it.title, 32f, Color.WHITE, true))
        body.addView(text("ئەکتەرەکان و دەستەی کار", 15f, 0xFFA9B8E0.toInt()), LinearLayout.LayoutParams(-2, -2).also { m2 -> m2.bottomMargin = dp(20f) })
        val people = LinearLayout(a)
        people.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val ps = HorizontalScrollView(a)
        ps.isHorizontalScrollBarEnabled = false
        ps.layoutDirection = View.LAYOUT_DIRECTION_RTL
        ps.addView(people)
        body.addView(ps)
        val head = text("", 17f, Color.WHITE, true)
        body.addView(head, LinearLayout.LayoutParams(-2, -2).also { m2 -> m2.topMargin = dp(22f); m2.bottomMargin = dp(10f) })
        val works = LinearLayout(a)
        works.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val ws = HorizontalScrollView(a)
        ws.isHorizontalScrollBarEnabled = false
        ws.layoutDirection = View.LAYOUT_DIRECTION_RTL
        ws.addView(works)
        body.addView(ws)
        if (it.cast.isEmpty()) body.addView(text("هێشتا ناوی ئەکتەرەکان دانەنراوە", 17f, 0xFFC9D3EE.toInt()))
        // The other works of one of them.
        fun others(p: VodPerson) {
            works.removeAllViews()
            val l = VodData.shown(a).filter { x -> x.id != it.id && x.cast.any { c -> c.n == p.n } }.take(10)
            head.text = if (l.isEmpty()) "" else "کارەکانی تری «" + p.n + "»"
            Fonts.fit(head)
            l.forEachIndexed { i, x ->
                val c = FrameLayout(a)
                c.isFocusable = true
                c.background = GradientDrawable().also { g -> g.setColor(GR[(i + 2) % GR.size]); g.cornerRadius = dp(12f).toFloat() }
                c.clipToOutline = true
                val img = ImageView(a)
                img.scaleType = ImageView.ScaleType.CENTER_CROP
                if (x.poster.isNotEmpty()) img.load(x.poster)
                c.addView(img, FrameLayout.LayoutParams(-1, -1))
                val sh = View(a)
                sh.background = GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, intArrayOf(0xE6000000.toInt(), 0))
                c.addView(sh, FrameLayout.LayoutParams(-1, dp(60f), Gravity.BOTTOM))
                val n = text(x.title, 14f, Color.WHITE, true)
                n.maxLines = 1
                n.setPadding(dp(10f), 0, dp(10f), dp(10f))
                c.addView(n, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
                c.setOnFocusChangeListener { v, has -> (v as FrameLayout).foreground = if (has) GradientDrawable().also { g -> g.cornerRadius = dp(12f).toFloat(); g.setStroke(dp(3f), Y) } else null }
                c.setOnClickListener { d.dismiss(); open(x) }
                works.addView(c, LinearLayout.LayoutParams(dp(110f), dp(150f)).also { m2 -> m2.marginEnd = dp(14f) })
            }
        }
        var first: View? = null
        it.cast.forEachIndexed { i, p ->
            val box = LinearLayout(a)
            box.orientation = LinearLayout.VERTICAL
            box.gravity = Gravity.CENTER_HORIZONTAL
            box.isFocusable = true
            val ring = FrameLayout(a)
            ring.setPadding(dp(5f), dp(5f), dp(5f), dp(5f))
            val pic = ImageView(a)
            pic.scaleType = ImageView.ScaleType.CENTER_CROP
            pic.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(GR[i % GR.size], GR[(i + 1) % GR.size])).also { g -> g.shape = GradientDrawable.OVAL }
            pic.clipToOutline = true
            if (p.p.isNotEmpty()) pic.load(p.p)
            ring.addView(pic, FrameLayout.LayoutParams(-1, -1))
            box.addView(ring, LinearLayout.LayoutParams(dp(110f), dp(110f)))
            box.addView(text(p.n, 15f, Color.WHITE, true), LinearLayout.LayoutParams(-2, -2).also { m2 -> m2.topMargin = dp(8f) })
            if (p.r.isNotEmpty()) box.addView(text(p.r, 12f, 0xFFA9B8E0.toInt()))
            box.setOnFocusChangeListener { _, has ->
                ring.background = if (has) GradientDrawable().also { g -> g.shape = GradientDrawable.OVAL; g.setStroke(dp(4f), Y) } else null
                if (has) others(p)
            }
            people.addView(box, LinearLayout.LayoutParams(-2, -2).also { m2 -> m2.marginEnd = dp(26f) })
            if (first == null) first = box
        }
        d.setContentView(root)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        d.show()
        first?.post { first?.requestFocus() }
    }
}
