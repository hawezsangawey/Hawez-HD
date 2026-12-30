package com.hawez.iptv

import android.app.Activity
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.widget.LinearLayout
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.lang.ref.WeakReference
import java.util.Calendar
import java.util.Locale

// «IP Audio»: the picture of the channel with the sound of a radio of the list: Quran Kurdish, Quran English, a commentary. The
// radios the owner puts under a category named "IP Audio" in the panel stand first, the others after them. The channel's own sound is
// off, or low behind it. ◀ ▶ bring the sound later or sooner, to fit a commentary to its picture. It ends when the channel
// is changed or the screen is left. Opened from the plugins (Plug.kt) and from the window of the sound (Tracks.kt).
@OptIn(UnstableApi::class)
object PlugAudio {
    const val GROUP = "IP Audio"
    private val main = Handler(Looper.getMainLooper())
    private var player: ExoPlayer? = null
    private var screen: WeakReference<PlayerScreen>? = null
    // The channel's player and link it was put over.
    private var over: ExoPlayer? = null
    private var link = ""
    var now: Channel? = null
        private set
    // How much of the channel's own sound stays, and how much later than it came the other is heard (ms).
    private var under = 0f
    private var late = 0

    private fun sources(a: MainActivity): List<Channel> {
        val l = a.master.filter { isRadio(it) && Lock.lets(a, it) && !YouTube.of(it.url) && !Embed.of(it.url) && !Premium.locked(it.url) }
        val (own, rest) = l.partition { it.group.trim().equals(GROUP, true) || "quran" in it.name.lowercase() || "قورئان" in it.name || "قرآن" in it.name }
        return own + rest
    }

    // While it plays: the channel's sound is kept low (another part may have given it back), the other is silent during the
    // app's own call to prayer, and all ends with the channel.
    private val tick = object : Runnable {
        override fun run() {
            val a = screen?.get()
            val e = a?.exo()
            if (e == null || e !== over || a.onAir()?.url != link || Quiet.held || Guard.found(a) != null) { stop(); return }
            if (e.volume > under) e.volume = under
            player?.volume = if (praying(a)) 0f else 1f
            main.postDelayed(this, 1000)
        }
    }

    private fun praying(a: Activity): Boolean {
        if (PrayerAlert.mode(a) != 2 && !PrayerAlert.hush(a)) return false
        val c = Calendar.getInstance()
        val m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
        return Prayer.times(a, c).any { m - it in 0..2 }
    }

