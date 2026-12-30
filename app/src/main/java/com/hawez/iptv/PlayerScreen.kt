package com.hawez.iptv

import android.content.SharedPreferences
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.load
import kotlin.math.roundToInt

// What the channels' servers are told the player is, unless a channel names something else (M3u.kt).
private const val AGENT = "Mozilla/5.0"

// The video side of the screen: the player, the channel info bar,
// the radio card and the watermark. MainActivity adds the channel list.
@OptIn(UnstableApi::class)
abstract class PlayerScreen : AppCompatActivity() {
    private lateinit var playerView: PlayerView
    private lateinit var infoBar: View
    // The channel card in the info bar, as chosen in Settings (InfoCard.kt, InfoLine.kt).
    private lateinit var info: InfoView
    // The look and the kind of card it was built in, and the channel it last showed.
    private var built = ""
    private var shown: Pair<Channel, Int>? = null
    private lateinit var radioBox: View
    private lateinit var radioLogo: ImageView
    private lateinit var radioName: TextView
    private lateinit var radioBg: ImageView
    private lateinit var videoBox: ViewGroup
    private lateinit var markView: ImageView
    private lateinit var down: DownNotice
    // Stands in the way while a VPN, a proxy or a capture app is found on the device (Guard.kt).
    private val guard by lazy { GuardNotice(this) { down.hide(); player?.stop(); YouTube.stop() } }
    private var marked: Channel? = null
    private var turn = LinkTurn(emptyList())
    private var readyAt = 0L
    // The size of the picture on air, once the player has told it.
    private var picture: VideoSize? = null
    protected var player: ExoPlayer? = null
    // Makes the player's connections to the channels' servers.
    private var http: DefaultHttpDataSource.Factory? = null
    protected var playing: Channel? = null
    fun onAir() = playing
    fun exo() = player
    // The bitrate on air, as its pieces tell (bits a second; 0 = not known yet).
    private var bitrate = 0L
    private val hideInfo = Runnable {
        infoBar.animate().alpha(0f).setDuration(300).withEndAction { infoBar.visibility = View.GONE }.start()
    }

    // The last speed reading taken from a stream that downloads in pieces (m3u8, mpd).
    private var heldQ = 0

    // The S and Q bars follow the network, read every two seconds while the screen is on.
    private val readMeters = object : Runnable {
        override fun run() {
            // Looked for again here, since it can come while a channel plays.
            guard.stops()
            val s = Meters.signal(this@PlayerScreen)
            var q = Meters.quality(this@PlayerScreen, s)
            // A plain stream (radio) cannot tell the line's speed: the last reading stays unless higher.
            if (s > 0 && player?.currentManifest == null) q = maxOf(q, heldQ) else heldQ = q
            info.meters(s, q)
            tellInfo()
            onMeters(s, q)
            infoBar.postDelayed(this, 2000)
        }
    }

    // The list side shows the same two numbers in its own bars.
    protected open fun onMeters(s: Int, q: Int) {}

    // Called when the player is ready and no channel is playing yet.
    protected abstract fun onPlayerReady()

