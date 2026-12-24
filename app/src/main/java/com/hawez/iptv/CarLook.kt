package com.hawez.iptv

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.net.TrafficStats
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

// A car's screen (DeviceForm.kt), sample 1: the usual channel list over the whole picture, and at the right the dhikr card
// over the speedometer (sample B). On a screen wider than 16:9 they stand beside the picture always; on 16:9 only a
// small speed stays while watching, and a touch or a change of channel brings the list and both for five seconds. The keys of
// the steering wheel (next and previous) change the channel, its voice key opens the search by voice (MainActivity). After
// sunset the screen is dimmed. Under the speedometer: the seconds kept ahead and the internet used today; a
// channel that stands still for want of the stream goes on by its next link. The speed is the GPS's, asked for once.
class CarLook(private val a: MainActivity) {
    private val prefs = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private val on by lazy { DeviceForm.of(a) == "car" }
    private val h = Handler(Looper.getMainLooper())
    private val d = a.resources.displayMetrics.density
    private fun px(v: Float) = (v * d + 0.5f).toInt()
    private var side: LinearLayout? = null
    private lateinit var gauge: Gauge
    private lateinit var zikr: ZikrCard
    private lateinit var facts: android.widget.TextView
    private lateinit var pill: android.widget.TextView
    private var session: MediaSession? = null
    private var gps = false
    private var speed = -1
    private var speedAt = 0L
    private var place: Location? = null
    private var stuck = 0L
    private var rx = -1L
    private var used = 0L
    private var ticks = 0
    private val light by lazy { prefs.getBoolean("car_light", false) || (a.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice }

    private fun likes(k: String) = prefs.getBoolean(k, true)
    // Nothing but the picture.
    private fun watching() = a.fullscreen && !a.listed

    // Five seconds with no touch: the list goes and the picture is whole again.
    private val rest = Runnable {
        due = false
        if (!on || a.editMode || a.isFinishing || Setup.open) return@Runnable
        // A window over the screen is being used.
        if (!a.hasWindowFocus() || a.currentFocus is android.widget.EditText) { again(); return@Runnable }
        if (!watching() && a.onAir() != null) a.setFullscreen(true)
    }
    private var due = false
    private fun again() { due = true; h.removeCallbacks(rest); h.postDelayed(rest, 5000) }

    fun touch() { if (on) again() }

    // The next or the previous channel, with the list for five seconds.
    private fun zap(by: Int) {
        a.step(by)
        a.setFullscreen(false)
        again()
    }

    fun key(e: KeyEvent): Boolean {
        if (!on) return false
        val by = when (e.keyCode) { KeyEvent.KEYCODE_MEDIA_NEXT -> 1; KeyEvent.KEYCODE_MEDIA_PREVIOUS -> -1; else -> return false }
        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0) zap(by)
        return true
    }

