package com.hawez.iptv

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import java.net.HttpURLConnection
import java.net.URL

// A channel whose link is on YouTube (a live or a video): played in YouTube's own player, in a web page over the
// picture, as YouTube asks of an app. YouTube wants to be told which app shows its player: the page is given the
// app's id as its address (https://com.hawez.iptv), which goes to YouTube as the Referer. Without it, or with another
// site's name, YouTube answers "error 153" or "152". Hawez VOD's own YouTube pages (VodPlayActivity.kt,
// VodLiveActivity.kt) take their address and words from here too.
// Links: youtube.com/watch?v=ID, /live/ID, /embed/ID, /shorts/ID, youtu.be/ID, and a channel's live page
// (youtube.com/@name/live, /channel/UC…/live), whose live of now is looked up each time.
// Only what its owner lets be shown elsewhere (Embed) plays; for the rest the viewer is told why.
object YouTube {
    private val main = Handler(Looper.getMainLooper())
    private val ids = listOf(
        Regex("^https?://(?:www\\.|m\\.)?youtube(?:-nocookie)?\\.com/(?:live|embed|shorts|v)/([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])", RegexOption.IGNORE_CASE),
        Regex("^https?://(?:www\\.|m\\.)?youtube\\.com/watch\\?(?:.*&)?v=([A-Za-z0-9_-]{11})", RegexOption.IGNORE_CASE),
        Regex("^https?://youtu\\.be/([A-Za-z0-9_-]{11})", RegexOption.IGNORE_CASE))
    private val live = Regex("^https?://(?:www\\.|m\\.)?youtube\\.com/(?:@[^/?#]+|channel/[^/?#]+|c/[^/?#]+|user/[^/?#]+)(?:/live)?/?(?:[?#].*)?$", RegexOption.IGNORE_CASE)
    private var box: FrameLayout? = null
    private var web: WebView? = null
    // Which playing this is: an answer that comes late, for a channel left meanwhile, is let go.
    private var turn = 0

    // The address the page is given: the app's id, as YouTube asks for it.
    fun site(c: Context) = "https://" + c.packageName

    // The page's own words for YouTube: who shows the player.
    fun who(c: Context) = "origin:'${site(c)}',widget_referrer:'${site(c)}'"
    const val HEAD = "<meta name=referrer content=strict-origin-when-cross-origin>"

    // Why YouTube did not play a video, from the number it gives.
    fun why(code: Int) = when (code) {
        100 -> "ئەم ڤیدیۆیە سڕاوەتەوە یان تایبەتە"
        101, 150 -> "خاوەنی ئەم ڤیدیۆیە ڕێگە نادات لە دەرەوەی YouTube پەخش بکرێت"
        2 -> "لینکی YouTube هەڵەیە"
        0 -> "ئەم کەناڵەی YouTube ئێستا پەخشی ڕاستەوخۆی نییە"
        else -> "YouTube ڤیدیۆکەی نەکردەوە ($code)"
    }

    fun id(link: String): String? = ids.firstNotNullOfOrNull { it.find(link.trim())?.groupValues?.get(1) }?.takeIf { it != "live_stream" }

    // A channel's live as YouTube's own embed address names it: /embed/live_stream?channel=UC…
    private fun ofChannel(link: String) = Regex("/live_stream\\?(?:.*&)?channel=([A-Za-z0-9_-]+)").find(link)?.groupValues?.get(1)

    fun of(link: String) = id(link) != null || live.matches(link.trim()) || ("youtube" in link && ofChannel(link) != null)

    // Plays it in "over", under "below" (the channel's card). "done" is told null when it plays, or why it did not.
    fun play(a: Activity, over: ViewGroup, below: View, link: String, done: (String?) -> Unit) {
        stop()
        val mine = turn
        val known = id(link)
        if (known != null) { open(a, over, below, known, mine, done); return }
        Thread {
            val found = try { now(link.trim()) } catch (_: Exception) { null }
            main.post {
                if (mine != turn || a.isFinishing) return@post
                if (found != null) open(a, over, below, found, mine, done) else done(why(0))
            }
        }.start()
    }

