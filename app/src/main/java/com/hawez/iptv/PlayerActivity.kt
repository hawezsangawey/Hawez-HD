package com.hawez.iptv

import android.os.Bundle
import android.util.Base64
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.drm.DefaultDrmSessionManager
import androidx.media3.exoplayer.drm.DrmSessionManager
import androidx.media3.exoplayer.drm.FrameworkMediaDrm
import androidx.media3.exoplayer.drm.LocalMediaDrmCallback
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

@OptIn(UnstableApi::class)
class PlayerActivity : AppCompatActivity() {
    private var player: ExoPlayer? = null
    private lateinit var view: PlayerView
    private lateinit var title: TextView
    private val hideTitle = Runnable { title.visibility = View.GONE }

    // ClearKey JSON of the channel being played (null = no DRM)
    private var clearJson: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_player)
        view = findViewById(R.id.player)
        title = findViewById(R.id.title)
        if (Store.list.isEmpty()) finish()
    }

    override fun onStart() {
        super.onStart()
        if (Store.list.isEmpty()) return
        val ds = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("Mozilla/5.0")
        val factory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(ds)
            .setDrmSessionManagerProvider { item ->
                val json = clearJson
                if (json != null && item.localConfiguration?.drmConfiguration != null) {
                    DefaultDrmSessionManager.Builder()
                        .setUuidAndExoMediaDrmProvider(C.CLEARKEY_UUID, FrameworkMediaDrm.DEFAULT_PROVIDER)
                        .build(LocalMediaDrmCallback(json.toByteArray()))
                } else DrmSessionManager.DRM_UNSUPPORTED
            }
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(factory)
            .build()
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Toast.makeText(
                    this@PlayerActivity,
                    error.errorCodeName + " " + (error.cause?.message ?: error.message ?: ""),
                    Toast.LENGTH_LONG
                ).show()
            }
        })
        view.player = p
        player = p
        playCurrent()
    }

    override fun onStop() {
        super.onStop()
        view.player = null
        player?.release()
        player = null
    }

    private fun b64(hex: String): String {
        val b = ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        return Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    // "url|kid:key" or "url|kid:key,kid2:key2"
    private fun buildItem(raw: String): MediaItem {
        var url = raw.trim()
        var json: String? = null
        val cut = url.lastIndexOf('|')
        if (cut > 0) {
            val tail = url.substring(cut + 1).trim()
            val pairs = tail.split(",").map { it.trim() }
            val ok = pairs.isNotEmpty() && pairs.all { Regex("^[0-9a-fA-F]{32}:[0-9a-fA-F]{32}$").matches(it) }
            if (ok) {
                url = url.substring(0, cut).trim()
                val keys = pairs.joinToString(",") {
                    val (kid, k) = it.split(":")
                    "{\"kty\":\"oct\",\"k\":\"" + b64(k) + "\",\"kid\":\"" + b64(kid) + "\"}"
                }
                json = "{\"keys\":[$keys],\"type\":\"temporary\"}"
            }
        }
        clearJson = json
        val b = MediaItem.Builder().setUri(url)
        if (url.substringBefore('?').endsWith(".mpd", true)) b.setMimeType(MimeTypes.APPLICATION_MPD)
        if (json != null) {
            b.setDrmConfiguration(MediaItem.DrmConfiguration.Builder(C.CLEARKEY_UUID).build())
        }
        return b.build()
    }

    private fun playCurrent() {
        val ch = Store.list[Store.index]
        player?.apply {
            setMediaItem(buildItem(ch.url))
            prepare()
            playWhenReady = true
        }
        title.text = ch.name + if (clearJson != null) "  [DRM]" else "  [NO-DRM]"
        title.visibility = View.VISIBLE
        title.removeCallbacks(hideTitle)
        title.postDelayed(hideTitle, 3000)
    }

    private fun step(d: Int) {
        val n = Store.list.size
        if (n == 0) return
        Store.index = (Store.index + d + n) % n
        playCurrent()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> { step(-1); true }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> { step(1); true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                title.visibility = View.VISIBLE
                title.removeCallbacks(hideTitle)
                title.postDelayed(hideTitle, 3000)
                true
            }
            else -> super.onKeyDown(keyCode, event)
        }
    }
}
