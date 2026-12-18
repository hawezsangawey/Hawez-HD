package com.hawez.iptv

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

// A film or an episode of Hawez VOD, full screen. Its own link (mp4, m3u8) plays here; a YouTube one ("yt:" and
// its id) in YouTube's own player, in a web page. ◀ ▶ go back or on ten seconds, OK stops and goes on. It starts
// where it was left (VodData.kt), and a series goes on to its next episode by itself. Back goes back to VOD.
@OptIn(UnstableApi::class)
class VodPlayActivity : AppCompatActivity() {
    companion object {
        fun start(c: Context, id: String, ep: Int) =
            c.startActivity(Intent(c, VodPlayActivity::class.java).putExtra("id", id).putExtra("ep", ep))
    }

    private var item: VodItem? = null
    private var ep = 0
    private var player: ExoPlayer? = null
    private var view: PlayerView? = null
    private var web: WebView? = null
    private lateinit var root: FrameLayout
    private lateinit var title: TextView
    private val h = Handler(Looper.getMainLooper())
    private val hide = Runnable { title.visibility = View.GONE }
    private val keep = object : Runnable { override fun run() { savePos(); h.postDelayed(this, 5000) } }
    // What the YouTube page last said of where it is: seconds played and in all.
    @Volatile private var ytAt = 0.0
    @Volatile private var ytAll = 0.0

    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val it = VodData.items.firstOrNull { x -> x.id == intent.getStringExtra("id") }
        if (it == null) { finish(); return }
        item = it
        ep = intent.getIntExtra("ep", 0).coerceIn(0, (it.eps.size - 1).coerceAtLeast(0))
        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        title = TextView(this)
        title.setTextColor(Color.WHITE)
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        title.typeface = Typeface.DEFAULT_BOLD
        title.setPadding(dp(18f), dp(10f), dp(18f), dp(10f))
        title.background = GradientDrawable().also { g -> g.setColor(0xCC0E1E48.toInt()); g.cornerRadius = dp(12f).toFloat(); g.setStroke(dp(1f), 0x55FFD400) }
        setContentView(root)
        begin()
    }

    // The film, or the episode "ep", from where it was left.
    private fun begin() {
        val it = item ?: return
        if (it.locked(ep)) { finish(); return }
        stopAll()
        root.removeAllViews()
        val link = it.link(ep)
        val from = VodData.pos(this, it.key(ep))
        if (link.startsWith("yt:")) youtube(link.removePrefix("yt:"), from) else media(link, from)
        root.addView(title, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.RIGHT).also { m -> m.setMargins(0, dp(24f), dp(28f), 0) })
        title.text = it.title + if (it.series) "  ·  " + (it.eps[ep].t.ifEmpty { "ئەڵقەی " + kurdishDigits((ep + 1).toString()) }) else ""
        Fonts.fit(title)
        say()
        h.removeCallbacks(keep)
        h.postDelayed(keep, 5000)
    }

    private fun say() {
        title.visibility = View.VISIBLE
        h.removeCallbacks(hide)
        h.postDelayed(hide, 4000)
    }

    private fun media(link: String, from: Long) {
        val ds = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent("Mozilla/5.0")
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(DefaultDataSource.Factory(this, ds)))
            .setSeekBackIncrementMs(10_000).setSeekForwardIncrementMs(10_000)
            .build()
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                Toast.makeText(this@VodPlayActivity, "ئەم ڤیدیۆیە لە ئێستادا ناکرێتەوە", Toast.LENGTH_LONG).show()
            }
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) ended() }
        })
        val v = PlayerView(this)
        v.player = p
        v.controllerShowTimeoutMs = 3500
        v.setShowNextButton(false)
        v.setShowPreviousButton(false)
        root.addView(v, FrameLayout.LayoutParams(-1, -1))
        p.setMediaItem(MediaItem.fromUri(link))
        if (from > 0) p.seekTo(from)
        p.prepare()
        p.playWhenReady = true
        player = p
        view = v
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun youtube(id: String, from: Long) {
        val w = WebView(this)
        w.setBackgroundColor(Color.BLACK)
        w.settings.javaScriptEnabled = true
        w.settings.mediaPlaybackRequiresUserGesture = false
        w.webChromeClient = WebChromeClient()
        w.isFocusable = false
        w.addJavascriptInterface(object {
            @JavascriptInterface fun end() { h.post { ended() } }
            @JavascriptInterface fun at(p: Double, d: Double) { ytAt = p; ytAll = d }
        }, "H")
        val html = "<html><head><meta name=viewport content='width=device-width,initial-scale=1'><style>html,body,#p{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style></head><body><div id=p></div>" +
            "<script src='https://www.youtube.com/iframe_api'></script><script>var pl;" +
            "function onYouTubeIframeAPIReady(){pl=new YT.Player('p',{width:'100%',height:'100%',videoId:'$id',playerVars:{autoplay:1,controls:1,rel:0,playsinline:1,start:${from / 1000}}," +
            "events:{onReady:function(e){e.target.playVideo()},onStateChange:function(e){if(e.data===0)H.end()}}})}" +
            "function sk(d){if(pl)pl.seekTo(Math.max(0,pl.getCurrentTime()+d),true)}" +
            "function tg(){if(pl){if(pl.getPlayerState()===1)pl.pauseVideo();else pl.playVideo()}}" +
            "setInterval(function(){if(pl&&pl.getCurrentTime)H.at(pl.getCurrentTime(),pl.getDuration())},3000);</script></body></html>"
        w.loadDataWithBaseURL("https://www.youtube.com", html, "text/html", "utf-8", null)
        root.addView(w, FrameLayout.LayoutParams(-1, -1))
        web = w
        ytAt = from / 1000.0
        ytAll = 0.0
    }

    // At the end: the next episode of a series (when it may be opened), else back to VOD.
    private fun ended() {
        val it = item ?: return
        val k = it.key(ep)
        VodData.save(this, k, 1, 1)
        if (it.series && ep + 1 < it.eps.size && !it.locked(ep + 1)) { ep++; begin() } else finish()
    }

    private fun savePos() {
        val it = item ?: return
        val p = player
        if (p != null) { if (p.duration > 0) VodData.save(this, it.key(ep), p.currentPosition, p.duration); return }
        if (web != null && ytAll > 0) VodData.save(this, it.key(ep), (ytAt * 1000).toLong(), (ytAll * 1000).toLong())
    }

    private fun stopAll() {
        savePos()
        view?.player = null
        player?.release()
        player = null
        view = null
        web?.destroy()
        web = null
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(e)
        val p = player
        val w = web
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                p?.seekBack(); w?.evaluateJavascript("sk(-10)", null); view?.showController(); return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                p?.seekForward(); w?.evaluateJavascript("sk(10)", null); view?.showController(); return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                if (e.repeatCount == 0) { if (p != null) p.playWhenReady = !p.playWhenReady; w?.evaluateJavascript("tg()", null); view?.showController(); say() }
                return true
            }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_INFO -> { view?.showController(); say(); return true }
        }
        return super.dispatchKeyEvent(e)
    }

    override fun onPause() {
        super.onPause()
        savePos()
        player?.playWhenReady = false
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        stopAll()
        super.onDestroy()
    }
}
