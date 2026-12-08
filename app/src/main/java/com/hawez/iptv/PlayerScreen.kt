package com.hawez.iptv

import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.load
import java.util.Locale

// The empty space left and right (first) and above and below (second) of a picture
// that is fitted, centred, into a box. Sizes in pixels; no space when a size is unknown.
fun pictureGap(boxW: Int, boxH: Int, picW: Float, picH: Float): Pair<Int, Int> {
    if (boxW <= 0 || boxH <= 0 || picW <= 0f || picH <= 0f) return Pair(0, 0)
    val scale = minOf(boxW / picW, boxH / picH)
    return Pair(((boxW - picW * scale) / 2).toInt(), ((boxH - picH * scale) / 2).toInt())
}

// Shows the Hawez mark (the H with the play sign, logo_h) where "Hawez HD" was written: small, in the top
// right corner of the screen and close to its edge. "own" is a picture named my_logo, when the app has one.
fun showWatermark(image: ImageView, own: Int, dp: Float) {
    image.setImageResource(if (own != 0) own else R.drawable.logo_h)
    (image.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
        it.topMargin = (7 * dp).toInt()
        it.rightMargin = (14 * dp).toInt()
        image.layoutParams = it
    }
    image.visibility = View.VISIBLE
}

// How far a channel's own logo stays from the top or the bottom of the screen, in pixels. "gap" is the empty
// space beside and above the picture. The Hawez mark stands in the top right corner of the screen (14dp from
// the side, 7dp from the top, 20dp high and about as wide): a logo that would touch it goes just below it.
fun markEdge(pos: String, gap: Pair<Int, Int>, dp: Float): Int {
    val edge = gap.second + (12 * dp).toInt()
    val touches = pos == "tr" && gap.first < 28 * dp && gap.second < 20 * dp
    return if (touches) maxOf(edge, (32 * dp).toInt()) else edge
}

// How the size of a picture is written in the info bar: "1080p" (style "p"), or a name such as FHD.
fun resolutionLabel(width: Int, height: Int, style: String): String {
    if (width <= 0 || height <= 0) return ""
    if (style == "p") return height.toString() + "p"
    return when {
        width >= 3800 || height >= 2000 -> "4K"
        width >= 2500 || height >= 1400 -> "2K"
        width >= 1900 || height >= 1000 -> "FHD"
        width >= 1200 || height >= 700 -> "HD"
        else -> "SD"
    }
}

// Which link of a channel to play: its own link first, then its backups in turn,
// and round to the first again after the last.
class LinkTurn(private val links: List<String>) {
    private var at = 0
    private var failed = 0

    val current: String get() = links[at]

    // The link in use has failed after playing for "playedMs" (0 when it never played).
    // Moves on to the next link, or returns false when every link has failed in a row.
    fun next(playedMs: Long): Boolean {
        // A link that played well for a while starts the count again.
        if (playedMs > 10_000) failed = 0
        failed++
        if (failed >= links.size) {
            failed = 0
            return false
        }
        at = (at + 1) % links.size
        return true
    }
}

// What the channels' servers are told the player is, unless a channel names something else (M3u.kt).
private const val AGENT = "Mozilla/5.0"

// The video side of the screen: the player, the channel info bar,
// the radio card and the watermark. MainActivity adds the channel list.
@OptIn(UnstableApi::class)
abstract class PlayerScreen : AppCompatActivity() {
    private lateinit var playerView: PlayerView
    private lateinit var infoBar: View
    private lateinit var infoNum: TextView
    private lateinit var infoLogo: ImageView
    private lateinit var infoName: TextView
    private lateinit var infoGroup: TextView
    private lateinit var infoBarS: ProgressBar
    private lateinit var infoBarQ: ProgressBar
    private lateinit var infoTvS: TextView
    private lateinit var infoTvQ: TextView
    private lateinit var infoBrand: TextView
    private lateinit var infoRes: TextView
    private lateinit var radioBox: View
    private lateinit var radioLogo: ImageView
    private lateinit var radioName: TextView
    private lateinit var radioBg: ImageView
    private lateinit var videoBox: ViewGroup
    private lateinit var markView: ImageView
    private lateinit var down: DownNotice
    // Stands in the way while a VPN, a proxy or a capture app is found on the device (Guard.kt).
    private val guard by lazy { GuardNotice(this) { down.hide(); player?.stop() } }
    private var marked: Channel? = null
    private var turn = LinkTurn(emptyList())
    private var readyAt = 0L
    // The size of the picture on air, once the player has told it.
    private var picture: VideoSize? = null
    protected var player: ExoPlayer? = null
    // Makes the player's connections to the channels' servers.
    private var http: DefaultHttpDataSource.Factory? = null
    protected var playing: Channel? = null
    private val hideInfo = Runnable {
        infoBar.animate().alpha(0f).setDuration(300).withEndAction { infoBar.visibility = View.GONE }.start()
    }

