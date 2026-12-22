package com.hawez.iptv

import android.annotation.SuppressLint
import android.app.Activity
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
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import coil.load
import java.util.Calendar

// «کەناڵی ٩٠٠» (N6, sample «سینەمای هەینی»): the films set in the panel's «کەناڵی ٩٠٠», each at its time, played
// as a live channel: whoever comes in late comes in where it is now, and nobody can go back or on. Opened by
// typing 900 (Remote.kt) or from the menu of Hawez VOD. At the bottom, the receiver's bar: 900, the poster, the
// name, now and next, how far it has gone, and the clock; OK or INFO shows it. Between two films, the next one
// and when. Back, ▲ or ▼ go back to the channels.
@OptIn(UnstableApi::class)
class VodLiveActivity : AppCompatActivity() {
    companion object {
        fun start(a: Activity) = a.startActivity(Intent(a, VodLiveActivity::class.java))
        private const val Y = 0xFFFFD400.toInt()
    }

    private val h = Handler(Looper.getMainLooper())
    private lateinit var root: FrameLayout
    private lateinit var stage: FrameLayout
    private lateinit var bar: LinearLayout
    private lateinit var poster: ImageView
    private lateinit var name: TextView
    private lateinit var line: TextView
    private lateinit var fill: View
    private lateinit var clock: TextView
    private lateinit var wait: TextView
    private var slots = emptyList<VodSlot>()
    private var skew = 0L
    private var on: VodSlot? = null
    private var player: ExoPlayer? = null
    private var web: WebView? = null
    private var gotAt = 0L
    private var ticks = 0

