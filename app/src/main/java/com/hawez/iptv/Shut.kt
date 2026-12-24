package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import java.lang.ref.WeakReference

// A VPN or a capture app is used (Guard.kt), or the app is still frozen for one (Ice.kt): the app closes. On every screen of
// the app this is looked at each second. The channels stop at once and the notice over them says why (GuardNotice); five
// seconds later the app is gone. The films, the browser and the other screens close at once, with the reason in a line.
// The launcher stays, since the TV would only open it again; it plays nothing meanwhile.
object Shut {
    private const val READ_MS = 5000L
    private val main = Handler(Looper.getMainLooper())
    private var screen: WeakReference<Activity>? = null
    // When the notice came up on this screen (0: nothing is wrong).
    private var since = 0L

    private val tick = object : Runnable {
        override fun run() {
            val a = screen?.get() ?: return
            if (a.isFinishing || a.isDestroyed) return
            val why = Guard.found(a)
            if (why == null || !Guard.danger) since = 0L
            else if (a is PlayerScreen) {
                val now = android.os.SystemClock.elapsedRealtime()
                if (since == 0L) since = now
                if (now - since >= READ_MS) { close(a); return }
            } else if (a !is HomeActivity) {
                Toast.makeText(a.applicationContext, Lang.tr(a, "ئەپەکە داخرا، چونکە VPN یان ئەپی مەترسیدار بەکارهات"), Toast.LENGTH_LONG).show()
                a.finish()
                return
            }
            main.postDelayed(this, 1000)
        }
    }

    // A screen of the app came to the front, or went from it.
    fun watch(a: Activity) {
        screen = WeakReference(a)
        since = 0L
        main.removeCallbacks(tick)
        main.post(tick)
    }

    fun leave(a: Activity) {
        if (screen?.get() !== a) return
        main.removeCallbacks(tick)
        screen = null
    }

    private fun close(a: Activity) {
        since = 0L
        screen = null
        a.finishAffinity()
        // The whole of it, when it is not the TV's launcher as well.
        val home = try {
            a.packageManager.getComponentEnabledSetting(android.content.ComponentName(a as Context, HomeActivity::class.java)) == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } catch (_: Exception) { true }
        if (!home) main.postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 1500)
    }
}
