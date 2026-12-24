package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.Uri
import android.os.Build
import android.os.Looper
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

// What a screen does each time it has looked for what stands in the way: go on as usual, hold still under
// the notice, or start afresh.
enum class GuardStep { GO, HOLD, AFRESH }

// Remembers whether something stood in the way since the screen was made. When it is gone the screen starts
// afresh, and so asks the server for the list as at every start: a list that was only kept on the device is
// never played without the server having been asked.
class GuardWatch {
    private var held = false

    fun step(found: Boolean): GuardStep {
        if (found) {
            held = true
            return GuardStep.HOLD
        }
        if (!held) return GuardStep.GO
        held = false
        return GuardStep.AFRESH
    }
}

// Looks for what lets someone watch the traffic of this device, and so read the links of the channels:
// a VPN (the capture apps, HttpCanary and PCAPdroid among them, work as one on the device itself), a proxy
// set for the network (how a capture program on a computer gets the traffic), and the capture apps themselves
// when they are only installed. While one of these is there, the list is not asked for and nothing is played.
// A VPN or a capture app also freezes the app for a time, longer each time (Ice.kt); a proxy only as long as it is there.
// And it closes the app (Shut.kt).
// (Capture on the router, or on a rooted device without a VPN, cannot be seen from here.)
object Guard {
    // The capture apps looked for. AndroidManifest.xml names the same ones under <queries>: without that,
    // Android 11 and later does not say whether another app is installed.
    private val TOOLS = arrayOf(
        "com.guoshi.httpcanary", "com.guoshi.httpcanary.premium", "com.emanuelef.remote_capture",
        "app.greyshirts.sslcapture", "com.minhui.networkcapture", "com.minhui.networkcapture.pro",
        "jp.co.taosoftware.android.packetcapture", "com.reqable.android", "com.network.proxy",
        "tech.httptoolkit.android.v1", "com.evbadroid.proxymon", "com.evbadroid.wicap",
        "com.egorovandreyrm.pcapremote", "lv.n3o.shark", "su.sniff.cepter", "org.sandroproxy.drony",
        // Those that open and change other apps.
        "bin.mt.plus", "bin.mt.plus.canary", "com.gmail.heagoo.apkeditor", "com.gmail.heagoo.apkeditor.pro",
        "com.chelpus.lackypatch", "org.lsposed.manager", "de.robv.android.xposed.installer", "org.meowcat.edxposed.manager"
    )

    // While no capture app is installed, the device is asked about them again only this often.
    private const val TOOLS_MS = 15_000L
    @Volatile private var tool: String? = null
    @Volatile private var toolAt = 0L
    // What was last seen, and when: the device is asked beside the screen, not by it (some boxes answer slowly).
    @Volatile private var vpnOn = false
    @Volatile private var proxyOn = false
    @Volatile private var at = 0L
    @Volatile private var busy = false
    // Whether what was last found closes the app (Shut.kt): a VPN, one of these apps, or the time it is frozen for them.
    @Volatile
    var danger = false
        private set

    // What stands in the way now, in words for the viewer; null when nothing does. A device that cannot be
    // asked counts as clear: nobody is kept out by a mistake of the device.
    // On the screen's own thread it tells what was seen in the last second; elsewhere (before the list is asked for) it looks.
    fun found(ctx: Context): String? {
        val now = SystemClock.elapsedRealtime()
        if (Looper.myLooper() != Looper.getMainLooper()) look(ctx.applicationContext)
        else {
            if (at == 0L) { vpnOn = vpn(ctx); at = now }
            if ((now - at > 900 || toolAt == 0L) && !busy) {
                busy = true
                val app = ctx.applicationContext
                Thread { try { look(app) } finally { busy = false } }.start()
            }
        }
        return say(ctx)
    }

    // A VPN has just come up: the next question looks at once.
    fun again() { at = 0L }

    private fun look(ctx: Context) {
        vpnOn = vpn(ctx)
        proxyOn = proxy(ctx)
        tools(ctx)
        at = SystemClock.elapsedRealtime()
    }

    @Synchronized
    private fun say(ctx: Context): String? {
        val vpn = vpnOn
        val app = if (vpn) null else tool
        if (vpn) Ice.seen(ctx, "vpn") else if (app != null) Ice.seen(ctx, "tool") else Ice.gone(ctx)
        val why = when {
            vpn -> ctx.getString(R.string.guard_vpn)
            app != null -> ctx.getString(R.string.guard_tool, app)
            proxyOn -> ctx.getString(R.string.guard_proxy)
            else -> null
        }
        val ice = Ice.words(ctx)
        danger = vpn || app != null || ice != null
        if (ice == null) return why
        return if (why == null) ice else why + "\n\n" + ice
    }