    // Once, right after setContentView.
    protected fun bindPlayerViews() {
        playerView = findViewById(R.id.player)
        infoBar = findViewById(R.id.infoBar)
        info = infoFor(this, infoBar as LinearLayout)
        radioBox = findViewById(R.id.radioBox)
        radioLogo = findViewById(R.id.radioLogo)
        radioName = findViewById(R.id.radioName)

        val d = resources.displayMetrics.density

        // A full-screen picture for radio, over the station's logo and name.
        radioBg = ImageView(this)
        radioBg.scaleType = ImageView.ScaleType.CENTER_CROP
        radioBg.visibility = View.GONE
        videoBox = findViewById(R.id.videoBox)
        videoBox.addView(
            radioBg, videoBox.indexOfChild(radioBox) + 1,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        // The owner's own logo over the picture (admin panel).
        markView = ImageView(this)
        markView.adjustViewBounds = true
        markView.visibility = View.GONE
        videoBox.addView(markView, videoBox.indexOfChild(radioBg) + 1, FrameLayout.LayoutParams(0, 0))
        // The corner of the picture moves when the screen changes shape.
        videoBox.addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
            if (r - l != oldR - oldL || b - t != oldB - oldT) videoBox.post { placeMark() }
        }

        // The notice for a channel whose link is down: under the Hawez mark and the info bar.
        down = DownNotice(this) { playLink() }
        videoBox.addView(
            down.view, videoBox.indexOfChild(markView) + 1,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        // The Hawez mark over the picture, seen when a channel starts.
        showWatermark(findViewById(R.id.watermark), resources.getIdentifier("my_logo", "drawable", packageName), d)
    }

    override fun onStart() {
        super.onStart()
        val ds = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent(AGENT)
        http = ds
        // rtmp:// too (DefaultDataSource); rtsp:// by its module.
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(DefaultDataSource.Factory(this, ds)).setDrmSessionManagerProvider(DrmPicker(ds)))
            .setLoadControl(Buffers.load(this))
            .setLivePlaybackSpeedControl(Buffers.live())
            .setRenderersFactory(SoftDecode.factory(this))
            .build()
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // Backup links in turn; when none is left, the notice, and the links tried again in a while.
                // Stopped too long in a live channel (Shift.kt): back to live.
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) { player?.seekToDefaultPosition(); player?.prepare(); return }
                // A link whose kind could not be told: looked at, then played again (Kinds.kt).
                if (Kinds.retry(error, turn.current, playing) { if (it == turn.current) playLink() }) return
                val played = if (readyAt == 0L) 0L else SystemClock.elapsedRealtime() - readyAt
                // A web page's stream whose time is up: the page is read again.
                if (played > 10_000 && Embed.of(turn.current)) { playLink(); return }
                if (turn.next(played)) playLink() else { down.show(); Downs.fail(this@PlayerScreen, playing); Problems.report(this@PlayerScreen, playing, error.errorCodeName) }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state != Player.STATE_READY) return
                if (readyAt == 0L) { readyAt = SystemClock.elapsedRealtime(); flashMark(findViewById(R.id.watermark)) }
                down.hide()
                if (player?.videoFormat == null) Quiet.seen()
                Downs.ok(this@PlayerScreen, playing)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                picture = videoSize
                showResolution()
                placeMark()
            }

            override fun onRenderedFirstFrame() {
                Quiet.seen()
                picture = player?.videoSize
                showResolution()
            }
        })
        // Each piece that arrives tells the bitrate: its size over the time it plays.
        p.addAnalyticsListener(object : AnalyticsListener {
            override fun onLoadCompleted(t: AnalyticsListener.EventTime, load: LoadEventInfo, media: MediaLoadData) {
                val ms = media.mediaEndTimeMs - media.mediaStartTimeMs
                if (media.dataType != C.DATA_TYPE_MEDIA || media.mediaStartTimeMs == C.TIME_UNSET || ms <= 0) return
                if (media.trackType == C.TRACK_TYPE_AUDIO && player?.videoFormat != null) return
                val b = load.bytesLoaded * 8000 / ms
                bitrate = if (bitrate == 0L) b else (bitrate + b) / 2
            }
        })
        playerView.player = p
        player = p
        Quiet.put(this)
        applySettings()
        guard.start()
        Notices.start(this)
        val c = playing
        if (c != null) startStream(c) else onPlayerReady()
        infoBar.removeCallbacks(readMeters)
        readMeters.run()
    }

    override fun onStop() {
        super.onStop()
        infoBar.removeCallbacks(readMeters)
        guard.close()
        Notices.stop()
        Watch.stop()
        YouTube.stop()
        down.pause()
        playerView.player = null
        player?.release()
        player = null
    }

    protected fun startStream(c: Channel) {
        turn = LinkTurn(listOf(c.url) + c.alts)
        bitrate = 0L
        // A new channel's subtitles are off, unless Settings say otherwise; the sound menu turns them on.
        val subs = prefs().getBoolean("subs_auto", false)
        player?.let { it.trackSelectionParameters = it.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subs).build() }
        Watch.play(this, c)
        HomeRow.watched(this, c)
        // The channel's server is told what its owner asked for, or the usual (for a web page: Embed.kt).
        Embed.tell(http, c, AGENT)
        down.tune(c)
        playLink()
    }

    private fun playLink() {
        // No link while a new version is put on (Quiet.kt), or the traffic of this device can be watched (the notice says why).
        if (Quiet.held || guard.stops()) return
        readyAt = 0L
        picture = null
        showResolution()
        val link = turn.current
        val c = playing
        YouTube.stop()
        // On YouTube: in YouTube's own player (YouTube.kt).
        if (YouTube.of(link)) {
            player?.stop()
            player?.clearMediaItems()
            down.hide()
            if (Quiet.wait { if (player != null && turn.current == link) playLink() }) return
            YouTube.play(this, videoBox, infoBar, link) { bad ->
                if (bad == null) { Downs.ok(this, c); flashMark(findViewById(R.id.watermark)) }
                else if (turn.next(0)) playLink() else { YouTube.stop(); down.show(bad); Downs.fail(this, c); Problems.report(this, c, "YOUTUBE") }
            }
            return
        }
        // A web page with a player in it (Embed.kt): its stream is found first.
        if (Embed.of(link)) Embed.find(link, c) { if (turn.current == link && playing === c) give(it ?: link, c) } else give(link, c)
    }

    // The channel once more, after the window of a new version was closed.
    fun again() { if (player != null && playing != null) playLink() }

    private fun give(link: String, c: Channel?) {
        if (Quiet.held) return
        // Premium channel, Free code: window P2 (Trial.kt).
        if (Premium.locked(link)) { player?.stop(); Premium.ask(this, c); return }
        // The channel's own light, contrast and colour (Picture.kt).
        Picture.put(playerView, player, c)
        player?.apply {
            if (SoftDecode.set(c)) stop()
            setMediaItem(mediaItem(link, c))
            prepare()
            playWhenReady = true
        }
    }

    protected fun updateRadioBox(c: Channel) {
        showMark(c)
        if (isRadio(c)) {
            RadioViz.on(this, videoBox, c, videoBox.indexOfChild(down.view))
            radioBox.visibility = View.VISIBLE
            radioName.text = c.name
            if (c.logo.isEmpty()) radioLogo.setImageDrawable(null) else radioLogo.load(c.logo)
            val bg = M3u.radioBg
            if (bg.isEmpty()) {
                radioBg.visibility = View.GONE
            } else {
                radioBg.visibility = View.VISIBLE
                radioBg.load(bg)
            }
        } else {
            RadioViz.off()
            radioBox.visibility = View.GONE
            radioBg.visibility = View.GONE
        }
    }

    // Draws the channel's own logo in its corner, or removes it when the channel has none.
    private fun showMark(c: Channel) {
        marked = c
        if (c.mark.isEmpty()) {
            markView.visibility = View.GONE
            markView.setImageDrawable(null)
            return
        }
        placeMark()
        markView.visibility = View.VISIBLE
        markView.load(c.mark)
    }

    // Puts the logo in its place on the picture, sized by the picture's width.
    private fun placeMark() {
        val c = marked ?: return
        if (c.mark.isEmpty()) return
        val dp = resources.displayMetrics.density
        val size = player?.videoSize
        // Radio has no picture of its own: its logo goes by the whole screen.
        val gap = if (size == null || isRadio(c)) Pair(0, 0) else
            pictureGap(videoBox.width, videoBox.height, size.width * size.pixelWidthHeightRatio, size.height.toFloat())
        val across = videoBox.width - 2 * gap.first
        val width = if (across > 0) {
            (across * when (c.markSize) { "s" -> 0.07f; "l" -> 0.14f; else -> 0.10f }).toInt()
        } else {
            // Not laid out yet: a first guess, corrected as soon as the size is known.
            (when (c.markSize) { "s" -> 56; "l" -> 132; else -> 88 } * dp).toInt()
        }
        // In its corner, or where the panel placed it by hand (MarkPlace.kt).
        markView.layoutParams = markPlace(c.markPos, width, gap, videoBox.width, videoBox.height, dp)
        markView.maxHeight = width
    }

    // The size of the picture on air, as chosen in Settings: "1080p", or "FHD 1080p".
    private fun sizeText(): String {
        val v = picture ?: return ""
        val p = resolutionLabel(v.width, v.height, "p")
        val style = prefs().getString("res_style", "p") ?: "p"
        return if (style == "p" || p.isEmpty()) p else resolutionLabel(v.width, v.height, style) + " " + p
    }

    // Tells the card what the player knows of the picture, the sound and the bitrate.
    private fun tellInfo() {
        val p = player
        val v = p?.videoFormat
        val au = p?.audioFormat
        val frames = if (v != null && v.frameRate > 0) "${v.frameRate.roundToInt()} fps" else ""
        val hdr = v?.colorInfo?.colorTransfer.let { it == C.COLOR_TRANSFER_ST2084 || it == C.COLOR_TRANSFER_HLG }
        info.facts(sizeText(), codecName(v?.sampleMimeType), frames, audioName(au?.sampleMimeType, au?.channelCount ?: 0), hdr, p?.isCurrentMediaItemLive == true)
        // A stream that comes in one piece says nothing while it arrives: then what it says of itself.
        info.rate(if (bitrate > 0) bitrate else maxOf(v?.bitrate ?: 0, 0).toLong())
    }

    // Writes the size of the picture on air in the card, as chosen in Settings.
    protected fun showResolution() = tellInfo()

    // Shows the channel card for a few seconds. "index" is the channel's place in the list.
    protected fun showInfo(c: Channel, index: Int) {
        shown = Pair(c, index)
        info.channel(c, index)
        Hotkeys.relabel(infoBar)
        tellInfo()
        infoBar.removeCallbacks(hideInfo)
        infoBar.animate().cancel()
        infoBar.visibility = View.VISIBLE
        infoBar.alpha = 0f
        infoBar.animate().alpha(Osd.alpha(this)).setDuration(250).start()
        infoBar.postDelayed(hideInfo, SettingsScreen.infoMs(this))
    }

    // The picture size and sound language chosen in Settings, and the card again.
    protected fun applySettings() {
        val pr = prefs()
        Subs.put(playerView)
        playerView.resizeMode = when (pr.getString("zoom", "fit")) {
            "fill" -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            "zoom" -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
        val lang = pr.getString("lang", "") ?: ""
        player?.let { it.trackSelectionParameters = it.trackSelectionParameters.buildUpon().setPreferredAudioLanguages(*AudioOrder.of(lang)).build() }
        // A new look or kind of card: the list and card are drawn again (Looks.kt).
        val now = (pr.getString("look", "") ?: "") + "/" + (pr.getString("bar", "") ?: "") + "/" + Style2.of(this)
        if (now != built) {
            if (built.isNotEmpty()) {
                info = infoFor(this, infoBar as LinearLayout)
                shown?.let { info.channel(it.first, it.second) }
            }
            built = now
            Looks.paintList(this)
        }
        tellInfo()
    }

    protected fun hideInfoNow() {
        infoBar.removeCallbacks(hideInfo)
        infoBar.animate().cancel()
        infoBar.visibility = View.GONE
    }

    // The picture has stood still for want of the stream: the channel's next link, when it has one (CarLook.kt).
    fun stalled() { if (!playing?.alts.isNullOrEmpty() && turn.next(0)) playLink() }

    // Fit, fill, zoom in turn (Hotkeys.kt).
    fun nextZoom() {
        val l = listOf("fit" to "Fit", "fill" to "Fill", "zoom" to "Zoom")
        val (k, n) = l[(l.indexOfFirst { it.first == prefs().getString("zoom", "fit") } + 1) % l.size]
        prefs().edit().putString("zoom", k).apply()
        applySettings()
        toast("قەبارەی وێنە: $n")
    }

    // Stops the picture while the service is under repair or the code is out (Live.kt), or lets it go.
    fun hold(on: Boolean) { player?.playWhenReady = !on; YouTube.hold(on) }

    protected fun prefs(): SharedPreferences = getSharedPreferences("kurdtv", MODE_PRIVATE)

    protected fun toast(s: String) = Toast.makeText(this, Lang.tr(this, s), Toast.LENGTH_SHORT).show()
}
