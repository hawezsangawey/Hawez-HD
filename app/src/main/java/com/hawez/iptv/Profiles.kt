package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.InputFilter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject

// Settings → Features → profiles: each one in the family has a profile of their own, with their own favourites
// and channels watched last. A children's profile shows only the categories for children: those that the
// parental lock does not close (Lock.kt), or, while the lock closes none, those whose names say children.
// When there are two profiles or more, the app asks who is watching as it opens. Leaving a children's
// profile asks for the lock's PIN, when there is one.
object Profiles {
    class One(val id: String, val name: String, val kids: Boolean, val color: String)

    private const val MAIN = "main"
    private val COLORS = listOf("#963C96", "#0E64A0", "#E0457F", "#1E9E6E", "#C9A03A", "#5B4BD6")
    private val KIDS_WORDS = listOf("منداڵ", "مندال", "kid", "cartoon", "child", "أطفال", "اطفال", "كرتون", "كارتون", "spacetoon", "baby")

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    fun on(c: Context) = Features.on(c, Features.PROFILES)

    // Every profile; the first, "main", is always there.
    fun all(c: Context): List<One> {
        val out = arrayListOf(One(MAIN, "سەرەکی", false, COLORS[0]))
        try {
            val arr = JSONArray(prefs(c).getString("profiles", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(One(o.getString("id"), o.getString("name"), o.optBoolean("kids"), o.optString("color", COLORS[i % COLORS.size])))
            }
        } catch (_: Exception) {}
        return out
    }

    private fun save(c: Context, list: List<One>) {
        val arr = JSONArray()
        for (p in list) if (p.id != MAIN) arr.put(JSONObject().put("id", p.id).put("name", p.name).put("kids", p.kids).put("color", p.color))
        prefs(c).edit().putString("profiles", arr.toString()).apply()
    }

    fun now(c: Context): One {
        val id = if (on(c)) prefs(c).getString("profile", MAIN) else MAIN
        return all(c).firstOrNull { it.id == id } ?: all(c)[0]
    }

    // Where a list of one's own is kept (favourites, channels watched last): the main profile keeps the old place.
    fun key(c: Context, base: String): String {
        val p = now(c)
        return if (p.id == MAIN) base else base + "_" + p.id
    }

    // The channels the profile in use may see.
    fun allowed(c: Context, list: List<Channel>): List<Channel> {
        if (!now(c).kids) return list
        // The channels the parents chose for the children in the launcher (HomeKids.kt) come first.
        prefs(c).getStringSet("kids_channels", null)?.let { chosen -> return list.filter { it.url in chosen } }
        val closed = if (Lock.pin(c).isEmpty()) emptySet() else Lock.closed(c)
        return if (closed.isNotEmpty()) list.filter { it.group !in closed }
        else list.filter { ch -> KIDS_WORDS.any { ch.group.contains(it, true) } }
    }

    fun add(c: Context, name: String, kids: Boolean) {
        val list = all(c)
        save(c, list + One("p" + System.currentTimeMillis(), name.trim().take(16), kids, COLORS[list.size % COLORS.size]))
    }

    fun remove(c: Context, id: String) {
        if (id == MAIN) return
        save(c, all(c).filter { it.id != id })
        if (prefs(c).getString("profile", MAIN) == id) prefs(c).edit().putString("profile", MAIN).apply()
    }

    // Who is watching? Asked as the app opens (after its opening screen), when there are two profiles or more.
    fun ask(a: Activity) {
        if (!on(a) || all(a).size < 2) return
        Handler(Looper.getMainLooper()).postDelayed({ if (!a.isFinishing && !a.isDestroyed) pick(a) }, 2300)
    }

    // The window of the profiles: a round sign for each, OK chooses. The app starts again in the one chosen.
    fun pick(a: Activity) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(a)
        root.orientation = LinearLayout.VERTICAL
        root.gravity = Gravity.CENTER
        root.background = Looks.screen(a)
        root.addView(Look.text(a, "کێ سەیر دەکات؟", 28f, "#FFFFFF", true))
        val row = LinearLayout(a)
        row.gravity = Gravity.CENTER
        row.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val cur = now(a)
        var first: View? = null
        for (p in all(a)) {
            val cell = LinearLayout(a)
            cell.orientation = LinearLayout.VERTICAL
            cell.gravity = Gravity.CENTER_HORIZONTAL
            cell.setPadding(px(10f), px(10f), px(10f), px(10f))
            Look.focusable(cell)
            val face = TextView(a)
            face.text = if (p.kids) "★" else p.name.take(1)
            face.gravity = Gravity.CENTER
            face.setTextColor(Color.WHITE)
            face.textSize = 34f
            face.background = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(Color.parseColor(p.color)); if (p.id == cur.id) it.setStroke(px(3f), Looks.now(a).accent) }
            Fonts.fit(face)
            cell.addView(face, LinearLayout.LayoutParams(px(96f), px(96f)))
            cell.addView(Look.text(a, p.name + if (p.kids) " · منداڵان" else "", 17f, "#FFFFFF").also { it.gravity = Gravity.CENTER }, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(8f) })
            cell.setOnClickListener {
                if (p.id == cur.id) { d.dismiss(); return@setOnClickListener }
                val go = {
                    a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).edit().putString("profile", p.id).commit()
                    d.dismiss()
                    a.recreate()
                }
                // Out of a children's profile only with the PIN.
                if (cur.kids && Lock.pin(a).isNotEmpty()) Lock.ask(a, "PIN بنووسە بۆ گۆڕینی پرۆفایل") { t -> (t == Lock.pin(a)).also { if (it) go() } }
                else go()
            }
            row.addView(cell, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(8f); it.marginEnd = px(8f) })
            if (p.id == cur.id) first = cell
        }
        root.addView(row, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(26f) })
        d.setContentView(root)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        (first ?: row.getChildAt(0))?.requestFocus()
    }
}

