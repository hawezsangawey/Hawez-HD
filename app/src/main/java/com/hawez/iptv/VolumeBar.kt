package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

// The sound's level in hundredths: "now" steps of "max" (0 when there are none).
fun volumePercent(now: Int, max: Int): Int = if (max <= 0) 0 else (now * 100 / max).coerceIn(0, 100)

// The sound of the device, changed with Left and Right of the remote while a channel fills the screen.
// Seven looks, chosen in the receiver menu → ڕووکارەکان · Skins (pref vol_style, RxExtras.kt):
// «سەرەکی» (Volume 3 of 24 Dec, the first): a capsule at the bottom, in the colours of the look (VolumePill.kt);
// «کەپسوول» (sample V2f): a glass capsule on the left filling with yellow from below, the number in it;
// «شریت» (sample N3): a receiver bar at the bottom, a yellow speaker, rising pieces and a big number;
// V3 «ڕیسیڤەری کلاسیک», V4 «ئەڵقە», V5 «ستوونی لای ڕاست» and V6 «مینی لە سەرەوە» (samples of 20 Dec, VolLook).
// A device whose sound cannot be changed here always gets the bar, with a word to use the TV's own remote.
// While the channel's card is on the screen the first one is used, over the card, whichever was chosen.
// It goes away by itself two seconds after the last press. Its drawings are in VolumeLooks.kt.
class VolumeBar(private val a: Activity) {
    private val dp = a.resources.displayMetrics.density
    private val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480
    private val audio = a.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val capsule = Capsule(dp)
    private val cap = View(a)
    private val bar = LinearLayout(a)
    private val barSpeaker = Speaker(Color.parseColor("#0A1A44"))
    private val pieces = Pieces()
    private val number = TextView(a)
    private val note = TextView(a)
    private val hint = TextView(a)
    private var cur: View = bar
    // The looks of 20 Dec, each a view drawn whole by VolLook.
    private val more = LinkedHashMap<String, View>()
    // Over the channel's card, or at the bottom; its colours are those of the look chosen, so it is drawn anew each time it comes.
    private val pill = View(a)
    private val screen = a.findViewById<FrameLayout>(android.R.id.content)
    private val hide = Runnable { val v = cur; v.animate().alpha(0f).setDuration(250).withEndAction { v.visibility = View.GONE }.start() }

    private fun px(v: Float) = (v * dp).toInt()

