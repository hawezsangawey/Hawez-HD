package com.hawez.iptv

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.io.File

// What makes the app open and answer sooner.
object Quick {
    private val main = Handler(Looper.getMainLooper())

    // ---- opening: the list kept on the device is read beside the drawing of the screen, not before it.
    // Its text, until the server's list has come and was compared with it (Loading.kt).
    @Volatile
    private var kept: String? = null

    fun list(a: MainActivity) {
        kept = null
        val f = File(a.filesDir, "playlist.m3u")
        val other = a.getString(R.string.other_group)
        Thread {
            try {
                if (!f.exists()) return@Thread
                val t = f.readText()
                val l = M3u.parse(t, other)
                main.post {
                    // Not over a list that came meanwhile.
                    if (!a.isDestroyed && a.original.isEmpty()) { a.setData(l); if (l.isNotEmpty()) kept = t }
                }
            } catch (_: Exception) {}
        }.also { it.priority = Thread.MAX_PRIORITY }.start()
    }

    // Whether the server's list is the very one on the screen: then nothing is drawn again. Asked once.
    fun same(text: String): Boolean {
        val k = kept
        kept = null
        return k != null && k == text
    }

    // ---- changing channels: the first press opens its channel at once. While more come quickly after it, only the card of
    // each channel passed is shown, and the one stopped at is opened: the remote is not held up by streams nobody waits for.
    private var aim: Channel? = null
    private var last = 0L
    private var open: Runnable? = null

    // The channel the next press counts from: the one just passed, or the one on air.
    fun from(playing: Channel?): Channel? = aim ?: playing

    fun go(a: MainActivity, c: Channel) {
        val now = SystemClock.uptimeMillis()
        val fast = now - last < 450
        last = now
        drop()
        if (!fast) { a.playChannel(c); return }
        aim = c
        a.peek(c)
        val r = Runnable { drop(); if (!a.isDestroyed) a.playChannel(c) }
        open = r
        main.postDelayed(r, 280)
    }

    // Another channel was opened, or the list: what was waiting is let go.
    fun drop() {
        open?.let { main.removeCallbacks(it) }
        open = null
        aim = null
    }
}
