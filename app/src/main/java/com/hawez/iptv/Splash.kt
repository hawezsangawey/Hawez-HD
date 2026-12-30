package com.hawez.iptv

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat

// The screen the app opens with: soft bubbles of pink, blue and yellow light drift behind, the Hawez H comes
// forward and settles, "Hawez" rises under it with HD in a yellow capsule, a pink-to-blue line fills, and after
// little more than a second it all fades away over the app, which loads behind it meanwhile.
// Its ground is in the colours of the look chosen in Settings (Looks.kt).
object Splash {
    fun show(a: Activity) {
        // Another opening, chosen in the plugins (PlugBoot.kt).
        if (PlugBoot.open(a)) return
        val root = a.findViewById<ViewGroup?>(android.R.id.content) ?: return
        // The channel behind it is not heard yet (Quiet.kt).
        Quiet.cover(a)
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val look = Looks.now(a)

        val cover = FrameLayout(a)
        cover.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, look.screen)
        // Takes the touches meant for the app while it is there.
        cover.isClickable = true

        // The bubbles of light: places and sizes fixed, so the screen is the same each time.
        val tints = intArrayOf(Color.parseColor("#59FF2E93"), Color.parseColor("#5919D3FF"), Color.parseColor("#59FFE066"))
        val spots = arrayOf(floatArrayOf(.08f, .18f, 90f), floatArrayOf(.80f, .12f, 120f), floatArrayOf(.18f, .72f, 140f), floatArrayOf(.70f, .78f, 100f),
            floatArrayOf(.45f, .08f, 60f), floatArrayOf(.92f, .50f, 80f), floatArrayOf(.04f, .48f, 70f), floatArrayOf(.55f, .90f, 70f),
            floatArrayOf(.30f, .30f, 50f), floatArrayOf(.66f, .36f, 56f))
        val dm = a.resources.displayMetrics
        val bubbles = ArrayList<View>()
        for ((k, sp) in spots.withIndex()) {
            val b = View(a)
            b.background = GradientDrawable().also {
                it.gradientType = GradientDrawable.RADIAL_GRADIENT
                it.gradientRadius = sp[2] * dp / 2
                it.colors = intArrayOf(tints[k % 3], Color.TRANSPARENT)
                it.shape = GradientDrawable.OVAL
            }
            val size = px(sp[2])
            val lp = FrameLayout.LayoutParams(size, size)
            lp.leftMargin = (dm.widthPixels * sp[0]).toInt() - size / 2
            lp.topMargin = (dm.heightPixels * sp[1]).toInt() - size / 2
            b.alpha = 0f
            cover.addView(b, lp)
            bubbles.add(b)
        }

        val glow = ImageView(a)
        glow.setImageResource(R.drawable.glow)
        glow.scaleType = ImageView.ScaleType.FIT_XY
        glow.imageTintList = ColorStateList.valueOf(Color.parseColor("#FF2E93"))
        glow.alpha = 0f
        cover.addView(glow, FrameLayout.LayoutParams(px(460f), px(460f), Gravity.CENTER))

        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_HORIZONTAL
        val mark = ImageView(a)
        mark.setImageResource(R.drawable.logo_h)
        mark.scaleType = ImageView.ScaleType.FIT_CENTER
        col.addView(mark, LinearLayout.LayoutParams(px(118f), px(110f)))

        // "Hawez", and HD in a yellow capsule.
        val fontId = a.resources.getIdentifier("my_font", "font", a.packageName)
        val own = if (fontId == 0) null else try { ResourcesCompat.getFont(a, fontId) } catch (_: Exception) { null }
        val word = LinearLayout(a)
        word.gravity = Gravity.CENTER_VERTICAL
        word.layoutDirection = View.LAYOUT_DIRECTION_LTR
        val name = TextView(a)
        name.text = "Hawez"
        name.setTextColor(Color.WHITE)
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
        name.letterSpacing = 0.06f
        name.setTypeface(own ?: Typeface.DEFAULT, Typeface.BOLD)
        word.addView(name)
        val hd = TextView(a)
        hd.text = "HD"
        hd.setTextColor(Color.parseColor("#0A1A44"))
        hd.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
        hd.setTypeface(own ?: Typeface.DEFAULT, Typeface.BOLD)
        hd.background = GradientDrawable().also { it.setColor(Color.parseColor("#FFE066")); it.cornerRadius = 99 * dp }
        hd.setPadding(px(14f), 0, px(14f), 0)
        word.addView(hd, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(12f) })
        col.addView(word, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(18f) })

        val track = FrameLayout(a)
        track.background = GradientDrawable().also { it.setColor(Color.parseColor("#33FFFFFF")); it.cornerRadius = 2 * dp }
        val fill = View(a)
        fill.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor("#FF2E93"), Color.parseColor("#19D3FF"))).also { it.cornerRadius = 2 * dp }
        track.addView(fill, FrameLayout.LayoutParams(-1, -1))
        col.addView(track, LinearLayout.LayoutParams(px(140f), px(4f)).also { it.topMargin = px(22f) })
        cover.addView(col, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))

        root.addView(cover, ViewGroup.LayoutParams(-1, -1))

        mark.scaleX = 0.4f
        mark.scaleY = 0.4f
        mark.alpha = 0f
        mark.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(450).setInterpolator(OvershootInterpolator(1.6f)).start()
        glow.animate().alpha(0.35f).setStartDelay(100).setDuration(600).start()
        // The bubbles come up one after another and drift a little upward.
        for ((k, b) in bubbles.withIndex()) {
            b.translationY = 20 * dp
            b.animate().alpha(1f).translationY(-14 * dp).setStartDelay(25L * k).setDuration(1000).start()
        }
        word.alpha = 0f
        word.translationY = 24 * dp
        word.animate().alpha(1f).translationY(0f).setStartDelay(180).setDuration(400).setInterpolator(DecelerateInterpolator()).start()
        fill.pivotX = 0f
        fill.scaleX = 0f
        fill.animate().scaleX(1f).setStartDelay(150).setDuration(800).start()
        cover.animate().alpha(0f).setStartDelay(1000).setDuration(280).withEndAction { root.removeView(cover); Quiet.uncover() }.start()
    }
}