    init {
        val root = a.findViewById<FrameLayout>(android.R.id.content)
        // The capsule.
        cap.background = capsule
        cap.visibility = View.GONE
        root.addView(cap, FrameLayout.LayoutParams(px(if (big) 64f else 50f), px(if (big) 380f else 260f),
            Gravity.START or Gravity.CENTER_VERTICAL).also { it.marginStart = px(if (big) 30f else 14f) })

        // The bar.
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.layoutDirection = View.LAYOUT_DIRECTION_RTL
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF2122860.toInt(), 0xF5081230.toInt())).also {
            it.cornerRadius = 14 * dp; it.setStroke(px(1f), 0x6678AAFF)
        }
        bar.setPadding(px(18f), px(12f), px(18f), px(12f))
        val ring = FrameLayout(a)
        ring.background = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(Color.parseColor("#FFD400")) }
        ring.addView(ImageView(a).also { it.setImageDrawable(barSpeaker) }, FrameLayout.LayoutParams(px(26f), px(26f), Gravity.CENTER))
        bar.addView(ring, LinearLayout.LayoutParams(px(46f), px(46f)))
        val mid = LinearLayout(a)
        mid.orientation = LinearLayout.VERTICAL
        val labels = LinearLayout(a)
        val name = word("دەنگ · VOLUME", 12f, 0xCCFFFFFF.toInt())
        hint.text = "◀ کەم · زیاد ▶"
        style(hint, 12f, 0xCCFFFFFF.toInt())
        labels.addView(name)
        labels.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        labels.addView(hint)
        mid.addView(labels, LinearLayout.LayoutParams(-1, -2))
        val ps = View(a)
        ps.background = pieces
        mid.addView(ps, LinearLayout.LayoutParams(-1, px(36f)).also { it.topMargin = px(6f) })
        // For a device whose own sound cannot be changed (its sound goes to the television at full).
        note.text = "دەنگ بە ڕیمۆتی تیڤییەکە بگۆڕە"
        style(note, 15f, Color.parseColor("#FFE066"))
        note.visibility = View.GONE
        mid.addView(note, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(4f) })
        bar.addView(mid, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(14f) })
        number.setTextColor(Color.parseColor("#FFD400"))
        number.setTextSize(TypedValue.COMPLEX_UNIT_SP, 38f)
        number.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        number.gravity = Gravity.CENTER
        bar.addView(number, LinearLayout.LayoutParams(px(72f), -2).also { it.marginStart = px(10f) })
        bar.visibility = View.GONE
        val w = minOf(px(560f), (a.resources.displayMetrics.widthPixels * .92f).toInt())
        root.addView(bar, FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).also { it.bottomMargin = px(if (big) 44f else 24f) })

        val k = if (big) 1f else 0.7f
        val ku = Skins.kurdish(a)
        // The card comes while the level is shown (a new channel): the level goes over it, or away.
        a.findViewById<View>(R.id.infoBar)?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (cur.visibility == View.VISIBLE) screen.post { if (cur === pill) VolumePill.place(a, screen, pill) else if (VolumePill.place(a, screen, pill)) hideNow() }
        }
        pill.visibility = View.GONE
        root.addView(pill, FrameLayout.LayoutParams(minOf(px(VolumePill.W * k), (a.resources.displayMetrics.widthPixels * .92f).toInt()), px(VolumePill.H * k)))
        for ((id, lp) in listOf(
            "v3" to FrameLayout.LayoutParams(minOf(px(600f * k), (a.resources.displayMetrics.widthPixels * .92f).toInt()), px(74f * k),
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).also { it.bottomMargin = px(40f * k) },
            "v4" to FrameLayout.LayoutParams(px(200f * k), px(200f * k), Gravity.END or Gravity.CENTER_VERTICAL).also { it.marginEnd = px(46f * k) },
            "v5" to FrameLayout.LayoutParams(px(54f * k), px(380f * k), Gravity.END or Gravity.CENTER_VERTICAL).also { it.marginEnd = px(22f * k) },
            "v6" to FrameLayout.LayoutParams(px(360f * k), px(50f * k), Gravity.TOP or Gravity.CENTER_HORIZONTAL).also { it.topMargin = px(30f * k) })) {
            val v = View(a)
            v.background = VolLook(id, dp * k, ku)
            v.visibility = View.GONE
            root.addView(v, lp)
            more[id] = v
        }
    }

    private fun style(t: TextView, sp: Float, col: Int) {
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); t.setTextColor(col); t.maxLines = 1; Fonts.fit(t)
    }
    private fun word(s: String, sp: Float, col: Int) = TextView(a).also { it.text = s; style(it, sp, col) }

    // One step up (1) or down (-1), then the sound's level shows.
    fun step(d: Int) {
        val stream = AudioManager.STREAM_MUSIC
        val fixed = audio.isVolumeFixed
        if (!fixed) {
            try {
                audio.adjustStreamVolume(stream, if (d > 0) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
            } catch (_: Exception) {}
        }
        val p = if (fixed) 100 else volumePercent(audio.getStreamVolume(stream), audio.getStreamMaxVolume(stream))
        show(p, fixed)
    }

    private fun show(p: Int, fixed: Boolean) {
        val style = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("vol_style", "pill") ?: "pill"
        // Once it is over the card it stays there until it goes, also when the card goes first.
        val over = VolumePill.place(a, screen, pill)
        val up = pill.visibility == View.VISIBLE && cur === pill
        if (!over && !up) VolumePill.rest(pill, px(if (big) 40f else 24f))
        val beside = over || up || style == "pill"
        val drawn = if (beside) pill else if (fixed) null else more[style]
        val useBar = !beside && (fixed || style == "bar")
        if (beside) {
            if (pill.visibility != View.VISIBLE) pill.background = VolumePill(a, dp * (if (big) 1f else .7f), Skins.kurdish(a))
            (pill.background as VolumePill).let { it.fixed = fixed; it.part = p }
        } else if (drawn != null) (drawn.background as VolLook).part = p
        if (useBar) {
            pieces.part = p / 100f
            barSpeaker.off = p == 0
            number.text = p.toString()
            number.setTextColor(Color.parseColor(if (p == 0) "#FF6FAE" else "#FFD400"))
            note.visibility = if (fixed) View.VISIBLE else View.GONE
            hint.visibility = if (fixed) View.GONE else View.VISIBLE
        } else if (drawn == null) {
            capsule.part = p / 100f
            capsule.shown = p
        }
        val v = drawn ?: if (useBar) bar else cap
        if (cur !== v) { cur.removeCallbacks(hide); cur.visibility = View.GONE }
        cur = v
        v.removeCallbacks(hide)
        v.animate().cancel()
        if (v.visibility != View.VISIBLE) {
            v.alpha = 0f
            v.visibility = View.VISIBLE
        }
        v.bringToFront()
        v.animate().alpha(1f).setDuration(150).start()
        v.postDelayed(hide, 2000)
    }

    fun hideNow() {
        for (v in listOf(cap, bar, pill) + more.values) {
            v.removeCallbacks(hide)
            v.animate().cancel()
            v.visibility = View.GONE
        }
    }
}
