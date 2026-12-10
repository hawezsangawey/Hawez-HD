package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.net.HttpURLConnection
import java.net.URL

// Settings → Features → preview: while the list is open, the channel the remote rests on plays small and
// without sound in the top corner of the picture, after a moment, so that it can be seen before it is chosen.
// It plays in a picture of standard size, to spare the line and the device. The channel on air, radio and
// locked categories are not previewed, nor anything while a VPN or a capture app is found (Guard.kt).
@OptIn(UnstableApi::class)
class Preview(private val a: Activity) {
    private val dp = a.resources.displayMetrics.density
    private val wait = Handler(Looper.getMainLooper())
    private val start = Runnable { play() }
    private var box: FrameLayout? = null
    private var screen: TextureView? = null
    private var label: TextView? = null
    private var player: ExoPlayer? = null
    private var want: Channel? = null

    private fun px(v: Float) = (v * dp).toInt()

    // The remote rests on "c"; "playing" is the channel on air.
    fun focus(c: Channel, playing: Channel?) {
        wait.removeCallbacks(start)
        if (!Features.on(a, Features.PREVIEW) || c.url == playing?.url || isRadio(c) || !Lock.lets(a, c.group)) {
            stop()
            return
        }
        if (want?.url == c.url && player != null) return
        want = c
        wait.postDelayed(start, 700)
    }

    fun stop() {
        wait.removeCallbacks(start)
        want = null
        player?.release()
        player = null
        box?.visibility = View.GONE
    }

    // The frame in the top corner of the picture: a thin line of the look's colour, the word preview and the name.
    private fun frame(): FrameLayout? {
        box?.let { return it }
        val video = a.findViewById<FrameLayout?>(R.id.videoBox) ?: return null
        val f = FrameLayout(a)
        val edge = GradientDrawable()
        edge.setColor(Color.BLACK)
        edge.cornerRadius = 12 * dp
        edge.setStroke(px(2f), Looks.now(a).accent)
        f.background = edge
        f.setPadding(px(2f), px(2f), px(2f), px(2f))
        f.clipToOutline = true
        val tv = TextureView(a)
        f.addView(tv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val tag = TextView(a)
        tag.text = "پێشبینین"
        tag.setTextColor(Color.WHITE)
        tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        tag.typeface = Typeface.DEFAULT_BOLD
        tag.background = GradientDrawable().also { it.setColor(Color.parseColor("#E11D48")); it.cornerRadius = 6 * dp }
        tag.setPadding(px(6f), px(1f), px(6f), px(1f))
        Fonts.fit(tag)
        f.addView(tag, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).also { it.setMargins(px(8f), px(8f), px(8f), 0) })
        val name = TextView(a)
        name.setTextColor(Color.WHITE)
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        name.typeface = Typeface.DEFAULT_BOLD
        name.setShadowLayer(6f, 0f, 1f, Color.BLACK)
        name.maxLines = 1
        f.addView(name, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).also { it.setMargins(px(10f), 0, px(10f), px(8f)) })
        f.visibility = View.GONE
        video.addView(f, FrameLayout.LayoutParams(0, 0, Gravity.TOP or Gravity.END))
        box = f
        screen = tv
        label = name
        return f
    }

    private fun play() {
        val c = want ?: return
        // Only while the list is open, and never while the traffic of the device can be watched.
        if (a.findViewById<View?>(R.id.panel)?.visibility != View.VISIBLE || Guard.found(a) != null) return
        val f = frame() ?: return
        val video = f.parent as View
        val w = (video.width * 0.36f).toInt().coerceAtLeast(px(220f))
        f.layoutParams = (f.layoutParams as FrameLayout.LayoutParams).also {
            it.width = w
            it.height = w * 9 / 16
            it.setMargins(0, px(24f), px(24f), 0)
        }
        player?.release()
        val ds = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent(c.agent.ifEmpty { "Mozilla/5.0" })
        if (c.referer.isNotEmpty()) ds.setDefaultRequestProperties(mapOf("Referer" to c.referer))
        val p = ExoPlayer.Builder(a)
            .setMediaSourceFactory(DefaultMediaSourceFactory(a).setDataSourceFactory(DefaultDataSource.Factory(a, ds)).setDrmSessionManagerProvider(DrmPicker(ds)))
            .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(3000, 8000, 800, 1500).build())
            .build()
        p.volume = 0f
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setMaxVideoSizeSd().build()
        p.setVideoTextureView(screen)
        p.addListener(object : Player.Listener {
            // A link whose kind could not be told is looked at and played again, if still wanted (Kinds.kt).
            override fun onPlayerError(error: PlaybackException) { if (!Kinds.retry(error, c.url, c) { if (want?.url == it) play() }) stop() }
        })
        p.setMediaItem(mediaItem(c.url, c))
        p.prepare()
        p.playWhenReady = true
        player = p
        label?.text = c.name
        f.visibility = View.VISIBLE
    }
}

// Settings → Features → fast change: when a channel starts, the app opens a line to the channels before and
// after it in the list, so that its server is already known and reached when the remote moves on.
object Zap {
    fun warm(ctx: Context, list: List<Channel>, c: Channel) {
        val n = list.size
        if (!Features.on(ctx, Features.FAST) || n < 2 || Guard.found(ctx) != null) return
        val i = list.indexOfFirst { it.url == c.url }
        if (i < 0) return
        val near = listOf(list[(i + 1) % n], list[(i - 1 + n) % n]).distinctBy { it.url }
            .filter { it.url != c.url && it.url.startsWith("http") && it.drm.isEmpty() }
        Thread {
            for (x in near) try {
                val u = URL(x.url).openConnection() as HttpURLConnection
                u.connectTimeout = 4000
                u.readTimeout = 4000
                u.setRequestProperty("User-Agent", x.agent.ifEmpty { "Mozilla/5.0" })
                if (x.referer.isNotEmpty()) u.setRequestProperty("Referer", x.referer)
                // A list of pieces (m3u8, mpd) is small and read whole; a stream is only begun.
                u.inputStream.use { s ->
                    val b = ByteArray(8192)
                    var left = 256 * 1024
                    while (left > 0) {
                        val r = s.read(b)
                        if (r < 0) break
                        left -= r
                    }
                }
            } catch (_: Exception) {}
        }.start()
    }
}
