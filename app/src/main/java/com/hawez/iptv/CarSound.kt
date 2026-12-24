package com.hawez.iptv

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

// The sound of the channel watched last goes on when the car's launcher (CarHome.kt) comes in front, also while the map's
// app is open: only the sound, no picture. It stops when Hawez HD is opened again (CarLook.kt), when the screen goes off, or
// five minutes after it was paused. The voice of the map's app lowers it, as it lowers any music.
@OptIn(UnstableApi::class)
object CarSound {
    private var player: ExoPlayer? = null
    private var list: List<Channel> = emptyList()
    private var app: Context? = null
    private val h = android.os.Handler(android.os.Looper.getMainLooper())
    private val rest = Runnable { stop() }
    // The launcher is in front now.
    var home = false
    // Told when what is said of it changes.
    var tell: () -> Unit = {}
    var now: Channel? = null
        private set
    val going get() = player?.playWhenReady == true

    fun likes(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getBoolean("car_sound", true)

    private fun may(c: Context, ch: Channel) = Lock.lets(c, ch) && !Premium.locked(ch.url) && !YouTube.of(ch.url) && !Embed.of(ch.url)

    // Hawez HD was left for the launcher while "ch" played; "from" is the list it was chosen in.
    fun carry(c: Context, ch: Channel, from: List<Channel>) {
        if (!home || !likes(c) || !may(c, ch) || Guard.found(c) != null) return
        list = from.filter { isRadio(it) == isRadio(ch) && may(c, it) }
        start(c.applicationContext, ch)
    }

    fun next() {
        val c = app ?: return
        if (list.size < 2) return
        start(c, list[(list.indexOfFirst { it.url == now?.url } + 1) % list.size])
    }

    fun toggle() {
        val p = player ?: return
        p.playWhenReady = !p.playWhenReady
        h.removeCallbacks(rest)
        if (!p.playWhenReady) h.postDelayed(rest, 5 * 60_000L) else p.seekToDefaultPosition()
        tell()
    }

    fun stop() {
        h.removeCallbacks(rest)
        player?.release()
        player = null
        now = null
        app?.let { try { it.unregisterReceiver(dark) } catch (_: Exception) {} }
        app = null
        tell()
    }

    // The car was turned off, or its screen.
    private val dark = object : BroadcastReceiver() { override fun onReceive(c: Context?, i: Intent?) = stop() }

    private fun start(c: Context, ch: Channel) {
        stop()
        app = c
        now = ch
        c.registerReceiver(dark, IntentFilter(Intent.ACTION_SCREEN_OFF))
        val ds = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent(ch.agent.ifEmpty { "Mozilla/5.0" })
        if (ch.referer.isNotEmpty()) ds.setDefaultRequestProperties(mapOf("Referer" to ch.referer))
        val p = ExoPlayer.Builder(c)
            .setMediaSourceFactory(DefaultMediaSourceFactory(c).setDataSourceFactory(DefaultDataSource.Factory(c, ds)).setDrmSessionManagerProvider(DrmPicker(ds)))
            .setLoadControl(Buffers.load(c))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build()
        val links = (listOf(ch.url) + ch.alts).iterator()
        fun give(link: String) { p.setMediaItem(mediaItem(link, ch)); p.prepare() }
        var link = links.next()
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (player !== p) return
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) { p.seekToDefaultPosition(); p.prepare(); return }
                if (Kinds.retry(error, link, ch) { if (player === p) give(it) }) return
                if (links.hasNext()) { link = links.next(); give(link) } else stop()
            }
        })
        player = p
        give(link)
        p.playWhenReady = true
        tell()
    }
}
