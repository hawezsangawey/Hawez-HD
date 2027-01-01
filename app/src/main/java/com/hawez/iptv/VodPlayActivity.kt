package com.hawez.iptv

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView

// A film or an episode of Hawez VOD, full screen. Its own link (mp4, m3u8, mpd) plays here; a YouTube one ("yt:" and
// its id) in YouTube's own player, in a web page; one of a site that agreed, in that site's player (VodEmbed.kt). All have the same bar (VodBar.kt): any key shows it, and it goes by
// itself after five seconds, or stays while the picture is stopped. ◀ ▶ go back or on ten seconds (held: faster),
// OK stops and goes on. The picture always fills the screen, the bar over it. Red (or 1): from the start; green (or 2, MENU): the speed; yellow (or 3): the sound and the
// subtitles, when there is a choice; blue (or 4): the next episode; 5 or INFO: the rest
// of it on the phone, by a QR code (VodPhone.kt). It starts where it was left (VodData.kt), and a
// series goes on to its next episode by itself (unless the panel says not). While its intro plays OK jumps over it.
// A subtitle file of the panel is shown at once; those of YouTube never by themselves, only by the yellow key. "trailer": its trailer, played once. Three episodes played
// one after another with no key pressed ask «هێشتا سەیر دەکەیت؟» before the fourth (VodAsk.kt). Back goes back to VOD.
@OptIn(UnstableApi::class)
class VodPlayActivity : AppCompatActivity() {
    companion object {
        fun start(c: Context, id: String, ep: Int, trailer: Boolean = false) =
            c.startActivity(Intent(c, VodPlayActivity::class.java).putExtra("id", id).putExtra("ep", ep).putExtra("trailer", trailer))
    }

