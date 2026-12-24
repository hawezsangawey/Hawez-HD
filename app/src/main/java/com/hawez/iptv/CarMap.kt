package com.hawez.iptv

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.location.Location
import android.net.Uri
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

// The map of the car's launcher (CarHome.kt). Waze: its Live Map, with the traffic, inside the card; Google Maps, a screen
// with little memory, or no internet: a map only drawn. The way itself is shown by the app chosen, Waze or Google Maps
// («car_nav»), opened with the place typed, or with «ماڵەوە» and «کار» as kept here (held: kept anew).
class CarMap(private val h: CarHome) {
    private val a = h.a
    private val prefs = h.prefs
    val view = FrameLayout(a)
    private var web: WebView? = null
    private var shown: Location? = null
    private var touched = 0L
    private var tried = 0L
    private lateinit var picks: List<TextView>

    companion object {
        const val WAZE = "com.waze"
        const val GOOGLE = "com.google.android.apps.maps"
        fun google(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("car_nav", "waze") == "google"
        private fun has(c: Context, pkg: String) = try { c.packageManager.getPackageInfo(pkg, 0); true } catch (_: PackageManager.NameNotFoundException) { false }
    }

    private val small = (a.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice
    private fun live() = prefs.getBoolean("car_map", true) && !small && !prefs.getBoolean("car_light", false) && !google(a)

    fun build() {
        view.background = h.glass(0xFF16245A.toInt(), 30f)
        view.clipToOutline = true
        view.addView(CarDrawnMap(a), FrameLayout.LayoutParams(-1, -1))
        val top = h.line()
        val find = h.line()
        find.background = h.touch(h.glass(0xD60E163E.toInt(), 22f), 22f)
        find.setPadding(h.u(18f), 0, h.u(18f), 0)
        find.addView(h.icon("find"), LinearLayout.LayoutParams(h.u(28f), h.u(28f)))
        find.addView(h.word(h.say("بۆ کوێ دەچیت؟", "إلى أين؟", "Where to?"), 22f, 0xCCFFFFFF.toInt()), LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = h.u(12f) })
        find.setOnClickListener { ask(h.say("بۆ کوێ دەچیت؟", "إلى أين؟", "Where to?"), null) { go(it) } }
        top.addView(find, LinearLayout.LayoutParams(0, h.u(66f), 1f))
        val seg = LinearLayout(a)
        seg.layoutDirection = View.LAYOUT_DIRECTION_LTR
        seg.background = h.glass(0xD60E163E.toInt(), 20f)
        seg.setPadding(h.u(5f), h.u(5f), h.u(5f), h.u(5f))
        picks = listOf("Google Maps" to "google", "Waze" to "waze").map { (n, k) ->
            h.word(n, 17f, Color.WHITE, true).also { t ->
                t.gravity = Gravity.CENTER
                t.setPadding(h.u(16f), 0, h.u(16f), 0)
                t.setOnClickListener { prefs.edit().putString("car_nav", k).apply(); paint(); refresh() }
                seg.addView(t, LinearLayout.LayoutParams(-2, h.u(56f)))
            }
        }
        top.addView(seg, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = h.u(12f) })
        view.addView(top, FrameLayout.LayoutParams(-1, -2, Gravity.TOP).also { it.setMargins(h.u(16f), h.u(16f), h.u(16f), 0) })

        val low = h.line()
        fun place(key: String, sign: String, name: String) {
            val b = pill(sign, name, 0xFFFFE066.toInt())
            b.setOnClickListener { saved(key, name) }
            b.setOnLongClickListener { keep(key, name); true }
            low.addView(b, LinearLayout.LayoutParams(-2, h.u(64f)).also { it.marginEnd = h.u(12f) })
        }
        place("home", "home", h.say("ماڵەوە", "المنزل", "Home"))
        place("work", "work", h.say("کار", "العمل", "Work"))
        low.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        val go = h.line()
        go.background = h.touch(h.glass(Color.WHITE, 21f, 0), 21f)
        go.setPadding(h.u(24f), 0, h.u(24f), 0)
        go.addView(h.icon("nav", CarHome.INK), LinearLayout.LayoutParams(h.u(26f), h.u(26f)))
        if (!h.tall) go.addView(h.word(h.say("دەستپێکردن", "ابدأ", "Start"), 21f, CarHome.INK, true), LinearLayout.LayoutParams(-2, -2).also { it.marginStart = h.u(11f) })
        go.setOnClickListener { app() }
        low.addView(go, LinearLayout.LayoutParams(-2, h.u(64f)))
        val me = FrameLayout(a)
        me.background = h.touch(h.glass(0xD60E163E.toInt(), 20f), 20f)
        me.addView(h.icon("loc"), FrameLayout.LayoutParams(h.u(30f), h.u(30f), Gravity.CENTER))
        me.setOnClickListener { shown = null; touched = 0L; tried = 0L; at(h.last) }
        low.addView(me, LinearLayout.LayoutParams(h.u(64f), h.u(64f)).also { it.marginStart = h.u(12f) })
        view.addView(low, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).also { it.setMargins(h.u(16f), 0, h.u(16f), h.u(16f)) })
        paint()
    }

    private fun pill(sign: String, name: String, col: Int): LinearLayout {
        val b = h.line()
        b.background = h.touch(h.glass(0xD60E163E.toInt(), 21f), 21f)
        b.setPadding(h.u(20f), 0, h.u(20f), 0)
        b.addView(h.icon(sign, col), LinearLayout.LayoutParams(h.u(28f), h.u(28f)))
        b.addView(h.word(name, 21f), LinearLayout.LayoutParams(-2, -2).also { it.marginStart = h.u(11f) })
        return b
    }

    private fun paint() = picks.forEachIndexed { i, t ->
        val on = google(a) == (i == 0)
        t.background = h.touch(if (on) h.glass(Color.WHITE, 15f, 0) else null, 15f)
        t.setTextColor(if (on) CarHome.INK else 0xE6FFFFFF.toInt())
    }

    // The live map on or off, as chosen; called when the launcher comes in front.
    fun refresh() {
        paint()
        if (!live()) { drop(); return }
        web?.onResume()
        at(h.last)
    }

    fun pause() { web?.onPause() }

    fun drop() {
        web?.let { view.removeView(it); it.destroy() }
        web = null
        shown = null
    }

    // The car is here: the live map is brought to it, again only after a kilometre and a half, and not while it is being touched.
    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    fun at(l: Location?) {
        if (!live()) return
        val was = shown
        if (web != null && was != null && (l == null || l.distanceTo(was) < 1500 || System.currentTimeMillis() - touched < 60_000)) return
        // No answer the last time (no internet): asked again after half a minute.
        if (web != null && was == null && System.currentTimeMillis() - tried < 30_000) return
        val lat = l?.latitude ?: prefs.getFloat("city_lat", 0f).let { if (it == 0f) 36.19 else it.toDouble() }
        val lon = l?.longitude ?: prefs.getFloat("city_lon", 0f).let { if (it == 0f) 44.01 else it.toDouble() }
        val w = web ?: try { WebView(a) } catch (_: Exception) { return }.also { n ->
            n.setBackgroundColor(0xFF16245A.toInt())
            n.settings.javaScriptEnabled = true
            n.settings.domStorageEnabled = true
            n.settings.cacheMode = WebSettings.LOAD_DEFAULT
            n.alpha = 0f
            n.webViewClient = object : WebViewClient() {
                private var bad = false
                override fun onPageStarted(v: WebView, u: String?, i: android.graphics.Bitmap?) { bad = false }
                override fun onPageFinished(v: WebView, u: String?) { v.animate().alpha(if (bad) 0f else 1f).setDuration(300).start() }
                override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) { if (r.isForMainFrame) { bad = true; v.alpha = 0f; shown = null } }
                // A link of the map (a way to a place) opens in Waze itself.
                override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean {
                    if (!r.isForMainFrame || !r.hasGesture() || r.url.host == "embed.waze.com") return false
                    open(Intent(Intent.ACTION_VIEW, r.url))
                    return true
                }
            }
            n.setOnTouchListener { _, _ -> touched = System.currentTimeMillis(); false }
            // Over the drawn map, under the buttons.
            view.addView(n, 1, FrameLayout.LayoutParams(-1, -1))
            web = n
        }
        shown = l
        tried = System.currentTimeMillis()
        w.loadUrl(String.format(Locale.US, "https://embed.waze.com/iframe?zoom=15&lat=%.5f&lon=%.5f&pin=1", lat, lon))
    }

    private fun open(i: Intent): Boolean = try { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: Exception) { false }

    // The app of the way is not on this screen: its page in the store.
    private fun missing(pkg: String) {
        Toastish.say(a, h.say("ئەم ئەپە لەسەر ئەم شاشەیە نییە", "هذا التطبيق غير مثبت", "This app is not installed"))
        open(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")))
    }

    fun app() {
        val pkg = if (google(a)) GOOGLE else WAZE
        val i = a.packageManager.getLaunchIntentForPackage(pkg)
        if (i == null || !open(i)) missing(pkg)
    }

    // The way to a place: words, or «latitude,longitude».
    private fun go(q: String) {
        val g = google(a)
        val pkg = if (g) GOOGLE else WAZE
        val point = Regex("-?\\d+\\.\\d+,-?\\d+\\.\\d+").matches(q)
        val u = when {
            g -> "google.navigation:q=" + Uri.encode(q, ",")
            point -> "https://waze.com/ul?ll=" + Uri.encode(q) + "&navigate=yes"
            else -> "https://waze.com/ul?q=" + Uri.encode(q) + "&navigate=yes"
        }
        if (!has(a, pkg)) { missing(pkg); return }
        if (!open(Intent(Intent.ACTION_VIEW, Uri.parse(u)).setPackage(pkg))) missing(pkg)
    }

    private fun saved(key: String, name: String) {
        val q = prefs.getString("car_$key", "") ?: ""
        if (q.isNotEmpty()) go(q)
        // Waze has its own home and work.
        else if (!google(a) && has(a, WAZE)) open(Intent(Intent.ACTION_VIEW, Uri.parse("https://waze.com/ul?favorite=$key&navigate=yes")).setPackage(WAZE))
        else keep(key, name)
    }

    private fun keep(key: String, name: String) {
        val here = h.last?.let { String.format(Locale.US, "%.6f,%.6f", it.latitude, it.longitude) }
        ask(name, here) { prefs.edit().putString("car_$key", it).apply(); Toastish.say(a, h.say("پاشەکەوت کرا", "تم الحفظ", "Saved")) }
    }

    // A place typed; with "here", also the place of the car now.
    private fun ask(title: String, here: String?, done: (String) -> Unit) {
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val w = LinearLayout(a)
        w.orientation = LinearLayout.VERTICAL
        w.layoutDirection = h.dir
        w.background = h.glass(0xFC24489F.toInt(), 28f)
        w.setPadding(h.u(24f), h.u(20f), h.u(24f), h.u(22f))
        w.addView(h.word(title, 26f, Color.WHITE, true))
        val e = EditText(a)
        e.setTextColor(Color.WHITE)
        e.setHintTextColor(0x99FFFFFF.toInt())
        e.hint = h.say("ناوی شوێن یان ناونیشان", "اسم المكان أو العنوان", "A place or an address")
        e.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, h.u(24f).toFloat())
        e.inputType = InputType.TYPE_CLASS_TEXT
        e.imeOptions = EditorInfo.IME_ACTION_GO or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        e.background = h.glass(0x47000A2E, 18f, 0x59FFFFFF)
        e.setPadding(h.u(18f), 0, h.u(18f), 0)
        w.addView(e, LinearLayout.LayoutParams(-1, h.u(70f)).also { it.topMargin = h.u(14f) })
        fun ok() { val q = e.text.toString().trim(); if (q.isEmpty()) return; d.dismiss(); done(q) }
        e.setOnEditorActionListener { _, id, k -> if (id == EditorInfo.IME_ACTION_GO || k?.keyCode == KeyEvent.KEYCODE_ENTER) { ok(); true } else false }
        val row = h.line()
        fun button(t: String, white: Boolean, act: () -> Unit) = row.addView(h.word(t, 22f, if (white) CarHome.INK else Color.WHITE, true).also {
            it.gravity = Gravity.CENTER
            it.background = h.touch(h.glass(if (white) Color.WHITE else 0x24FFFFFF, 18f, if (white) 0 else 0x45FFFFFF), 18f)
            it.setOnClickListener { act() }
        }, LinearLayout.LayoutParams(0, h.u(66f), 1f).also { if (row.childCount > 0) it.marginStart = h.u(12f) })
        button(h.say("باشە", "موافق", "OK"), true) { ok() }
        if (here != null) button(h.say("ئێرە", "هنا", "Here"), false) { d.dismiss(); done(here) }
        w.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = h.u(16f) })
        d.setContentView(w)
        d.window?.let {
            it.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            it.setGravity(Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            it.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        d.show()
        d.window?.setLayout(minOf(a.resources.displayMetrics.widthPixels * 9 / 10, h.u(720f)), -2)
        e.requestFocus()
    }
}
