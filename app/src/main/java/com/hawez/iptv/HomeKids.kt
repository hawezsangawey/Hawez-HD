package com.hawez.iptv

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load
import java.io.File

// Where the launcher sends the app (Home.kt): straight to the radios or to the favourites. Kept until the channel
// list is ready in MainActivity, which takes it once (MainActivity.rebuild).
object HomeGo {
    fun open(c: Context, what: String) {
        c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).edit().putString("home_go", what).commit()
        c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }

    fun take(a: MainActivity) {
        val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        val w = p.getString("home_go", "") ?: ""
        if (w.isEmpty() || a.master.isEmpty()) return
        p.edit().remove("home_go").apply()
        when (w) {
            "radio" -> if (!a.radioMode) a.toggleRadio()
            "fav" -> {
                if (a.radioMode) a.toggleRadio()
                val i = a.groups.indexOf(Lists.FAV)
                if (i > 0) { a.gi = i; a.applyGroup() } else Toastish.say(a, "هێشتا دڵخوازت نییە")
            }
        }
        a.setFullscreen(false)
    }
}

// «دۆخی منداڵان» of the launcher, as in the sample S3: only the children's channels and the apps the parents allowed,
// over the home screen; Back does not leave it, only the PIN of the parental lock (Lock.kt) does. When a children's
// profile is made (Profiles.kt), it is put on too, so the channel list shows children's channels only.
object HomeKids {
    private val WORDS = listOf("منداڵ", "مندال", "kid", "cartoon", "child", "أطفال", "اطفال", "كرتون", "كارتون", "spacetoon", "baby")
    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    fun on(c: Context) = prefs(c).getBoolean("home_kids", false)
    private fun apps(c: Context): Set<String> = prefs(c).getStringSet("kids_apps", null)?.toSet() ?: emptySet()

    // The children's channels: those the parents chose (⚙ کەناڵەکان), or, until they choose, those whose name or
    // category says they are for children.
    private fun channels(c: Context, all: List<Channel>): List<Channel> {
        val tv = all.filter { !it.radio }
        val chosen = prefs(c).getStringSet("kids_channels", null) ?: return tv.filter { ch -> WORDS.any { ch.group.contains(it, true) || ch.name.contains(it, true) } }
        return tv.filter { it.url in chosen }
    }
    private fun read(a: HomeActivity) = try { M3u.parse(File(a.filesDir, "playlist.m3u").readText(), a.getString(R.string.other_group)) } catch (_: Exception) { emptyList() }

    fun enter(a: HomeActivity) {
        val p = prefs(a)
        val kid = Profiles.all(a).firstOrNull { it.kids }
        val e = p.edit().putBoolean("home_kids", true)
        if (kid != null) e.putString("profile_before", p.getString("profile", "main")).putString("profile", kid.id)
        e.apply()
        show(a)
    }

    private fun leave(a: HomeActivity, d: Dialog) {
        val p = prefs(a)
        val e = p.edit().putBoolean("home_kids", false)
        p.getString("profile_before", null)?.let { e.putString("profile", it).remove("profile_before") }
        e.apply()
        d.dismiss()
        open = null
    }

    // The parents' door: the PIN when there is one.
    private fun parents(a: HomeActivity, go: () -> Unit) {
        if (Lock.pin(a).isEmpty()) go() else Lock.ask(a, "PIN ی دایک و باوک") { t -> (t == Lock.pin(a)).also { if (it) go() } }
    }

    // The window while it is open; the home screen opens it again when it comes back (HOME key).
    private var open: Dialog? = null
    fun showing() = open?.isShowing == true

