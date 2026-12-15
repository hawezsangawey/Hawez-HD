package com.hawez.iptv

import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

// «تاقیکردنەوەی کەناڵەکان» (Channel Test, from Tools): the channels of the open category are tried one by one,
// each asked for the start of its stream: «کار دەکات» when it answers fast, «لاواز» when slowly, «No Signal»
// when it does not. The time it took is shown. A channel that fails is told to the panel, as when it will not
// play (Problems, Live.kt). Links that are web pages or carry DRM are only asked for their first answer.
object ChannelTest {
    private class Row(val c: Channel, val state: TextView, val time: TextView)

    fun show(a: MainActivity) {
        val list = a.shown.take(200)
        if (list.isEmpty()) return
        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        fun text(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(a).also {
            it.text = s
            it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            it.setTextColor(col)
            if (bold) it.typeface = Typeface.DEFAULT_BOLD
            it.maxLines = 1
            Fonts.fit(it)
        }
        val yellow = Color.parseColor("#FFD400")
        val w = LinearLayout(a)
        w.orientation = LinearLayout.VERTICAL
        w.layoutDirection = View.LAYOUT_DIRECTION_RTL
        w.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF70E1E48.toInt(), 0xFA060E26.toInt())).also {
            it.cornerRadius = 16 * dp; it.setStroke(px(1f), 0x5978AAFF)
        }
        w.clipToOutline = true
        val bar = LinearLayout(a)
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(px(16f), 0, px(16f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(text("🩺 تاقیکردنەوەی کەناڵەکان", 17f))
        bar.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        bar.addView(text("${a.tvGroup.text}", 13f, 0xD9FFFFFF.toInt()))
        w.addView(bar, LinearLayout.LayoutParams(-1, px(44f)))
        w.addView(View(a).also { it.setBackgroundColor(yellow) }, LinearLayout.LayoutParams(-1, px(2f)))
        // The counts: working, weak, no signal, and how far along.
        val sum = LinearLayout(a)
        sum.gravity = Gravity.CENTER_VERTICAL
        sum.setPadding(px(16f), px(8f), px(16f), px(4f))
        val ok = text("🟢 0", 15f, Color.WHITE, true)
        val weak = text("🟡 0", 15f, Color.WHITE, true)
        val bad = text("🔴 0", 15f, Color.WHITE, true)
        val count = text("0 / ${list.size}", 14f, yellow, true)
        count.textDirection = View.TEXT_DIRECTION_LTR
        for (t in listOf(ok, weak, bad)) sum.addView(t, LinearLayout.LayoutParams(-2, -2).also { it.marginEnd = px(18f) })
        sum.addView(View(a), LinearLayout.LayoutParams(0, 1, 1f))
        sum.addView(count)
        w.addView(sum)
        val track = FrameLayout(a)
        track.background = GradientDrawable().also { it.setColor(0x26FFFFFF); it.cornerRadius = 3 * dp }
        val fill = View(a)
        fill.background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(Color.parseColor("#FF2E93"), Color.parseColor("#19D3FF"))).also { it.cornerRadius = 3 * dp }
        track.addView(fill, FrameLayout.LayoutParams(0, -1, Gravity.START))
        w.addView(track, LinearLayout.LayoutParams(-1, px(6f)).also { it.setMargins(px(16f), px(4f), px(16f), px(6f)) })

        val rows = LinearLayout(a)
        rows.orientation = LinearLayout.VERTICAL
        rows.setPadding(px(12f), 0, px(12f), px(6f))
        val made = ArrayList<Row>()
        for ((i, c) in list.withIndex()) {
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(px(10f), 0, px(10f), 0)
            r.background = GradientDrawable().also { it.setColor(0x0DFFFFFF); it.cornerRadius = 8 * dp }
            r.isFocusable = true
            r.setOnFocusChangeListener { v, has -> (v.background as GradientDrawable).setColor(if (has) 0x40FFD400 else 0x0DFFFFFF) }
            val num = text(String.format(Locale.US, "%03d", i + 1), 13f, yellow, true)
            num.textDirection = View.TEXT_DIRECTION_LTR
            r.addView(num, LinearLayout.LayoutParams(px(40f), -2))
            r.addView(text(c.name, 14f), LinearLayout.LayoutParams(0, -2, 1f).also { it.marginStart = px(8f) })
            val time = text("", 12f, 0xCCFFFFFF.toInt())
            time.textDirection = View.TEXT_DIRECTION_LTR
            r.addView(time, LinearLayout.LayoutParams(px(70f), -2))
            val state = text("…", 13f, 0x99FFFFFF.toInt(), true)
            r.addView(state, LinearLayout.LayoutParams(px(110f), -2))
            made.add(Row(c, state, time))
            rows.addView(r, LinearLayout.LayoutParams(-1, px(32f)).also { it.topMargin = px(3f) })
        }
        val scroll = ScrollView(a)
        scroll.addView(rows)
        w.addView(scroll, LinearLayout.LayoutParams(-1, px(260f)))
        w.addView(text("BACK وەستاندن و داخستن", 12f, 0xB3FFFFFF.toInt()).also { it.gravity = Gravity.CENTER },
            LinearLayout.LayoutParams(-1, -2).also { it.setMargins(0, px(4f), 0, px(8f)) })

        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val outer = FrameLayout(a)
        outer.setBackgroundColor(0x8C000008.toInt())
        outer.addView(w, FrameLayout.LayoutParams(minOf(px(620f), a.resources.displayMetrics.widthPixels - px(32f)), -2, Gravity.CENTER))
        d.setContentView(outer)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        rows.getChildAt(0)?.requestFocus()

        // One channel at a time, on its own thread; the answers are put on the screen as they come.
        val main = Handler(Looper.getMainLooper())
        var on = true
        d.setOnDismissListener { on = false }
        val n = IntArray(3)
        Thread {
            for ((i, r) in made.withIndex()) {
                if (!on) break
                main.post { r.state.text = "⏳"; rows.getChildAt(i)?.let { scroll.smoothScrollTo(0, it.top - px(60f)) } }
                // rtmp, rtsp and the like cannot be asked this way: left untold.
                if (!r.c.url.startsWith("http", true)) { main.post { r.state.text = "—"; count.text = "${i + 1} / ${made.size}" }; continue }
                val ms = probe(r.c)
                val kind = when { ms < 0 -> 2; ms > 3000 -> 1; else -> 0 }
                if (kind == 2) Problems.report(a, r.c, "TEST_NO_SIGNAL")
                main.post {
                    n[kind]++
                    r.state.text = listOf("● کار دەکات", "● لاواز", "● No Signal")[kind]
                    r.state.setTextColor(Color.parseColor(listOf("#2EE59D", "#FFD400", "#FF4D6D")[kind]))
                    r.time.text = if (ms < 0) "—" else String.format(Locale.US, "%.1f s", ms / 1000f)
                    for (t in listOf(r.state)) Fonts.fit(t)
                    ok.text = "🟢 ${n[0]}"; weak.text = "🟡 ${n[1]}"; bad.text = "🔴 ${n[2]}"
                    count.text = "${i + 1} / ${made.size}"
                    fill.layoutParams = fill.layoutParams.also { it.width = track.width * (i + 1) / made.size }
                }
            }
        }.start()
    }

    // How long the channel's first link took to start answering with its stream (ms), or -1 when it did not.
    private fun probe(c: Channel): Long {
        val t0 = SystemClock.elapsedRealtime()
        return try {
            val k = URL(c.url).openConnection() as HttpURLConnection
            k.connectTimeout = 6000
            k.readTimeout = 6000
            k.instanceFollowRedirects = true
            k.setRequestProperty("User-Agent", c.agent.ifEmpty { "Mozilla/5.0" })
            if (c.referer.isNotEmpty()) k.setRequestProperty("Referer", c.referer)
            val code = k.responseCode
            if (code in 200..399) k.inputStream.use { it.read(ByteArray(2048)) }
            k.disconnect()
            if (code in 200..399) SystemClock.elapsedRealtime() - t0 else -1
        } catch (_: Exception) { -1 }
    }
}
