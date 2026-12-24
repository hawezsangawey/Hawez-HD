package com.hawez.iptv

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.provider.Settings
import android.view.Window
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView

// The other apps that the car's launcher opens (CarHome.kt), and its page in Settings.

// The app the driver chose for a button; else the usual one; else it is asked which. A held button asks again.
internal fun CarHome.open(key: String, name: String, usual: Intent?) {
    val pkg = prefs.getString("car_app_$key", "") ?: ""
    val mine = if (pkg.isEmpty()) null else a.packageManager.getLaunchIntentForPackage(pkg)
    if (mine != null && go(mine)) return
    if (usual != null && go(usual)) return
    choose(key, name)
}

internal fun CarHome.choose(key: String, name: String) {
    val d = Dialog(a)
    d.requestWindowFeature(Window.FEATURE_NO_TITLE)
    val w = LinearLayout(a)
    w.orientation = LinearLayout.VERTICAL
    w.layoutDirection = dir
    w.background = glass(0xFC24489F.toInt(), 28f)
    w.setPadding(u(16f), u(20f), u(16f), u(12f))
    w.addView(word(name + ": " + say("کام ئەپ بکرێتەوە؟", "أي تطبيق يفتح؟", "which app?"), 24f, Color.WHITE, true), LinearLayout.LayoutParams(-1, -2).also { it.setMargins(u(10f), 0, u(10f), u(12f)) })
    val list = LinearLayout(a)
    list.orientation = LinearLayout.VERTICAL
    val pm = a.packageManager
    for (r in HomeApps.list(a, true)) {
        if (r.activityInfo.packageName == a.packageName) continue
        val row = line()
        row.background = touch(null, 18f)
        row.setPadding(u(12f), 0, u(12f), 0)
        row.addView(ImageView(a).also { it.setImageDrawable(r.loadIcon(pm)) }, LinearLayout.LayoutParams(u(48f), u(48f)))
        row.addView(word(r.loadLabel(pm).toString(), 21f), LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = u(16f) })
        row.setOnClickListener { prefs.edit().putString("car_app_$key", r.activityInfo.packageName).apply(); d.dismiss(); a.launchApp(r) }
        list.addView(row, LinearLayout.LayoutParams(-1, u(72f)))
    }
    w.addView(ScrollView(a).also { it.addView(list) }, LinearLayout.LayoutParams(-1, 0, 1f))
    d.setContentView(w)
    d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    d.show()
    d.window?.setLayout(minOf(root.width * 9 / 10, u(640f)), root.height * 85 / 100)
}

// Settings of a car → «لەنچەری سەیارە» (SettingsTouch.kt): whether it is the home of the screen, the app of the way, the live map.
internal fun SettingsScreen.carLauncherPage() {
    val on = LauncherInfo.active(a)
    title(say("لەنچەری سەیارە", "لانشر السيارة", "Car launcher"))
    val c = card()
    c.addView(text(if (on) say("● چالاکە: دوگمەی HOME ئەم لەنچەرە دەکاتەوە", "● مفعّل: زر HOME يفتح هذا اللانشر", "● On: HOME opens this launcher")
        else say("ناچالاکە", "غير مفعّل", "Off"), 17f, if (on) "#2EE59D" else "#FFFFFF", true))
    if (!on) c.addView(text(say("«چالاککردن» دابگرە، پاشان Hawez HD و «هەمیشە / Always» هەڵبژێرە.", "اضغط «تفعيل» ثم اختر Hawez HD و«دائماً».", "Press the button, then choose Hawez HD and «Always»."), 15f, "#C9D3EE"), lp(top = 6f))
    add(c, 4f)
    if (on) add(button(say("ناچالاککردن", "إيقاف", "Turn off"), 'r') { HomeActivity.set(a, false); again() }, 12f)
    else add(button(say("چالاککردن", "تفعيل", "Turn on"), 'y') {
        HomeActivity.set(a, true)
        val go = { i: Intent -> try { a.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true } catch (_: Exception) { false } }
        if (!go(Intent(Settings.ACTION_HOME_SETTINGS))) go(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
    }, 12f)
    choice(say("ئەپی ڕێپیشاندان", "تطبيق الملاحة", "Navigation app"), "car_nav", listOf("waze", "google"), listOf("Waze", "Google Maps"), "waze")
    yesNo(say("نەخشەی زیندوو لە لەنچەرەکەدا (Waze)", "خريطة حية في اللانشر (Waze)", "Live map in the launcher (Waze)"), "car_map", true)
    yesNo(say("دەنگی کەناڵ بەردەوام بێت لە لەنچەرەکەدا", "استمرار صوت القناة في اللانشر", "The channel's sound goes on in the launcher"), "car_sound", true)
    note(say("نەخشەی زیندوو ئینتەرنێت بەکار دەهێنێت. لە «دۆخی سووک»دا نەخشەکە تەنها وێنەیە.", "الخريطة الحية تستهلك الإنترنت. في الوضع الخفيف تكون رسماً فقط.", "The live map uses the internet. In the light mode it is only a drawing."))
}
