package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import androidx.recyclerview.widget.RecyclerView

// One look of the app, chosen in Settings ("look"): the colours of the screen behind the list, its two glows,
// the list's card, its rows (as they are, and with the remote on them), the channel card at the bottom of the
// picture, and the colour that stands out (the numbers) with the colour written on it.
class Skin(
    val key: String, val name: String,
    val screen: IntArray, val glowA: Int, val glowB: Int,
    val panelTop: Int, val panelBottom: Int, val panelEdge: Int,
    val rowTop: Int, val rowBottom: Int, val rowEdge: Int,
    val onTop: Int, val onBottom: Int, val onEdge: Int,
    val bar: IntArray, val barEdge: Int,
    val accent: Int, val ink: Int
)

private fun c(s: String) = Color.parseColor(s)
private fun cs(vararg s: String) = IntArray(s.size) { c(s[it]) }

object Looks {
    // The first is the app's own look, as it was before there was a choice.
    val all = listOf(
        Skin("classic", "Classic", cs("#07163A", "#0B2F7A", "#0E5A8F"), c("#FF2E93"), c("#19D3FF"),
            c("#38FFFFFF"), c("#14FFFFFF"), c("#55FFFFFF"), c("#1FFFFFFF"), c("#0DFFFFFF"), c("#26FFFFFF"),
            c("#5589C4FF"), c("#2FFFFFFF"), c("#DDFFFFFF"), cs("#D1963C96", "#DB1C3E96", "#D60E64A0"), c("#61FFFFFF"),
            c("#FFE066"), c("#0A1A44")),
        Skin("black", "Black", cs("#000000", "#050505", "#0D0D0D"), c("#2A2A2A"), c("#1E1E1E"),
            c("#F20D0D0D"), c("#F2000000"), c("#2EFFFFFF"), c("#12FFFFFF"), c("#08FFFFFF"), c("#1FFFFFFF"),
            c("#38FFFFFF"), c("#1FFFFFFF"), c("#FFFFFF"), cs("#EB000000", "#EB0A0A0A", "#EB000000"), c("#3DFFFFFF"),
            c("#FFFFFF"), c("#000000")),
        Skin("glass", "Liquid Glass", cs("#0B1F4F", "#1C3E96", "#3A2C7A"), c("#FF2E93"), c("#19D3FF"),
            c("#52FFFFFF"), c("#1AFFFFFF"), c("#B3FFFFFF"), c("#29FFFFFF"), c("#12FFFFFF"), c("#47FFFFFF"),
            c("#70FFFFFF"), c("#38FFFFFF"), c("#FFFFFF"), cs("#47FFFFFF", "#38FFFFFF", "#47FFFFFF"), c("#B3FFFFFF"),
            c("#FFFFFF"), c("#0A1A44")),
        Skin("gold", "Gold", cs("#0C0A05", "#1A1408", "#2A1F0A"), c("#C9A03A"), c("#7A5A1A"),
            c("#EB1A1408"), c("#EB0C0A05"), c("#C9A03A"), c("#14F3D77A"), c("#08F3D77A"), c("#40C9A03A"),
            c("#99C9A03A"), c("#59F3D77A"), c("#F3D77A"), cs("#F01A1408", "#F02A1F0A", "#F01A1408"), c("#C9A03A"),
            c("#F3D77A"), c("#1A1408")),
        Skin("neon", "Neon", cs("#02050F", "#040A1E", "#06123A"), c("#19D3FF"), c("#FF2E93"),
            c("#EB040A1E"), c("#EB02050F"), c("#19D3FF"), c("#1219D3FF"), c("#0519D3FF"), c("#4019D3FF"),
            c("#4D19D3FF"), c("#2619D3FF"), c("#19D3FF"), cs("#EB040A1E", "#EB06123A", "#EB040A1E"), c("#19D3FF"),
            c("#19D3FF"), c("#02050F")),
        // The colours of the flag of Kurdistan: red above, green below, and the yellow of the sun that stands out.
        Skin("kurdistan", "Kurdistan", cs("#2A060C", "#101410", "#06301A"), c("#C8102E"), c("#1E8C3A"),
            c("#E06A0A18"), c("#E00A4020"), c("#FDB913"), c("#17FFFFFF"), c("#08FFFFFF"), c("#2EFFFFFF"),
            c("#73FDB913"), c("#33FDB913"), c("#FDB913"), cs("#E8C8102E", "#E8181818", "#E81E8C3A"), c("#FDB913"),
            c("#FDB913"), c("#1A1A1A")),
        Skin("emerald", "Emerald", cs("#04140E", "#0B3D2E", "#0F6B4A"), c("#2EE59D"), c("#19D3FF"),
            c("#E60B3D2E"), c("#E6062018"), c("#1E9E6E"), c("#142EE59D"), c("#082EE59D"), c("#402EE59D"),
            c("#592EE59D"), c("#262EE59D"), c("#2EE59D"), cs("#E60B3D2E", "#E60F6B4A", "#E60B3D2E"), c("#2EE59D"),
            c("#2EE59D"), c("#04140E"))
    )

    fun now(ctx: Context): Skin {
        val k = ctx.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("look", "classic")
        return all.firstOrNull { it.key == k } ?: all[0]
    }

    private fun dp(ctx: Context) = ctx.resources.displayMetrics.density

    fun screen(ctx: Context): Drawable = GradientDrawable(GradientDrawable.Orientation.TL_BR, now(ctx).screen)

