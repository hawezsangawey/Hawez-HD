package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// «لەنچەر» of the receiver's main menu (ReceiverMenu.kt), as in the samples L-A3 and L-A4: what Hawez Launcher
// (Home.kt) gives, whether it is the TV's home screen now, and the button that makes it so or takes it away.
// When the window comes back from Android's own page, it looks again whether the launcher is the home now.
object LauncherInfo {
    private val Y = Color.parseColor("#FFD400")
    private val INK = Color.parseColor("#0A1A44")
    private val GREEN = Color.parseColor("#22C55E")

    // The launcher is on, and Android opens it on HOME (not only offers it).
    fun active(c: Context): Boolean {
        if (!HomeActivity.on(c)) return false
        val r = try { c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY) } catch (_: Exception) { null }
        return r?.activityInfo?.packageName == c.packageName
    }

    // Android's page where the home app is chosen; where it has none, Android asks which home to open.
    private fun homePage(a: Activity) {
        try { a.startActivity(Intent(Settings.ACTION_HOME_SETTINGS)); return } catch (_: Exception) {}
        try { a.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
    }

    fun show(a: Activity) {
        lateinit var fill: () -> Unit
        val d = object : Dialog(a) {
            override fun onWindowFocusChanged(has: Boolean) { super.onWindowFocusChanged(has); if (has) fill() }
        }
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val dp = a.resources.displayMetrics.density
        val root = FrameLayout(a)
        root.setBackgroundColor(0xB3000008.toInt())
        // Drawn on 960 × 540 and scaled to the screen, as the home screen is.
        val stage = FrameLayout(a)
        root.addView(stage, FrameLayout.LayoutParams((960 * dp).toInt(), (540 * dp).toInt(), Gravity.CENTER))
        root.post {
            val k = minOf(root.width / (960 * dp), root.height / (540 * dp))
            stage.scaleX = k; stage.scaleY = k
        }
        fill = {
            val focus = stage.findFocus()?.tag
            stage.removeAllViews()
            val panel = build(a, d) { fill() }
            stage.addView(panel, FrameLayout.LayoutParams((720 * dp).toInt(), -2, Gravity.CENTER))
            (panel.findViewWithTag<View>(focus) ?: panel.findViewWithTag("go"))?.requestFocus()
        }
        d.setContentView(root)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        fill()
    }

    private fun build(a: Activity, d: Dialog, again: () -> Unit): LinearLayout {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
            it.text = s; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); it.setTextColor(col)
            if (bold) it.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(it)
        }
        fun round(col: Int, r: Float, edge: Int = 0, w: Float = 1f) = GradientDrawable().also {
            it.setColor(col); it.cornerRadius = r * dp; if (edge != 0) it.setStroke(px(w), edge)
        }
        val on = active(a)

        val panel = LinearLayout(a)
        panel.orientation = LinearLayout.VERTICAL
        panel.layoutDirection = View.LAYOUT_DIRECTION_RTL
        panel.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#122860"), Color.parseColor("#081230"))).also {
            it.cornerRadius = 16 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        panel.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(px(18f), 0, px(18f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(word("لەنچەر", 17f, Color.WHITE, true))
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(word("LAUNCHER", 12f, 0xCCFFFFFF.toInt()))
        panel.addView(bar, LinearLayout.LayoutParams(-1, px(48f)))
        panel.addView(View(a).also { it.setBackgroundColor(Y) }, LinearLayout.LayoutParams(-1, px(2f)))
        val body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(px(18f), px(16f), px(18f), px(18f))
        panel.addView(body)

        // The head: the mark, the name, and whether it is on.
        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        val mark = ImageView(a)
        mark.setImageDrawable(LIcon("home", INK))
        mark.setPadding(px(11f), px(11f), px(11f), px(11f))
        mark.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Y, Color.parseColor("#F5B800"))).also { it.cornerRadius = 13 * dp }
        head.addView(mark, LinearLayout.LayoutParams(px(52f), px(52f)))
        val names = LinearLayout(a)
        names.orientation = LinearLayout.VERTICAL
        names.addView(word("Hawez Launcher", 20f, Color.WHITE, true).also { it.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) })
        names.addView(word("شاشەی سەرەکی بۆ تی‌ڤی و بۆکس", 13f, 0xBFFFFFFF.toInt()))
        head.addView(names, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(14f) })
        val state = LinearLayout(a)
        state.gravity = Gravity.CENTER_VERTICAL
        state.setPadding(px(14f), px(6f), px(14f), px(6f))
        val sc = if (on) GREEN else Color.parseColor("#9CA3AF")
        state.background = round(if (on) 0x2422C55E else 0x33000000, 99f, sc)
        state.addView(View(a).also { it.background = GradientDrawable().also { g -> g.shape = GradientDrawable.OVAL; g.setColor(sc) } }, LinearLayout.LayoutParams(px(10f), px(10f)))
        state.addView(word(if (on) "چالاکە" else "ناچالاکە", 14f, sc, true), LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(8f) })
        head.addView(state)
        body.addView(head)

        // What it gives, two in a row.
        val feats = listOf(
            Triple("globe", "وێبگەڕی خێرا لەگەڵ ڕێگری ڕیکلام", "#60A5FA"), Triple("crown", "ڕووکارێکی شاهانە", "#FFD400"),
            Triple("bolt", "سووک لەسەر بۆکسی 1GB RAM", "#22C55E"), Triple("kb", "کیبۆردی کوردی", "#F472B6"),
            Triple("tv", "بۆ تی‌ڤی ئەندرۆیدی تەقلیدی وەک General و هاوشێوەکانی", "#A78BFA"), Triple("box", "بۆ تی‌ڤی بۆکس", "#FB923C"))
        for (r in 0 until 3) {
            val row = LinearLayout(a)
            for (k in 0 until 2) {
                val (icon, text, hex) = feats[r * 2 + k]
                val col = Color.parseColor(hex)
                val f = LinearLayout(a)
                f.gravity = Gravity.CENTER_VERTICAL
                f.setPadding(px(12f), px(8f), px(12f), px(8f))
                f.background = round(0x0DFFFFFF, 12f, 0x3378AAFF)
                val ic = ImageView(a)
                ic.setImageDrawable(LIcon(icon, col))
                ic.setPadding(px(7f), px(7f), px(7f), px(7f))
                ic.background = round((col and 0x00FFFFFF) or 0x22000000, 10f, (col and 0x00FFFFFF) or 0x88000000.toInt())
                f.addView(ic, LinearLayout.LayoutParams(px(36f), px(36f)))
                val t = word(text, 14f, Color.WHITE, true)
                t.maxLines = 2
                f.addView(t, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(12f) })
                row.addView(f, LinearLayout.LayoutParams(0, px(58f), 1f).also { if (k == 1) it.marginStart = px(10f) })
            }
            body.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(if (r == 0) 14f else 10f) })
        }

        // Off: the three steps. On: that it is the home now.
        val line = LinearLayout(a)
        line.gravity = Gravity.CENTER_VERTICAL
        if (on) {
            line.addView(word("✓ لەنچەری Hawez ئێستا شاشەی سەرەکییە. HOME لێبدە بۆ بینینی.", 15f, GREEN, true))
        } else {
            line.addView(word("چۆن؟", 15f, Y, true))
            listOf("«چالاککردن» لێبدە", "Hawez HD و Always هەڵبژێرە", "HOME لێبدە").forEachIndexed { i, s ->
                if (i > 0) line.addView(word("‹", 15f, 0x80FFFFFF.toInt()), LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(10f) })
                val n = word((i + 1).toString(), 13f, Y, true)
                n.gravity = Gravity.CENTER
                n.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                n.background = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(0x38FFD400) }
                line.addView(n, LinearLayout.LayoutParams(px(22f), px(22f)).also { it.marginStart = px(10f) })
                line.addView(word(s, 15f), LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(7f) })
            }
        }
        body.addView(line, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(14f) })

        // The buttons: yellow under the remote, with dark words.
        fun button(tag: String, label: String, icon: String?, look: GradientDrawable, ink: Int, go: () -> Unit): LinearLayout {
            val b = LinearLayout(a)
            b.tag = tag
            b.gravity = Gravity.CENTER
            b.setPadding(px(12f), 0, px(12f), 0)
            val ic = icon?.let { LIcon(it, ink) }
            if (ic != null) b.addView(ImageView(a).also { it.setImageDrawable(ic) }, LinearLayout.LayoutParams(px(18f), px(18f)).also { it.marginEnd = px(10f) })
            val n = word(label, 15f, ink, true)
            b.addView(n)
            val s = StateListDrawable()
            s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Y, Color.parseColor("#F5B800"))).also { it.cornerRadius = 12 * dp; it.setStroke(px(2f), Color.WHITE) })
            s.addState(intArrayOf(), look)
            b.background = s
            b.isFocusable = true
            b.isClickable = true
            b.setOnFocusChangeListener { _, has ->
                n.setTextColor(if (has) INK else ink)
                ic?.let { it.color = if (has) INK else ink; it.invalidateSelf() }
            }
            b.setOnClickListener { go() }
            return b
        }
        val row = LinearLayout(a)
        val go = if (on) button("go", "✕ ناچالاککردن · گەڕانەوە بۆ لەنچەری پێشوو", null,
            round(0x2EE11D48, 12f, Color.parseColor("#E11D48"), 2f), Color.WHITE) {
            HomeActivity.set(a, false)
            Toastish.say(a, "لەنچەری پێشوو گەڕایەوە")
            again()
        } else button("go", "چالاککردن وەک شاشەی سەرەکی", "home",
            round(0x26FFD400, 12f, Y, 2f), Y) {
            HomeActivity.set(a, true)
            Toastish.say(a, "Hawez HD هەڵبژێرە و «Always / هەمیشە» دابگرە")
            homePage(a)
        }
        row.addView(go, LinearLayout.LayoutParams(0, px(46f), 1.4f))
        val page = button("page", "پەڕەی Home app ی ئەندرۆید", "gear", round(0x14FFFFFF, 12f, 0x4D78AAFF), Color.WHITE) { homePage(a) }
        row.addView(page, LinearLayout.LayoutParams(0, px(46f), 1f).also { it.marginStart = px(12f) })
        body.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(14f) })
        return panel
    }

    // Thin line icons of this window, drawn on 24 × 24.
    private class LIcon(kind: String, var color: Int) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).also {
            it.style = Paint.Style.STROKE; it.strokeCap = Paint.Cap.ROUND; it.strokeJoin = Paint.Join.ROUND; it.strokeWidth = 1.8f
        }
        private val path = Path().also { p ->
            fun line(vararg xy: Float) { p.moveTo(xy[0], xy[1]); var k = 2; while (k < xy.size) { p.lineTo(xy[k], xy[k + 1]); k += 2 } }
            fun box(l: Float, t: Float, r: Float, b: Float, c: Float) = p.addRoundRect(RectF(l, t, r, b), c, c, Path.Direction.CW)
            when (kind) {
                "home" -> { line(4f, 11f, 12f, 4f, 20f, 11f, 20f, 20f, 4f, 20f, 4f, 11f); line(10f, 20f, 10f, 14f, 14f, 14f, 14f, 20f) }
                "globe" -> { p.addCircle(12f, 12f, 9f, Path.Direction.CW); p.addOval(RectF(8f, 3f, 16f, 21f), Path.Direction.CW); line(3f, 12f, 21f, 12f) }
                "crown" -> line(3f, 8f, 7f, 12f, 12f, 5f, 17f, 12f, 21f, 8f, 19f, 19f, 5f, 19f, 3f, 8f)
                "bolt" -> line(13f, 2f, 4f, 14f, 11f, 14f, 10f, 22f, 19f, 10f, 12f, 10f, 13f, 2f)
                "kb" -> { box(2f, 6f, 22f, 18f, 2f); line(6f, 10f, 7f, 10f); line(10f, 10f, 11f, 10f); line(14f, 10f, 15f, 10f); line(18f, 10f, 19f, 10f); line(7f, 14f, 17f, 14f) }
                "tv" -> { box(3f, 6f, 21f, 18f, 2f); line(8f, 21f, 16f, 21f); line(9f, 3f, 12f, 6f, 15f, 3f) }
                "box" -> { box(3f, 8f, 21f, 17f, 2f); line(7f, 12.5f, 11f, 12.5f); line(16f, 12.5f, 17f, 12.5f) }
                else -> { p.addCircle(12f, 12f, 3f, Path.Direction.CW); p.addCircle(12f, 12f, 7f, Path.Direction.CW)
                    for (i in 0 until 8) { val r = Math.toRadians(i * 45.0); line(12 + 7 * Math.cos(r).toFloat(), 12 + 7 * Math.sin(r).toFloat(), 12 + 9.5f * Math.cos(r).toFloat(), 12 + 9.5f * Math.sin(r).toFloat()) } }
            }
        }

        override fun draw(c: Canvas) {
            val b = bounds
            val k = minOf(b.width(), b.height()) / 24f
            paint.color = color
            c.save()
            c.translate(b.left + (b.width() - 24 * k) / 2, b.top + (b.height() - 24 * k) / 2)
            c.scale(k, k)
            c.drawPath(path, paint)
            c.restore()
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha }
        override fun setColorFilter(cf: ColorFilter?) { paint.colorFilter = cf }
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = PixelFormat.TRANSLUCENT
    }
}
