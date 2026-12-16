package com.hawez.iptv

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// A notice from the panel, as the server gives it (/notes). "pm": a private message to this code alone.
class Notice(val id: String, val title: String, val text: String, val img: String, val color: String, val style: String, val once: Boolean, val pm: Boolean = false)

// Reads the server's answer; what cannot be read is left out.
fun readNotices(answer: String): List<Notice> = try {
    val a = JSONArray(answer)
    (0 until a.length()).mapNotNull { i ->
        val o = a.optJSONObject(i) ?: return@mapNotNull null
        val id = o.optString("id", "")
        if (id.isEmpty()) null else Notice(id, o.optString("title", ""), o.optString("text", ""), o.optString("img", ""),
            o.optString("color", "#FFD400").ifEmpty { "#FFD400" }, o.optString("style", "pop"), o.optBoolean("once", false), o.optBoolean("pm", false))
    }
} catch (_: Exception) { emptyList() }

// Which of them are shown now: a notice "once" only to a device that has not seen it; any other once each time
// the app is opened ("shown" holds those shown since it was opened).
fun dueNotices(all: List<Notice>, seen: Set<String>, shown: Set<String>): List<Notice> =
    all.filter { !(it.once && it.id in seen) && it.id !in shown }

// The panel's notices on the screen, in the three looks it offers: a line at the top ("top", for eight seconds),
// a window in the middle ("pop", closed with OK) and a running line at the bottom ("tick", twice across).
// They are asked for when the app comes to the front and every two hours (fewer questions to the server, which
// is on Cloudflare's free plan), and shown one after another.
object Notices {
    private const val EVERY = 2 * 60 * 60 * 1000L
    private val main = Handler(Looper.getMainLooper())
    private val shown = HashSet<String>()
    private val queue = ArrayList<Notice>()
    private var a: Activity? = null
    private var busy = false
    private val again = Runnable { ask() }

    fun start(activity: Activity) {
        a = activity
        main.removeCallbacks(again)
        ask()
    }

