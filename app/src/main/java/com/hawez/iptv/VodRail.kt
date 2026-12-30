package com.hawez.iptv

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

// The menu on the right of Hawez VOD (VodActivity.kt): the first page, the search, «کەناڵی ٩٠٠», the week, and then all
// the categories (VodData.cats), however many the server names: it moves up and down with the remote. "pick" is told
// the part chosen.
class VodRail(private val a: Activity, private val pick: (String) -> Unit) {
    companion object {
        const val HOME = ""
        const val FIND = "/find"
        const val LIVE = "/900"
        const val WEEK = "/week"
        // Its width (dp).
        const val WIDE = 146f
    }

    val view = ScrollView(a)
    private val box = LinearLayout(a)
    private val tabs = ArrayList<Pair<String, TextView>>()
    private var now = HOME
    private fun dp(v: Float) = (v * a.resources.displayMetrics.density).toInt()

    init {
        view.isVerticalScrollBarEnabled = false
        view.isFillViewport = true
        view.setBackgroundColor(0xCC08122E.toInt())
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.setPadding(dp(8f), dp(16f), dp(8f), dp(16f))
        view.addView(box)
        fill()
    }

    private fun parts() = listOf(HOME to "سەرەکی", FIND to "گەڕان", LIVE to "کەناڵی ٩٠٠", WEEK to "خشتە") + VodData.catsOf(a).map { it.id to it.short }

    private fun fill() {
        val had = tabs.firstOrNull { it.second.hasFocus() }?.first
        box.removeAllViews()
        tabs.clear()
        val logo = ImageView(a)
        logo.setImageResource(R.drawable.logo_h)
        box.addView(logo, LinearLayout.LayoutParams(dp(40f), dp(40f)).also { it.bottomMargin = dp(10f) })
        for ((k, n) in parts()) {
            val t = TextView(a)
            t.text = n
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            t.gravity = Gravity.CENTER
            t.isFocusable = true
            t.setPadding(dp(4f), dp(8f), dp(4f), dp(8f))
            t.setOnClickListener { pick(k) }
            t.setOnFocusChangeListener { _, _ -> colours() }
            box.addView(t, LinearLayout.LayoutParams(-1, -2).also { it.bottomMargin = dp(4f) })
            tabs.add(k to t)
            // A thin line between the parts and the categories.
            if (k == WEEK) box.addView(View(a).also { it.setBackgroundColor(0x4078AAFF) }, LinearLayout.LayoutParams(dp(90f), dp(1f)).also { it.topMargin = dp(4f); it.bottomMargin = dp(8f) })
        }
        if (had != null) tab(had)?.requestFocus()
    }

    fun tab(k: String): TextView? = (tabs.firstOrNull { it.first == k } ?: tabs.firstOrNull())?.second

    // "k" is the part open now; the categories are made again when the server has sent others.
    fun paint(k: String) {
        now = k
        if (parts() != tabs.map { it.first to it.second.text.toString() }) fill()
        colours()
    }

    private fun colours() {
        for ((k, t) in tabs) {
            val on = k == now
            t.setTextColor(if (on) 0xFF0A1A44.toInt() else if (t.hasFocus()) Color.WHITE else 0xFF8EA2D6.toInt())
            t.typeface = if (on) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            val d = a.resources.displayMetrics.density
            t.background = if (!on && !t.hasFocus()) null else GradientDrawable().also { g ->
                g.cornerRadius = 14 * d
                g.setColor(if (on) 0xFFFFD400.toInt() else 0x33FFFFFF)
                if (t.hasFocus()) g.setStroke(dp(2f), Color.WHITE)
            }
            Fonts.fit(t)
        }
    }
}

// A film whose link the list kept on the TV does not have (one brought before everything was open to every code).
fun vodPremium(a: Activity, it: VodItem) = Toastish.say(a, "«" + it.title + "» ئێستا بەردەست نییە، کەمێکی تر هەوڵ بدەوە")
