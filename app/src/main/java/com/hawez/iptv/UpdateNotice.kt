package com.hawez.iptv

import android.app.Activity
import android.app.Application
import android.app.Dialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

// The newest version the app's users should have, as the server tells it: its number, where its file is,
// and whether the app may still be used without it.
class Update(val version: Int, val url: String, val must: Boolean)

// Reads the server's answer ({"version":57,"url":"https://…/HawezHD.apk","must":false}). Null when the
// version installed here is not older, or when the answer cannot be used.
fun newerThan(installed: Int, answer: String): Update? {
    val o = try { JSONObject(answer) } catch (_: Exception) { return null }
    val version = o.optString("version", "").toIntOrNull() ?: return null
    val url = o.optString("url", "")
    if (version <= installed || !url.startsWith("https://")) return null
    return Update(version, url, o.optString("must", "") == "true")
}

// How much of a file has come, in hundredths; -1 while its size is not known.
fun percent(done: Long, total: Long): Int = if (total <= 0) -1 else (done * 100 / total).toInt().coerceIn(0, 100)

// The notice that a newer version is there: the app's colours, a glass card with the Hawez mark and the
// words for the user, and a button that downloads the new version and hands it to the system to install.
// "Later" closes it until the server is asked again. With "must" there is no "later": Back leaves the app.
class UpdateNotice private constructor(private val a: Activity, private val up: Update) {
    companion object {
        private const val EVERY_MS = 6 * 60 * 60 * 1000L
        private var asked = 0L            // when the server last answered (0 = not yet)
        private var last: Update? = null  // what it said then
        private var busy = false
        private var open: UpdateNotice? = null

        // Called each time a screen of the app comes to the front. The server is asked at most once in six
        // hours; a version that must be installed is shown again every time.
        fun look(a: Activity) {
            // Not over a film or a trailer: the next screen asks.
            if (open != null || busy || a is VodPlayActivity || a is VodLiveActivity) return
            val now = SystemClock.elapsedRealtime()
            if (asked != 0L && now - asked < EVERY_MS) {
                val u = last
                if (u != null && u.must) UpdateNotice(a, u).show()
                return
            }
            busy = true
            val api = a.getString(R.string.api_url).trimEnd('/')
            val installed = installed(a)
            Thread {
                val answer = try { read("$api/app") } catch (_: Exception) { null }
                a.runOnUiThread {
                    busy = false
                    // Without an answer (no internet, say) the server is asked again the next time.
                    if (answer != null) {
                        asked = now
                        last = newerThan(installed, answer)
                        val u = last
                        if (u != null && open == null && !a.isFinishing && !a.isDestroyed) UpdateNotice(a, u).show()
                    }
                }
            }.start()
        }

        // Asked from Settings: the server is asked now, whenever it was asked last.
        fun check(a: Activity) {
            asked = 0L
            look(a)
        }

        // The screen under the notice is going away: the notice goes with it.
        fun closed(a: Activity) {
            val n = open
            if (n != null && n.a === a) n.dialog.dismiss()
        }

        // The system could not install the new version, or the user said no.
        fun failed() {
            open?.fail()
        }

        @Suppress("DEPRECATION")
        private fun installed(a: Activity): Int =
            try { a.packageManager.getPackageInfo(a.packageName, 0).versionCode } catch (_: Exception) { 0 }

        private fun read(address: String): String {
            val c = URL(address).openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 15000
            try {
                if (c.responseCode != 200) throw IOException("HTTP " + c.responseCode)
                return c.inputStream.bufferedReader().use { it.readText() }
            } finally {
                c.disconnect()
            }
        }
    }

    private val dp = a.resources.displayMetrics.density
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val fill = ViewGroup.LayoutParams.MATCH_PARENT

    // A television or a tablet has room for larger writing than a phone.
    private val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480

    private val dialog = Dialog(a)
    private val file = File(a.cacheDir, "update.apk")
    private lateinit var state: TextView
    private lateinit var bar: ProgressBar
    private lateinit var buttons: LinearLayout
    private lateinit var go: TextView
    // «هەنگاوەکان», when it is the look chosen, and the step it is at (0 the download, 1 the installing).
    private var steps: UpdateSteps? = null
    private var step = 0

    // True once the notice is closed: a download still running then stops by itself.
    @Volatile private var gone = false

    private fun px(v: Int) = (v * dp).toInt()

    private fun text(s: String, sp: Float, color: String, bold: Boolean = false): TextView {
        val t = TextView(a)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(Color.parseColor(color))
        t.gravity = Gravity.CENTER
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        // Kurdish writing takes the app's own font.
        Fonts.fit(t)
        return t
    }