    fun stop() {
        main.removeCallbacks(again)
        a = null
    }

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)

    private fun ask() {
        val act = a ?: return
        main.postDelayed(again, EVERY)
        val code = prefs(act).getString("code", "") ?: ""
        // Not before the app has a code: the first screen asks for it (or makes one) first.
        if (code.isEmpty() && (prefs(act).getString("url", "") ?: "").isEmpty()) return
        val api = act.getString(R.string.api_url).trimEnd('/')
        val kind = Access.kind(act)
        Thread {
            val got = try {
                val c = URL("$api/notes?code=" + java.net.URLEncoder.encode(code, "UTF-8") + "&kind=" + kind).openConnection() as HttpURLConnection
                c.connectTimeout = 15000
                c.readTimeout = 15000
                try { readNotices(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
            } catch (_: Exception) { emptyList() }
            main.post {
                val now = a ?: return@post
                val seen = prefs(now).getStringSet("seen_notes", emptySet()) ?: emptySet()
                for (n in dueNotices(got, seen, shown)) if (queue.none { it.id == n.id }) queue.add(n)
                next()
            }
        }.start()
    }

    private fun next() {
        val act = a ?: return
        if (busy || queue.isEmpty() || act.isFinishing) return
        val n = queue.removeAt(0)
        busy = true
        shown.add(n.id)
        val seen = HashSet(prefs(act).getStringSet("seen_notes", emptySet()) ?: emptySet())
        if (seen.add(n.id)) {
            prefs(act).edit().putStringSet("seen_notes", seen).apply()
            tell(act, n.id)
        }
        val done: () -> Unit = {
            busy = false
            main.postDelayed({ next() }, 800)
        }
        try {
            when {
                n.pm -> mine(act, n, done)
                n.style == "top" -> top(act, n, done)
                // On a channel with the religious shoulder, its own running line shows the notices (Shoulder.kt).
                n.style == "tick" && Shoulder.shown -> done()
                n.style == "tick" -> tick(act, n, done)
                else -> pop(act, n, done)
            }
        } catch (_: Exception) { done() }
    }

    // The server counts the devices that saw a notice.
    private fun tell(c: Context, id: String) {
        val api = c.getString(R.string.api_url).trimEnd('/')
        val body = JSONObject().put("id", id).put("device", Access.deviceKey(c)).toString()
        Thread {
            try {
                val k = URL("$api/seen").openConnection() as HttpURLConnection
                k.requestMethod = "POST"
                k.doOutput = true
                k.setRequestProperty("content-type", "application/json")
                k.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                k.responseCode
                k.disconnect()
            } catch (_: Exception) {}
        }.start()
    }

    private fun dp(c: Context) = c.resources.displayMetrics.density
    private fun big(c: Context) = minOf(c.resources.displayMetrics.widthPixels, c.resources.displayMetrics.heightPixels) / dp(c) >= 480
    private fun color(s: String) = try { Color.parseColor(s) } catch (_: Exception) { Color.parseColor("#FFD400") }

    private fun text(c: Context, s: String, sp: Float, col: Int, bold: Boolean = false): TextView {
        val t = TextView(c)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, if (big(c)) sp else sp - 3)
        t.setTextColor(col)
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(t)
        return t
    }

    private fun glass(c: Context, r: Float, edge: Int, w: Float): GradientDrawable {
        val g = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#F0963C96"), Color.parseColor("#F01C3E96"), Color.parseColor("#F00E64A0")))
        g.cornerRadius = r * dp(c)
        g.setStroke((w * dp(c)).toInt(), edge)
        return g
    }

    private fun root(act: Activity) = act.findViewById<FrameLayout>(android.R.id.content)

    // A line at the top of the screen, with a band of the notice's colour on its right side.
    private fun top(act: Activity, n: Notice, done: () -> Unit) {
        val d = dp(act)
        val box = LinearLayout(act)
        box.orientation = LinearLayout.VERTICAL
        box.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val back = glass(act, 18f, Color.parseColor("#66FFFFFF"), 1.5f)
        val band = GradientDrawable()
        band.setColor(color(n.color))
        band.cornerRadius = 18 * d
        val layers = LayerDrawable(arrayOf(band, back))
        layers.setLayerInset(1, 0, 0, (6 * d).toInt(), 0)
        box.background = layers
        box.setPadding((18 * d).toInt(), (12 * d).toInt(), (22 * d).toInt(), (12 * d).toInt())
        if (n.title.isNotEmpty()) box.addView(text(act, "📣 " + n.title, 22f, color(n.color), true))
        if (n.text.isNotEmpty()) box.addView(text(act, n.text, 18f, Color.WHITE))
        val w = minOf(act.resources.displayMetrics.widthPixels - (24 * d).toInt(), (760 * d).toInt())
        root(act).addView(box, FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
            .also { it.topMargin = (18 * d).toInt() })
        box.alpha = 0f
        box.translationY = -40 * d
        box.animate().alpha(1f).translationY(0f).setDuration(350).start()
        box.postDelayed({
            box.animate().alpha(0f).translationY(-40 * d).setDuration(300).withEndAction { (box.parent as? ViewGroup)?.removeView(box); done() }.start()
        }, 8000)
    }

    // A window in the middle, with its picture when it has one; OK closes it.
    private fun pop(act: Activity, n: Notice, done: () -> Unit) {
        val d = dp(act)
        val dialog = Dialog(act)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val card = LinearLayout(act)
        card.orientation = LinearLayout.VERTICAL
        card.gravity = Gravity.CENTER_HORIZONTAL
        card.background = glass(act, 24f, color(n.color), 2f)
        card.setPadding((22 * d).toInt(), (20 * d).toInt(), (22 * d).toInt(), (18 * d).toInt())
        if (n.img.isNotEmpty()) {
            val im = ImageView(act)
            im.adjustViewBounds = true
            im.scaleType = ImageView.ScaleType.FIT_CENTER
            im.maxHeight = (200 * d).toInt()
            im.load(n.img)
            card.addView(im, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.bottomMargin = (12 * d).toInt() })
        }
        if (n.title.isNotEmpty()) card.addView(text(act, n.title, 24f, color(n.color), true).also { it.gravity = Gravity.CENTER })
        if (n.text.isNotEmpty()) card.addView(text(act, n.text, 19f, Color.WHITE).also { it.gravity = Gravity.CENTER; it.setPadding(0, (6 * d).toInt(), 0, 0) })
        val ok = text(act, "باشە", 19f, Color.parseColor("#0A1A44"), true)
        ok.gravity = Gravity.CENTER
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#FFD400"))
        bg.cornerRadius = 16 * d
        bg.setStroke((3 * d).toInt(), Color.WHITE)
        ok.background = bg
        ok.setPadding(0, (11 * d).toInt(), 0, (11 * d).toInt())
        ok.isFocusable = true
        ok.isClickable = true
        ok.setOnClickListener { dialog.dismiss() }
        card.addView(ok, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = (16 * d).toInt() })
        dialog.setContentView(card)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setOnDismissListener { done() }
        dialog.show()
        val w = minOf(act.resources.displayMetrics.widthPixels - (32 * d).toInt(), ((if (big(act)) 560 else 420) * d).toInt())
        dialog.window?.setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT)
        ok.requestFocus()
    }

    // A private message, sent from the panel to this code alone: «پەیامێک بۆ تۆ» beside the Hawez H, the words,
    // and a yellow OK, in a deep blue card in the middle.
    private fun mine(act: Activity, n: Notice, done: () -> Unit) {
        val d = dp(act)
        fun px(v: Float) = (v * d).toInt()
        val dialog = Dialog(act)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val card = LinearLayout(act)
        card.orientation = LinearLayout.VERTICAL
        card.layoutDirection = View.LAYOUT_DIRECTION_RTL
        card.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xF50B1E5C.toInt(), 0xF50D2A7E.toInt())).also {
            it.cornerRadius = 26 * d
            it.setStroke(px(1.5f), 0x4DFFFFFF)
        }
        card.setPadding(px(22f), px(18f), px(22f), px(18f))
        val head = LinearLayout(act)
        head.gravity = Gravity.CENTER_VERTICAL
        val mark = ImageView(act)
        mark.setImageResource(R.drawable.logo_h)
        mark.setPadding(px(9f), px(9f), px(9f), px(9f))
        mark.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF9B3FB5.toInt(), 0xFF3A3FB0.toInt())).also { it.cornerRadius = 14 * d }
        head.addView(mark, LinearLayout.LayoutParams(px(50f), px(50f)))
        head.addView(text(act, n.title.ifEmpty { "پەیامێک بۆ تۆ" }, 22f, Color.WHITE, true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).also { it.marginStart = px(12f) })
        card.addView(head)
        if (n.text.isNotEmpty()) {
            val words = text(act, n.text, 18f, Color.parseColor("#E6ECFA"))
            words.setLineSpacing(0f, 1.3f)
            words.textDirection = View.TEXT_DIRECTION_FIRST_STRONG
            card.addView(words, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also { it.topMargin = px(14f) })
        }
        val ok = text(act, "OK", 18f, Color.parseColor("#0A1A44"), true)
        ok.gravity = Gravity.CENTER
        ok.background = GradientDrawable().also { it.setColor(Color.parseColor("#FFE066")); it.cornerRadius = 16 * d; it.setStroke(px(3f), Color.WHITE) }
        ok.setPadding(px(26f), px(10f), px(26f), px(10f))
        ok.isFocusable = true
        ok.isClickable = true
        ok.setOnClickListener { dialog.dismiss() }
        card.addView(ok, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).also {
            it.topMargin = px(16f)
            it.gravity = Gravity.END
        })
        dialog.setContentView(card)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.setOnDismissListener { done() }
        dialog.show()
        val w = minOf(act.resources.displayMetrics.widthPixels - px(32f), px(if (big(act)) 540f else 400f))
        dialog.window?.setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT)
        ok.requestFocus()
    }

    // A running line at the bottom: the word "ئاگاداری" in the notice's colour, then the words, twice across.
    private fun tick(act: Activity, n: Notice, done: () -> Unit) {
        val d = dp(act)
        val bar = LinearLayout(act)
        bar.layoutDirection = View.LAYOUT_DIRECTION_RTL
        bar.gravity = Gravity.CENTER_VERTICAL
        val bg = GradientDrawable()
        bg.setColor(Color.parseColor("#E6060E26"))
        bar.background = bg
        val tag = text(act, "ئاگاداری", 17f, Color.parseColor("#0A1A44"), true)
        tag.setBackgroundColor(color(n.color))
        tag.gravity = Gravity.CENTER
        tag.setPadding((14 * d).toInt(), 0, (14 * d).toInt(), 0)
        bar.addView(tag, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val lane = FrameLayout(act)
        lane.clipChildren = true
        lane.layoutDirection = View.LAYOUT_DIRECTION_LTR
        val words = text(act, listOf(n.title, n.text).filter { it.isNotEmpty() }.joinToString("  ·  "), 18f, Color.WHITE)
        words.maxLines = 1
        words.setSingleLine(true)
        lane.addView(words, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.LEFT or Gravity.CENTER_VERTICAL))
        bar.addView(lane, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        root(act).addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (46 * d).toInt(), Gravity.BOTTOM))
        lane.post {
            val wide = lane.width.toFloat()
            words.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
            val len = words.measuredWidth.toFloat()
            words.layoutParams = (words.layoutParams as FrameLayout.LayoutParams).also { it.width = words.measuredWidth }
            words.translationX = -len
            // From the left edge across to the right, as Kurdish is read.
            val run = ValueAnimator.ofFloat(-len, wide)
            run.duration = ((wide + len) / (90 * d) * 1000).toLong().coerceAtLeast(4000)
            run.repeatCount = 1
            run.interpolator = LinearInterpolator()
            run.addUpdateListener { words.translationX = it.animatedValue as Float }
            run.addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    (bar.parent as? ViewGroup)?.removeView(bar)
                    done()
                }
            })
            run.start()
        }
    }
}
