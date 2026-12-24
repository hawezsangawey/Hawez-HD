package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.media3.common.text.Cue
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.SubtitleView

// «ژێرنووس»: the page of the subtitles' look (Subs.kt), sample 3. The rows on one side, each changed with ◀ ▶, OK or a
// finger; on the other a small picture with a line written by the player's own subtitles, so it is as on the channel.
// Opened from Settings → لێدەر و دەنگ (SettingsRows.kt) and from the window of the sound and the subtitles (Tracks.kt).
@OptIn(UnstableApi::class)
class SubsPage(private val a: Activity) {
    private val ui = AvUi(a)
    private val prefs = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private val sample = SubtitleView(a)
    private val rows = LinearLayout(a)
    private val d = Dialog(a, android.R.style.Theme_Material_NoActionBar)

    fun show() {
        val root = FrameLayout(a)
        root.addView(Backdrop(a, true), FrameLayout.LayoutParams(-1, -1))
        val all = LinearLayout(a)
        all.orientation = LinearLayout.VERTICAL
        all.layoutDirection = ui.dir
        val side = ui.u(if (ui.tall) 18f else 34f)
        all.setPadding(side, ui.u(if (ui.tall) 34f else 22f), side, ui.u(14f))
        val head = ui.line()
        val back = FrameLayout(a)
        back.background = ui.lit(20f)
        back.isClickable = true
        back.isFocusable = ui.touch
        back.contentDescription = ui.say("گەڕانەوە", "رجوع", "Back")
        back.addView(ui.icon(if (ui.rtl) "right" else "left"), FrameLayout.LayoutParams(ui.u(21f), ui.u(21f), Gravity.CENTER))
        back.setOnClickListener { d.dismiss() }
        head.addView(back, ui.box(40f, 40f))
        head.addView(ui.word(ui.say("ژێرنووس", "الترجمة", "Subtitles"), 25f), LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = ui.u(12f) })
        head.addView(ui.word(ui.say("بۆ کەناڵەکان و VOD", "للقنوات و VOD", "For channels and VOD"), 14f, AvUi.PALE))
        all.addView(head, LinearLayout.LayoutParams(-1, -2).also { it.bottomMargin = ui.u(18f) })