    private var item: VodItem? = null
    private var ep = 0
    private var player: ExoPlayer? = null
    private var view: PlayerView? = null
    private var web: WebView? = null
    // The page is YouTube's, not another site's.
    private var tube = false
    private lateinit var root: FrameLayout
    // The picture, and the bar over it.
    private lateinit var stage: FrameLayout
    private lateinit var bar: VodBar
    // The Hawez mark, top right, as on the channels.
    private lateinit var mark: ImageView
    private var trailer = false
    private var speed = 1f
    // Episodes begun by themselves since a key was last pressed.
    private var alone = 0
    // Seconds watched of the film or episode on screen, for the panel's numbers (N17): told when it is left or ends.
    private var secs = 0
    private fun told(done: Boolean) {
        val it = item ?: return
        if (trailer || secs < 60) { secs = 0; return }
        VodData.report(this, it, ep, secs / 60, (now() / 60).toInt().coerceAtLeast(0), done)
        secs = 0
    }
    // Where it is now, in seconds; -1 when not known.
    private fun now(): Double = player?.let { it.currentPosition / 1000.0 } ?: if (web != null) ytAt else -1.0
    private fun inIntro(): Boolean { val i = item?.intro ?: return false; val t = now(); return !trailer && t >= i.first && t < i.second - 1 }
    // Twice a second: the time in the bar, and the bar itself when the intro begins, for «Skip Intro».
    private var intro = false
    private val watch = object : Runnable { override fun run() {
        val i = inIntro()
        if (i != intro) { intro = i; keys(); if (i) show() }
        if (bar.open && aim < 0) bar.time(now(), all(), on())
        if (bar.open) bar.tag(sharp())
        h.postDelayed(this, 500)
    } }
    private fun all(): Double = player?.let { if (it.duration > 0) it.duration / 1000.0 else 0.0 } ?: ytAll
    private fun on() = player?.playWhenReady ?: ytOn
    // How sharp the picture is; a film of YouTube is named so.
    private fun sharp(): String {
        if (web != null) return if (tube) "YouTube" else ""
        val s = player?.videoSize ?: return ""
        return when { s.width == 0 -> ""; s.width >= 3000 || s.height >= 1600 -> "4K"; s.width >= 1800 || s.height >= 1000 -> "FHD"; s.width >= 1200 || s.height >= 700 -> "HD"; else -> "SD" }
    }
    // The subtitles of YouTube, turned on by the viewer for this film.
    private var cc = false
    private val h = Handler(Looper.getMainLooper())
    private val hide = Runnable { if (on()) bar.hide() }
    // Where ◀ ▶ are going, in seconds, until they are let go; -1: nowhere.
    private var aim = -1.0
    private val go = Runnable { val t = aim; aim = -1.0; if (t >= 0) jump(t) }
    // The bar was open before the finger came down.
    private var was = false
    private val keep = object : Runnable { override fun run() {
        savePos()
        if (player?.isPlaying == true || (web != null && ytOn)) secs += 5
        h.postDelayed(this, 5000)
    } }
    // What the YouTube page last said of where it is: seconds played and in all.
    @Volatile private var ytAt = 0.0
    @Volatile private var ytAll = 0.0
    @Volatile private var ytOn = false

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val it = VodData.items.firstOrNull { x -> x.id == intent.getStringExtra("id") }
        if (it == null) { finish(); return }
        item = it
        trailer = intent.getBooleanExtra("trailer", false) && it.trailer.isNotEmpty()
        ep = intent.getIntExtra("ep", 0).coerceIn(0, (it.eps.size - 1).coerceAtLeast(0))
        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        stage = object : FrameLayout(this) {
            // A finger anywhere on the picture shows the bar; the touch goes on to what is under it.
            override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
                if (e.actionMasked == MotionEvent.ACTION_DOWN) { was = bar.open; alone = 0; show() }
                return false
            }
        }
        root.addView(stage, FrameLayout.LayoutParams(-1, -1))
        mark = ImageView(this)
        mark.adjustViewBounds = true
        mark.maxWidth = (120 * resources.displayMetrics.density).toInt()
        mark.maxHeight = mark.maxWidth / 2
        root.addView(mark, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.RIGHT))
        showWatermark(mark, resources.getIdentifier("my_logo", "drawable", packageName), resources.displayMetrics.density)
        bar = VodBar(this, root, stage) { p -> if (all() > 0) { jump(all() * p); show() } }
        // The subtitle stands over the bar while it is shown.
        bar.onOpen = { o -> lift(o) }
        setContentView(root)
        begin()
        h.postDelayed(watch, 500)
    }

    private fun lift(up: Boolean) { view?.subtitleView?.translationY = if (up) -165 * resources.displayMetrics.density else 0f }

    // The film, or the episode "ep", from where it was left.
    private fun begin() {
        val it = item ?: return
        if (!trailer && it.locked(ep)) { finish(); return }
        stopAll()
        stage.removeAllViews()
        bar.hide()
        val link = if (trailer) it.trailer else it.link(ep)
        val from = if (trailer) 0L else VodData.pos(this, it.key(ep))
        if (link.startsWith("yt:") || VodEmbed.of(link)) inPage(link, from) else media(link, from, if (trailer) "" else it.sub)
        bar.set(it.title, if (trailer) "ترەیلەر" else if (it.series) (if (it.eps.any { x -> x.s > 1 }) "وەرزی " + kurdishDigits(it.eps[ep].s.toString()) + " · " else "") + it.eps[ep].t.ifEmpty { "ئەڵقەی " + kurdishDigits((ep + 1).toString()) } else "", it.poster)
        intro = false
        cc = false
        keys()
        h.removeCallbacks(keep)
        h.postDelayed(keep, 5000)
    }

    // The bar, for five seconds; it stays while the picture is stopped.
    private fun show() {
        bar.time(if (aim >= 0) aim else now(), all(), on())
        bar.show()
        h.removeCallbacks(hide)
        h.postDelayed(hide, 5000)
    }

    // The picture has come: the cover goes, and the bar is shown once.
    private fun ready() { bar.ready(); flashMark(mark); keys(); show() }

    private fun nextUp(): Boolean { val it = item ?: return false; return !trailer && it.series && ep + 1 < it.eps.size && !it.locked(ep + 1) }

    // What the colour keys do now.
    private fun keys() {
        val l = ArrayList<VodKey>()
        if (intro) l.add(VodKey(VodBar.OK, "Skip Intro") { skip() })
        l.add(VodKey(VodBar.RED, "لە سەرەتاوە") { jump(0.0); show() })
        l.add(VodKey(VodBar.GREEN, "خێرایی " + (if (speed % 1f == 0f) speed.toInt().toString() else speed.toString()) + "×") {
            VodAsk.speeds(this, speed) { x -> speed = x; player?.setPlaybackSpeed(x); js("pl.setPlaybackRate($x)"); keys(); show() } })
        val g = player?.currentTracks?.groups
        if (g != null && (g.any { it.type == C.TRACK_TYPE_TEXT } || g.filter { it.type == C.TRACK_TYPE_AUDIO }.sumOf { it.length } > 1))
            l.add(VodKey(VodBar.YELLOW, "دەنگ و ژێرنووس") { TrackMenu.show(this, player) })
        if (web != null && tube) l.add(VodKey(VodBar.YELLOW, if (cc) "ژێرنووس: کراوە" else "ژێرنووس: کوژاوە") { cc = !cc; js(if (cc) "ccOn()" else "ccOff()"); keys(); show() })
        if (nextUp()) l.add(VodKey(VodBar.BLUE, "ئەڵقەی دواتر") { stopAll(); ep++; begin() })
        // Left out while «Skip Intro» needs the room.
        if (!trailer && !intro && item?.link(ep)?.let { VodPhone.can(it) && !VodEmbed.of(it) } == true) l.add(VodKey(VodPhone.KEY, "5 · مۆبایل") { phone() })
        bar.keys(l)
    }

    // The film stops here, and its QR code comes; what the phone has watched is kept as this one's place.
    private var lent = false
    private fun phone() {
        val it = item ?: return
        savePos()
        lent = true
        player?.playWhenReady = false
        if (web != null) { ytOn = false; js("pl.pauseVideo()") }
        VodPhone.show(this, it, ep, now().coerceAtLeast(0.0), all())
    }

    private fun js(s: String) = web?.evaluateJavascript("(function(pl){if(pl&&pl.getPlayerState){$s}})(window.hzpl||window.pl)", null)
    private fun jump(sec: Double) {
        player?.seekTo((sec * 1000).toLong())
        if (web != null) { js("pl.seekTo($sec,true)"); ytAt = sec }
    }
    private fun skip() { jump((item?.intro?.second ?: 0).toDouble()); show() }
    private fun toggle() {
        val p = player
        if (p != null) p.playWhenReady = !p.playWhenReady else if (web != null) { ytOn = !ytOn; js("if(!pl.skip||!pl.skip())" + if (ytOn) "pl.playVideo()" else "pl.pauseVideo()") }
        show()
    }

    // ◀ ▶: the place is shown at once, and gone to when the key has been still for a moment.
    private fun move(e: KeyEvent, by: Int) {
        if (e.repeatCount % 3 != 0) return
        val end = all()
        if (end <= 0) { show(); return }
        aim = ((if (aim >= 0) aim else now()) + by * (if (e.repeatCount > 20) 30 else 10)).coerceIn(0.0, (end - 3).coerceAtLeast(0.0))
        show()
        h.removeCallbacks(go)
        h.postDelayed(go, 450)
    }

    private var begun = false
    private fun media(link: String, from: Long, sub: String) {
        val ds = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent("Mozilla/5.0")
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(DefaultDataSource.Factory(this, ds)))
            .build()
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                bar.ready()
                Toast.makeText(this@VodPlayActivity, "ئەم ڤیدیۆیە لە ئێستادا ناکرێتەوە", Toast.LENGTH_LONG).show()
            }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY && !begun) { begun = true; ready() }
                if (state == Player.STATE_ENDED) ended()
            }
        })
        begun = false
        val v = PlayerView(this)
        v.player = p
        Subs.put(v)
        v.useController = false
        v.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        v.setOnClickListener { if (was) toggle() }
        v.isFocusable = false
        stage.addView(v, FrameLayout.LayoutParams(-1, -1))
        val m = MediaItem.Builder().setUri(link)
        // The subtitle file of the panel, shown at once: .vtt, or else .srt.
        if (sub.isNotEmpty()) m.setSubtitleConfigurations(listOf(MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub))
            .setMimeType(if (sub.lowercase().substringBefore('?').endsWith(".srt")) MimeTypes.APPLICATION_SUBRIP else MimeTypes.TEXT_VTT)
            .setLanguage("ku").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()))
        p.setMediaItem(m.build())
        if (from > 0) p.seekTo(from)
        p.prepare()
        p.setPlaybackSpeed(speed)
        p.playWhenReady = true
        player = p
        view = v
        lift(bar.open)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun inPage(link: String, from: Long) {
        tube = link.startsWith("yt:")
        val w = WebView(this)
        w.setBackgroundColor(Color.BLACK)
        w.settings.javaScriptEnabled = true
        w.settings.mediaPlaybackRequiresUserGesture = false
        w.webChromeClient = WebChromeClient()
        w.isFocusable = false
        w.addJavascriptInterface(object {
            @JavascriptInterface fun none() { h.post { if (web === w && cc) { cc = false; keys(); Toastish.say(this@VodPlayActivity, "ئەم ڤیدیۆیە ژێرنووسی نییە") } } }
            @JavascriptInterface fun err(code: Int) { h.post { bar.ready(); Toastish.say(this@VodPlayActivity, YouTube.why(code)) } }
            @JavascriptInterface fun end() { h.post { ended() } }
            // The film runs: it is uncovered.
            @JavascriptInterface fun up() { h.post { if (web != null) ready() } }
            @JavascriptInterface fun st(n: Int) { h.post { if (web != null) { val o = ytOn; ytOn = n == 1 || n == 3; if ((n == 2 && o) || (n == 1 && !o && bar.open)) show() } } }
            @JavascriptInterface fun at(p: Double, d: Double) { if (aim < 0) ytAt = p; ytAll = d }
        }, "H")
        if (tube) w.loadDataWithBaseURL(YouTube.site(this), VodTube.page(this, link.removePrefix("yt:"), from, speed), "text/html", "utf-8", null)
        else VodEmbed.open(w, link, from, speed) { h.post { if (web === w) { bar.ready(); Toastish.say(this, "ئەم ڤیدیۆیە لە سایتەکەی خۆی نەکرایەوە") } } }
        stage.addView(w, FrameLayout.LayoutParams(-1, -1))
        web = w
        ytAt = from / 1000.0
        ytAll = 0.0
        ytOn = true
        // Not reached: said, in place of a cover that never goes.
        h.postDelayed({ if (web === w && bar.covered) { bar.ready(); Toastish.say(this, (if (tube) "YouTube" else "سایتەکە") + " وەڵامی نەدایەوە") } }, 40_000)
    }

    // At the end: the next episode of a series (when it may be opened), else back to VOD.
    private fun ended() {
        val it = item ?: return
        if (trailer) { finish(); return }
        told(true)
        // Let go before "ep" moves on, so that its place is not kept as the next one's.
        stopAll()
        VodData.save(this, it.key(ep), 1, 1)
        if (it.next && nextUp()) {
            ep++
            alone++
            if (alone >= 3) VodAsk.still(this, { alone = 0; begin() }, { finish() }) else begin()
        } else finish()
    }

    private fun savePos() {
        val it = item ?: return
        // On the phone now: its place is told from there, not by the picture that stands here.
        if (on()) lent = false
        if (trailer || lent) return
        val p = player
        if (p != null) { if (p.duration > 0) VodData.save(this, it.key(ep), p.currentPosition, p.duration); return }
        if (web != null && ytAll > 0) VodData.save(this, it.key(ep), (ytAt * 1000).toLong(), (ytAll * 1000).toLong())
    }

    private fun stopAll() {
        savePos()
        told(false)
        h.removeCallbacks(go)
        aim = -1.0
        view?.player = null
        player?.release()
        player = null
        view = null
        web?.destroy()
        web = null
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action != KeyEvent.ACTION_DOWN || !::bar.isInitialized) return super.dispatchKeyEvent(e)
        alone = 0
        val c = when (e.keyCode) {
            KeyEvent.KEYCODE_PROG_RED, KeyEvent.KEYCODE_1 -> VodBar.RED
            KeyEvent.KEYCODE_PROG_GREEN, KeyEvent.KEYCODE_2, KeyEvent.KEYCODE_MENU -> VodBar.GREEN
            KeyEvent.KEYCODE_PROG_YELLOW, KeyEvent.KEYCODE_3 -> VodBar.YELLOW
            KeyEvent.KEYCODE_PROG_BLUE, KeyEvent.KEYCODE_4 -> VodBar.BLUE
            KeyEvent.KEYCODE_5, KeyEvent.KEYCODE_INFO -> VodPhone.KEY
            else -> -1
        }
        if (c != -1) { if (e.repeatCount == 0 && !bar.press(c)) show(); return true }
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> { move(e, -1); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { move(e, 1); return true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> { if (e.repeatCount == 0) { if (inIntro()) skip() else toggle() }; return true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> { show(); return true }
        }
        return super.dispatchKeyEvent(e)
    }

    override fun onPause() {
        super.onPause()
        savePos()
        player?.playWhenReady = false
        if (web != null) { ytOn = false; js("pl.pauseVideo()") }
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        stopAll()
        super.onDestroy()
    }
}
