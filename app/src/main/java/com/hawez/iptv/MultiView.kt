package com.hawez.iptv

import android.app.ActivityManager
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ArrayAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

// Settings → Features → Multi-View (a row of the red button's window): four channels at once on the screen,
// or two on a device with little memory. The sound is of the one the remote stands on, framed in the look's
// colour. OK on it fills the screen with it; holding OK (or MENU) chooses another channel for it; Back closes.
// The main picture waits while it is open.
@OptIn(UnstableApi::class)
object MultiView {
    private class Cell(val box: FrameLayout, val screen: TextureView, val name: TextView, val note: TextView) {
        var ch: Channel? = null
        var player: ExoPlayer? = null
    }

    // Two pictures on a device with little memory (under 1.5 GB), four on the others.
    fun count(c: Context): Int {
        val am = c.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo()
        am.getMemoryInfo(mi)
        return if (am.isLowRamDevice || mi.totalMem < 1_500_000_000L) 2 else 4
    }

    fun show(a: PlayerScreen, all: List<Channel>, play: (Channel) -> Unit) {
        val list = all.filter { !isRadio(it) && Lock.lets(a, it.group) }
        if (list.isEmpty()) return
        val n = count(a)
        // The channel on air first, then the favourites, then the channels after it in the list.
        val favs = Lists.favs(a)
        val air = a.onAir()
        val first = (listOfNotNull(list.firstOrNull { it.url == air?.url }) + list.filter { it.url in favs } +
            list.dropWhile { it.url != air?.url } + list).distinctBy { it.url }.take(n)

        val dp = a.resources.displayMetrics.density
        fun px(v: Float) = (v * dp).toInt()
        val accent = Looks.now(a).accent
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(a)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.BLACK)
        val cells = ArrayList<Cell>()
        var at = 0

        fun frame(c: Cell, on: Boolean) {
            c.box.background = GradientDrawable().also { it.setColor(Color.BLACK); it.setStroke(px(if (on) 3f else 1f), if (on) accent else Color.parseColor("#33FFFFFF")) }
            c.player?.volume = if (on) 1f else 0f
        }

        fun start(c: Cell, ch: Channel) {
            c.player?.release()
            c.player = null
            c.ch = ch
            c.name.text = ch.name
            Fonts.fit(c.name)
            c.note.visibility = View.GONE
            val ds = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent(ch.agent.ifEmpty { "Mozilla/5.0" })
            if (ch.referer.isNotEmpty()) ds.setDefaultRequestProperties(mapOf("Referer" to ch.referer))
            val p = ExoPlayer.Builder(a)
                .setMediaSourceFactory(DefaultMediaSourceFactory(a).setDataSourceFactory(DefaultDataSource.Factory(a, ds)).setDrmSessionManagerProvider(DrmPicker(ds)))
                .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(4000, 15000, 1000, 2000).build())
                .build()
            val sel = p.trackSelectionParameters.buildUpon()
            p.trackSelectionParameters = (if (n > 2) sel.setMaxVideoSizeSd() else sel.setMaxVideoSize(1280, 720)).build()
            p.setVideoTextureView(c.screen)
            p.addListener(object : Player.Listener {
                // A link whose kind could not be told is looked at and started again, if still wanted (Kinds.kt).
                override fun onPlayerError(error: PlaybackException) {
                    if (!Kinds.retry(error, ch.url, ch) { if (d.isShowing && c.ch === ch) start(c, ch) }) c.note.visibility = View.VISIBLE
                }
            })
            p.setMediaItem(mediaItem(ch.url, ch))
            p.prepare()
            p.playWhenReady = true
            c.player = p
            frame(c, cells.indexOf(c) == at)
        }

        // Another channel for a picture: the list of channels, OK chooses.
        fun choose(c: Cell) {
            val pick = Dialog(a)
            pick.requestWindowFeature(Window.FEATURE_NO_TITLE)
            val lv = ListView(a)
            lv.setBackgroundColor(Color.parseColor("#F2101848"))
            lv.adapter = object : ArrayAdapter<String>(a, android.R.layout.simple_list_item_1, list.map { it.name }) {
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val t = super.getView(position, convertView, parent) as TextView
                    t.setTextColor(Color.WHITE)
                    Fonts.fit(t)
                    return t
                }
            }
            lv.setOnItemClickListener { _, _, i, _ -> pick.dismiss(); start(c, list[i]) }
            pick.setContentView(lv)
            pick.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            pick.show()
            pick.window?.setLayout(minOf(a.resources.displayMetrics.widthPixels - px(40f), px(460f)), (a.resources.displayMetrics.heightPixels * 0.8f).toInt())
            lv.setSelection(maxOf(0, list.indexOfFirst { it.url == c.ch?.url }))
            lv.requestFocus()
        }

        val rows = if (n > 2) 2 else 1
        for (r in 0 until rows) {
            val line = LinearLayout(a)
            for (k in 0 until 2) {
                val box = FrameLayout(a)
                box.isFocusable = true
                box.isClickable = true
                box.setPadding(px(3f), px(3f), px(3f), px(3f))
                val tv = TextureView(a)
                box.addView(tv, FrameLayout.LayoutParams(-1, -1))
                val name = TextView(a)
                name.setTextColor(Color.WHITE)
                name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                name.typeface = Typeface.DEFAULT_BOLD
                name.setShadowLayer(6f, 0f, 1f, Color.BLACK)
                box.addView(name, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.END).also { it.setMargins(px(10f), px(8f), px(10f), 0) })
                val note = TextView(a)
                note.text = "ئەم کەناڵە لێرە کار ناکات"
                note.setTextColor(Color.parseColor("#FF8FB8"))
                note.visibility = View.GONE
                Fonts.fit(note)
                box.addView(note, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
                val c = Cell(box, tv, name, note)
                cells.add(c)
                box.setOnFocusChangeListener { _, has -> if (has) { at = cells.indexOf(c); cells.forEach { x -> frame(x, x === c) } } }
                box.setOnClickListener {
                    val i = cells.indexOf(c)
                    if (i != at) { at = i; cells.forEach { x -> frame(x, x === c) }; return@setOnClickListener }
                    val ch = c.ch ?: return@setOnClickListener
                    d.dismiss()
                    play(ch)
                }
                box.setOnLongClickListener { choose(c); true }
                line.addView(box, LinearLayout.LayoutParams(0, -1, 1f))
            }
            root.addView(line, LinearLayout.LayoutParams(-1, 0, 1f))
        }
        val hint = TextView(a)
        hint.text = "OK: پڕکردنەوەی شاشە   ·   OK ڕاگرە یان MENU: گۆڕینی کەناڵ   ·   Back: داخستن"
        hint.setTextColor(Color.parseColor("#AAB6D3"))
        hint.gravity = Gravity.CENTER
        hint.setPadding(0, px(4f), 0, px(4f))
        Fonts.fit(hint)
        root.addView(hint, LinearLayout.LayoutParams(-1, -2))

        d.setContentView(root)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        d.setOnKeyListener { _, k, e ->
            if (k == KeyEvent.KEYCODE_MENU && e.action == KeyEvent.ACTION_UP) { choose(cells[at]); true } else false
        }
        d.setOnDismissListener {
            cells.forEach { it.player?.release(); it.player = null }
            a.hold(false)
        }
        a.hold(true)
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        for ((i, ch) in first.withIndex()) start(cells[i], ch)
        cells[0].box.requestFocus()
    }
}
