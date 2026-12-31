package com.hawez.iptv

import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.util.UnstableApi
import kotlin.math.roundToInt

// The channel list of a receiver skin (Skin.kt), over the picture. It is opened and given the keys by the iCone
// list (IconeList.kt), which hands everything to it while a skin is chosen. Up and Down one channel, CH+ and CH-
// a page; Left and Right the category; OK plays it: the list goes and the info bar comes (never the two together); Back closes.
// Red: the categories; green: a favourite or not; yellow (editing) and blue (Settings) close it for the screen.
// S5 puts the picture in its window while the list is up, and back over the whole screen after.
class SkinList(
    private val a: AppCompatActivity,
    private val list: () -> List<Channel>,
    private val playing: () -> Channel?,
    private val play: (Channel) -> Unit,
    private val group: (Int) -> Unit,
    private val groupName: () -> String
) {
    private var root: SkinView? = null
    private var sel = 0
    private var back: OnBackPressedCallback? = null
    // The picture in the look's window (S5), seen to before each drawing.
    private val pic = PicWindow(a, playing)
    private val seen = ViewTreeObserver.OnPreDrawListener { shrink(); true }
    private val tick = object : Runnable {
        override fun run() {
            val v = root ?: return
            render()
            v.postDelayed(this, 2000)
        }
    }

    val isOpen get() = root != null

    private fun isPlaying(c: Channel?) = c != null && c.url == playing()?.url

    fun open(): Boolean {
        val id = Skins.of(a) ?: return false
        if (list().isEmpty()) return false
        sel = placeIn(list(), playing()).coerceAtLeast(0)
        val look = Skins.look(id)
        if (root == null) build(look) else root?.look = look
        if (look.window == null) pic.back() else shrink()
        render()
        hideZap()
        return true
    }

    fun close() {
        val v = root ?: return
        v.removeCallbacks(tick)
        v.viewTreeObserver.removeOnPreDrawListener(seen)
        (v.parent as? ViewGroup)?.removeView(v)
        root = null
        back?.isEnabled = false
        pic.back()
    }

    private fun build(look: SkinLook) {
        val content = a.findViewById<FrameLayout>(android.R.id.content)
        val v = SkinView(a, look, true)
        v.isClickable = true
        v.setOnClickListener { close() }
        content.addView(v, FrameLayout.LayoutParams(-1, -1))
        root = v
        v.viewTreeObserver.addOnPreDrawListener(seen)
        if (back == null) back = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = close()
        }.also { a.onBackPressedDispatcher.addCallback(a, it) }
        back?.isEnabled = true
        v.postDelayed(tick, 2000)
    }

    private fun shrink() {
        val v = root ?: return
        pic.put(v, v.look.window ?: return)
    }

    private fun render() {
        val v = root ?: return
        val l = list()
        if (l.isEmpty()) return close()
        sel = Math.floorMod(sel, l.size)
        val d = v.data
        d.list = l
        d.sel = sel
        d.ch = l[sel]
        d.num = sel + 1
        d.group = groupName()
        (a as? MainActivity)?.let { d.groups = it.groups; d.gi = it.gi }
        d.favs = Lists.favs(a)
        val sig = Meters.signal(a)
        d.s = sig
        d.q = Meters.quality(a, sig)
        if (isPlaying(d.ch)) fill(d) else { d.label = Style2.quality(d.ch!!); d.coding = ""; d.audio = ""; d.rate = "" }
        skinTime(a, d)
        v.invalidate()
    }

    @OptIn(UnstableApi::class)
    private fun fill(d: SkinData) {
        val p = (a as? PlayerScreen)?.exo() ?: return
        val vf = p.videoFormat
        val au = p.audioFormat
        val h = vf?.height ?: 0
        d.label = when { h == 0 -> ""; h >= 2000 -> "4K"; h >= 1000 -> "FHD"; h >= 700 -> "HD"; else -> "SD" }
        d.coding = codecName(vf?.sampleMimeType)
        d.audio = audioName(au?.sampleMimeType, au?.channelCount ?: 0)
        val fps = if (vf != null && vf.frameRate > 0) "${vf.frameRate.roundToInt()}fps" else ""
        d.rate = listOf(rateText(maxOf(vf?.bitrate ?: 0, 0).toLong()), fps).filter { it.isNotEmpty() }.joinToString(" · ")
    }

    private fun hideZap() {
        a.findViewById<View>(R.id.infoBar)?.let { it.animate().cancel(); it.visibility = View.GONE }
    }

    private fun enter() {
        val c = list().getOrNull(sel) ?: return
        val same = isPlaying(c)
        close()
        // The one on air already: only its bar.
        if (same) (a as? MainActivity)?.peek(c) else play(c)
    }

    fun key(e: KeyEvent): Boolean {
        if (root == null) return false
        val rows = root?.look?.rows ?: 9
        when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> { sel--; render() }
            KeyEvent.KEYCODE_DPAD_DOWN -> { sel++; render() }
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> { sel -= rows; render() }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> { sel += rows; render() }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                group(if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
                sel = placeIn(list(), playing()).coerceAtLeast(0)
                render()
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> if (e.repeatCount == 0) enter()
            // The categories of the screen (CategoryScreen.kt); the list opens again on the one chosen.
            KeyEvent.KEYCODE_PROG_RED -> if (e.repeatCount == 0) { close(); (a as? MainActivity)?.showPackages() }
            KeyEvent.KEYCODE_PROG_GREEN -> if (e.repeatCount == 0) { (a as? MainActivity)?.fav(sel); render() }
            KeyEvent.KEYCODE_PROG_YELLOW -> { close(); return false }
            in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9, KeyEvent.KEYCODE_LAST_CHANNEL -> { close(); return false }
            KeyEvent.KEYCODE_PROG_BLUE -> { close(); return false }
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE, KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_GUIDE,
            KeyEvent.KEYCODE_MEDIA_AUDIO_TRACK, KeyEvent.KEYCODE_CAPTIONS -> return false
        }
        return true
    }
}
