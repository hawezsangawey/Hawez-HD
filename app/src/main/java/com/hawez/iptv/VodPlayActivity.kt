package com.hawez.iptv

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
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

// A film or an episode of Hawez VOD, full screen. Its own link (mp4, m3u8) plays here; a YouTube one ("yt:" and
// its id) in YouTube's own player, in a web page. ◀ ▶ go back or on ten seconds, OK stops and goes on. It starts
// where it was left (VodData.kt), and a series goes on to its next episode by itself (unless the panel says not).
// While its intro plays, «Skip Intro» shows, and OK jumps over it; a subtitle file of the panel is shown under the
// picture. "trailer": its trailer, played once. MENU (or the green key, or 2) opens the speed, sample N14; three
// episodes played one after another with no key pressed ask «هێشتا سەیر دەکەیت؟» before the fourth (N10).
// Back goes back to VOD.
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
    private lateinit var root: FrameLayout
    private lateinit var title: TextView
    private lateinit var skip: TextView
    private var trailer = false
    private var speed = 1f
    // Episodes begun by themselves since a key was last pressed.
    private var alone = 0
    // Where it is now, in seconds; -1 when not known.
    private fun now(): Double = player?.let { it.currentPosition / 1000.0 } ?: if (web != null) ytAt else -1.0
    private fun inIntro(): Boolean { val i = item?.intro ?: return false; val t = now(); return !trailer && t >= i.first && t < i.second - 1 }
    private val watch = object : Runnable { override fun run() { skip.visibility = if (inIntro()) View.VISIBLE else View.GONE; h.postDelayed(this, 500) } }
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
        trailer = intent.getBooleanExtra("trailer", false) && it.trailer.isNotEmpty()
        ep = intent.getIntExtra("ep", 0).coerceIn(0, (it.eps.size - 1).coerceAtLeast(0))
        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        title = TextView(this)
        title.setTextColor(Color.WHITE)
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        title.typeface = Typeface.DEFAULT_BOLD
        title.setPadding(dp(18f), dp(10f), dp(18f), dp(10f))
        title.background = GradientDrawable().also { g -> g.setColor(0xCC0E1E48.toInt()); g.cornerRadius = dp(12f).toFloat(); g.setStroke(dp(1f), 0x55FFD400) }
        skip = TextView(this)
        skip.text = "⏭  Skip Intro  ·  OK"
        skip.setTextColor(0xFF0A1A44.toInt())
        skip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        skip.typeface = Typeface.DEFAULT_BOLD
        skip.setPadding(dp(20f), dp(12f), dp(20f), dp(12f))
        skip.background = GradientDrawable().also { g -> g.setColor(0xFFFFD400.toInt()); g.cornerRadius = dp(12f).toFloat() }
        skip.visibility = View.GONE
        setContentView(root)
        begin()
        h.postDelayed(watch, 500)
    }

    // The film, or the episode "ep", from where it was left.
    private fun begin() {
        val it = item ?: return
        if (!trailer && it.locked(ep)) { finish(); return }
        stopAll()
        root.removeAllViews()
        val link = if (trailer) it.trailer else it.link(ep)
        val from = if (trailer) 0L else VodData.pos(this, it.key(ep))
        if (link.startsWith("yt:")) youtube(link.removePrefix("yt:"), from) else media(link, from, if (trailer) "" else it.sub)
        root.addView(skip, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.RIGHT).also { m -> m.setMargins(0, 0, dp(40f), dp(90f)) })
        root.addView(title, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.RIGHT).also { m -> m.setMargins(0, dp(24f), dp(28f), 0) })
        title.text = (if (trailer) "ترەیلەر · " else "") + it.title + if (it.series && !trailer) "  ·  " + (it.eps[ep].t.ifEmpty { "ئەڵقەی " + kurdishDigits((ep + 1).toString()) }) else ""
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

    private fun media(link: String, from: Long, sub: String) {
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
            "events:{onReady:function(e){e.target.setPlaybackRate($speed);e.target.playVideo()},onStateChange:function(e){if(e.data===0)H.end()}}})}" +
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
        if (trailer) { finish(); return }
        VodData.save(this, it.key(ep), 1, 1)
        if (it.series && it.next && ep + 1 < it.eps.size && !it.locked(ep + 1)) {
            ep++
            alone++
            if (alone >= 3) still() else begin()
        } else finish()
    }

    private fun savePos() {
        val it = item ?: return
        if (trailer) return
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

    // N14: the speed, in a receiver window; for this film and the episodes after it.
    private fun speeds() {
        val all = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
        val d = android.app.Dialog(this)
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val box = android.widget.LinearLayout(this)
        box.orientation = android.widget.LinearLayout.VERTICAL
        box.background = GradientDrawable().also { g -> g.setColor(0xF20E1E48.toInt()); g.cornerRadius = dp(18f).toFloat(); g.setStroke(dp(1f), 0x4D78AAFF) }
        box.setPadding(dp(16f), dp(14f), dp(16f), dp(16f))
        val head = TextView(this)
        head.text = "خێرایی پەخش  ·  SPEED"
        head.setTextColor(Color.WHITE)
        head.typeface = Typeface.DEFAULT_BOLD
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        Fonts.fit(head)
        box.addView(head)
        val row = android.widget.LinearLayout(this)
        row.layoutDirection = View.LAYOUT_DIRECTION_LTR
        var at: View? = null
        all.forEach { x ->
            val t = TextView(this)
            t.text = (if (x % 1f == 0f) x.toInt().toString() else x.toString()) + "×"
            t.gravity = Gravity.CENTER
            t.typeface = Typeface.DEFAULT_BOLD
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
            t.isFocusable = true
            fun paint(has: Boolean) {
                t.setTextColor(if (has) 0xFF0A1A44.toInt() else Color.WHITE)
                t.background = GradientDrawable().also { g -> g.cornerRadius = dp(10f).toFloat(); g.setColor(if (has) 0xFFFFD400.toInt() else if (x == speed) 0x33FFD400 else 0x14FFFFFF) }
            }
            paint(false)
            t.setOnFocusChangeListener { _, has -> paint(has) }
            t.setOnClickListener {
                speed = x
                player?.setPlaybackSpeed(x)
                web?.evaluateJavascript("if(pl)pl.setPlaybackRate($x)", null)
                d.dismiss()
            }
            row.addView(t, android.widget.LinearLayout.LayoutParams(dp(84f), dp(54f)).also { m -> m.marginEnd = dp(8f) })
            if (x == speed) at = t
        }
        box.addView(row, android.widget.LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = dp(12f) })
        d.setContentView(box)
        d.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        d.show()
        at?.post { at?.requestFocus() }
    }

    // N10: after three episodes by themselves, the next one waits for a yes; with no answer in a minute, back to VOD.
    private fun still() {
        player?.playWhenReady = false
        val d = android.app.Dialog(this)
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val box = android.widget.LinearLayout(this)
        box.orientation = android.widget.LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.background = GradientDrawable().also { g -> g.setColor(0xF20E1E48.toInt()); g.cornerRadius = dp(18f).toFloat(); g.setStroke(dp(1f), 0x4D78AAFF) }
        box.setPadding(dp(28f), dp(22f), dp(28f), dp(22f))
        fun line(s: String, sp: Float, bold: Boolean) = TextView(this).also { t -> t.text = s; t.setTextColor(Color.WHITE); t.gravity = Gravity.CENTER
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); if (bold) t.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(t); box.addView(t) }
        line("هێشتا سەیر دەکەیت؟", 22f, true)
        val left = line("", 14f, false)
        var n = 60
        val tick = object : Runnable { override fun run() { left.text = "ئەڵقەی دواتر  ·  " + kurdishDigits(n.toString()) + " چرکە"; Fonts.fit(left); if (n-- <= 0) { d.dismiss(); finish() } else h.postDelayed(this, 1000) } }
        val keys = android.widget.LinearLayout(this)
        keys.layoutDirection = View.LAYOUT_DIRECTION_RTL
        listOf("بەڵێ، بەردەوام بە" to true, "نا، بوەستێنە" to false).forEach { (s, go) ->
            val t = TextView(this)
            t.text = s
            t.gravity = Gravity.CENTER
            t.typeface = Typeface.DEFAULT_BOLD
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            t.isFocusable = true
            t.setPadding(dp(18f), dp(10f), dp(18f), dp(10f))
            t.setOnFocusChangeListener { _, has ->
                t.setTextColor(if (has) 0xFF0A1A44.toInt() else Color.WHITE)
                t.background = GradientDrawable().also { g -> g.cornerRadius = dp(10f).toFloat(); g.setColor(if (has) 0xFFFFD400.toInt() else 0x14FFFFFF) }
            }
            t.setOnClickListener { h.removeCallbacks(tick); d.dismiss(); alone = 0; if (go) begin() else finish() }
            t.setTextColor(Color.WHITE)
            Fonts.fit(t)
            keys.addView(t, android.widget.LinearLayout.LayoutParams(-2, -2).also { m -> m.marginEnd = dp(10f) })
        }
        box.addView(keys, android.widget.LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = dp(16f) })
        d.setContentView(box)
        d.setCancelable(false)
        d.window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
        d.show()
        h.post(tick)
        keys.getChildAt(0)?.post { keys.getChildAt(0)?.requestFocus() }
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(e)
        alone = 0
        val p = player
        val w = web
        when (e.keyCode) {
            KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_PROG_GREEN, KeyEvent.KEYCODE_2 -> { if (e.repeatCount == 0) speeds(); return true }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                p?.seekBack(); w?.evaluateJavascript("sk(-10)", null); view?.showController(); return true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                p?.seekForward(); w?.evaluateJavascript("sk(10)", null); view?.showController(); return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                if (e.repeatCount == 0 && inIntro()) {
                    val to = item?.intro?.second ?: 0
                    p?.seekTo(to * 1000L); w?.evaluateJavascript("if(pl)pl.seekTo($to,true)", null); skip.visibility = View.GONE; return true
                }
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
}package com.hawez.iptv

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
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