    private fun start(a: MainActivity, c: Channel) {
        stop()
        val e = a.exo() ?: return
        val on = a.onAir() ?: return
        if (YouTube.of(on.url)) { a.say("لەسەر کەناڵی YouTube کار ناکات"); return }
        if (Guard.found(a) != null) return
        val ds = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent(c.agent.ifEmpty { "Mozilla/5.0" })
        if (c.referer.isNotEmpty()) ds.setDefaultRequestProperties(mapOf("Referer" to c.referer))
        val p = ExoPlayer.Builder(a)
            .setMediaSourceFactory(DefaultMediaSourceFactory(a).setDataSourceFactory(DefaultDataSource.Factory(a, ds)).setDrmSessionManagerProvider(DrmPicker(ds)))
            .build()
        p.trackSelectionParameters = p.trackSelectionParameters.buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build()
        val links = (listOf(c.url) + c.alts).iterator()
        var at = links.next()
        fun give(l: String) { p.setMediaItem(mediaItem(l, c)); p.prepare() }
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (player !== p) return
                if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) { p.seekToDefaultPosition(); p.prepare(); return }
                if (Kinds.retry(error, at, c) { if (player === p) give(it) }) return
                if (links.hasNext()) { at = links.next(); give(at) } else { stop(); a.say("${c.name}: ئێستا کار ناکات") }
            }
            // The channel is made low only when the other is there, so there is no silence between.
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_READY && player === p) { main.removeCallbacks(tick); tick.run() }
            }
        })
        player = p
        now = c
        over = e
        link = on.url
        late = 0
        screen = WeakReference(a)
        give(at)
        p.playWhenReady = true
        main.postDelayed(tick, 12_000)
        a.say("🎧 ${c.name}")
    }

    fun stop() {
        main.removeCallbacks(tick)
        main.removeCallbacks(go)
        val had = player != null
        player?.release()
        player = null
        now = null
        // The channel's own sound back, when it is still the same player.
        if (had) screen?.get()?.exo()?.let { if (it === over) it.volume = 1f }
        over = null
    }

    private val go = Runnable { player?.playWhenReady = true }

    // Half a second later: it waits; half a second sooner: it leaps within what is already there.
    private fun move(ms: Int): Boolean {
        val p = player ?: return false
        // A radio in one piece cannot leap: it is opened again, at what is on air now.
        if (ms < 0 && !p.isCurrentMediaItemSeekable) { if (late <= 0) return false; p.stop(); p.prepare(); late = 0; return true }
        if (ms < 0 && p.totalBufferedDuration < -ms + 300) return false
        if (ms > 0) { p.playWhenReady = false; main.removeCallbacks(go); main.postDelayed(go, ms.toLong()) } else p.seekTo(p.currentPosition - ms)
        late += ms
        return true
    }

    fun show(a: MainActivity) {
        val w = RxWin(a, "IP Audio · دەنگی دەرەوە", a.onAir()?.name ?: "", .5f, listOf(RxWin.NONE to "OK هەڵبژاردن", RxWin.NONE to "◀ ▶ کاتی دەنگ", RxWin.NONE to "BACK"), true)
        val list = sources(a)
        lateinit var draw: (Int) -> Unit
        draw = { keep ->
            w.body.removeAllViews()
            var focus: View? = null
            var n = 0
            fun row(name: String, end: String, on: Boolean, press: () -> Unit): View {
                val r = w.line()
                r.setPadding(w.px(14f), 0, w.px(14f), 0)
                val t = w.word(name, 15f, Color.WHITE, on)
                t.maxLines = 1
                t.ellipsize = android.text.TextUtils.TruncateAt.END
                val x = w.word(end, 13f, RxWin.YELLOW, true)
                r.addView(t, LinearLayout.LayoutParams(0, -2, 1f))
                r.addView(x)
                w.focusable(r, listOf(t, x), 10f, on)
                r.setOnClickListener { press() }
                w.body.addView(r, LinearLayout.LayoutParams(-1, w.px(40f)).also { it.topMargin = w.px(5f) })
                if (focus == null || n == keep || keep < 0 && on) focus = r
                n++
                return r
            }
            row("دەنگی خودی کەناڵ", if (now == null) "✓" else "", now == null) { stop(); draw(0) }
            if (now != null) {
                row("دەنگی کەناڵ لە پشتەوە", if (under == 0f) "کوژاوە" else "${(under * 100).toInt()}%", false) {
                    under = when (under) { 0f -> .1f; .1f -> .25f; else -> 0f }
                    a.exo()?.volume = under
                    draw(1)
                }
                row("کاتی دەنگ (بە ◀ ▶)", String.format(Locale.US, "%+.1f s", late / 1000f), false) { move(500); draw(2) }
            }
            val from = n
            for ((i, c) in list.withIndex()) row(c.name, if (c.url == now?.url) "✓" else "", c.url == now?.url) { start(a, c); draw(from + i + if (from == 1) 2 else 0) }
            if (list.isEmpty()) w.body.addView(w.word("هێشتا هیچ ڕادیۆیەک لە لیستەکەدا نییە.", 15f), LinearLayout.LayoutParams(-1, w.px(60f)))
            focus?.let { f -> f.post { f.requestFocus() } }
        }
        w.d.setOnKeyListener { _, k, e ->
            if (now != null && (k == KeyEvent.KEYCODE_DPAD_LEFT || k == KeyEvent.KEYCODE_DPAD_RIGHT)) {
                if (e.action == KeyEvent.ACTION_DOWN) { if (!move(if (k == KeyEvent.KEYCODE_DPAD_RIGHT) 500 else -500)) a.say("زووتر ناکرێت"); draw(2) }
                true
            } else false
        }
        draw(-1)
        w.show()
    }
}