    // A soft light of one colour behind the card, as on the channel list.
    private fun glow(color: String, strength: Float): ImageView {
        val g = ImageView(a)
        g.setImageResource(R.drawable.glow)
        g.scaleType = ImageView.ScaleType.FIT_XY
        g.setColorFilter(Color.parseColor(color))
        g.alpha = strength
        return g
    }

    // A filled button; a white line goes round it while the remote's focus is on it.
    private fun button(label: String, fill: String, ink: String): TextView {
        val b = text(label, if (big) 19f else 17f, ink, true)
        val shape = { focused: Boolean ->
            val d = GradientDrawable()
            d.setColor(Color.parseColor(fill))
            d.cornerRadius = 18 * dp
            d.setStroke(px(if (focused) 3 else 1), Color.parseColor(if (focused) "#FFFFFF" else "#40FFFFFF"))
            d
        }
        val back = StateListDrawable()
        back.addState(intArrayOf(android.R.attr.state_focused), shape(true))
        back.addState(intArrayOf(android.R.attr.state_pressed), shape(true))
        back.addState(intArrayOf(), shape(false))
        b.background = back
        b.isFocusable = true
        b.isClickable = true
        b.minimumHeight = px(if (big) 52 else 46)
        return b
    }

    private fun below(gap: Int): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(fill, wrap)
        p.topMargin = px(gap)
        return p
    }

    // The glass card with its two glows: the older look.
    private fun card(): View {
        val root = FrameLayout(a)
        root.setBackgroundResource(R.drawable.bg_screen)
        val pink = FrameLayout.LayoutParams(px(520), px(520), Gravity.TOP or Gravity.LEFT)
        pink.setMargins(-px(160), -px(160), 0, 0)
        root.addView(glow("#FF2E93", 0.55f), pink)
        val blue = FrameLayout.LayoutParams(px(520), px(520), Gravity.BOTTOM or Gravity.RIGHT)
        blue.setMargins(0, 0, -px(140), -px(200))
        root.addView(glow("#19D3FF", 0.5f), blue)

        val card = LinearLayout(a)
        card.orientation = LinearLayout.VERTICAL
        card.setGravity(Gravity.CENTER_HORIZONTAL)
        card.layoutDirection = View.LAYOUT_DIRECTION_RTL
        card.setBackgroundResource(R.drawable.glass_panel)
        card.setPadding(px(28), px(22), px(28), px(20))

        val logo = ImageView(a)
        logo.setImageResource(R.drawable.logo_h)
        val high = if (big) 56 else 40
        card.addView(logo, LinearLayout.LayoutParams(px(high * 256 / 238), px(high)))
        card.addView(text(a.getString(R.string.update_title), if (big) 26f else 20f, "#FFE066", true), below(12))
        card.addView(text(a.getString(R.string.update_text), if (big) 21f else 16f, "#FFFFFF"), below(6))
        card.addView(state, below(12))
        card.addView(bar, below(6))
        card.addView(buttons, below(16))

        val width = minOf(a.resources.displayMetrics.widthPixels - px(32), px(if (big) 560 else 420))
        root.addView(card, FrameLayout.LayoutParams(width, wrap, Gravity.CENTER))
        return root
    }

    private fun show() {
        open = this
        // The channel does not play behind it (Quiet.kt).
        Quiet.hold(a)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        // While the new version is coming: how far it is, as a line and in words.
        state = text("", if (big) 16f else 14f, "#CCFFFFFF")
        state.visibility = View.GONE
        bar = ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal)
        bar.max = 100
        val yellow = ColorStateList.valueOf(Color.parseColor("#FFD400"))
        bar.progressTintList = yellow
        bar.indeterminateTintList = yellow
        bar.progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#40FFFFFF"))
        bar.visibility = View.GONE

        buttons = LinearLayout(a)
        buttons.orientation = LinearLayout.HORIZONTAL
        go = button(a.getString(R.string.update_now), "#FFD400", "#101418")
        go.setOnClickListener { start() }
        buttons.addView(go, LinearLayout.LayoutParams(0, wrap, 1f))
        if (!up.must) {
            val later = button(a.getString(R.string.update_later), "#26FFFFFF", "#FFFFFF")
            later.setOnClickListener { dialog.dismiss() }
            val laterAt = LinearLayout.LayoutParams(0, wrap, 1f)
            laterAt.marginStart = px(10)
            buttons.addView(later, laterAt)
        }

        // «هەنگاوەکان» (UpdateSteps.kt), or the glass card, as chosen in Settings.
        val root = if (UpdateSteps.chosen(a)) {
            val s = UpdateSteps(a, big, up.version)
            steps = s
            s.build(a.getString(R.string.update_text), state, bar, buttons)
        } else card()

        dialog.setContentView(root)
        dialog.setCanceledOnTouchOutside(false)
        // A version that must be installed leaves nothing to go back to: Back leaves the app.
        dialog.setOnCancelListener { if (up.must) a.finish() }
        dialog.setOnDismissListener {
            gone = true
            if (open === this) open = null
            Quiet.free(a)
        }
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        dialog.window?.setLayout(fill, fill)
        go.requestFocus()
    }

    // What the line under the words says: how far the download is, or what went wrong (in red).
    private fun say(words: String, wrong: Boolean = false) {
        state.text = words
        state.setTextColor(Color.parseColor(if (wrong) "#FF8080" else "#CCFFFFFF"))
        state.visibility = View.VISIBLE
        Fonts.fit(state)
    }

    private fun progress(p: Int) {
        bar.isIndeterminate = p < 0
        if (p >= 0) bar.progress = p
        say(if (p < 0) a.getString(R.string.update_wait) else a.getString(R.string.update_loading, p))
    }

    // The button was pressed: the new version is downloaded, then given to the system, which asks the user
    // for a yes on a screen of its own. UpdateDone hears how that went.
    private fun start() {
        step = 0
        steps?.at(0)
        buttons.visibility = View.GONE
        bar.visibility = View.VISIBLE
        progress(0)
        Thread {
            val ok = try { download(); hand(); true } catch (_: Exception) { false }
            a.runOnUiThread {
                if (!gone) {
                    if (ok) {
                        step = 1
                        steps?.at(1)
                        bar.isIndeterminate = true
                        say(a.getString(R.string.update_wait))
                    } else {
                        fail()
                    }
                }
            }
        }.start()
    }

    private fun fail() {
        if (gone) return
        steps?.at(step, true)
        bar.visibility = View.GONE
        buttons.visibility = View.VISIBLE
        say(a.getString(R.string.update_failed), true)
        go.requestFocus()
    }

    private fun download() {
        val c = URL(up.url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        try {
            if (c.responseCode != 200) throw IOException("HTTP " + c.responseCode)
            val total = c.contentLength.toLong()
            var done = 0L
            var shown = 0
            c.inputStream.use { input ->
                file.outputStream().use { out ->
                    val part = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(part)
                        if (n < 0) break
                        if (gone) throw IOException("closed")
                        out.write(part, 0, n)
                        done += n
                        val p = percent(done, total)
                        if (p != shown) {
                            shown = p
                            a.runOnUiThread { if (!gone) progress(p) }
                        }
                    }
                }
            }
        } finally {
            c.disconnect()
        }
    }

    // Hands the downloaded file to the system's installer. The file must be this app; the system itself
    // refuses a file that is not signed with the key of the app installed here.
    private fun hand() {
        val pm = a.packageManager
        val info = pm.getPackageArchiveInfo(file.path, 0)
        if (info == null || info.packageName != a.packageName) throw IOException("not this app")
        val installer = pm.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(a.packageName)
        val id = installer.createSession(params)
        val session = installer.openSession(id)
        try {
            session.openWrite("hawez", 0, file.length()).use { out ->
                file.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            // The system adds its answer to this intent, so it has to be one that can be changed.
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            session.commit(PendingIntent.getBroadcast(a, id, Intent(a, UpdateDone::class.java), flags).intentSender)
        } catch (e: Exception) {
            session.abandon()
            throw e
        } finally {
            session.close()
        }
    }
}

// Hears from the system how the installation started by UpdateNotice goes. First the system wants the
// user's yes, on a screen of its own, which is opened here. After a yes the app is replaced and this
// process ends; anything else is a failure, and the notice says so.
class UpdateDone : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val ask = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                try {
                    context.startActivity(ask!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } catch (_: Exception) {
                    UpdateNotice.failed()
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {}
            else -> UpdateNotice.failed()
        }
    }
}

// Starts with the app. Each time one of the app's screens comes to the front, a newer version is looked for,
// and a VPN or a capture app (Shut.kt).
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, state: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityResumed(activity: Activity) { UpdateNotice.look(activity); CacheGuard.check(activity); PrayerAlert.watch(activity); Trial.watch(activity); Shut.watch(activity) }
            override fun onActivityPaused(activity: Activity) { PrayerAlert.leave(activity); Trial.leave(activity); Shut.leave(activity) }
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) = UpdateNotice.closed(activity)
        })
    }
}
