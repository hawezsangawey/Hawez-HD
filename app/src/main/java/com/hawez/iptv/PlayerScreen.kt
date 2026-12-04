package com.hawez.iptv

import android.content.SharedPreferences
import android.graphics.Typeface
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.load
import java.util.Locale
import kotlin.random.Random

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
    private lateinit var radioBox: View
    private lateinit var radioLogo: ImageView
    private lateinit var radioName: TextView
    private lateinit var radioBg: ImageView
    protected var player: ExoPlayer? = null
    protected var playing: Channel? = null
    private val hideInfo = Runnable {
        infoBar.animate().alpha(0f).setDuration(300).withEndAction { infoBar.visibility = View.GONE }.start()
    }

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

        // A full-screen picture for radio. It lies over the station's logo and name,
        // so those are seen only while the picture is missing or still loading.
        radioBg = ImageView(this)
        radioBg.scaleType = ImageView.ScaleType.CENTER_CROP
        radioBg.visibility = View.GONE
        val box = findViewById<ViewGroup>(R.id.videoBox)
        box.addView(
            radioBg, box.indexOfChild(radioBox) + 1,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        val fontId = resources.getIdentifier("my_font", "font", packageName)
        if (fontId != 0) {
            try {
                ResourcesCompat.getFont(this, fontId)?.let { infoBrand.setTypeface(it, Typeface.BOLD) }
            } catch (_: Exception) {}
        }

        val wmImage = findViewById<ImageView>(R.id.watermark)
        val wmText = findViewById<TextView>(R.id.watermarkText)
        // The "Hawez HD" mark: small, light and close to the top edge,
        // so it stays clear of the channel's own logo.
        wmText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        wmText.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        wmText.letterSpacing = 0.14f
        wmText.alpha = 0.75f
        (wmText.layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            val dp = resources.displayMetrics.density
            it.topMargin = (6 * dp).toInt()
            it.rightMargin = (14 * dp).toInt()
            wmText.layoutParams = it
        }
        val logoId = resources.getIdentifier("my_logo", "drawable", packageName)
        if (logoId != 0) {
            wmImage.setImageResource(logoId)
            wmImage.visibility = View.VISIBLE
            wmText.visibility = View.GONE
        } else {
            wmImage.visibility = View.GONE
            wmText.visibility = View.VISIBLE
        }
    }

    override fun onStart() {
        super.onStart()
        val ds = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("Mozilla/5.0")
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(ds))
            .build()
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                toast(getString(R.string.stream_error))
            }
        })
        playerView.player = p
        player = p
        val c = playing
        if (c != null) startStream(c) else onPlayerReady()
    }

    override fun onStop() {
        super.onStop()
        playerView.player = null
        player?.release()
        player = null
    }

    protected fun startStream(c: Channel) {
        player?.apply {
            setMediaItem(MediaItem.fromUri(c.url))
            prepare()
            playWhenReady = true
        }
    }

    protected fun updateRadioBox(c: Channel) {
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

    // Shows the info bar for a few seconds. "index" is the place of the channel in the list.
    protected fun showInfo(c: Channel, index: Int) {
        infoNum.text = String.format(Locale.US, "%04d", index + 1)
        infoName.text = c.name
        infoGroup.text = c.group
        if (c.logo.isEmpty()) infoLogo.setImageDrawable(null) else infoLogo.load(c.logo)
        val s = Random.nextInt(92, 100)
        val q = Random.nextInt(78, 96)
        infoBarS.progress = s
        infoBarQ.progress = q
        infoTvS.text = "$s%"
        infoTvQ.text = "$q%"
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
