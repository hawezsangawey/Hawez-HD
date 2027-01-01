package com.hawez.iptv

import android.content.Context

// The page a film of YouTube is played in (VodPlayActivity.kt): YouTube's own player, with none of its bar. The page
// tells the app, by "H", when the film runs (the cover of VodBar.kt goes then) and where it is; the app asks it by "pl", "ccOn()" and "ccOff()".
// YouTube puts its subtitles on by itself for some viewers: here they are taken off whenever they come, until the
// viewer asks for them (the yellow key); then the Kurdish one is taken, or else the first there is.
object VodTube {
    fun page(c: Context, id: String, from: Long, speed: Float) =
        "<html><head>${YouTube.HEAD}<meta name=viewport content='width=device-width,initial-scale=1'><style>html,body,#p{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style></head><body><div id=p></div>" +
            "<script src='https://www.youtube.com/iframe_api'></script><script>var pl,cc=0;${YouTube.veil("H.up()")}" +
            "function has(){try{return (pl.getOptions()||[]).indexOf('captions')>=0}catch(e){return false}}" +
            "function ccOff(){cc=0;try{if(has())pl.setOption('captions','track',{});pl.unloadModule('captions')}catch(e){}}" +
            "function ccOn(){cc=1;try{pl.loadModule('captions')}catch(e){}var n=0,t=setInterval(function(){if(!cc){clearInterval(t);return}var l=[];try{l=pl.getOption('captions','tracklist')||[]}catch(e){}" +
            "if(l.length){clearInterval(t);var k=l.filter(function(x){return /^(ku|ckb)/.test(x.languageCode)})[0]||l[0];try{pl.setOption('captions','track',{languageCode:k.languageCode})}catch(e){}}" +
            "else if(++n>12){clearInterval(t);cc=0;H.none()}},400)}" +
            "function quiet(){if(!cc&&has())ccOff()}" +
            "function onYouTubeIframeAPIReady(){pl=new YT.Player('p',{width:'100%',height:'100%',videoId:'$id',playerVars:{autoplay:1,controls:0,disablekb:1,fs:0,iv_load_policy:3,rel:0,playsinline:1,${YouTube.who(c)},start:${from / 1000}}," +
            "events:{onReady:function(e){veil();e.target.setPlaybackRate($speed);e.target.playVideo()},onStateChange:function(e){H.st(e.data);if(e.data===1){quiet();setTimeout(quiet,700);setTimeout(quiet,2500)}if(e.data===0)H.end()},onApiChange:quiet,onError:function(e){H.err(e.data)}}})}" +
            "setInterval(function(){if(pl&&pl.getCurrentTime)H.at(pl.getCurrentTime(),pl.getDuration())},1000);</script></body></html>"
}
