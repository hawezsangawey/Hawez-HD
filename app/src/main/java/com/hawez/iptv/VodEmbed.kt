package com.hawez.iptv

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.view.MotionEvent
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient

// A film of Hawez VOD shown by the player of the site it is on, as the site's own «Embed» page gives it, for sites
// that agreed to it (now: Rashaba, https://rashaba.com/e/<number>; the server lets no other through, vod.js). The
// page stays whole, with its adverts: nothing of it is hidden or taken out, and the film's own address is never read.
// What this adds is the remote: VodPlayActivity.kt speaks to the page as to YouTube's ("pl", and back by "H"), and
// here "pl" is the page's video. While an advert runs, ◀ ▶ do nothing and OK presses its «Skip Ad» when it is there.
object VodEmbed {
    private val page = Regex("^https://(?:www\\.)?rashaba\\.com/e/\\d{1,10}/?$", RegexOption.IGNORE_CASE)

    fun of(link: String) = page.matches(link.trim())

    // Opens the page in "w"; "bad" when it cannot be had.
    fun open(w: WebView, link: String, from: Long, speed: Float, bad: () -> Unit) {
        w.settings.domStorageEnabled = true
        w.addJavascriptInterface(object { @JavascriptInterface fun tap() { w.post { press(w) } } }, "HE")
        w.webViewClient = object : WebViewClient() {
            // The film's page is not left for another site (an advert that opens one by itself).
            private fun away(u: Uri): Boolean { val h = u.host ?: ""; return h != "rashaba.com" && !h.endsWith(".rashaba.com") }
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = r.isForMainFrame && away(r.url)
            @Deprecated("Android 6 and older")
            override fun shouldOverrideUrlLoading(v: WebView, url: String) = away(Uri.parse(url))
            override fun onPageFinished(v: WebView, url: String) { v.evaluateJavascript(script(from, speed), null) }
            @Deprecated("The newer one comes here too, for the page itself")
            override fun onReceivedError(v: WebView, code: Int, why: String?, url: String?) = bad()
            override fun onReceivedHttpError(v: WebView, r: WebResourceRequest, a: WebResourceResponse) { if (r.isForMainFrame) bad() }
        }
        // As with YouTube (YouTube.kt): the site is told which app shows it.
        w.loadUrl(link.trim(), mapOf("Referer" to YouTube.site(w.context) + "/"))
        // A page whose adverts are slow to come is not waited for to its end.
        for (t in listOf(4000L, 9000L)) w.postDelayed({ try { w.evaluateJavascript(script(from, speed), null) } catch (_: Exception) {} }, t)
    }

    // A finger in the middle of the page: its start button.
    private fun press(w: WebView) {
        val t = SystemClock.uptimeMillis()
        for ((kind, at) in listOf(MotionEvent.ACTION_DOWN to t, MotionEvent.ACTION_UP to t + 60)) {
            val e = MotionEvent.obtain(t, at, kind, w.width / 2f, w.height / 2f, 0)
            w.onTouchEvent(e)
            e.recycle()
        }
    }

    // Under two minutes, or with «Skip Ad» beside it, a video is an advert; the longest one to be seen is the film.
    private fun script(from: Long, speed: Float) =
        "(function(){if(window.hzpl)return;var from=${from / 1000},sp=$speed,begun=0,done=0,up=0,st=-1,taps=0,t0=Date.now(),idle=Date.now(),k=0;" +
            "function vis(e){var r=e.getBoundingClientRect(),c=getComputedStyle(e);return r.width>1&&r.height>1&&c.visibility!=='hidden'&&c.display!=='none'&&+c.opacity>0.05}" +
            "function all(){return [].slice.call(document.querySelectorAll('video'))}" +
            "function film(){var a=all(),l=a.filter(vis);return (l.length?l:a).sort(function(x,y){return (y.duration||0)-(x.duration||0)})[0]||null}" +
            "function skip(){var l=document.querySelectorAll('button,a,[role=button],div,span');for(var i=0;i<l.length;i++){var t=(l[i].textContent||'').trim();" +
            "if(t.length<30&&/skip\\s*ad/i.test(t)&&vis(l[i])&&!l[i].querySelector('button,a'))return l[i]}return null}" +
            "function big(v){return v&&v.duration>=120&&!skip()}" +
            "function play(v){try{var p=v.play();if(p&&p.catch)p.catch(function(){})}catch(e){}}" +
            "window.hzpl={getPlayerState:function(){return st}," +
            "seekTo:function(t){var v=film();if(big(v))v.currentTime=t},playVideo:function(){var v=film();if(!v)HE.tap();else if(!all().some(function(x){return x!==v&&!x.paused&&!x.ended}))play(v)}," +
            "pauseVideo:function(){var v=film();if(v)v.pause()},setPlaybackRate:function(x){sp=x;var v=film();if(big(v))v.playbackRate=x}," +
            "skip:function(){var s=skip();st=-9;if(!s)return false;s.click();return true}};" +
            "setInterval(function(){k++;var v=film(),now=Date.now(),run=all().some(function(x){return !x.paused&&!x.ended});" +
            "if(!up&&((run&&v&&v.currentTime>0.4)||now-t0>7000)){up=1;H.up()}" +
            // Nothing began by itself: the page's own start button, as a finger would.
            "if(run||begun||skip())idle=now;else if(taps<3&&now-idle>3500){taps++;idle=now;HE.tap()}" +
            "if(!v)return;var s=v.ended?0:v.paused?2:1;if(s!==st&&s){st=s;H.st(s)}if(!big(v))return;" +
            "if(!begun&&s===1){begun=1;v.muted=false;if(!v.volume)v.volume=1;if(sp!==1)v.playbackRate=sp;if(from>5&&from<v.duration-5)v.currentTime=from}" +
            "if(begun&&k%2===0)H.at(v.currentTime,isFinite(v.duration)?v.duration:0);" +
            "if(begun&&v.ended&&!done){done=1;H.end()}},500)})()"
}