// Settings → Features, under the yes or no of the profiles: the profiles there are, a new one, and a change.
internal fun SettingsScreen.profiles() {
    if (!Profiles.on(a)) return
    val cur = Profiles.now(a)
    for (p in Profiles.all(a)) {
        val r = LinearLayout(a)
        r.gravity = Gravity.CENTER_VERTICAL
        r.addView(text((if (p.id == cur.id) "● " else "") + p.name + if (p.kids) "  (منداڵان)" else "", 16f, if (p.id == cur.id) "#FFE066" else "#FFFFFF"), lp(0, wrap, 0f, 1f))
        if (p.id != "main") r.addView(button("سڕینەوە", 'r') { Profiles.remove(a, p.id); again() }, lp(wrap))
        add(r, 6f)
    }
    val name = EditText(a)
    name.hint = "ناوی پرۆفایلی نوێ"
    name.filters = arrayOf(InputFilter.LengthFilter(16))
    name.setTextColor(Color.WHITE)
    name.setHintTextColor(Color.parseColor("#88FFFFFF"))
    name.background = shape("#1AFFFFFF", 12f, "#40FFFFFF")
    name.setPadding(px(12f), px(8f), px(12f), px(8f))
    Fonts.fit(name)
    add(name, 10f)
    fun make(kids: Boolean) {
        val n = name.text.toString().trim()
        if (n.isEmpty()) { name.error = "ناوێک بنووسە"; return }
        Profiles.add(a, n, kids)
        again()
    }
    add(pair(button("زیادکردن") { make(false) }, button("زیادکردن بۆ منداڵان") { make(true) }, 1f), 6f)
    add(button("گۆڕینی پرۆفایل", 'y') { dialog.dismiss(); Profiles.pick(a) }, 10f)
    note("پرۆفایلی منداڵان تەنها ئەو پۆلانە نیشان دەدات کە لە «قفڵی منداڵان» دانەخراون؛ ئەگەر هیچ پۆلێک دانەخرابێت، تەنها پۆلەکانی منداڵان (بە ناو).")
}
