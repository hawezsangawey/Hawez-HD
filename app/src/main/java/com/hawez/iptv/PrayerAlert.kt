package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.lang.ref.WeakReference
import java.util.Calendar

// «ئاگادارکردنەوەی بانگ» (sample P1): at a prayer time a banner comes over whatever is on the screen of the app
// (a channel, the launcher, the browser), with the sound of the adhan if chosen. It also reminds a few minutes
// before a prayer, and in Ramadan ten minutes before the iftar. The app watches the clock only while one of its
// own screens is in front (App in UpdateNotice.kt tells it which), so nothing runs in the background.
// The adhan's sound is res/raw/azan (an mp3 that the app's owner adds); without it a short chime plays.
object PrayerAlert {
    private val Y = Color.parseColor("#FFD400")
    private val INK = Color.parseColor("#0A1A44")
    private val main = Handler(Looper.getMainLooper())
    private var front: WeakReference<Activity>? = null
    private var banner: Dialog? = null
    private var sound: MediaPlayer? = null
    private var hushed: Pair<WeakReference<MainActivity>, Float>? = null
    // While the banner goes by itself, a quiet channel stays quiet to the end of its three minutes.
    private var keep = false

    // The screen of the app in front, also for the phone remote (PhoneRemote.kt).
    fun front(): Activity? = front?.get()?.takeIf { !it.isFinishing }

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    fun mode(c: Context) = prefs(c).getInt("pa_mode", 1)            // 0 off, 1 banner, 2 banner and adhan
    fun which(c: Context) = prefs(c).getInt("pa_which", 31)         // one bit for each of the five
    fun before(c: Context) = prefs(c).getInt("pa_before", 0)        // minutes, 0 = no reminder before
    fun hush(c: Context) = prefs(c).getBoolean("pa_mute", false)     // the channel is quiet while the adhan plays

    private val tick = object : Runnable {
        override fun run() { look(); main.postDelayed(this, 15_000) }
    }

    fun watch(a: Activity) { front = WeakReference(a); main.removeCallbacks(tick); main.postDelayed(tick, 2_000) }
    fun leave(a: Activity) { if (front?.get() === a) { main.removeCallbacks(tick); front = null } }

    private fun look() {
        val a = front() ?: return
        val now = System.currentTimeMillis()
        val day = Calendar.getInstance().also {
            it.set(Calendar.HOUR_OF_DAY, 0); it.set(Calendar.MINUTE, 0); it.set(Calendar.SECOND, 0); it.set(Calendar.MILLISECOND, 0)
        }
        val stamp = "${day.get(Calendar.YEAR)}-${day.get(Calendar.DAY_OF_YEAR)}"
        val times = Prayer.times(a, day)
        // Each reminder once, within its first minute.
        fun due(key: String, at: Long): Boolean {
            if (now < at || now >= at + 60_000) return false
            val done = prefs(a).getString("pa_done", "") ?: ""
            val k = "$stamp/$key"
            if (k in done.split(',')) return false
            prefs(a).edit().putString("pa_done", (done.split(',').filter { it.startsWith("$stamp/") } + k).joinToString(",")).apply()
            return true
        }
        if (mode(a) > 0) for (i in 0 until 5) {
            if (which(a) and (1 shl i) == 0) continue
            val at = day.timeInMillis + times[i] * 60_000L
            if (due("p$i", at)) { show(a, i, 0); return }
            val b = before(a)
            if (b > 0 && due("b$i", at - b * 60_000L)) { show(a, i, b); return }
        }
        if (Ramadan.on(a) && prefs(a).getBoolean("pa_iftar", true) && due("iftar", Ramadan.day(a, now).second - 10 * 60_000L)) show(a, 3, 10, true)
    }

