package com.hawez.iptv

import android.Manifest
import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.net.wifi.ScanResult
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSuggestion
import android.os.Build
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.RequiresApi
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

// «Wi-Fi و تۆڕ» of the launcher's settings (HomeSettings.kt), as in the samples W1 and W2: Wi-Fi on or off, the
// networks around with their strength (the one in use in green), and joining one with its password typed on the
// receiver's keyboard (RxKeyboard.kt). Android 9 and older join at once; Android 10 and later show their own small
// window to agree. Seeing the networks needs the location permission, asked for the first time.
class HomeWifi(private val s: HomeSettings) {
    private val a = s.a
    private val wm = a.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

    private fun allowed() = ContextCompat.checkSelfPermission(a, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    // The bars of a network's strength, 0–4.
    private fun bars(level: Int) = "▂▄▆█".take(WifiManager.calculateSignalLevel(level, 5).coerceIn(1, 4))

    @SuppressLint("MissingPermission")
    fun fill() {
        lateinit var state: TextView
        fun st() = if (wm.isWifiEnabled) "هەڵکراو" else "کوژاوە"
        state = s.row("Wi-Fi", st(), {
            if (Build.VERSION.SDK_INT < 29) { @Suppress("DEPRECATION") wm.setWifiEnabled(!wm.isWifiEnabled); state.postDelayed({ s.again() }, 1500) }
            else s.system("android.settings.panel.action.WIFI")
        })
        if (!wm.isWifiEnabled) { s.note("Wi-Fi کوژاوەیە."); return }
        val now = wm.connectionInfo?.ssid?.trim('"')?.takeIf { it.isNotEmpty() && it != "<unknown ssid>" }
        if (now != null) s.row("بەستراوە بە", "✓ $now", { info(now) })
        if (!allowed()) {
            s.note("بۆ بینینی تۆڕەکان، ئەندرۆید داوای ڕێگەی شوێن دەکات.")
            s.row("ڕێگەدان و پیشاندانی تۆڕەکان", "", { ActivityCompat.requestPermissions(a, arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 7) })
            return
        }
        s.note("تۆڕە بەردەستەکان")
        val list = try { wm.scanResults } catch (_: Exception) { emptyList<ScanResult>() }
        val seen = HashSet<String>()
        for (r in list.sortedByDescending { it.level }) {
            @Suppress("DEPRECATION") val name = r.SSID ?: ""
            if (name.isEmpty() || !seen.add(name) || name == now) continue
            val locked = r.capabilities.contains("WPA") || r.capabilities.contains("WEP") || r.capabilities.contains("SAE")
            s.row(name, (if (locked) "🔒  " else "کراوە  ") + bars(r.level), { if (locked) password(name) else join(name, "") })
            if (seen.size >= 12) break
        }
        if (seen.isEmpty()) s.note("هیچ تۆڕێک نەدۆزرایەوە. Location ی ئەندرۆید هەڵکراوە؟")
        s.row("گەڕانەوە", "⟳", { @Suppress("DEPRECATION") wm.startScan(); s.body.postDelayed({ s.again() }, 3000) })
        s.row("ڕێکخستنی Wi-Fi ی ئەندرۆید", "", { s.system(Settings.ACTION_WIFI_SETTINGS) })
        @Suppress("DEPRECATION") wm.startScan()
    }

    // The network in use: its address and speed.
    private fun info(name: String) {
        val i = wm.connectionInfo ?: return
        val ip = i.ipAddress.let { "${it and 255}.${it shr 8 and 255}.${it shr 16 and 255}.${it shr 24 and 255}" }
        Toastish.say(a, "$name · IP $ip · ${i.linkSpeed} Mbps")
    }

    // W2: the password, typed with the receiver's keyboard; OK on it joins.
    private fun password(name: String) {
        val dp = s.dp
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val w = LinearLayout(a)
        w.orientation = LinearLayout.VERTICAL
        w.layoutDirection = View.LAYOUT_DIRECTION_RTL
        w.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFA122860.toInt(), 0xFC081230.toInt())).also { it.cornerRadius = 14 * dp; it.setStroke(s.px(1f), 0x5978AAFF) }
        w.setPadding(s.px(18f), s.px(14f), s.px(18f), s.px(16f))
        w.addView(s.word("پەیوەندی بە $name", 17f, Color.WHITE, true))
        w.addView(s.word("وشەی نهێنی بنووسە، پاشان OK", 13f, 0xBBFFFFFF.toInt()), LinearLayout.LayoutParams(-2, -2).also { it.topMargin = s.px(4f) })
        val f = EditText(a)
        f.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        f.setTextColor(Color.WHITE)
        f.textSize = 20f
        f.textDirection = View.TEXT_DIRECTION_LTR
        f.background = s.round(0x59000000, 10f, s.y)
        f.setPadding(s.px(14f), s.px(8f), s.px(14f), s.px(8f))
        f.isSingleLine = true
        w.addView(f, LinearLayout.LayoutParams(-1, s.px(50f)).also { it.topMargin = s.px(10f) })
        val ok = s.word("✓ پەیوەندی", 16f, Color.WHITE, true)
        ok.gravity = Gravity.CENTER
        ok.background = s.round(Color.parseColor("#22C55E"), 10f)
        ok.isFocusable = true
        ok.setOnClickListener { val p = f.text.toString(); if (p.length >= 8) { d.dismiss(); join(name, p) } else Toastish.say(a, "وشەی نهێنی دەبێت لانیکەم ٨ پیت بێت") }
        w.addView(ok, LinearLayout.LayoutParams(-1, s.px(46f)).also { it.topMargin = s.px(12f) })
        // On a TV the receiver's keyboard opens with OK on the input; else the device's own.
        RxKeyboard.attach(a, f) { ok.requestFocus() }
        val outer = FrameLayout(a)
        outer.addView(w, FrameLayout.LayoutParams(minOf(a.resources.displayMetrics.widthPixels - s.px(60f), s.px(520f)), -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL).also { it.topMargin = s.px(40f) })
        d.setContentView(outer)
        d.window?.setBackgroundDrawable(ColorDrawable(0x99000000.toInt()))
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        f.requestFocus()
        if (RxKeyboard.wanted(a)) f.post { RxKeyboard.show(a, f) { ok.requestFocus() } }
    }

    // Android 10 and later: the network is offered to Android, which asks the viewer in its own window.
    @RequiresApi(29)
    private fun suggest(name: String, pass: String) {
        val b = WifiNetworkSuggestion.Builder().setSsid(name)
        if (pass.isNotEmpty()) b.setWpa2Passphrase(pass)
        val sug = b.build()
        if (Build.VERSION.SDK_INT >= 30) {
            a.startActivity(Intent(Settings.ACTION_WIFI_ADD_NETWORKS).putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST, arrayListOf(sug)))
        } else {
            wm.addNetworkSuggestions(listOf(sug))
            Toastish.say(a, "پەسەندی بکە لە پەنجەرەی ئەندرۆید")
        }
    }

    @Suppress("DEPRECATION")
    private fun join(name: String, pass: String) {
        try {
            when {
                Build.VERSION.SDK_INT < 29 -> {
                    val c = WifiConfiguration()
                    c.SSID = "\"$name\""
                    if (pass.isEmpty()) c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE) else c.preSharedKey = "\"$pass\""
                    val id = wm.addNetwork(c)
                    if (id < 0) { Toastish.say(a, "نەتوانرا پەیوەندی بکرێت"); return }
                    wm.disconnect(); wm.enableNetwork(id, true); wm.reconnect()
                    Toastish.say(a, "پەیوەندی دەکرێت بە $name…")
                    s.body.postDelayed({ s.again() }, 5000)
                }
                else -> suggest(name, pass)
            }
        } catch (_: Exception) {
            Toastish.say(a, "ئەم ئامێرە ڕێگە نادات، لە ڕێکخستنی ئەندرۆید بیکە")
            s.system(Settings.ACTION_WIFI_SETTINGS)
        }
    }
}