    // The last speed reading taken from a stream that downloads in pieces (m3u8, mpd).
    private var heldQ = 0

    // The S and Q bars follow the network: they are read again every two seconds while the screen is on.
    private val readMeters = object : Runnable {
        override fun run() {
            // Looked for again here, since it can come while a channel plays.
            guard.stops()
            val s = Meters.signal(this@PlayerScreen)
            var q = Meters.quality(this@PlayerScreen, s)
            // A stream that arrives at its own pace (radio, a plain link) cannot show how fast the line is:
            // there the last reading from a stream in pieces stays, unless the new one is higher.
            if (s > 0 && player?.currentManifest == null) q = maxOf(q, heldQ) else heldQ = q
            infoBarS.progress = s
            infoBarQ.progress = q
            infoTvS.text = "$s%"
            infoTvQ.text = "$q%"
            onMeters(s, q)
            infoBar.postDelayed(this, 2000)
        }
    }

    // The list side shows the same two numbers in its own bars.
    protected open fun onMeters(s: Int, q: Int) {}

    // Called when the player is ready and no channel is playing yet.
    protected abstract fun onPlayerReady()

    // Call once, right after setContentView.
    protected fun bindPlayerViews() {
        playerView = findViewById(R.id.player)
        infoBar = findViewById(R.id.infoBar)
        infoNum = findViewById(R.id.infoNum)
        infoLogo = findViewById(R.id.infoLogo)
        infoName = findViewById(R.id.infoName)
        infoGroup = findViewById(R.id.infoGroup)
        infoBarS = findViewById(R.id.infoBarS)
        infoBarQ = findViewById(R.id.infoBarQ)
        infoTvS = findViewById(R.id.infoTvS)
        infoTvQ = findViewById(R.id.infoTvQ)
        infoBrand = findViewById(R.id.infoBrand)
        radioBox = findViewById(R.id.radioBox)
        radioLogo = findViewById(R.id.radioLogo)
        radioName = findViewById(R.id.radioName)

        // The picture's resolution, written after the channel's name in the info bar.
        val d = resources.displayMetrics.density
        infoRes = TextView(this)
        infoRes.setBackgroundResource(R.drawable.badge)
        infoRes.setTextColor(Color.WHITE)
        infoRes.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        infoRes.typeface = Typeface.DEFAULT_BOLD
        infoRes.setPadding((8 * d).toInt(), (2 * d).toInt(), (8 * d).toInt(), (2 * d).toInt())
        infoRes.visibility = View.GONE
        val nameRow = infoName.parent as ViewGroup
        val resAt = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        resAt.marginStart = (12 * d).toInt()
        nameRow.addView(infoRes, nameRow.indexOfChild(infoName) + 1, resAt)

        // A full-screen picture for radio. It lies over the station's logo and name,
        // so those are seen only while the picture is missing or still loading.
        radioBg = ImageView(this)
        radioBg.scaleType = ImageView.ScaleType.CENTER_CROP
        radioBg.visibility = View.GONE
        videoBox = findViewById(R.id.videoBox)
        videoBox.addView(
            radioBg, videoBox.indexOfChild(radioBox) + 1,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        // The owner's own logo over the picture, for the channels that have one (set in the admin panel).
        markView = ImageView(this)
        markView.adjustViewBounds = true
        markView.visibility = View.GONE
        videoBox.addView(markView, videoBox.indexOfChild(radioBg) + 1, FrameLayout.LayoutParams(0, 0))
        // The corner of the picture moves when the screen changes shape.
        videoBox.addOnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
            if (r - l != oldR - oldL || b - t != oldB - oldT) videoBox.post { placeMark() }
        }

        // The notice for a channel whose link is down. It lies over the picture and the logo,
        // under the Hawez mark and the info bar.
        down = DownNotice(this) { playLink() }
        videoBox.addView(
            down.view, videoBox.indexOfChild(markView) + 1,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        val fontId = resources.getIdentifier("my_font", "font", packageName)
        if (fontId != 0) {
            try {
                ResourcesCompat.getFont(this, fontId)?.let { infoBrand.setTypeface(it, Typeface.BOLD) }
            } catch (_: Exception) {}
        }

        // The Hawez mark over the picture. The words "Hawez HD" that stood there stay hidden.
        showWatermark(findViewById(R.id.watermark), resources.getIdentifier("my_logo", "drawable", packageName), d)
    }

    override fun onStart() {
        super.onStart()
        val ds = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent(AGENT)
        http = ds
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(ds))
            .build()
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                // A channel with backup links moves on to the next one. When none is left the notice comes,
                // and the links are tried again from time to time until the channel is back.
                val played = if (readyAt == 0L) 0L else SystemClock.elapsedRealtime() - readyAt
                if (turn.next(played)) playLink() else down.show(reason(error))
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state != Player.STATE_READY) return
                if (readyAt == 0L) readyAt = SystemClock.elapsedRealtime()
                down.hide()
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                picture = videoSize
                showResolution()
                placeMark()
            }

            override fun onRenderedFirstFrame() {
                picture = player?.videoSize
                showResolution()
            }
        })
        playerView.player = p
        player = p
        guard.start()
        val c = playing
        if (c != null) startStream(c) else onPlayerReady()
        infoBar.removeCallbacks(readMeters)
        readMeters.run()
    }

    override fun onStop() {
        super.onStop()
        infoBar.removeCallbacks(readMeters)
        guard.close()
        down.pause()
        playerView.player = null
        player?.release()
        player = null
    }

    protected fun startStream(c: Channel) {
        turn = LinkTurn(listOf(c.url) + c.alts)
        // The channel's server is told what its owner asked for, and the usual otherwise.
        http?.setUserAgent(c.agent.ifEmpty { AGENT })
        http?.setDefaultRequestProperties(if (c.referer.isEmpty()) emptyMap() else mapOf("Referer" to c.referer))
        down.hide()
        playLink()
    }

    private fun playLink() {
        // No link is given to the player while the traffic of this device can be watched; the notice says why.
        if (guard.stops()) return
        readyAt = 0L
        picture = null
        showResolution()
        player?.apply {
            setMediaItem(MediaItem.fromUri(turn.current))
            prepare()
            playWhenReady = true
        }
    }

    // Why a channel would not play, in a few words under the notice: what went wrong (with the answer of the
    // channel's server, when it gave one) and the browser name the server was told.
    private fun reason(e: PlaybackException): String {
        var why = e.errorCodeName.removePrefix("ERROR_CODE_")
        var c: Throwable? = e.cause
        while (c != null) {
            if (c is HttpDataSource.InvalidResponseCodeException) {
                why += " • HTTP " + c.responseCode
                break
            }
            if (c.cause == null) why += " • " + c.javaClass.simpleName
            c = c.cause
        }
        val agent = playing?.agent ?: ""
        return why + "\nUA: " + (if (agent.isEmpty()) AGENT else agent.take(60))
    }

    protected fun updateRadioBox(c: Channel) {
        showMark(c)
        if (isRadio(c)) {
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

    // Puts the logo in its corner of the picture, sized by the picture's width. On a screen wider
    // than the picture (a phone, for one) that corner is not the corner of the screen.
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
        val pos = if (c.markPos.length == 2) c.markPos else "tl"
        val gravity = (if (pos[0] == 'b') Gravity.BOTTOM else Gravity.TOP) or
            (if (pos[1] == 'r') Gravity.RIGHT else Gravity.LEFT)
        val side = gap.first + (14 * dp).toInt()
        val edge = markEdge(pos, gap, dp)
        val lp = FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT, gravity)
        lp.setMargins(side, edge, side, edge)
        markView.layoutParams = lp
        markView.maxHeight = width
    }

    // Writes the resolution of the picture on air in the info bar, in the style chosen in Settings.
    protected fun showResolution() {
        val v = picture
        val text = if (v == null) "" else resolutionLabel(v.width, v.height, prefs().getString("res_style", "p") ?: "p")
        infoRes.text = text
        infoRes.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }

    // Shows the info bar for a few seconds. "index" is the place of the channel in the list.
    protected fun showInfo(c: Channel, index: Int) {
        infoNum.text = String.format(Locale.US, "%04d", index + 1)
        infoName.text = c.name
        infoGroup.text = c.group
        if (c.logo.isEmpty()) infoLogo.setImageDrawable(null) else infoLogo.load(c.logo)
        infoBar.removeCallbacks(hideInfo)
        infoBar.animate().cancel()
        infoBar.visibility = View.VISIBLE
        infoBar.alpha = 0f
        infoBar.animate().alpha(1f).setDuration(250).start()
        infoBar.postDelayed(hideInfo, 4500)
    }

    protected fun hideInfoNow() {
        infoBar.removeCallbacks(hideInfo)
        infoBar.animate().cancel()
        infoBar.visibility = View.GONE
    }

    protected fun prefs(): SharedPreferences = getSharedPreferences("kurdtv", MODE_PRIVATE)

    protected fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
