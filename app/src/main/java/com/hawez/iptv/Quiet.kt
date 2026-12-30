package com.hawez.iptv

import android.app.Activity
import android.os.Handler
import android.os.Looper
import androidx.media3.common.util.UnstableApi
import java.lang.ref.WeakReference

// When a channel is not to be heard, or not to play at all:
//   as the app opens: the channel loads behind the opening screen (Splash.kt) without sound; the sound comes up softly
//   once that screen has gone and the channel's first picture is there (a radio: once it is ready), and in any case
//   eight seconds after the opening;
//   while the window of a new version is up (UpdateNotice.kt): the channel is stopped, so the whole line is left to the
//   download, and it plays again when the window is closed.
@OptIn(UnstableApi::class)
object Quiet {
    private const val LONGEST = 8000L
    private val main = Handler(Looper.getMainLooper())
    private var screen: WeakReference<PlayerScreen>? = null

    // ---- the opening
    private var covered = false
    private var seen = false
    private var mute = false
    private var after: (() -> Unit)? = null
    private val late = Runnable { covered = false; lift() }

    // The opening screen is up.
    fun cover(a: Activity) {
        screen = WeakReference(a as? PlayerScreen ?: return)
        covered = true
        seen = false
        mute = true
        after = null
        a.exo()?.volume = 0f
        main.removeCallbacks(late)
        main.postDelayed(late, LONGEST)
    }

    // It has gone.
    fun uncover() {
        covered = false
        if (seen || after != null) lift()
    }

    // The first picture of the channel, or a radio that is ready.
    fun seen() {
        seen = true
        if (!covered) lift()
    }

    // A player just made: without sound while the app opens.
    fun put(a: PlayerScreen) {
        if (mute && screen?.get() === a) a.exo()?.volume = 0f
    }

    // YouTube has a player of its own, whose sound is not held here: it starts once the opening screen has gone.
    fun wait(go: () -> Unit): Boolean {
        if (!covered) return false
        after = go
        return true
    }

    private fun lift() {
        main.removeCallbacks(late)
        val go = after
        after = null
        if (mute) {
            mute = false
            screen?.get()?.exo()?.let { p ->
                // Up in ten small steps; a channel closed meanwhile, or made silent by a hand, is left alone.
                for (i in 1..10) main.postDelayed({
                    if (!mute && screen?.get()?.exo() === p && p.volume in (i - 1.5f) / 10..(i - 0.5f) / 10) p.volume = i / 10f
                }, 40L * i)
            }
        }
        go?.invoke()
    }

    // ---- a new version
    var held = false
        private set

    fun hold(a: Activity) {
        held = true
        (a as? PlayerScreen)?.let { it.exo()?.stop(); YouTube.stop() }
    }

    fun free(a: Activity) {
        if (!held) return
        held = false
        if (!a.isFinishing && !a.isDestroyed) (a as? PlayerScreen)?.again()
    }
}