// A film or an episode of Hawez VOD, full screen. Its own link (mp4, m3u8) plays here; a YouTube one ("yt:" and
// its id) in YouTube's own player, in a web page. ◀ ▶ go back or on ten seconds, OK stops and goes on. It starts
// where it was left (VodData.kt), and a series goes on to its next episode by itself (unless the panel says not).
// While its intro plays, «Skip Intro» shows, and OK jumps over it; a subtitle file of the panel is shown under the
// picture. "trailer": its trailer, played once. Back goes back to VOD.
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
    private lateinit var root: FrameLayout
    private lateinit var title: TextView
    private lateinit var skip: TextView
    private var trailer = false
    // Where it is now, in seconds; -1 when not known.
    private fun now(): Double = player?.let { it.currentPosition / 1000.0 } ?: if (web != null) ytAt else -1.0
    private fun inIntro(): Boolean { val i = item?.intro ?: return false; val t = now(); return !trailer && t >= i.first && t < i.second - 1 }
    private val watch = object : Runnable { override fun run() { skip.visibility = if (inIntro()) View.VISIBLE else View.GONE; h.postDelayed(this, 500) } }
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
        trailer = intent.getBooleanExtra("trailer", false) && it.trailer.isNotEmpty()
        ep = intent.getIntExtra("ep", 0).coerceIn(0, (it.eps.size - 1).coerceAtLeast(0))
        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        title = TextView(this)
        title.setTextColor(Color.WHITE)
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        title.typeface = Typeface.DEFAULT_BOLD
        title.setPadding(dp(18f), dp(10f), dp(18f), dp(10f))
        title.background = GradientDrawable().also { g -> g.setColor(0xCC0E1E48.toInt()); g.cornerRadius = dp(12f).toFloat(); g.setStroke(dp(1f), 0x55FFD400) }
        skip = TextView(this)
        skip.text = "⏭  Skip Intro  ·  OK"
        skip.setTextColor(0xFF0A1A44.toInt())
        skip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        skip.typeface = Typeface.DEFAULT_BOLD
        skip.setPadding(dp(20f), dp(12f), dp(20f), dp(12f))
        skip.background = GradientDrawable().also { g -> g.setColor(0xFFFFD400.toInt()); g.cornerRadius = dp(12f).toFloat() }
        skip.visibility = View.GONE
        setContentView(root)
        begin()
        h.postDelayed(watch, 500)
    }

    // The film, or the episode "ep", from where it was left.
    private fun begin() {
        val it = item ?: return
        if (!trailer && it.locked(ep)) { finish(); return }
        stopAll()
        root.removeAllViews()
        val link = if (trailer) it.trailer else it.link(ep)
        val from = if (trailer) 0L else VodData.pos(this, it.key(ep))
        if (link.startsWith("yt:")) youtube(link.removePrefix("yt:"), from) else media(link, from, if (trailer) "" else it.sub)
        root.addView(skip, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.RIGHT).also { m -> m.setMargins(0, 0, dp(40f), dp(90f)) })
        root.addView(title, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.RIGHT).also { m -> m.setMargins(0, dp(24f), dp(28f), 0) })
        title.text = (if (trailer) "ترەیلەر · " else "") + it.title + if (it.series && !trailer) "  ·  " + (it.eps[ep].t.ifEmpty { "ئەڵقەی " + kurdishDigits((ep + 1).toString()) }) else ""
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

    private fun media(link: String, from: Long, sub: String) {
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
        val m = MediaItem.Builder().setUri(link)
        // The subtitle file of the panel, shown at once: .vtt, or else .srt.
        if (sub.isNotEmpty()) m.setSubtitleConfigurations(listOf(MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub))
            .setMimeType(if (sub.lowercase().substringBefore('?').endsWith(".srt")) MimeTypes.APPLICATION_SUBRIP else MimeTypes.TEXT_VTT)
            .setLanguage("ku").setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build()))
        p.setMediaItem(m.build())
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
        if (trailer) { finish(); return }
        VodData.save(this, it.key(ep), 1, 1)
        if (it.series && it.next && ep + 1 < it.eps.size && !it.locked(ep + 1)) { ep++; begin() } else finish()
    }

    private fun savePos() {
        val it = item ?: return
        if (trailer) return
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
                if (e.repeatCount == 0 && inIntro()) {
                    val to = item?.intro?.second ?: 0
                    p?.seekTo(to * 1000L); w?.evaluateJavascript("if(pl)pl.seekTo($to,true)", null); skip.visibility = View.GONE; return true
                }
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
