package com.hawez.iptv

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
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

// The screen the app opens with: the Hawez H comes forward and settles, "Hawez HD" rises under it, a thin
// line fills, and after under two seconds it all fades away over the app, which loads behind it meanwhile.
// It is in the colours of the look chosen in Settings (Looks.kt).
object Splash {
    fun show(a: Activity) {
        val root = a.findViewById<ViewGroup?>(android.R.id.content) ?: return
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val look = Looks.now(a)

        val cover = FrameLayout(a)
        cover.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, look.screen)
        // Takes the touches meant for the app while it is there.
        cover.isClickable = true

        val glow = ImageView(a)
        glow.setImageResource(R.drawable.glow)
        glow.scaleType = ImageView.ScaleType.FIT_XY
        glow.imageTintList = ColorStateList.valueOf(look.glowA)
        glow.alpha = 0f
        cover.addView(glow, FrameLayout.LayoutParams(px(460f), px(460f), Gravity.CENTER))

        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_HORIZONTAL
        val mark = ImageView(a)
        mark.setImageResource(R.drawable.logo_h)
        mark.scaleType = ImageView.ScaleType.FIT_CENTER
        col.addView(mark, LinearLayout.LayoutParams(px(118f), px(110f)))

        val word = TextView(a)
        val s = SpannableString("Hawez HD")
        s.setSpan(ForegroundColorSpan(look.accent), 6, 8, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        word.text = s
        word.setTextColor(Color.WHITE)
        word.setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
        val fontId = a.resources.getIdentifier("my_font", "font", a.packageName)
        val own = if (fontId == 0) null else try { ResourcesCompat.getFont(a, fontId) } catch (_: Exception) { null }
        word.setTypeface(own ?: Typeface.DEFAULT, Typeface.BOLD)
        col.addView(word, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(18f) })

        val track = FrameLayout(a)
        track.background = GradientDrawable().also { it.setColor(Color.parseColor("#33FFFFFF")); it.cornerRadius = 2 * dp }
        val fill = View(a)
        fill.background = GradientDrawable().also { it.setColor(look.accent); it.cornerRadius = 2 * dp }
        track.addView(fill, FrameLayout.LayoutParams(-1, -1))
        col.addView(track, LinearLayout.LayoutParams(px(140f), px(4f)).also { it.topMargin = px(22f) })
        cover.addView(col, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))

        root.addView(cover, ViewGroup.LayoutParams(-1, -1))

        mark.scaleX = 0.4f
        mark.scaleY = 0.4f
        mark.alpha = 0f
        mark.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(700).setInterpolator(OvershootInterpolator(1.6f)).start()
        glow.animate().alpha(0.35f).setStartDelay(200).setDuration(900).start()
        word.alpha = 0f
        word.translationY = 24 * dp
        word.animate().alpha(1f).translationY(0f).setStartDelay(350).setDuration(600).setInterpolator(DecelerateInterpolator()).start()
        fill.pivotX = 0f
        fill.scaleX = 0f
        fill.animate().scaleX(1f).setStartDelay(300).setDuration(1300).start()
        cover.animate().alpha(0f).setStartDelay(1800).setDuration(450).withEndAction { root.removeView(cover) }.start()
    }
}