        rows.orientation = LinearLayout.VERTICAL
        val roll = ScrollView(a)
        roll.isVerticalScrollBarEnabled = false
        roll.addView(rows)
        val show = LinearLayout(a)
        show.orientation = LinearLayout.VERTICAL
        val pic = FrameLayout(a)
        pic.background = ui.glass(Color.BLACK, 18f)
        pic.clipToOutline = true
        pic.addView(Hills(a), FrameLayout.LayoutParams(-1, -1))
        pic.addView(sample, FrameLayout.LayoutParams(-1, -1))
        pic.addView(View(a).also { it.background = ui.glass(Color.TRANSPARENT, 18f, 0x59FFFFFF) }, FrameLayout.LayoutParams(-1, -1))
        val wide = a.resources.displayMetrics.widthPixels - 2 * side
        val w = if (ui.tall) wide else (wide * .455f).toInt()
        show.addView(pic, LinearLayout.LayoutParams(w, w * 9 / 16))
        show.addView(ui.word(ui.say("پێشبینین: وەک لەسەر شاشە دەردەکەوێت", "معاينة: كما تظهر على الشاشة", "Preview: as it is on the screen"), 14f, AvUi.PALE).also { it.textAlignment = View.TEXT_ALIGNMENT_CENTER },
            LinearLayout.LayoutParams(-1, -2).also { it.topMargin = ui.u(11f) })
        if (ui.tall) {
            all.addView(show, LinearLayout.LayoutParams(-1, -2).also { it.bottomMargin = ui.u(16f) })
            all.addView(roll, LinearLayout.LayoutParams(-1, 0, 1f))
        } else {
            val two = LinearLayout(a)
            two.layoutDirection = ui.dir
            two.addView(roll, LinearLayout.LayoutParams(0, -1, 1f))
            two.addView(show, LinearLayout.LayoutParams(w, -2).also { it.marginStart = ui.u(20f) })
            all.addView(two, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        all.addView(ui.keys("◀ ▶" to ui.say("گۆڕین", "تغيير", "Change"), "BACK" to ui.say("گەڕانەوە", "رجوع", "Back")), LinearLayout.LayoutParams(-1, -2).also { it.topMargin = ui.u(8f) })
        root.addView(all, FrameLayout.LayoutParams(-1, -1))
        fill()
        sample.setCues(listOf(Cue.Builder().setText(ui.say("خۆر لە پشت چیاکانەوە ئاوا دەبێت", "تغيب الشمس خلف الجبال", "The sun sets behind the mountains")).build()))
        Subs.put(sample)
        d.setContentView(root)
        d.window?.let {
            it.setBackgroundDrawable(ColorDrawable(0xFF142F7A.toInt()))
            it.statusBarColor = 0xFF142F7A.toInt()
            it.navigationBarColor = 0xFF3A2C7A.toInt()
        }
        d.show()
        d.window?.setLayout(-1, -1)
        rows.getChildAt(0)?.requestFocus()
    }

    private fun fill() {
        rows.removeAllViews()
        val y = ui.say("بەڵێ", "نعم", "Yes"); val n = ui.say("نەخێر", "لا", "No")
        choice("subs", ui.say("خۆی دەربکەوێت", "تظهر تلقائياً", "Show by themselves"), listOf(n, y), if (prefs.getBoolean("subs_auto", false)) 1 else 0) {
            prefs.edit().putBoolean("subs_auto", it == 1).apply() }
        part(0, "size", ui.say("قەبارە", "الحجم", "Size"), listOf(ui.say("بچووک", "صغير", "Small"), ui.say("ئاسایی", "عادي", "Normal"), ui.say("گەورە", "كبير", "Large"), ui.say("زۆر گەورە", "كبير جداً", "Very large")))
        colors()
        part(2, "back", ui.say("پشتەوە", "الخلفية", "Background"), listOf(ui.say("بێ پشتەوە", "بدون", "None"), ui.say("نیوە ڕوون", "نصف شفافة", "Half clear"), ui.say("ڕەش", "سوداء", "Black")))
        part(3, "edge", ui.say("لێوار", "الحافة", "Edge"), listOf(ui.say("بێ لێوار", "بدون", "None"), ui.say("سێبەر", "ظل", "Shadow"), ui.say("هێڵی ڕەش", "إطار أسود", "Outline")))
        part(4, "place", ui.say("شوێن", "الموضع", "Place"), listOf(ui.say("خوارەوە", "أسفل", "Bottom"), ui.say("بەرزتر", "أعلى قليلاً", "Higher"), ui.say("سەرەوە", "فوق", "Top")))
        val r = ui.word(ui.say("گەڕانەوە بۆ شێوەی بنەڕەت", "العودة إلى الشكل الأصلي", "Back to the first look"), 16f)
        r.gravity = Gravity.CENTER
        r.textAlignment = View.TEXT_ALIGNMENT_CENTER
        r.background = ui.lit(13f)
        r.isFocusable = true
        r.isClickable = true
        r.setOnClickListener { Subs.forget(a); told(); fill(); rows.getChildAt(rows.childCount - 1)?.requestFocus() }
        put(r)
    }

    private fun put(v: View) = rows.addView(v, LinearLayout.LayoutParams(-1, ui.u(50f)).also { it.bottomMargin = ui.u(7f) })
    private fun told() { Subs.put(sample); Subs.apply(a) }
    private fun part(i: Int, sign: String, name: String, names: List<String>) = choice(sign, name, names, Subs.now(a, i)) { Subs.set(a, i, it); told() }

    // ◀ goes on in Kurdish and Arabic, ▶ in English, as they are read.
    private fun turned(r: View, go: (Int) -> Unit) {
        r.setOnKeyListener { _, k, e ->
            if (k != KeyEvent.KEYCODE_DPAD_LEFT && k != KeyEvent.KEYCODE_DPAD_RIGHT) return@setOnKeyListener false
            if (e.action == KeyEvent.ACTION_DOWN) go(if ((k == KeyEvent.KEYCODE_DPAD_LEFT) == ui.rtl) 1 else -1)
            true
        }
        r.setOnClickListener { go(1) }
    }

    private fun choice(sign: String, name: String, names: List<String>, now: Int, pick: (Int) -> Unit) {
        var at = now.coerceIn(names.indices)
        val v = ui.word(names[at], 15f, 0xFFFFE066.toInt())
        v.textAlignment = View.TEXT_ALIGNMENT_CENTER
        fun go(by: Int) { at = (at + by + names.size) % names.size; v.text = names[at]; Fonts.fit(v); pick(at) }
        fun arrow(kind: String, by: Int) = ImageView(a).also {
            it.setImageDrawable(AvIcon(kind))
            val g = ui.u(8f)
            it.setPadding(g, g, g, g)
            it.setOnClickListener { go(by) }
            it.isFocusable = false
        }
        val r = ui.row(ui.icon(sign), name, emptyList(), 16f) {}
        r.addView(arrow(if (ui.rtl) "right" else "left", -1), ui.box(34f, 40f))
        r.addView(v, LinearLayout.LayoutParams(ui.u(86f), -2))
        r.addView(arrow(if (ui.rtl) "left" else "right", 1), ui.box(34f, 40f))
        turned(r) { go(it) }
        put(r)
    }

    private fun colors() {
        val all = ArrayList<View>()
        fun paint() = all.forEachIndexed { i, v ->
            v.background = ui.glass(Color.TRANSPARENT, 15f, if (i == Subs.now(a, 1)) Color.WHITE else 0)
        }
        fun pick(i: Int) { Subs.set(a, 1, i); paint(); told() }
        val r = ui.row(ui.icon("color"), ui.say("ڕەنگ", "اللون", "Colour"), emptyList(), 16f) {}
        Subs.COLORS.forEachIndexed { i, c ->
            val v = ImageView(a)
            v.setImageDrawable(ui.glass(c, 11f).also { it.setSize(ui.u(20f), ui.u(20f)) })
            val g = ui.u(5f)
            v.setPadding(g, g, g, g)
            v.isFocusable = false
            v.setOnClickListener { pick(i) }
            all.add(v)
            r.addView(v, ui.box(30f, 30f, 3f))
        }
        paint()
        turned(r) { by -> pick((Subs.now(a, 1) + by + Subs.COLORS.size) % Subs.COLORS.size) }
        put(r)
    }

    // Mountains at sunset, behind the line that is tried.
    private class Hills(c: Context) : View(c) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(c: Canvas) {
            val w = width / 960f; val h = height / 540f
            if (w <= 0) return
            c.save()
            c.scale(w, h)
            p.shader = LinearGradient(0f, 0f, 0f, 540f, intArrayOf(0xFF1B2F55.toInt(), 0xFFA5647A.toInt(), 0xFFF0A868.toInt()), floatArrayOf(0f, .45f, .68f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, 960f, 540f, p)
            p.shader = RadialGradient(330f, 262f, 150f, intArrayOf(0xFFFFF1C4.toInt(), 0xBFFFD98C.toInt(), 0x00FFB35C), floatArrayOf(0f, .25f, 1f), Shader.TileMode.CLAMP)
            c.drawCircle(330f, 262f, 150f, p)
            p.shader = null
            fun hill(col: Int, vararg f: Float) {
                val q = Path()
                q.moveTo(0f, 540f)
                var i = 0
                while (i < f.size) { q.lineTo(f[i], f[i + 1]); i += 2 }
                q.lineTo(960f, 540f)
                q.close()
                p.color = col
                c.drawPath(q, p)
            }
            hill(0xFF7A5673.toInt(), 0f, 300f, 90f, 235f, 160f, 270f, 260f, 190f, 350f, 262f, 430f, 215f, 540f, 285f, 640f, 200f, 740f, 270f, 850f, 210f, 960f, 280f)
            hill(0xFF4C3F60.toInt(), 0f, 350f, 120f, 290f, 230f, 340f, 340f, 285f, 470f, 350f, 600f, 290f, 720f, 345f, 850f, 295f, 960f, 340f)
            hill(0xFF2C3148.toInt(), 0f, 405f, 180f, 380f, 420f, 400f, 660f, 380f, 960f, 410f)
            hill(0xFF1B2136.toInt(), 0f, 455f, 260f, 440f, 560f, 462f, 960f, 448f)
            c.restore()
        }
    }
}