    // The live a channel's page shows now: the page names it as its own address.
    private fun now(link: String): String? {
        val base = ofChannel(link)?.let { "https://www.youtube.com/channel/$it" } ?: link.substringBefore('?').substringBefore('#').trimEnd('/')
        val k = URL(if (base.endsWith("/live", true)) base else "$base/live").openConnection() as HttpURLConnection
        k.connectTimeout = 10000
        k.readTimeout = 10000
        k.setRequestProperty("User-Agent", Embed.UA)
        k.setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        try {
            if (k.responseCode >= 400) return null
            val t = k.inputStream.bufferedReader().use { it.readText() }
            return liveIn(t)
        } finally { k.disconnect() }
    }

    fun liveIn(page: String): String? =
        Regex("<link rel=\"canonical\" href=\"https://www\\.youtube\\.com/watch\\?v=([A-Za-z0-9_-]{11})\"").find(page)?.groupValues?.get(1)

    @SuppressLint("SetJavaScriptEnabled")
    private fun open(a: Activity, over: ViewGroup, below: View, id: String, mine: Int, done: (String?) -> Unit) {
        var told = false
        fun tell(bad: String?) { if (!told && mine == turn) { told = true; done(bad) } }
        // A television with no web view cannot play it.
        val w = try { WebView(a) } catch (_: Throwable) { tell("ئەم ئامێرە WebView ـی نییە"); return }
        w.setBackgroundColor(Color.BLACK)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.mediaPlaybackRequiresUserGesture = false
        w.webChromeClient = WebChromeClient()
        w.isFocusable = false
        w.keepScreenOn = true
        w.addJavascriptInterface(object {
            @JavascriptInterface fun on() { main.post { tell(null) } }
            @JavascriptInterface fun err(code: Int) { main.post { told = false; tell(why(code)) } }
        }, "H")
        // The remote stays the app's, and so does a touch (it opens the list).
        val b = object : FrameLayout(a) {
            override fun onInterceptTouchEvent(e: MotionEvent) = true
        }
        b.setBackgroundColor(Color.BLACK)
        b.addView(w, FrameLayout.LayoutParams(-1, -1))
        val at = over.indexOfChild(below)
        over.addView(b, if (at >= 0) at else over.childCount, ViewGroup.LayoutParams(-1, -1))
        box = b
        web = w
        val html = "<html><head>$HEAD<meta name=viewport content='width=device-width,initial-scale=1'><style>html,body,#p{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style></head><body><div id=p></div>" +
            "<script>var pl;function onYouTubeIframeAPIReady(){pl=new YT.Player('p',{width:'100%',height:'100%',videoId:'$id'," +
            "playerVars:{autoplay:1,controls:0,disablekb:1,rel:0,playsinline:1,${who(a)}},events:{onReady:function(e){e.target.playVideo()}," +
            "onStateChange:function(e){if(e.data===1||e.data===3)H.on();if(e.data===0){pl.seekTo(0,true);pl.playVideo()}},onError:function(e){H.err(e.data)}}})}</script>" +
            "<script src='https://www.youtube.com/iframe_api'></script></body></html>"
        w.loadDataWithBaseURL(site(a), html, "text/html", "utf-8", null)
        // Nothing at all after a while (no line, or YouTube is not reached).
        main.postDelayed({ tell("YouTube وەڵامی نەدایەوە") }, 45_000)
    }

    // Stops the picture for a while, or lets it go (PlayerScreen.hold).
    fun hold(on: Boolean) { web?.evaluateJavascript(if (on) "if(pl&&pl.pauseVideo)pl.pauseVideo()" else "if(pl&&pl.playVideo)pl.playVideo()", null) }

    fun stop() {
        turn++
        box?.let { (it.parent as? ViewGroup)?.removeView(it); it.removeAllViews() }
        box = null
        web?.destroy()
        web = null
    }
}