    private fun grad(top: Int, bottom: Int, edge: Int, r: Float, w: Float, d: Float) =
        GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(top, bottom)).also {
            it.cornerRadius = r * d
            it.setStroke((w * d).toInt().coerceAtLeast(1), edge)
        }

    // The list's card (as glass_panel.xml draws it in the app's own look).
    fun panel(ctx: Context): Drawable {
        val l = now(ctx)
        return grad(l.panelTop, l.panelBottom, l.panelEdge, 28f, 1.5f, dp(ctx))
    }

    // A row of a list, and the same with the remote on it (as glass_row.xml does).
    fun row(ctx: Context, r: Float = 18f): Drawable {
        val l = now(ctx)
        val d = dp(ctx)
        val on = grad(l.onTop, l.onBottom, l.onEdge, r, 2f, d)
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), on)
        s.addState(intArrayOf(android.R.attr.state_pressed), grad(l.onTop, l.onBottom, l.onEdge, r, 2f, d))
        s.addState(intArrayOf(), grad(l.rowTop, l.rowBottom, l.rowEdge, r, 1f, d))
        return s
    }

    // A card in the colours of the channel card: from one side to the other, or corner to corner.
    fun card(ctx: Context, r: Float, across: Boolean = true): GradientDrawable {
        val l = now(ctx)
        val g = GradientDrawable(if (across) GradientDrawable.Orientation.LEFT_RIGHT else GradientDrawable.Orientation.TL_BR, l.bar)
        g.cornerRadius = r * dp(ctx)
        g.setStroke((1.5f * dp(ctx)).toInt(), l.barEdge)
        return g
    }

    // Paints the screen of the channel list in the chosen look: the colours behind, the glows, the card, the rows.
    fun paintList(a: Activity) {
        val panel = a.findViewById<ViewGroup?>(R.id.panel) ?: return
        val l = now(a)
        panel.background = screen(a)
        var glows = 0
        for (i in 0 until panel.childCount) {
            val v = panel.getChildAt(i)
            if (v is ImageView && glows < 2) {
                v.imageTintList = ColorStateList.valueOf(if (glows == 0) l.glowA else l.glowB)
                glows++
            } else if (v is LinearLayout) {
                v.background = panel(a)
            }
        }
        a.findViewById<RecyclerView?>(R.id.list)?.adapter?.let { it.notifyItemRangeChanged(0, it.itemCount) }
    }

    // The kinds of channel card that can be chosen, kept as "bar" in Settings. The first, "keys", is the main one:
    // the full card with the remote's keys under it (InfoKeys.kt).
    val bars = listOf(Pair("keys", "کارت بە دوگمەکان"), Pair("card", "کارتی تەواو"), Pair("gold", "ڕەسیڤەری ڕەش و زێڕ"), Pair("recv", "ڕەسیڤەر"), Pair("glass", "شووشەیی"), Pair("thin", "هێڵی باریک"), Pair("thinh", "باریک بە H"))

    // The card in use: the one chosen in Settings, or the main one when none was chosen (or one no longer here).
    fun barOf(c: Context): String {
        val b = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("bar", "keys") ?: "keys"
        return if (bars.any { it.first == b }) b else "keys"
    }
}

// The two choices of the look in Settings: the look of the app and the kind of channel card. Their chips
// can be more than the page is wide, so they roll sideways under their names.
internal fun SettingsScreen.lookChoices() {
    // The language of the app first (Lang.kt).
    langChoice()
    fun wide(r: LinearLayout): View {
        r.orientation = LinearLayout.VERTICAL
        r.gravity = Gravity.START
        val label = r.getChildAt(0)
        val seg = r.getChildAt(1)
        r.removeView(seg)
        label.layoutParams = lp()
        val roll = HorizontalScrollView(a)
        roll.isHorizontalScrollBarEnabled = false
        roll.addView(seg)
        r.addView(roll, lp(top = 6f))
        return r
    }
    val looks = Looks.all
    val at = looks.indexOf(Looks.now(a)).coerceAtLeast(0)
    add(wide(option("ڕووکاری ئەپ", looks.map { it.name }, at) {
        prefs.edit().putString("look", looks[it].key).apply()
        onLook()
        paint()
    }), 8f)
    // The style: the usual list and card, or one of the second kind, which brings its own list and bar
    // (Style2Bar.kt); not on a phone.
    if (!PhoneLook.phone(a)) {
        val st = Style2.styles
        val now = Style2.of(a)
        add(wide(option("ستایل", st.map { it.second }, st.indexOfFirst { it.first == now }.coerceAtLeast(0)) {
            prefs.edit().putString("style", st[it].first).apply()
            onLook()
        }), 8f)
    }
    val bars = Looks.bars
    val bar = Looks.barOf(a)
    add(wide(option("شێوەی شریتی زانیاری", bars.map { it.second }, bars.indexOfFirst { it.first == bar }.coerceAtLeast(0)) {
        prefs.edit().putString("bar", bars[it].first).apply()
        onLook()
    }), 8f)
    // The look of the app on a phone held upright (PhoneLook.kt), on a phone only. The screen is made anew in it.
    if (PhoneLook.phone(a)) {
        val ph = PhoneLook.STYLES
        val now = prefs.getString("phone_look", "") ?: ""
        val name = when (Lang.code(a)) { "ar" -> "واجهة الهاتف"; "en" -> "Phone look"; else -> "ڕووکاری مۆبایل" }
        add(wide(option(name, ph.map { it.second }, ph.indexOfFirst { it.first == now }.coerceAtLeast(0)) {
            prefs.edit().putString("phone_look", ph[it].first).apply()
            dialog.dismiss()
            a.recreate()
        }), 8f)
    }
}
