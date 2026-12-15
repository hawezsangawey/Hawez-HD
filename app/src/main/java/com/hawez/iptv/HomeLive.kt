package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

// The channel watched last plays live in the LIVE window of the launcher (Home.kt), in a picture of standard
// size, without sound unless «ڕێکخستن → شاشە» says so; the logo stays until the first picture comes, and comes back
// if the channel cannot be played. As in Preview.kt: no radio, no locked channel, no web-page channel, and
// nothing while the traffic of the device can be watched (Guard.kt).
@OptIn(UnstableApi::class)
class HomeLive(private val a: Activity) {
    private var player: ExoPlayer? = null
    private var screen: TextureView? = null
    private val wait = Handler(Looper.getMainLooper())

    companion object {
        private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        fun on(c: Context) = prefs(c).getBoolean("home_live", true)
        fun sound(c: Context) = prefs(c).getBoolean("home_live_sound", false)
        // Minutes before the launcher's screensaver; 0: never.
        fun saver(c: Context) = prefs(c).getInt("home_saver", 10)
    }

    // "box" is the LIVE window's picture, "logo" the channel's logo in it.
    fun show(box: FrameLayout, logo: View, c: Channel) {
        stop()
        if (!on(a) || isRadio(c) || !Lock.lets(a, c) || Embed.of(c.url) || Guard.found(a) != null) return
        // A moment first, so that moving through the home screen does not start it at once.
        wait.postDelayed({ play(box, logo, c) }, 900)
    }

    fun stop() {
        wait.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        screen?.let { (it.parent as? FrameLayout)?.removeView(it) }
        screen = null
    }

    private fun play(box: FrameLayout, logo: View, c: Channel) {
        if (!box.isAttachedToWindow) return
        val tv = TextureView(a)
        tv.alpha = 0f
        box.addView(tv, 0, FrameLayout.LayoutParams(-1, -1).also { it.setMargins(3, 3, 3, 3) })
        screen = tv
        val ds = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent(c.agent.ifEmpty { "Mozilla/5.0" })
        if (c.referer.isNotEmpty()) ds.setDefaultRequestProperties(mapOf("Referer" to c.referer))
        val p = ExoPlayer.Builder(a)
            .setMediaSourceFactory(DefaultMediaSourceFactory(a).setDataSourceFactory(DefaultDataSource.Factory(a, ds)).setDrmSessionManagerProvider(DrmPicker(ds)))
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(3000, 8000, 800, 1500).build())
            .build()
        p.volume = if (sound(a)) 1f else 0f
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setMaxVideoSizeSd().build()
        p.setVideoTextureView(tv)
        p.addListener(object : Player.Listener {
            override fun onRenderedFirstFrame() {
                tv.animate().alpha(1f).setDuration(300).start()
                logo.animate().alpha(0f).setDuration(300).start()
            }
            override fun onPlayerError(error: PlaybackException) {
                if (!Kinds.retry(error, c.url, c) { if (player === p) { p.setMediaItem(mediaItem(it, c)); p.prepare() } }) {
                    logo.alpha = 1f
                    stop()
                }
            }
        })
        p.setMediaItem(mediaItem(c.url, c))
        p.prepare()
        p.playWhenReady = true
        player = p
    }
}
