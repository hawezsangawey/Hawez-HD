package com.hawez.iptv

import android.app.Activity
import android.app.ActivityManager
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.StatFs
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// «مێنیووی سەرەکی»: the blue key opens it in place of Settings, as a satellite receiver's MENU. Twelve big tiles and «لەنچەر» under them;
// the parts of Settings open from them at their own section (SettingsScreen.kt), and «زانیاری سیستەم» and
// «ئامرازەکان» are windows of their own here. All in the receiver's blue: a navy window, a blue title bar with a
// yellow line under it, the tile under the remote in yellow, and the keys at the bottom.
class ReceiverMenu(
    private val a: MainActivity,
    private val settings: (Int) -> Unit,
    private val refresh: () -> Unit,
    private val resetOrder: () -> Unit
) {
    private val dp = a.resources.displayMetrics.density
    private fun px(v: Float) = (v * dp).toInt()
    private val yellow = Color.parseColor("#FFD400")
    private val ink = Color.parseColor("#0A1A44")

    private fun text(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
        it.text = s
        it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        it.setTextColor(col)
        it.gravity = Gravity.CENTER
        if (bold) it.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(it)
    }

    private fun round(col: Int, r: Float, edge: Int = 0, w: Float = 1f) = GradientDrawable().also {
        it.setColor(col); it.cornerRadius = r * dp; if (edge != 0) it.setStroke(px(w), edge)
    }

    // A receiver window over the picture: title bar, body, keys. Returns the dialog and its body.
    private fun window(title: String, small: String, keys: List<Pair<Int, String>>, wide: Float): Pair<Dialog, LinearLayout> {
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val outer = FrameLayout(a)
        outer.setBackgroundColor(0x8C000008.toInt())
        val win = LinearLayout(a)
        win.orientation = LinearLayout.VERTICAL
        win.layoutDirection = View.LAYOUT_DIRECTION_RTL
        win.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF70E1E48.toInt(), 0xFA060E26.toInt())).also {
            it.cornerRadius = 16 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        win.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(px(18f), 0, px(18f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(text(title, 18f))
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(text(small, 13f, 0xD9FFFFFF.toInt()).also { it.textDirection = View.TEXT_DIRECTION_LTR })
        win.addView(bar, LinearLayout.LayoutParams(-1, px(46f)))
        win.addView(View(a).also { it.setBackgroundColor(yellow) }, LinearLayout.LayoutParams(-1, px(2f)))
        val body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(px(18f), px(14f), px(18f), px(10f))
        win.addView(body, LinearLayout.LayoutParams(-1, -2))
        val foot = LinearLayout(a)
        foot.gravity = Gravity.CENTER_VERTICAL
        foot.setPadding(px(18f), px(8f), px(18f), px(8f))
        foot.setBackgroundColor(0x59000000)
        for ((c, t) in keys) {
            foot.addView(View(a).also { it.background = round(c, 3f) }, LinearLayout.LayoutParams(px(12f), px(12f)).also { it.marginStart = px(14f) })
            foot.addView(text(t, 13f), LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(6f) })
        }
        win.addView(foot, LinearLayout.LayoutParams(-1, -2))
        val w = minOf(a.resources.displayMetrics.widthPixels * wide, 900 * dp).toInt()
        outer.addView(win, FrameLayout.LayoutParams(w, -2, Gravity.CENTER))
        d.setContentView(outer)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        return d to body
    }

    private fun show(d: Dialog) {
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    // A tile or row the remote stops on: yellow with dark words when on it.
    private fun pick(v: LinearLayout, words: List<TextView>, r: Float, go: () -> Unit) {
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(yellow, Color.parseColor("#F5B800"))).also { it.cornerRadius = r * dp; it.setStroke(px(2f), Color.WHITE) })
        s.addState(intArrayOf(), round(0x12FFFFFF, r, 0x4078AAFF))
        v.background = s
        v.isFocusable = true
        v.isClickable = true
        v.setOnFocusChangeListener { _, has -> for (w in words) w.setTextColor(if (has) ink else Color.WHITE) }
        v.setOnClickListener { go() }
    }

    fun show() {
        val clock = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        val (d, body) = window("📡 مێنیووی سەرەکی", "Hawez HD · $clock",
            listOf(Color.parseColor("#22BB22") to "OK کردنەوە", Color.parseColor("#E33333") to "BACK دەرچوون"), .86f)
        val tiles = listOf(
            Triple("📡", "کەناڵەکان", "TV / Radio") to { d.dismiss(); a.showPackages() },
            Triple("⚙", "ڕێکخستن", "Settings") to { settings(0) },
            Triple("🧩", "پلاگینەکان", "Plugins") to { Plug.show(a) { settings(2) } },
            Triple("📶", "تۆڕ", "Network") to { settings(5) },
            Triple("ℹ", "زانیاری", "System Info") to { info() },
            Triple("⬆", "نوێکردنەوە", "Update") to { settings(6) },
            Triple("🔒", "منداڵان", "Parental") to { settings(3) },
            Triple("🧰", "ئامرازەکان", "Tools") to { tools() },
            Triple("📈", "سیگناڵ", "Signal Info") to { Plugins.signal(a) },
            Triple("☁", "کەشوهەوا", "Weather") to { Plugins.weather(a) },
            Triple("🎨", "ڕووکارەکان", "Skins") to { RxExtras.skins(a) },
            Triple("⌨", "دوگمە خێراکان", "Hotkeys") to { Hotkeys.show(a) })
        val cols = if (a.resources.displayMetrics.widthPixels / dp >= 600) 6 else 2
        var first: View? = null
        for (k in tiles.indices step cols) {
            val row = LinearLayout(a)
            for ((i, t) in tiles.subList(k, minOf(k + cols, tiles.size)).withIndex()) {
                val (icon, name, en) = t.first
                val v = LinearLayout(a)
                v.orientation = LinearLayout.VERTICAL
                v.gravity = Gravity.CENTER
                val n = text(name, 15f, Color.WHITE, true)
                val e = text(en, 11f)
                e.typeface = Typeface.SANS_SERIF
                v.addView(text(icon, 34f))
                v.addView(n, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(4f) })
                v.addView(e)
                pick(v, listOf(n, e), 16f, t.second)
                if (first == null) first = v
                row.addView(v, LinearLayout.LayoutParams(0, px(96f), 1f).also { if (i > 0) it.marginStart = px(14f) })
            }
            body.addView(row, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = if (k == 0) 0 else px(14f) })
        }
        // Under the tiles, the whole width: «لەنچەر» (LauncherInfo.kt), with whether it is on.
        val l = LinearLayout(a)
        l.gravity = Gravity.CENTER_VERTICAL
        l.setPadding(px(18f), 0, px(18f), 0)
        val ln = text("🏠  Hawez Launcher · لەنچەر", 16f, Color.WHITE, true)
        val on = LauncherInfo.active(a)
        val ls = text(if (on) "● چالاکە  ›" else "شاشەی سەرەکی بۆ تی‌ڤی و بۆکس  ›", 13f, if (on) Color.parseColor("#22C55E") else Color.WHITE)
        l.addView(ln)
        l.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        l.addView(ls)
        pick(l, listOf(ln) + if (on) emptyList() else listOf(ls), 14f) { d.dismiss(); LauncherInfo.show(a) }
        // Beside it: the phone as a remote (PhoneRemote.kt).
        val r = LinearLayout(a)
        r.gravity = Gravity.CENTER
        val rn = text("📱  مۆبایل وەک ڕیمۆت", 16f, Color.WHITE, true)
        r.addView(rn)
        pick(r, listOf(rn), 14f) { d.dismiss(); PhoneRemote.show(a) }
        val under = LinearLayout(a)
        under.addView(l, LinearLayout.LayoutParams(0, -1, 1.6f))
        under.addView(r, LinearLayout.LayoutParams(0, -1, 1f).also { it.marginStart = px(14f) })
        body.addView(under, LinearLayout.LayoutParams(-1, px(52f)).also { it.topMargin = px(14f) })
        top = d
        show(d)
        first?.requestFocus()
    }

    // The menu itself, closed too by a tool that needs the picture to be seen.
    private var top: Dialog? = null

    // «زانیاری سیستەم» (STB info): the device, the app, the code, memory, the network.
    private fun info() {
        val (d, body) = window("ℹ زانیاری سیستەم", "STB Info", listOf(Color.parseColor("#E33333") to "BACK گەڕانەوە"), .7f)
        val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        val version = try { a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
        val code = p.getString("code", "") ?: ""
        val exp = p.getString("expires", "") ?: ""
        val left = daysLeft(exp, System.currentTimeMillis())
        val mem = ActivityManager.MemoryInfo().also { (a.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it) }
        val disk = try { StatFs(a.filesDir.path) } catch (_: Exception) { null }
        fun gb(b: Long) = String.format(Locale.US, "%.1f GB", b / 1_073_741_824.0)
        val dm = a.resources.displayMetrics
        val rows = listOf(
            "ئامێر" to "${Build.MANUFACTURER} ${Build.MODEL}",
            "Android" to "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            "وەشانی ئەپ" to version,
            "کۆد" to code.ifEmpty { "—" },
            "بەسەرچوون" to (if (exp.isEmpty()) "—" else exp + (left?.let { "  ·  $it ڕۆژ ماوە" } ?: "")),
            "کەناڵەکان" to "${a.master.size}",
            "بیرگە (RAM)" to "${gb(mem.availMem)} بەتاڵ / ${gb(mem.totalMem)}",
            "شوێنی هەڵگرتن" to (disk?.let { "${gb(it.availableBytes)} بەتاڵ / ${gb(it.totalBytes)}" } ?: "—"),
            "IP" to (ip() ?: "—"),
            "شاشە" to "${dm.widthPixels} × ${dm.heightPixels}")
        var first: View? = null
        for ((k, v) in rows) {
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(px(14f), 0, px(14f), 0)
            val kt = text(k, 15f, 0xCCFFFFFF.toInt())
            val vt = text(v, 15f, Color.WHITE, true)
            vt.textDirection = View.TEXT_DIRECTION_LTR
            r.addView(kt)
            r.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
            r.addView(vt)
            pick(r, listOf(kt, vt), 10f) {}
            if (first == null) first = r
            body.addView(r, LinearLayout.LayoutParams(-1, px(31f)).also { it.topMargin = px(3f) })
        }
        show(d)
        first?.requestFocus()
    }

    private fun ip(): String? = try {
        NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
            .firstOrNull { !it.isLoopbackAddress && it is Inet4Address }?.hostAddress
    } catch (_: Exception) { null }

    // «ئامرازەکان»: start the app again, clear what it keeps, load the list again, the first order back.
    private fun tools() {
        val (d, body) = window("🧰 ئامرازەکان", "Tools", listOf(Color.parseColor("#22BB22") to "OK کردن", Color.parseColor("#E33333") to "BACK گەڕانەوە"), .62f)
        val cache = size(a.cacheDir)
        val items = listOf(
            Triple("🔄", "دووبارە کردنەوەی ئەپ", "ئەپەکە دادەخرێت و دەکرێتەوە") to { restart(a) },
            Triple("🧹", "پاککردنەوەی Cache", String.format(Locale.US, "%.0f MB بەتاڵ دەکاتەوە", cache / 1_048_576.0)) to {
                a.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
                a.say("Cache پاککرایەوە")
                d.dismiss()
            },
            Triple("🩺", "تاقیکردنەوەی کەناڵەکان", "کەناڵەکانی ئەم پۆلە یەک بە یەک تاقی دەکاتەوە") to { d.dismiss(); ChannelTest.show(a) },
            Triple("🖥", "شوێنی کارتی کەناڵ", "OSD Position: سەرەوە/خوارەوە، بەرزی و ڕوونی") to { d.dismiss(); top?.dismiss(); Osd.show(a) },
            Triple("🎨", "ڕێکخستنی وێنە", "ڕووناکی، کۆنتراست و ڕەنگی ئەم کەناڵە") to { d.dismiss(); top?.dismiss(); Picture.show(a) },
            Triple("📝", "چی نوێیە", "تازەکانی ئەم وەشانەی ئەپ") to { WhatsNew.show(a) },
            Triple("🌙", "Standby", "کاتژمێری گەورە؛ هەر دوگمەیەک دەیگەڕێنێتەوە") to { d.dismiss(); a.hold(true); Standby.show(a) { a.hold(false) }; Unit },
            Triple("🔍", "گەڕانی کەناڵ", "لیستی کەناڵەکان نوێ دەکرێتەوە") to { d.dismiss(); top?.dismiss(); ChannelSearch.show(a) { refresh() } },
            Triple("↺", "ڕیزبەندی بنەڕەت", "ڕیزبەندی کەناڵەکان دەگەڕێتەوە بۆ یەکەمجار") to { d.dismiss(); resetOrder() })
        var first: View? = null
        for ((t, go) in items) {
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(px(14f), 0, px(14f), 0)
            val name = text(t.second, 16f)
            val sub = text(t.third, 12f, 0xCCFFFFFF.toInt())
            val words = LinearLayout(a)
            words.orientation = LinearLayout.VERTICAL
            words.addView(name)
            words.addView(sub)
            name.gravity = Gravity.START
            sub.gravity = Gravity.START
            r.addView(text(t.first, 24f))
            r.addView(words, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(14f) })
            r.addView(text("◀", 16f))
            pick(r, listOf(name, sub), 12f, go)
            if (first == null) first = r
            body.addView(r, LinearLayout.LayoutParams(-1, px(40f)).also { it.topMargin = px(3f) })
        }
        show(d)
        first?.requestFocus()
    }

    private fun size(f: File): Long = if (f.isDirectory) (f.listFiles()?.sumOf { size(it) } ?: 0L) else f.length()

    companion object {
        // Starts the app again from the beginning.
        fun restart(a: Activity) {
            val i = a.packageManager.getLaunchIntentForPackage(a.packageName) ?: return
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            a.startActivity(i)
            a.finish()
        }
    }
}