    private fun dp(v: Float) = (v * resources.displayMetrics.density).toInt()
    private fun now() = System.currentTimeMillis() + skew
    private fun hm(ms: Long): String = Calendar.getInstance().let { c -> c.timeInMillis = ms; String.format(java.util.Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)) }
    private fun item(s: VodSlot?) = if (s == null) null else VodData.items.firstOrNull { it.id == s.id }
    private fun title(s: VodSlot?): String {
        val it = item(s) ?: return ""
        return it.title + if (it.series) " · ئەڵقەی " + kurdishDigits((s!!.ep + 1).toString()) else ""
    }
    private fun text(sp: Float, c: Int, bold: Boolean) = TextView(this).also { t -> t.setTextColor(c); t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); if (bold) t.typeface = Typeface.DEFAULT_BOLD }

    // Every second: the clock and the line; every ten, whether another film should be on; every ten minutes, the list again.
    private val tick = object : Runnable { override fun run() {
        clock.text = hm(now())
        on?.let { s -> fill.layoutParams = (fill.layoutParams as FrameLayout.LayoutParams).also { m -> m.width = ((fill.parent as View).width * ((now() - s.at).toFloat() / (s.end - s.at)).coerceIn(0f, 1f)).toInt() } }
        if (++ticks % 10 == 0) pick()
        if (System.currentTimeMillis() - gotAt > 10 * 60_000L) fetch()
        h.postDelayed(this, 1000)
    } }
    private val hide = Runnable { bar.visibility = View.GONE }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        stage = FrameLayout(this)
        root.addView(stage, FrameLayout.LayoutParams(-1, -1))
        // Between two films: the H and the next one.
        wait = text(20f, Color.WHITE, true)
        wait.gravity = Gravity.CENTER
        wait.setLineSpacing(0f, 1.3f)
        wait.setCompoundDrawablesWithIntrinsicBounds(null, getDrawable(R.drawable.logo_h)?.also { d -> d.setBounds(0, 0, dp(90f), dp(90f)) }, null, null)
        wait.compoundDrawablePadding = dp(18f)
        root.addView(wait, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        // The bar, as in the sample: number, poster, name and now/next, the line, the clock.
        bar = LinearLayout(this)
        bar.layoutDirection = View.LAYOUT_DIRECTION_RTL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(26f), dp(16f), dp(26f), dp(16f))
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xF2172248.toInt(), 0xF20A1026.toInt())).also { g -> g.cornerRadius = dp(18f).toFloat(); g.setStroke(dp(1f), 0x4D78AAFF) }
        val num = text(34f, Y, true)
        num.text = "900"
        bar.addView(num)
        poster = ImageView(this)
        poster.scaleType = ImageView.ScaleType.CENTER_CROP
        poster.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xFF5B21B6.toInt(), 0xFFC084FC.toInt())).also { g -> g.cornerRadius = dp(10f).toFloat() }
        poster.clipToOutline = true
        bar.addView(poster, LinearLayout.LayoutParams(dp(96f), dp(60f)).also { m -> m.marginStart = dp(18f) })
        val mid = LinearLayout(this)
        mid.orientation = LinearLayout.VERTICAL
        mid.layoutDirection = View.LAYOUT_DIRECTION_RTL
        name = text(22f, Color.WHITE, true)
        line = text(13f, 0xFFC9D3EE.toInt(), false)
        val track = FrameLayout(this)
        track.background = GradientDrawable().also { g -> g.setColor(0x33FFFFFF); g.cornerRadius = dp(3f).toFloat() }
        fill = View(this)
        fill.background = GradientDrawable().also { g -> g.setColor(Y); g.cornerRadius = dp(3f).toFloat() }
        track.addView(fill, FrameLayout.LayoutParams(0, -1, Gravity.RIGHT))
        mid.addView(name)
        mid.addView(line, LinearLayout.LayoutParams(-2, -2).also { m -> m.topMargin = dp(2f) })
        mid.addView(track, LinearLayout.LayoutParams(-1, dp(5f)).also { m -> m.topMargin = dp(8f) })
        bar.addView(mid, LinearLayout.LayoutParams(0, -2, 1f).also { m -> m.marginStart = dp(18f); m.marginEnd = dp(30f) })
        clock = text(26f, Color.WHITE, true)
        bar.addView(clock)
        root.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).also { m -> m.setMargins(dp(24f), 0, dp(24f), dp(20f)) })
        setContentView(root)
        wait.text = "…"
        VodData.load(this, false, { if (gotAt == 0L) fetch() }, { why -> wait.text = why; Fonts.fit(wait) })
        h.post(tick)
    }

    private fun fetch() {
        gotAt = System.currentTimeMillis()
        VodData.sched(this) { l, s -> slots = l.sortedBy { it.at }; skew = s; on = null; pick() }
    }

    // The film that should be on now; when it is another than the one on, it starts, where it is now.
    private fun pick() {
        val t = now()
        val s = slots.lastOrNull { it.at <= t && t < it.end && item(it) != null }
        if (s != null && s === on) return
        if (s == null && on == null && wait.visibility == View.VISIBLE && wait.text != "…") { waiting(); return }
        on = s
        stopAll()
        if (s == null) { waiting(); show(); return }
        val it = item(s)!!
        val i = if (it.series) s.ep.coerceIn(0, it.eps.size - 1) else 0
        if (it.locked(i)) { wait.text = title(s) + "\n\nئەم فیلمە تەنها بۆ 💎 Premiumـە"; wait.visibility = View.VISIBLE; Fonts.fit(wait); show(); return }
        wait.visibility = View.GONE
        val link = it.link(i)
        val from = (t - s.at).coerceAtLeast(0L)
        if (link.startsWith("yt:")) youtube(link.removePrefix("yt:"), from) else media(link, from)
        show()
    }

    // Nothing on now: the next one, and at what time.
    private fun waiting() {
        val t = now()
        val n = slots.firstOrNull { it.at > t && item(it) != null }
        wait.text = if (n == null) "کەناڵی ٩٠٠ · سینەمای Hawez\nئێستا هیچ فیلمێک لە خشتەدا نییە" else "دواتر لە کەناڵی ٩٠٠\n" + title(n) + "\nکاتژمێر " + hm(n.at)
        wait.visibility = View.VISIBLE
        Fonts.fit(wait)
    }

    private fun show() {
        val s = on
        val n = slots.firstOrNull { it.at >= (s?.end ?: now()) && item(it) != null }
        name.text = if (s != null) title(s) else "سینەمای Hawez"
        line.text = (if (s != null) "ئێستا: " + title(s) + " · " + hm(s.at) + " – " + hm(s.end) else "ئێستا: هیچ") + if (n != null) " · دواتر: " + title(n) + " " + hm(n.at) else ""
        val p = item(s)?.poster ?: ""
        if (p.isNotEmpty()) poster.load(p) else poster.setImageDrawable(null)
        Fonts.fit(name); Fonts.fit(line)
        bar.visibility = View.VISIBLE
        h.removeCallbacks(hide)
        h.postDelayed(hide, 6000)
    }

    private fun media(link: String, from: Long) {
        val ds = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent("Mozilla/5.0")
        val p = ExoPlayer.Builder(this).setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(DefaultDataSource.Factory(this, ds))).build()
        p.addListener(object : Player.Listener {
            // Shorter than its time in the list: the rest of its time waits for the next one.
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) { stopAll(); waiting() } }
        })
        val v = PlayerView(this)
        v.player = p
        v.useController = false
        stage.addView(v, FrameLayout.LayoutParams(-1, -1))
        p.setMediaItem(MediaItem.fromUri(link))
        if (from > 0) p.seekTo(from)
        p.prepare()
        p.playWhenReady = true
        player = p
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun youtube(id: String, from: Long) {
        val w = WebView(this)
        w.setBackgroundColor(Color.BLACK)
        w.settings.javaScriptEnabled = true
        w.settings.mediaPlaybackRequiresUserGesture = false
        w.webChromeClient = WebChromeClient()
        w.isFocusable = false
        w.addJavascriptInterface(object { @JavascriptInterface fun err(code: Int) { h.post { Toastish.say(this@VodLiveActivity, YouTube.why(code)) } }
            @JavascriptInterface fun end() { h.post { stopAll(); waiting() } } }, "H")
        val html = "<html><head>${YouTube.HEAD}<meta name=viewport content='width=device-width,initial-scale=1'><style>html,body,#p{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style></head><body><div id=p></div>" +
            "<script src='https://www.youtube.com/iframe_api'></script><script>" +
            "function onYouTubeIframeAPIReady(){new YT.Player('p',{width:'100%',height:'100%',videoId:'$id',playerVars:{autoplay:1,controls:0,disablekb:1,rel:0,playsinline:1,${YouTube.who(this)},start:${from / 1000}}," +
            "events:{onReady:function(e){e.target.playVideo()},onStateChange:function(e){if(e.data===0)H.end()},onError:function(e){H.err(e.data)}}})}</script></body></html>"
        w.loadDataWithBaseURL(YouTube.site(this), html, "text/html", "utf-8", null)
        stage.addView(w, FrameLayout.LayoutParams(-1, -1))
        web = w
    }

    private fun stopAll() {
        player?.release()
        player = null
        web?.destroy()
        web = null
        stage.removeAllViews()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(e)
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_INFO -> { show(); return true }
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_CHANNEL_DOWN -> { finish(); return true }
            // A channel: no going back or on.
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> return true
        }
        return super.dispatchKeyEvent(e)
    }

    override fun onPause() {
        super.onPause()
        if (isFinishing) return
        stopAll()
        on = null
    }

    override fun onResume() {
        super.onResume()
        if (gotAt > 0 && on == null) pick()
    }

    override fun onDestroy() {
        h.removeCallbacksAndMessages(null)
        stopAll()
        super.onDestroy()
    }
}