    @Suppress("DEPRECATION")
    private fun vpn(ctx: Context): Boolean = try {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.allNetworks.any { cm.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
    } catch (_: Exception) {
        false
    }

    private fun proxy(ctx: Context): Boolean = try {
        val named = !System.getProperty("http.proxyHost").isNullOrBlank() || !System.getProperty("https.proxyHost").isNullOrBlank()
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val p = if (Build.VERSION.SDK_INT >= 23) cm.defaultProxy else null
        named || (p != null && (!p.host.isNullOrBlank() || p.pacFileUrl != Uri.EMPTY))
    } catch (_: Exception) {
        false
    }

    // The name of a capture app that is installed, or null.
    private fun tools(ctx: Context) {
        val now = SystemClock.elapsedRealtime()
        if (toolAt != 0L && now - toolAt < (if (tool == null) TOOLS_MS else 2000L)) return
        val pm = ctx.packageManager
        tool = TOOLS.firstNotNullOfOrNull { name ->
            try { pm.getApplicationLabel(pm.getApplicationInfo(name, 0)).toString() } catch (_: Exception) { null }
        }
        toolAt = now
    }
}

// The notice that covers the whole screen while something stands in the way: the app's colours and a glass
// card with the Hawez mark, as on the other notices. The screen asks "stops" each time a link is about to be
// played and every two seconds while it is up; "halt" is what stops the screen's player. Back leaves the app.
class GuardNotice(private val a: Activity, private val halt: () -> Unit) {
    private val dp = a.resources.displayMetrics.density
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val fill = ViewGroup.LayoutParams.MATCH_PARENT

    // A television or a tablet has room for larger writing than a phone.
    private val big = minOf(a.resources.displayMetrics.widthPixels, a.resources.displayMetrics.heightPixels) / dp >= 480

    private val watch = GuardWatch()
    private var dialog: Dialog? = null
    private var words: TextView? = null
    private var listening = false

    // A VPN that comes up is seen at once, without waiting for the screen's next look.
    private val net = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            a.runOnUiThread { if (listening) { Guard.again(); stops() } }
        }
    }

    // True when nothing may be played now. Puts the notice up, changes its words or takes it away, as needed.
    fun stops(): Boolean {
        if (a.isFinishing || a.isDestroyed) return true
        val found = Guard.found(a)
        when (watch.step(found != null)) {
            GuardStep.GO -> return false
            GuardStep.HOLD -> {
                halt()
                show(found ?: "")
            }
            GuardStep.AFRESH -> {
                close()
                a.recreate()
            }
        }
        return true
    }

    // The screen is up.
    fun start() {
        if (listening) return
        try {
            val vpns = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()
            (a.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).registerNetworkCallback(vpns, net)
            listening = true
        } catch (_: Exception) {}
    }

    // The screen is going away: the notice goes with it, and comes back with the screen if it is still needed.
    fun close() {
        if (listening) {
            listening = false
            try {
                (a.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(net)
            } catch (_: Exception) {}
        }
        val d = dialog
        dialog = null
        words = null
        try { d?.dismiss() } catch (_: Exception) {}
    }

    private fun px(v: Int) = (v * dp).toInt()

    private fun text(s: String, sp: Float, color: String, bold: Boolean = false): TextView {
        val t = TextView(a)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(Color.parseColor(color))
        t.gravity = Gravity.CENTER
        t.maxWidth = px(if (big) 560 else 380)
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

    private fun below(gap: Int): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(wrap, wrap)
        p.topMargin = px(gap)
        return p
    }

    private fun show(why: String) {
        val shown = words
        if (shown != null) {
            if (shown.text.toString() != why) {
                shown.text = why
                Fonts.fit(shown)
            }
            return
        }
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)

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
        card.setPadding(px(28), px(22), px(28), px(22))

        val logo = ImageView(a)
        logo.setImageResource(R.drawable.logo_h)
        val high = if (big) 56 else 40
        card.addView(logo, LinearLayout.LayoutParams(px(high * 256 / 238), px(high)))
        card.addView(text(a.getString(R.string.guard_title), if (big) 26f else 20f, "#FFE066", true), below(12))
        val body = text(why, if (big) 21f else 16f, "#FFFFFF")
        card.addView(body, below(6))
        card.addView(text(if (Guard.danger) "ئەپەکە ئێستا دادەخرێت" else a.getString(R.string.guard_note), if (big) 16f else 14f, "#CCFFFFFF"), below(10))

        // A small turning ring: the app goes on looking, and plays again by itself.
        val ring = ProgressBar(a)
        ring.isIndeterminate = true
        ring.indeterminateTintList = ColorStateList.valueOf(Color.parseColor("#FFD400"))
        val ringAt = LinearLayout.LayoutParams(px(26), px(26))
        ringAt.topMargin = px(12)
        card.addView(ring, ringAt)

        val cardAt = FrameLayout.LayoutParams(wrap, wrap, Gravity.CENTER)
        cardAt.setMargins(px(16), px(16), px(16), px(16))
        root.addView(card, cardAt)

        d.setContentView(root)
        d.setCanceledOnTouchOutside(false)
        // There is nothing to go back to: Back leaves the app.
        d.setOnCancelListener { a.finish() }
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        try {
            d.show()
        } catch (_: Exception) {
            return
        }
        d.window?.setLayout(fill, fill)
        dialog = d
        words = body
    }
}
