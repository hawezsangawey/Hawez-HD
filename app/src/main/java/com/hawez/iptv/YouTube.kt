package com.hawez.iptv

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ImageView
import coil.load
import java.net.HttpURLConnection
import java.net.URL

// A channel whose link is on YouTube (a live or a video): played in YouTube's own player, in a web page over the
// picture, as YouTube asks of an app. YouTube wants to be told which app shows its player: the page is given the
// app's id as its address (https://com.hawez.iptv), which goes to YouTube as the Referer. Without it, or with another
// site's name, YouTube answers "error 153" or "152". Hawez VOD's own YouTube pages (VodPlayActivity.kt,
// VodLiveActivity.kt) take their address and words from here too.
// Links: youtube.com/watch?v=ID, /live/ID, /embed/ID, /shorts/ID, youtu.be/ID, and a channel's live page
// (youtube.com/@name/live, /channel/UC…/live), whose live of now is looked up each time.
// A playlist (youtube.com/playlist?list=PL…) is a channel that never ends: its videos one after another, and from the
// first again. A video that may not be shown here is passed over. On each device it goes on from where it was left.
// Several playlists in one channel (the others written as its backup links): a video of the first, one of the second, one
// of the third and so on, then the next of each. Every list keeps its own order, and goes round by itself when it is over.
// Only what its owner lets be shown elsewhere (Embed) plays; for the rest the viewer is told why.
object YouTube {
    private val main = Handler(Looper.getMainLooper())
    private val ids = listOf(
        Regex("^https?://(?:www\\.|m\\.)?youtube(?:-nocookie)?\\.com/(?:live|embed|shorts|v)/([A-Za-z0-9_-]{11})(?![A-Za-z0-9_-])", RegexOption.IGNORE_CASE),
        Regex("^https?://(?:www\\.|m\\.)?youtube\\.com/watch\\?(?:.*&)?v=([A-Za-z0-9_-]{11})", RegexOption.IGNORE_CASE),
        Regex("^https?://youtu\\.be/([A-Za-z0-9_-]{11})", RegexOption.IGNORE_CASE))
    private val live = Regex("^https?://(?:www\\.|m\\.)?youtube\\.com/(?:@[^/?#]+|channel/[^/?#]+|c/[^/?#]+|user/[^/?#]+)(?:/live)?/?(?:[?#].*)?$", RegexOption.IGNORE_CASE)
    private val lists = Regex("^https?://(?:www\\.|m\\.)?youtube\\.com/playlist\\?(?:.*&)?list=((?:PL|UU|OL|FL|EC)[A-Za-z0-9_-]{8,})", RegexOption.IGNORE_CASE)
    private var box: FrameLayout? = null
    private var web: WebView? = null
    private var cover: View? = null
    // Which playing this is: an answer that comes late, for a channel left meanwhile, is let go.
    private var turn = 0

    // The address the page is given: the app's id, as YouTube asks for it.
    fun site(c: Context) = "https://" + c.packageName

    // The page's own words for YouTube: who shows the player.
    fun who(c: Context) = "origin:'${site(c)}',widget_referrer:'${site(c)}'"
    const val HEAD = "<meta name=referrer content=strict-origin-when-cross-origin>"

    // While YouTube's player gets ready (its first picture, its big button, its wheel) the app's own cover stands over
    // it. The page calls veil(1) when a video is to begin and "call" when it runs (its time moves on); after seven
    // seconds the cover goes anyway, so that an advert or a slow line is never hidden for long.
    fun veil(call: String) = "var vl=1,v0=-1,vn=0,vt=0;function veil(){vl=1;v0=-1;vn=0;vt=Date.now()}function seen(){vl=0;$call}" +
        "setInterval(function(){if(!vl||!vt||!pl||!pl.getPlayerState)return;if(Date.now()-vt>7000){seen();return}if(pl.getPlayerState()!==1)return;" +
        "var t=pl.getCurrentTime();if(v0>=0&&t>v0&&t-v0<1&&++vn>3)seen();v0=t},200);"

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

    private fun list(link: String): String? = lists.find(link.trim())?.groupValues?.get(1)

    fun of(link: String) = id(link) != null || list(link) != null || live.matches(link.trim()) || ("youtube" in link && ofChannel(link) != null)

    // The playlists of a channel, when it has more than one and "link" is its own first link (a backup link plays alone).
    private fun mix(a: Activity, link: String): List<String> {
        val c = (a as? PlayerScreen)?.onAir() ?: return emptyList()
        if (c.url != link || list(link) == null) return emptyList()
        return (listOf(link) + c.alts).mapNotNull { list(it) }.distinct().takeIf { it.size > 1 } ?: emptyList()
    }