    fun start() {
        if (!on) return
        CarSound.stop()
        if (side == null) build()
        // The keys of the steering wheel come here on most cars, as those of a headset.
        session = try {
            MediaSession(a, "HawezCar").also { s ->
                s.setCallback(object : MediaSession.Callback() {
                    override fun onSkipToNext() = zap(1)
                    override fun onSkipToPrevious() = zap(-1)
                    override fun onPlay() { a.exo()?.playWhenReady = true }
                    override fun onPause() { a.exo()?.playWhenReady = false }
                }, h)
                @Suppress("DEPRECATION")
                s.setFlags(MediaSession.FLAG_HANDLES_MEDIA_BUTTONS or MediaSession.FLAG_HANDLES_TRANSPORT_CONTROLS)
                s.setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE).setState(PlaybackState.STATE_PLAYING, 0L, 1f).build())
                s.isActive = true
            }
        } catch (_: Exception) { null }
        if (likes("car_speed") && !allowed() && Build.VERSION.SDK_INT >= 23 && !prefs.getBoolean("car_gps_asked", false) && Setup.done(a)) {
            prefs.edit().putBoolean("car_gps_asked", true).apply()
            a.requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 78)
        }
        h.removeCallbacks(tick)
        h.post(tick)
        place()
    }

    fun stop() {
        if (!on) return
        // Left for the car's launcher: the sound goes on there (CarSound.kt).
        a.onAir()?.let { if (a.exo()?.playWhenReady == true && !a.isChangingConfigurations) CarSound.carry(a, it, a.shown) }
        h.removeCallbacks(tick)
        h.removeCallbacks(rest)
        due = false
        if (gps) try { (a.getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(ear) } catch (_: Exception) {}
        gps = false
        session?.let { try { it.isActive = false; it.release() } catch (_: Exception) {} }
        session = null
        keepUsed()
    }

    private fun allowed() = Build.VERSION.SDK_INT < 23 || a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    // Every one of its methods is written: older Androids call them all.
    private val ear = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            place = l
            speedAt = SystemClock.elapsedRealtime()
            speed = if (l.hasSpeed()) (l.speed * 3.6f + 0.5f).toInt() else 0
            // Standing still, the GPS still says one or two.
            if (speed < 3) speed = 0
            tell()
        }
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(p: String?, s: Int, b: Bundle?) {}
        override fun onProviderEnabled(p: String) {}
        override fun onProviderDisabled(p: String) {}
    }

    private fun listen() {
        if (gps || !likes("car_speed") || !allowed()) return
        try {
            val m = a.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            if (LocationManager.GPS_PROVIDER !in m.allProviders) return
            m.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, ear, Looper.getMainLooper())
            gps = true
        } catch (_: SecurityException) {} catch (_: Exception) {}
    }

    private fun build() {
        val root = a.findViewById<FrameLayout>(android.R.id.content)
        val s = LinearLayout(a)
        s.orientation = LinearLayout.VERTICAL
        s.gravity = Gravity.CENTER_HORIZONTAL
        zikr = ZikrCard(a, light)
        gauge = Gauge(a, light)
        facts = android.widget.TextView(a)
        facts.setTextColor(0xD9FFFFFF.toInt())
        facts.textSize = 12f
        facts.gravity = Gravity.CENTER
        facts.textDirection = View.TEXT_DIRECTION_LTR
        facts.setPadding(px(8f), px(4f), px(8f), px(4f))
        facts.background = android.graphics.drawable.GradientDrawable().also { it.setColor(0x99060E26.toInt()); it.cornerRadius = 9 * d }
        s.addView(zikr, LinearLayout.LayoutParams(px(150f), -2))
        s.addView(gauge, LinearLayout.LayoutParams(px(138f), px(138f)).also { it.topMargin = px(12f) })
        s.addView(facts, LinearLayout.LayoutParams(-2, -2).also { it.topMargin = px(6f) })
        // Just over the screen itself: the setup, the opening screen and every notice stay over these.
        root.addView(s, minOf(1, root.childCount), FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.RIGHT).also { it.setMargins(0, 0, px(16f), px(14f)) })
        side = s
        pill = android.widget.TextView(a)
        pill.setTextColor(Color.WHITE)
        pill.textSize = 18f
        pill.typeface = android.graphics.Typeface.DEFAULT_BOLD
        pill.setPadding(px(13f), px(5f), px(13f), px(5f))
        pill.textDirection = View.TEXT_DIRECTION_LTR
        pill.background = android.graphics.drawable.GradientDrawable().also { it.setColor(0xB3060E26.toInt()); it.cornerRadius = 18 * d; it.setStroke(px(1f), 0x40FFFFFF) }
        // Under the Hawez mark of the corner.
        root.addView(pill, minOf(1, root.childCount), FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.RIGHT).also { it.setMargins(0, px(78f), px(18f), 0) })
        for (v in listOf<View>(s, pill)) { v.isClickable = false; v.isFocusable = false }
        // In the list, over the S and Q bars: what the keys of the wheel do.
        (a.tvInfo.parent as? LinearLayout)?.let { l ->
            val t = android.widget.TextView(a)
            t.text = "⏮ ⏭ دوگمەی سووکان = گۆڕینی کەناڵ"
            t.setTextColor(0xE6FFFFFF.toInt())
            t.textSize = 13f
            t.gravity = Gravity.CENTER
            t.setPadding(0, px(5f), 0, px(5f))
            t.background = android.graphics.drawable.GradientDrawable().also { it.setColor(0x1FFFFFFF); it.cornerRadius = 12 * d; it.setStroke(px(1f), 0x40FFFFFF) }
            Fonts.fit(t)
            l.addView(t, l.indexOfChild(a.tvInfo), LinearLayout.LayoutParams(-1, -2).also { it.topMargin = px(6f) })
        }
        val day = today()
        used = if (prefs.getInt("car_day", 0) == day) prefs.getLong("car_used", 0L) else 0L
    }

    // What is on the screen now: called when the list comes or goes, and every second.
    fun place() {
        val s = side ?: return
        val dm = a.resources.displayMetrics
        val beside = dm.widthPixels.toFloat() / dm.heightPixels > 1.95f
        val seen = !Setup.open && a.onAir() != null
        val all = seen && (beside || !watching())
        s.visibility = if (all) View.VISIBLE else View.GONE
        zikr.visibility = if (likes("car_zikr")) View.VISIBLE else View.GONE
        gauge.visibility = if (likes("car_speed")) View.VISIBLE else View.GONE
        pill.visibility = if (seen && !all && likes("car_speed") && speed >= 0) View.VISIBLE else View.GONE
        if (!watching() && !due) again()
    }

    private fun tell() {
        if (side == null) return
        gauge.set(speed)
        pill.text = "$speed km/h"
    }

    private val tick = object : Runnable {
        override fun run() {
            if (a.isFinishing || a.isDestroyed) return
            h.postDelayed(this, 1000)
            ticks++
            listen()
            // In a tunnel the GPS is silent: no old speed is shown as the one now.
            if (speed >= 0 && SystemClock.elapsedRealtime() - speedAt > 5000) { speed = -1; tell() }
            zikr.tick()
            line()
            if (ticks % 60 == 1) { night(); keepUsed() }
            place()
        }
    }

    // The seconds kept ahead, the internet used today; yellow when little is left, and the next link when it stands still.
    private fun line() {
        val now = TrafficStats.getUidRxBytes(Process.myUid())
        if (rx in 0..now) used += now - rx
        rx = now
        val p = a.exo()
        val s = (p?.totalBufferedDuration ?: 0L) / 1000
        val mb = used / 1_048_576.0
        facts.text = "Buffer ${s}s  ·  " + if (mb >= 1024) String.format(Locale.US, "%.1f GB", mb / 1024) else "${mb.toInt()} MB"
        val low = p != null && p.playWhenReady && s < 3
        facts.setTextColor(if (low) RxWin.YELLOW else 0xD9FFFFFF.toInt())
        if (p == null || !p.playWhenReady || p.playbackState != androidx.media3.common.Player.STATE_BUFFERING) { stuck = 0L; return }
        val t = SystemClock.elapsedRealtime()
        if (stuck == 0L) stuck = t else if (t - stuck > 12_000) { stuck = t + 18_000; a.stalled() }
    }

    private fun today() = Calendar.getInstance().let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }

    private fun keepUsed() {
        if (side == null) return
        val day = today()
        if (prefs.getInt("car_day", 0) != day && prefs.contains("car_day")) used = 0L
        prefs.edit().putInt("car_day", day).putLong("car_used", used).apply()
    }

    // Dim from sunset to sunrise, where the car is (or the city chosen).
    private fun night() {
        val c = Calendar.getInstance()
        val lat = place?.latitude ?: prefs.getFloat("city_lat", 0f).let { if (it == 0f) 36.19 else it.toDouble() }
        val lon = place?.longitude ?: prefs.getFloat("city_lon", 0f).let { if (it == 0f) 44.01 else it.toDouble() }
        val tz = TimeZone.getDefault().getOffset(c.timeInMillis) / 3_600_000.0
        val t = Pray.times(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH), lat, lon, tz)
        val now = c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60.0
        val dark = likes("car_night") && (now < t[1] || now >= t[4])
        val l = a.window.attributes
        val want = if (dark) 0.35f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        if (l.screenBrightness != want) { l.screenBrightness = want; a.window.attributes = l }
    }
}