    // The banner. "early" = minutes before (0 = it is the time now); "iftar" = the Ramadan reminder.
    fun show(a: Activity, i: Int, early: Int, iftar: Boolean = false, test: Boolean = false) {
        if (a.isFinishing) return
        close()
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
            it.text = s; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); it.setTextColor(col); it.maxLines = 1
            if (bold) it.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(it)
        }
        val adhan = early == 0 && !iftar && mode(a) == 2
        val t = Prayer.times(a, Calendar.getInstance())[i]
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.layoutDirection = View.LAYOUT_DIRECTION_RTL
        box.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF7122860.toInt(), 0xF7081230.toInt())).also {
            it.cornerRadius = 14 * dp; it.setStroke(px(1.5f), 0x99FFD400.toInt())
        }
        box.clipToOutline = true
        val top = LinearLayout(a)
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(px(14f), px(12f), px(14f), px(12f))
        val moon = TextView(a)
        moon.text = "☾"
        moon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        moon.setTextColor(INK)
        moon.gravity = Gravity.CENTER
        moon.background = GradientDrawable().also { it.shape = GradientDrawable.OVAL; it.setColor(Y); it.setStroke(px(5f), 0x2EFFD400) }
        top.addView(moon, LinearLayout.LayoutParams(px(54f), px(54f)))
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        val small = when {
            iftar -> "ڕەمەزان · ${City.now(a)}"
            early > 0 -> "${Hijri.kd(early)} خولەکی ماوە · ${City.now(a)}"
            else -> "ئێستا کاتی بانگە · ${City.now(a)}"
        }
        col.addView(word(small, 13f, 0xBFFFFFFF.toInt()))
        col.addView(word(if (iftar) "بەربانگ نزیکە" else "بانگی ${Prayer.NAMES[i]}", 24f, Color.WHITE, true))
        top.addView(col, LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(12f) })
        val clock = word(Prayer.hm(t), 26f, Y, true)
        clock.typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        clock.textDirection = View.TEXT_DIRECTION_LTR
        top.addView(clock)
        box.addView(top)
        val foot = word((if (adhan) "🔊 دەنگی بانگ   ·   " else "") + "OK داخستن", 12f, 0xCCFFFFFF.toInt())
        foot.gravity = Gravity.CENTER
        foot.setPadding(0, px(6f), 0, px(6f))
        foot.setBackgroundColor(0x40000000)
        box.addView(foot)

        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        d.setContentView(box)
        d.window?.let { w ->
            w.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            w.setGravity(Gravity.TOP or Gravity.END)
            w.attributes = w.attributes.also { it.x = (a.resources.displayMetrics.widthPixels * .03f).toInt(); it.y = (a.resources.displayMetrics.heightPixels * .05f).toInt() }
        }
        // OK or BACK close it and stop the adhan; the volume keys still work.
        d.setOnKeyListener { _, k, e ->
            when (k) {
                KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE -> false
                else -> { if (e.action == KeyEvent.ACTION_UP) d.dismiss(); true }
            }
        }
        d.setOnDismissListener { if (banner === d) { banner = null; quiet() } }
        banner = d
        try { d.show() } catch (_: Exception) { banner = null; return }
        d.window?.setLayout(minOf(px(430f), (a.resources.displayMetrics.widthPixels * .9f).toInt()), ViewGroup.LayoutParams.WRAP_CONTENT)

        if (adhan) {
            // The adhan is not played over the channel's own sound.
            mute(a)
            play(a)
        } else if (early == 0 && !iftar && hush(a)) {
            mute(a)
            main.postDelayed({ unmute() }, 180_000)
        } else chime(a)
        // It goes by itself after 20 seconds, or when the adhan ends.
        main.postDelayed({ if (banner === d && sound == null) { keep = true; close(); keep = false } }, 20_000)
        if (test) Toastish.say(a, "تاقیکردنەوە")
    }

    fun close() { val d = banner; banner = null; try { d?.dismiss() } catch (_: Exception) {}; quiet() }

    private fun quiet() {
        try { sound?.stop() } catch (_: Exception) {}
        try { sound?.release() } catch (_: Exception) {}
        sound = null
        if (!keep) unmute()
    }

    private fun play(a: Activity) {
        val id = a.resources.getIdentifier("azan", "raw", a.packageName)
        if (id == 0) { chime(a); return }
        try {
            val m = MediaPlayer.create(a, id) ?: run { chime(a); return }
            m.setOnCompletionListener { sound = null; try { it.release() } catch (_: Exception) {}; unmute(); main.postDelayed({ close() }, 3_000) }
            sound = m
            m.start()
        } catch (_: Exception) { chime(a) }
    }

    private fun chime(a: Context) {
        try {
            val g = ToneGenerator(AudioManager.STREAM_MUSIC, 70)
            g.startTone(ToneGenerator.TONE_PROP_ACK, 400)
            main.postDelayed({ try { g.release() } catch (_: Exception) {} }, 1_000)
        } catch (_: Exception) {}
    }

    // The channel on air is made quiet, and its sound given back after.
    private fun mute(a: Activity) {
        val m = a as? MainActivity ?: return
        val p = m.exo() ?: return
        if (hushed == null) hushed = WeakReference(m) to p.volume
        p.volume = 0f
    }

    private fun unmute() {
        val (m, v) = hushed ?: return
        hushed = null
        m.get()?.exo()?.volume = if (v > 0f) v else 1f
    }

    // The settings window: opened from «گۆڕینی شار» (City.kt) and the launcher's settings (HomeSettings.kt).
    fun settings(a: Activity, done: () -> Unit = {}) {
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val p = prefs(a)
        fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
            it.text = s; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); it.setTextColor(col); it.maxLines = 1
            it.gravity = Gravity.CENTER; if (bold) it.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(it)
        }
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val win = LinearLayout(a)
        win.orientation = LinearLayout.VERTICAL
        win.layoutDirection = View.LAYOUT_DIRECTION_RTL
        win.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#122860"), Color.parseColor("#081230"))).also {
            it.cornerRadius = 16 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        win.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(px(18f), 0, px(18f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(word("🔔 ئاگادارکردنەوەی بانگ", 17f, Color.WHITE, true))
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(word(Hijri.text(a), 12f, 0xCCFFFFFF.toInt()))
        win.addView(bar, LinearLayout.LayoutParams(-1, px(46f)))
        win.addView(View(a).also { it.setBackgroundColor(Y) }, LinearLayout.LayoutParams(-1, px(2f)))
        val body = LinearLayout(a)
        body.orientation = LinearLayout.VERTICAL
        body.setPadding(px(16f), px(6f), px(16f), px(12f))
        val sc = ScrollView(a)
        sc.isVerticalScrollBarEnabled = false
        sc.addView(body)
        win.addView(sc, LinearLayout.LayoutParams(-1, 0, 1f))

        var first: View? = null
        // A row: its name and value; ◀ ▶ (or OK) change it.
        fun row(label: String, value: () -> String, step: (Int) -> Unit) {
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(px(14f), 0, px(14f), 0)
            val n = word(label, 14f)
            val v = word(value(), 14f, Y, true)
            r.addView(n)
            r.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
            r.addView(v)
            val s = StateListDrawable()
            s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Y, Color.parseColor("#F5B800"))).also { it.cornerRadius = 12 * dp; it.setStroke(px(2f), Color.WHITE) })
            s.addState(intArrayOf(), GradientDrawable().also { it.setColor(0x10FFFFFF); it.cornerRadius = 12 * dp; it.setStroke(px(1f), 0x4078AAFF) })
            r.background = s
            r.isFocusable = true
            r.isClickable = true
            r.setOnFocusChangeListener { _, has -> n.setTextColor(if (has) INK else Color.WHITE); v.setTextColor(if (has) INK else Y) }
            r.setOnKeyListener { _, k, e ->
                if (e.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                when (k) {
                    KeyEvent.KEYCODE_DPAD_LEFT -> { step(1); v.text = value(); true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { step(-1); v.text = value(); true }
                    else -> false
                }
            }
            r.setOnClickListener { step(1); v.text = value() }
            if (first == null) first = r
            body.addView(r, LinearLayout.LayoutParams(-1, px(42f)).also { it.topMargin = px(7f) })
        }
        fun yes(b: Boolean) = if (b) "✓ بەڵێ" else "✕ نەخێر"
        fun cyc(i: Int, by: Int, n: Int) = ((i + by) % n + n) % n

        val modes = listOf("کوژاوە", "تەنها بانەر", "بانەر + دەنگی بانگ")
        row("ئاگادارکردنەوە", { "◀ ${modes[mode(a)]} ▶" }) { p.edit().putInt("pa_mode", cyc(mode(a), it, 3)).apply() }
        for (i in 0 until 5) row("بانگی ${Prayer.NAMES[i]}", { yes(which(a) and (1 shl i) != 0) }) {
            p.edit().putInt("pa_which", which(a) xor (1 shl i)).apply()
        }
        val befores = listOf(0, 5, 10, 15)
        row("بیرخستنەوە پێش بانگ", { before(a).let { if (it == 0) "◀ نا ▶" else "◀ ${Hijri.kd(it)} خولەک ▶" } }) {
            p.edit().putInt("pa_before", befores[cyc(befores.indexOf(before(a)).coerceAtLeast(0), it, 4)]).apply()
        }
        row("بێدەنگکردنی کەناڵ لە کاتی بانگ", { yes(hush(a)) }) { p.edit().putBoolean("pa_mute", !hush(a)).apply() }

        body.addView(word("☾ ڕەمەزان", 14f, Y, true).also { it.gravity = Gravity.START }, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(14f) })
        row("دۆخی ڕەمەزان", { yes(p.getBoolean("ramadan_on", true)) }) { p.edit().putBoolean("ramadan_on", !p.getBoolean("ramadan_on", true)).apply() }
        row("ئاگادارکردنەوە ١٠ خولەک پێش بەربانگ", { yes(p.getBoolean("pa_iftar", true)) }) { p.edit().putBoolean("pa_iftar", !p.getBoolean("pa_iftar", true)).apply() }
        row("بەرواری هیجری", { Hijri.shift(a).let { "◀ ${Hijri.text(a)}${if (it != 0) " (${if (it > 0) "+" else ""}$it)" else ""} ▶" } }) {
            p.edit().putInt("hijri_shift", (Hijri.shift(a) + it).coerceIn(-2, 2)).apply()
        }
        row("پیشاندانی پەنجەرەی ڕەمەزان", { "›" }) { Ramadan.show(a) }
        row("تاقیکردنەوەی ئاگادارکردنەوە", { "›" }) { d.dismiss(); main.postDelayed({ show(a, Prayer.next(a).first, 0, test = true) }, 400) }

        val foot = word("◀ ▶ گۆڕین   ·   OK گۆڕین   ·   BACK گەڕانەوە", 12f, 0xB3FFFFFF.toInt())
        foot.setPadding(0, px(7f), 0, px(7f))
        foot.setBackgroundColor(0x59000000)
        win.addView(foot, LinearLayout.LayoutParams(-1, -2))
        val outer = FrameLayout(a)
        outer.setBackgroundColor(0x8C000008.toInt())
        val m = a.resources.displayMetrics
        outer.addView(win, FrameLayout.LayoutParams(minOf((m.widthPixels * .8f).toInt(), px(640f)), (m.heightPixels * .88f).toInt(), Gravity.CENTER))
        d.setContentView(outer)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.setOnDismissListener { done() }
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        first?.requestFocus()
    }
            }