    // Plays it in "over", under "below" (the channel's card). "done" is told null when it plays, or why it did not.
    fun play(a: Activity, over: ViewGroup, below: View, link: String, done: (String?) -> Unit) {
        stop()
        val mine = turn
        val all = mix(a, link)
        if (all.isNotEmpty()) { open(a, over, below, "m" + all.joinToString(",").hashCode(), mine, done, true, all); return }
        val known = id(link) ?: list(link)
        if (known != null) { open(a, over, below, known, mine, done, id(link) == null); return }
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
    private fun open(a: Activity, over: ViewGroup, below: View, id: String, mine: Int, done: (String?) -> Unit, many: Boolean = false, all: List<String> = emptyList()) {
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
        val p = a.applicationContext.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        // What videos the mixed playlists hold, kept for half a day, so that the channel opens at once.
        val kept = a.applicationContext.getSharedPreferences("yt_mix", Context.MODE_PRIVATE)
        w.addJavascriptInterface(object {
            @JavascriptInterface fun on() { main.post { tell(null) } }
            @JavascriptInterface fun err(code: Int) { main.post { told = false; tell(why(code)) } }
            @JavascriptInterface fun veil(on: Boolean) { main.post { if (mine == turn) cover?.visibility = if (on) View.VISIBLE else View.GONE } }
            // Where a playlist is: its video, and the second of it.
            @JavascriptInterface fun at(i: Int, s: Int) { p.edit().putString("yt_at_$id", "$i,$s").apply() }
            // The videos of a mix; "full" when every list answered (else it is asked again sooner).
            @JavascriptInterface fun keep(v: String, full: Boolean) {
                kept.edit().putString(id, v).putLong("$id.t", System.currentTimeMillis() + (if (full) 12 else 1) * 3_600_000L).apply()
            }
        }, "H")
        // The remote stays the app's, and so does a touch (it opens the list).
        val b = object : FrameLayout(a) {
            override fun onInterceptTouchEvent(e: MotionEvent) = true
        }
        b.setBackgroundColor(Color.BLACK)
        b.addView(w, FrameLayout.LayoutParams(-1, -1))
        // The cover: the channel's logo on black.
        cover = FrameLayout(a).also { v ->
            v.setBackgroundColor(Color.BLACK)
            val logo = (a as? PlayerScreen)?.onAir()?.logo ?: ""
            val side = (110 * a.resources.displayMetrics.density).toInt()
            if (logo.isNotEmpty()) v.addView(ImageView(a).also { it.load(logo) }, FrameLayout.LayoutParams(side, side, Gravity.CENTER))
            b.addView(v, FrameLayout.LayoutParams(-1, -1))
        }
        // Over the picture of the other channels, but under the owner's logo, the Hawez mark and the info bar.
        val tv = over.findViewById<View>(R.id.player)
        val radio = over.findViewById<View>(R.id.radioBox)
        val at = if (radio != null) over.indexOfChild(radio) + 2 else over.indexOfChild(below)
        over.addView(b, if (at in 0..over.childCount) at else over.childCount, ViewGroup.LayoutParams(-1, -1))
        // With the religious shoulder on (Shoulder.kt) the picture is smaller, in its corner: so is this.
        if (tv != null) {
            b.pivotX = 0f
            b.pivotY = 0f
            b.scaleX = tv.scaleX
            b.scaleY = tv.scaleY
            b.translationX = tv.translationX
            b.translationY = tv.translationY
        }
        box = b
        web = w
        val left = (p.getString("yt_at_$id", "") ?: "").split(',').mapNotNull { it.toIntOrNull() }
        val html = "<html><head>$HEAD<meta name=viewport content='width=device-width,initial-scale=1'><style>html,body,#p{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style></head><body><div id=p></div>" +
            // YouTube's own subtitles, which it puts on by itself for some viewers, are taken off.
            "<script>var pl;${veil("H.veil(false)")}function quiet(){try{if((pl.getOptions()||[]).indexOf('captions')>=0){pl.setOption('captions','track',{});pl.unloadModule('captions')}}catch(e){}}" +
            (if (all.isNotEmpty()) mixed(all, known(kept, id), left.getOrElse(0) { 0 }, left.getOrElse(1) { 0 }) else if (many) listed(id, left.getOrElse(0) { 0 }, left.getOrElse(1) { 0 }) else "function first(){pl.playVideo()}function over(){pl.seekTo(0,true);pl.playVideo()}function good(){}function bad(c){H.err(c)}") +
            "function onYouTubeIframeAPIReady(){pl=new YT.Player('p',{width:'100%',height:'100%'${if (many) "" else ",videoId:'$id'"}," +
            "playerVars:{autoplay:1,controls:0,disablekb:1,rel:0,playsinline:1,${who(a)}},events:{onReady:function(){veil();first()}," +
            "onStateChange:function(e){if(e.data===1||e.data===3)H.on();if(e.data===1){good();quiet();setTimeout(quiet,1500)}if(e.data===0){H.veil(true);veil();over()}},onApiChange:quiet,onError:function(e){bad(e.data)}}})}</script>" +
            "<script src='https://www.youtube.com/iframe_api'></script></body></html>"
        w.loadDataWithBaseURL(site(a), html, "text/html", "utf-8", null)
        // Nothing at all after a while (no line, or YouTube is not reached).
        main.postDelayed({ tell("YouTube وەڵامی نەدایەوە") }, 45_000)
    }

    // The kept videos of a mix, or "[]" when there are none or they are old.
    private fun known(p: android.content.SharedPreferences, id: String): String {
        val far = p.getLong("$id.t", 0L) - System.currentTimeMillis()
        val v = p.getString(id, "") ?: ""
        return if (far in 1..12 * 3_600_000L && Regex("[\\[\\]\",A-Za-z0-9_-]+").matches(v)) v else "[]"
    }

    // What the page does for several playlists: asks YouTube for the videos of each ("V"), then plays them in turn. "n"
    // counts the videos played: it says whose turn it is, and which video of that list.
    private fun mixed(all: List<String>, known: String, n: Int, s: Int) =
        "var L=[${all.joinToString(",") { "'$it'" }}],V=$known,n=$n,bads=0,was='',busy=0,on=0;" +
            "function first(){if(V.length)go($s);else ask(0)}" +
            "function ask(k){if(k>=L.length){busy=0;if(!V.length){H.err(2);return}H.keep(JSON.stringify(V),V.length===L.length);go($s);return}" +
            // The cover stays while the lists are asked for: nothing plays yet.
            "busy=1;vt=0;var t=0;pl.cuePlaylist({listType:'playlist',list:L[k]});" +
            "var w=setInterval(function(){var g=null;try{g=pl.getPlaylist()}catch(e){}" +
            // Until the new list is in, the player still names the one before it.
            "if(g&&g.length&&g.join()!==was){was=g.join();V.push(g.slice())}else if(++t<24)return;clearInterval(w);ask(k+1)},250)}" +
            "function go(s){var a=V[n%V.length];on=0;H.veil(true);veil();pl.loadVideoById({videoId:a[Math.floor(n/V.length)%a.length],startSeconds:s||0})}" +
            "function good(){on=1;bads=0}" +
            // Once for each video, and only for one that has played.
            "function over(){if(busy||!on)return;n++;go(0)}" +
            "function bad(c){if(busy)return;if(++bads>12){H.err(c);return}n++;setTimeout(function(){go(0)},600)}" +
            "setInterval(function(){if(!busy&&pl&&pl.getPlayerState&&pl.getPlayerState()===1)H.at(n,Math.floor(pl.getCurrentTime()))},10000);"

    // What the page does for a playlist: begins at its video "i", second "s"; goes round when it is over; passes over a
    // video that does not play, and gives up only when many one after another do not; and tells where it is.
    private fun listed(id: String, i: Int, s: Int) =
        "var bads=0,ok=0;function size(){try{return (pl.getPlaylist()||[]).length}catch(e){return 0}}" +
            "function start(i,s){pl.loadPlaylist({listType:'playlist',list:'$id',index:i,startSeconds:s})}" +
            // The list may have grown shorter since: then from its first.
            "function first(){start($i,$s);if($i>0)setTimeout(function(){if(!ok)start(0,0)},12000)}" +
            "function next(){var n=size(),k=pl.getPlaylistIndex();if(n&&k>=n-1)pl.playVideoAt(0);else pl.nextVideo()}" +
            "function good(){ok=1;bads=0;try{pl.setLoop(true)}catch(e){}}" +
            // YouTube goes on by itself; only when it has stood still at the end is it moved.
            "function over(){setTimeout(function(){if(pl.getPlayerState()===0)next()},2500)}" +
            "function bad(c){bads++;var n=size();if(c===2&&!n||bads>(n?Math.min(n,8):0)){H.err(c);return}setTimeout(next,600)}" +
            "setInterval(function(){if(pl&&pl.getPlayerState&&pl.getPlayerState()===1)H.at(pl.getPlaylistIndex(),Math.floor(pl.getCurrentTime()))},10000);"

    // Stops the picture for a while, or lets it go (PlayerScreen.hold).
    fun hold(on: Boolean) { web?.evaluateJavascript(if (on) "if(pl&&pl.pauseVideo)pl.pauseVideo()" else "if(pl&&pl.playVideo)pl.playVideo()", null) }

    fun stop() {
        turn++
        box?.let { (it.parent as? ViewGroup)?.removeView(it); it.removeAllViews() }
        box = null
        cover = null
        web?.destroy()
        web = null
    }
}
