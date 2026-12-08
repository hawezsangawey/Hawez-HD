package com.hawez.iptv

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView

// The notice that covers the picture while a channel's link is down: the app's colours, and a glass card
// with the Hawez mark and the words for the viewer. While it is shown the link is tried again every
// RETRY_MS, by calling "again"; the screen hides the notice as soon as the channel plays.
class DownNotice(private val a: Activity, private val again: () -> Unit) {
    companion object {
        const val RETRY_MS = 20_000L
    }

    private val dp = a.resources.displayMetrics.density
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val fill = ViewGroup.LayoutParams.MATCH_PARENT

    // A television or a tablet has room for larger writing than a phone.
    private val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480

    // The channel list, which covers the left of the screen while it is open.
    private val panel: View? = a.findViewById(R.id.panel)
    private val holder = FrameLayout(a)
    private val retry = Runnable { again() }
    // Why the link failed, small and under the words: for the owner, when a channel will not play.
    private lateinit var why: TextView

    // Add this to the video box, above the picture.
    val view: View = build()

    private fun px(v: Int) = (v * dp).toInt()

    private fun text(id: Int, sp: Float, color: String, bold: Boolean = false): TextView {
        val t = TextView(a)
        t.text = a.getString(id)
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(Color.parseColor(color))
        t.gravity = Gravity.CENTER
        t.maxWidth = px(if (big) 560 else 380)
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        // Kurdish writing takes the app's own font.
        Fonts.fit(t)
        return t
    }

    // A soft light of one colour behind the card, as on the channel list.
    private fun glow(color: String, strength: Float): ImageView {
        val g = ImageView(a)
        g.setImageResource(R.drawable.glow)
        g.scaleType = ImageView.ScaleType.FIT_XY
        g.setColorFilter(Color.parseColor(color))
        g.alpha = strength
        return g
    }

    private fun below(gap: Int): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(wrap, wrap)
        p.topMargin = px(gap)
        return p
    }

    private fun build(): View {
        val root = FrameLayout(a)
        root.setBackgroundResource(R.drawable.bg_screen)
        val pink = FrameLayout.LayoutParams(px(520), px(520), Gravity.TOP or Gravity.LEFT)
        pink.setMargins(-px(160), -px(160), 0, 0)
        root.addView(glow("#FF2E93", 0.55f), pink)
        val blue = FrameLayout.LayoutParams(px(520), px(520), Gravity.BOTTOM or Gravity.RIGHT)
        blue.setMargins(0, 0, -px(140), -px(200))
        root.addView(glow("#19D3FF", 0.5f), blue)

        val card = LinearLayout(a)
        card.orientation = LinearLayout.VERTICAL
        card.setGravity(Gravity.CENTER_HORIZONTAL)
        card.layoutDirection = View.LAYOUT_DIRECTION_RTL
        card.setBackgroundResource(R.drawable.glass_panel)
        card.setPadding(px(28), px(22), px(28), px(22))

        val logo = ImageView(a)
        logo.setImageResource(R.drawable.logo_h)
        val high = if (big) 56 else 40
        card.addView(logo, LinearLayout.LayoutParams(px(high * 256 / 238), px(high)))
        card.addView(text(R.string.down_title, if (big) 26f else 20f, "#FFE066", true), below(12))
        card.addView(text(R.string.down_text, if (big) 21f else 16f, "#FFFFFF"), below(6))
        card.addView(text(R.string.down_note, if (big) 16f else 14f, "#CCFFFFFF"), below(10))
        why = TextView(a)
        why.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (big) 13f else 11f)
        why.setTextColor(Color.parseColor("#99FFFFFF"))
        why.gravity = Gravity.CENTER
        why.textDirection = View.TEXT_DIRECTION_LTR
        why.maxWidth = px(if (big) 560 else 380)
        why.visibility = View.GONE
        card.addView(why, below(8))

        // A small turning ring: the link is being tried again.
        val ring = ProgressBar(a)
        ring.isIndeterminate = true
        ring.indeterminateTintList = ColorStateList.valueOf(Color.parseColor("#FFD400"))
        val ringAt = LinearLayout.LayoutParams(px(26), px(26))
        ringAt.topMargin = px(12)
        card.addView(ring, ringAt)

        val cardAt = FrameLayout.LayoutParams(wrap, wrap, Gravity.CENTER)
        cardAt.setMargins(px(16), px(16), px(16), px(16))
        holder.addView(card, cardAt)
        root.addView(holder, FrameLayout.LayoutParams(fill, fill))

        root.visibility = View.GONE
        // The list opens and closes while the notice is up: the card moves with it.
        root.viewTreeObserver.addOnGlobalLayoutListener { place() }
        return root
    }

    // Keeps the card in the part of the picture that the channel list leaves free.
    private fun place() {
        val left = if (panel != null && panel.visibility == View.VISIBLE) panel.width else 0
        if (holder.paddingLeft != left) holder.setPadding(left, 0, 0, 0)
    }

    // The link is down: show the notice, and try the link again in a while. "detail" is why, if known.
    fun show(detail: String = "") {
        why.text = detail
        why.visibility = if (detail.isEmpty()) View.GONE else View.VISIBLE
        place()
        view.visibility = View.VISIBLE
        view.removeCallbacks(retry)
        view.postDelayed(retry, RETRY_MS)
    }

    // The channel plays, or another one was chosen.
    fun hide() {
        view.removeCallbacks(retry)
        view.visibility = View.GONE
    }

    // The screen is going away: nothing is tried until it is back.
    fun pause() {
        view.removeCallbacks(retry)
    }
}