    fun show(a: HomeActivity) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val y = Color.parseColor("#FFD400")
        val ink = Color.parseColor("#0A1A44")
        fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
            it.text = s; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); it.setTextColor(col); it.maxLines = 1
            if (bold) it.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(it)
        }
        fun tile(v: View, words: List<TextView>, go: () -> Unit) {
            val s = StateListDrawable()
            s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable().also { it.cornerRadius = 14 * dp; it.setColor(0x33FFD400); it.setStroke(px(3f), y) })
            s.addState(intArrayOf(), v.background ?: GradientDrawable().also { it.cornerRadius = 14 * dp; it.setColor(0x14FFFFFF) })
            v.background = s; v.isFocusable = true; v.isClickable = true
            v.setOnFocusChangeListener { _, has -> words.forEach { t -> t.setTextColor(if (has) y else Color.WHITE) } }
            v.setOnClickListener { go() }
        }
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(a)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.setPadding(px(22f), px(18f), px(22f), px(18f))
        root.background = GradientDrawable(GradientDrawable.Orientation.TR_BL, intArrayOf(Color.parseColor("#0E7490"), Color.parseColor("#0A1638"), Color.parseColor("#040810")))

        // The head: the sign, the name, and the parents' door.
        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(px(18f), px(14f), px(18f), px(14f))
        head.background = GradientDrawable().also { it.cornerRadius = 16 * dp; it.setColor(0xCC0B1638.toInt()); it.setStroke(px(1f), 0x5978AAFF) }
        val sign = ImageView(a)
        sign.setImageDrawable(HomeIcon("kid", ink))
        sign.setPadding(px(14f), px(14f), px(14f), px(14f))
        sign.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(y, Color.parseColor("#F97316"))).also { it.shape = GradientDrawable.OVAL }
        head.addView(sign, LinearLayout.LayoutParams(px(72f), px(72f)))
        val names = LinearLayout(a)
        names.orientation = LinearLayout.VERTICAL
        names.addView(word("دۆخی منداڵان", 24f, Color.WHITE, true))
        names.addView(word("تەنها کەناڵ و ئەپە ڕێگەپێدراوەکان", 13f, 0xCCFFFFFF.toInt()))
        head.addView(names, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(16f) })
        val again = { d.dismiss(); show(a) }
        val chs = word("⚙ کەناڵەکان", 14f)
        chs.setPadding(px(14f), px(8f), px(14f), px(8f))
        tile(chs, listOf(chs)) { parents(a) { chooseChannels(a, again) } }
        head.addView(chs)
        val set = word("⚙ ئەپەکان", 14f)
        set.setPadding(px(14f), px(8f), px(14f), px(8f))
        tile(set, listOf(set)) { parents(a) { choose(a, again) } }
        head.addView(set, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(8f) })
        val out = word("🔒 دەرچوون", 14f)
        out.setPadding(px(14f), px(8f), px(14f), px(8f))
        tile(out, listOf(out)) { parents(a) { leave(a, d) } }
        head.addView(out, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(8f) })
        root.addView(head)

        // The children's channels, from the list the app keeps.
        root.addView(word("کەناڵەکانی منداڵان", 15f, Color.WHITE, true), LinearLayout.LayoutParams(-2, -2).also { it.setMargins(px(4f), px(16f), 0, px(8f)) })
        val chRow = LinearLayout(a)
        val chScroll = HorizontalScrollView(a)
        chScroll.isHorizontalScrollBarEnabled = false
        chScroll.addView(chRow)
        root.addView(chScroll, LinearLayout.LayoutParams(-1, px(110f)))
        var first: View? = null
        Thread {
            val kids = channels(a, read(a)).take(40)
            a.runOnUiThread {
                if (kids.isEmpty()) chRow.addView(word("هیچ کەناڵێکی منداڵان نییە", 14f, 0xAAFFFFFF.toInt()))
                for (c in kids) {
                    val t = FrameLayout(a)
                    t.background = GradientDrawable().also { it.cornerRadius = 14 * dp; it.setColor(0x1AFFFFFF) }
                    val logo = ImageView(a)
                    logo.scaleType = ImageView.ScaleType.FIT_CENTER
                    if (c.logo.isNotEmpty()) logo.load(c.logo)
                    t.addView(logo, FrameLayout.LayoutParams(-1, px(60f), Gravity.TOP).also { it.setMargins(px(10f), px(8f), px(10f), 0) })
                    val n = word(c.name, 13f, Color.WHITE, true)
                    n.gravity = Gravity.CENTER
                    t.addView(n, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).also { it.bottomMargin = px(8f) })
                    tile(t, listOf(n)) { HomeActivity.play(a, c.url) }
                    chRow.addView(t, LinearLayout.LayoutParams(px(150f), px(100f)).also { it.marginEnd = px(12f) })
                    if (first == null) { first = t; t.requestFocus() }
                }
            }
        }.start()

        // The apps the parents allowed.
        root.addView(word("ئەپەکانی منداڵان", 15f, Color.WHITE, true), LinearLayout.LayoutParams(-2, -2).also { it.setMargins(px(4f), px(16f), 0, px(8f)) })
        val apRow = LinearLayout(a)
        val allowed = apps(a)
        val pm = a.packageManager
        val list = HomeApps.list(a, true).filter { it.activityInfo.packageName in allowed }
        if (list.isEmpty()) apRow.addView(word("هێشتا ئەپێک ڕێگەپێنەدراوە (⚙ ئەپەکان)", 13f, 0xAAFFFFFF.toInt()))
        for (r in list.take(6)) {
            val t = LinearLayout(a)
            t.orientation = LinearLayout.VERTICAL
            t.gravity = Gravity.CENTER
            t.addView(ImageView(a).also { it.setImageDrawable(r.loadIcon(pm)) }, LinearLayout.LayoutParams(px(44f), px(44f)))
            val n = word(r.loadLabel(pm).toString(), 13f)
            t.addView(n)
            tile(t, listOf(n)) { a.launchApp(r) }
            apRow.addView(t, LinearLayout.LayoutParams(px(140f), px(96f)).also { it.marginEnd = px(12f) })
        }
        root.addView(apRow)

        d.setContentView(root)
        d.setCancelable(false)
        d.setOnKeyListener { _, k, _ -> k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_PROG_BLUE }
        d.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        open = d
    }

    // The parents choose which channels are the children's: OK puts a ✓ on or off; all the TV channels of the list.
    private fun chooseChannels(a: HomeActivity, done: () -> Unit) {
        Thread {
            val all = read(a).filter { !it.radio }.distinctBy { it.url }
            val now = channels(a, all).map { it.url }.toMutableSet()
            a.runOnUiThread {
                if (all.isEmpty()) { Toastish.say(a, "هێشتا لیستی کەناڵ نییە"); return@runOnUiThread }
                android.app.AlertDialog.Builder(a)
                    .setTitle("کەناڵەکانی منداڵان · ${now.size}")
                    .setMultiChoiceItems(all.map { it.name }.toTypedArray(), all.map { it.url in now }.toBooleanArray()) { _, i, yes ->
                        if (yes) now.add(all[i].url) else now.remove(all[i].url)
                    }
                    .setPositiveButton("پاشەکەوت") { _, _ -> prefs(a).edit().putStringSet("kids_channels", now).apply(); done() }
                    .setNeutralButton("خۆکار") { _, _ -> prefs(a).edit().remove("kids_channels").apply(); done() }
                    .setNegativeButton("گەڕانەوە", null)
                    .show()
            }
        }.start()
    }

    // The parents choose which apps the children may open, hidden ones of the home screen too: OK puts a ✓ on or off.
    private fun choose(a: HomeActivity, done: () -> Unit) {
        val pm = a.packageManager
        val apps = HomeApps.list(a, true)
        val chosen = apps(a).toMutableSet()
        val names = apps.map { it.loadLabel(pm).toString() }.toTypedArray()
        android.app.AlertDialog.Builder(a)
            .setTitle("ئەپەکانی منداڵان")
            .setMultiChoiceItems(names, apps.map { it.activityInfo.packageName in chosen }.toBooleanArray()) { _, i, yes ->
                val p = apps[i].activityInfo.packageName
                if (yes) chosen.add(p) else chosen.remove(p)
            }
            .setPositiveButton("پاشەکەوت") { _, _ -> prefs(a).edit().putStringSet("kids_apps", chosen).apply(); done() }
            .setNegativeButton("گەڕانەوە", null)
            .show()
    }
}
