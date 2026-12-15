package com.hawez.iptv

import android.app.ActivityManager
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.widget.BaseAdapter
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

// Settings → Features → Multi-View (a row of the red button's window): channels at once on the screen, in three
// looks, the yellow key going from one to the next (kept for next time): two side by side, four in a grid, or one
// large with three small beside it. A device with little memory has two side by side only. The sound is of the
// picture the remote stands on, framed in gold with «🔊 دەنگ»; the others are silent. OK fills the screen with it
// (in the third look, OK on a small one makes it the large one first); green, or holding OK, or MENU, chooses
// another channel for it from a list on the left; red takes it away; Back closes. The main picture waits meanwhile.
@OptIn(UnstableApi::class)
object MultiView {
    private const val GOLD = 0xFFFFD400.toInt()
    private val LOOKS = listOf("⧉ دوو کەناڵ", "⧉ چوار کەناڵ", "⧉ یەکی گەورە + سێ")

    private class Cell(val box: FrameLayout, val screen: TextureView, val label: TextView, val badge: TextView, val note: TextView) {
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

    // Where each picture goes in a look, in units of a 960 × 540 screen: x, y, width, height.
    private fun places(look: Int): List<FloatArray> = when (look) {
        0 -> listOf(floatArrayOf(484f, 120f, 466f, 262f), floatArrayOf(10f, 120f, 466f, 262f))
        1 -> listOf(floatArrayOf(485f, 10f, 465f, 238f), floatArrayOf(10f, 10f, 465f, 238f), floatArrayOf(485f, 256f, 465f, 238f), floatArrayOf(10f, 256f, 465f, 238f))
        else -> listOf(floatArrayOf(250f, 10f, 700f, 394f), floatArrayOf(10f, 10f, 232f, 128f), floatArrayOf(10f, 143f, 232f, 128f), floatArrayOf(10f, 276f, 232f, 128f))
    }

    fun show(a: PlayerScreen, all: List<Channel>, play: (Channel) -> Unit) {
        val list = all.filter { !isRadio(it) && Lock.lets(a, it) }
        if (list.isEmpty()) return
        val prefs = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
        val max = count(a)
        var look = if (max < 4) 0 else prefs.getInt("mv_look", 1).coerceIn(0, 2)
        // The channel on air first, then the favourites, then the channels after it in the list.
        val favs = Lists.favs(a)
        val air = a.onAir()
        val order = (listOfNotNull(list.firstOrNull { it.url == air?.url }) + list.filter { it.url in favs } +
            list.dropWhile { it.url != air?.url } + list).distinctBy { it.url }

        val dm = a.resources.displayMetrics
        val u = dm.widthPixels / 960f
        fun px(v: Float) = (v * u).toInt()
        fun py(v: Float) = (v * dm.heightPixels / 540f).toInt()
        fun sp(t: TextView, v: Float) = t.setTextSize(TypedValue.COMPLEX_UNIT_PX, v * u)
        fun round(fill: Int, r: Float, stroke: Int = 0, w: Float = 0f) =
            GradientDrawable().also { it.setColor(fill); it.cornerRadius = r * u; if (w > 0) it.setStroke(px(w).coerceAtLeast(1), stroke) }

        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = FrameLayout(a)
        root.setBackgroundColor(0xFF05070D.toInt())
        val title = TextView(a)
        title.setTextColor(Color.WHITE)
        sp(title, 18f)
        Fonts.fit(title)
        root.addView(title, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.RIGHT).also { it.topMargin = py(70f); it.rightMargin = px(14f) })
        val cells = ArrayList<Cell>()
        var at = 0

        fun frame() {
            for ((i, c) in cells.withIndex()) {
                val on = i == at && c.ch != null
                c.box.foreground = round(0, 10f, if (i == at) GOLD else 0x33FFFFFF, if (i == at) 3f else 1f)
                c.box.elevation = if (i == at) 8f * u else 0f
                c.player?.volume = if (on) 1f else 0f
                c.badge.visibility = if (c.ch == null) View.GONE else View.VISIBLE
                c.badge.text = if (on) "🔊 دەنگ" else "🔇"
                c.badge.background = round(if (on) GOLD else 0x8C000000.toInt(), 8f)
                c.badge.setTextColor(if (on) 0xFF0A1A44.toInt() else Color.WHITE)
                Fonts.fit(c.badge)
            }
        }

        fun stop(c: Cell) {
            c.player?.release()
            c.player = null
        }

        // A channel in a picture, or none («+»: green puts one there).
        fun start(c: Cell, ch: Channel?) {
            stop(c)
            c.ch = ch
            c.note.visibility = if (ch == null) View.VISIBLE else View.GONE
            c.note.text = "＋ دوگمەی سەوز: کەناڵێک دابنێ"
            c.note.setTextColor(0xFFAAB6D3.toInt())
            Fonts.fit(c.note)
            c.label.visibility = if (ch == null) View.GONE else View.VISIBLE
            if (ch == null) { frame(); return }
            c.label.text = "${list.indexOf(ch) + 1}  ${ch.name}"
            Fonts.fit(c.label)
            val ds = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent(ch.agent.ifEmpty { "Mozilla/5.0" })
            if (ch.referer.isNotEmpty()) ds.setDefaultRequestProperties(mapOf("Referer" to ch.referer))
            val p = ExoPlayer.Builder(a)
                .setMediaSourceFactory(DefaultMediaSourceFactory(a).setDataSourceFactory(DefaultDataSource.Factory(a, ds)).setDrmSessionManagerProvider(DrmPicker(ds)))
                .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(4000, 15000, 1000, 2000).build())
                .build()
            val sel = p.trackSelectionParameters.buildUpon()
            p.trackSelectionParameters = (if (cells.size > 2) sel.setMaxVideoSizeSd() else sel.setMaxVideoSize(1280, 720)).build()
            p.setVideoTextureView(c.screen)
            p.addListener(object : Player.Listener {
                // A link whose kind could not be told is looked at and started again, if still wanted (Kinds.kt).
                override fun onPlayerError(error: PlaybackException) {
                    if (!Kinds.retry(error, ch.url, ch) { if (d.isShowing && c.ch === ch) start(c, ch) }) {
                        c.note.text = "ئەم کەناڵە لێرە کار ناکات"
                        c.note.setTextColor(0xFFFF8FB8.toInt())
                        c.note.visibility = View.VISIBLE
                    }
                }
            })
            p.setMediaItem(mediaItem(ch.url, ch))
            p.prepare()
            p.playWhenReady = true
            c.player = p
            frame()
        }

        // Another channel for a picture: a list on the left, its own channel lit; OK chooses.
        fun choose(c: Cell) {
            val pick = Dialog(a)
            pick.requestWindowFeature(Window.FEATURE_NO_TITLE)
            val box = LinearLayout(a)
            box.orientation = LinearLayout.VERTICAL
            box.layoutDirection = View.LAYOUT_DIRECTION_RTL
            box.background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(0xF5963C96.toInt(), 0xF51C3E96.toInt(), 0xF50E64A0.toInt()))
            box.setPadding(px(14f), px(14f), px(14f), px(10f))
            val head = TextView(a)
            head.text = if (c.ch == null) "⧉ زیادکردنی کەناڵ" else "⧉ گۆڕینی کەناڵ"
            head.setTextColor(Color.WHITE)
            sp(head, 18f)
            Fonts.fit(head)
            box.addView(head)
            val lv = ListView(a)
            lv.divider = null
            lv.selector = ColorDrawable(Color.TRANSPARENT)
            lv.adapter = object : BaseAdapter() {
                override fun getCount() = list.size
                override fun getItem(i: Int) = list[i]
                override fun getItemId(i: Int) = i.toLong()
                override fun getView(i: Int, old: View?, parent: ViewGroup): View {
                    val t = (old as? TextView) ?: TextView(a).also { v ->
                        v.setPadding(px(10f), px(8f), px(10f), px(8f))
                        sp(v, 15f)
                        v.isDuplicateParentStateEnabled = true
                        v.background = StateListDrawable().also { s ->
                            s.addState(intArrayOf(android.R.attr.state_selected), round(GOLD, 12f))
                            s.addState(intArrayOf(android.R.attr.state_pressed), round(GOLD, 12f))
                            s.addState(intArrayOf(), ColorDrawable(Color.TRANSPARENT))
                        }
                    }
                    t.text = "${i + 1}   ${list[i].name}"
                    t.setTextColor(if (lv.selectedItemPosition == i) 0xFF0A1A44.toInt() else Color.WHITE)
                    t.typeface = if (lv.selectedItemPosition == i) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    Fonts.fit(t)
                    return t
                }
            }
            lv.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: android.widget.AdapterView<*>?, v: View?, i: Int, id: Long) { (lv.adapter as BaseAdapter).notifyDataSetChanged() }
                override fun onNothingSelected(p: android.widget.AdapterView<*>?) {}
            }
            lv.setOnItemClickListener { _, _, i, _ -> pick.dismiss(); start(c, list[i]) }
            box.addView(lv, LinearLayout.LayoutParams(-1, 0, 1f).also { it.topMargin = px(8f) })
            pick.setContentView(box)
            pick.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            pick.window?.setGravity(Gravity.LEFT or Gravity.TOP)
            pick.show()
            pick.window?.setLayout(px(300f), dm.heightPixels)
            lv.setSelection(maxOf(0, list.indexOfFirst { it.url == c.ch?.url }))
            lv.requestFocus()
        }

        // A new picture: its screen with round corners, the channel's number and name, the sound mark, a note.
        fun cell(): Cell {
            val box = FrameLayout(a)
            box.isFocusable = true
            box.isClickable = true
            box.setBackgroundColor(Color.BLACK)
            box.clipToOutline = true
            box.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, o: Outline) { o.setRoundRect(0, 0, v.width, v.height, 10f * u) }
            }
            val tv = TextureView(a)
            box.addView(tv, FrameLayout.LayoutParams(-1, -1))
            val label = TextView(a)
            label.setTextColor(Color.WHITE)
            sp(label, 12f)
            label.background = round(0x99000000.toInt(), 8f)
            label.setPadding(px(9f), px(3f), px(9f), px(3f))
            box.addView(label, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.RIGHT).also { it.setMargins(0, 0, px(8f), px(8f)) })
            val badge = TextView(a)
            sp(badge, 12f)
            badge.setPadding(px(8f), px(2f), px(8f), px(2f))
            box.addView(badge, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.LEFT).also { it.setMargins(px(8f), px(8f), 0, 0) })
            val note = TextView(a)
            sp(note, 14f)
            note.gravity = Gravity.CENTER
            box.addView(note, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
            val c = Cell(box, tv, label, badge, note)
            box.setOnFocusChangeListener { _, has -> if (has) { at = cells.indexOf(c); frame() } }
            box.setOnClickListener {
                val i = cells.indexOf(c)
                if (i != at) { at = i; frame(); return@setOnClickListener }
                val ch = c.ch ?: return@setOnClickListener choose(c)
                // In the third look a small picture becomes the large one; the large one fills the screen.
                if (look == 2 && i != 0) {
                    val big = cells[0]
                    val bp = big.player; val bc = big.ch
                    big.player = c.player; big.ch = ch
                    c.player = bp; c.ch = bc
                    big.player?.setVideoTextureView(big.screen)
                    c.player?.setVideoTextureView(c.screen)
                    for (x in listOf(big, c)) {
                        x.label.text = x.ch?.let { "${list.indexOf(it) + 1}  ${it.name}" } ?: ""
                        x.label.visibility = if (x.ch == null) View.GONE else View.VISIBLE
                        x.note.visibility = if (x.ch == null) View.VISIBLE else View.GONE
                    }
                    at = 0
                    big.box.requestFocus()
                    frame()
                    return@setOnClickListener
                }
                d.dismiss()
                play(ch)
            }
            box.setOnLongClickListener { choose(c); true }
            return c
        }

        // The pictures of a look: as many as it has, the channels kept, the others filled from the list.
        fun build() {
            val want = places(look)
            val keep = cells.map { it.ch }
            while (cells.size > want.size) { val c = cells.removeAt(cells.size - 1); stop(c); root.removeView(c.box) }
            val fresh = ArrayList<Cell>()
            while (cells.size < want.size) { val c = cell(); cells.add(c); fresh.add(c); root.addView(c.box) }
            for ((i, c) in cells.withIndex()) {
                val p = want[i]
                c.box.layoutParams = FrameLayout.LayoutParams(px(p[2]), py(p[3])).also { it.leftMargin = px(p[0]); it.topMargin = py(p[1]); it.gravity = Gravity.TOP or Gravity.LEFT }
                c.label.visibility = if (c.ch == null) View.GONE else View.VISIBLE
            }
            val shown = keep.filterNotNull().map { it.url }.toMutableSet()
            for (c in fresh) {
                val ch = order.firstOrNull { it.url !in shown }
                if (ch != null) shown.add(ch.url)
                start(c, ch)
            }
            title.text = LOOKS[look] + if (max > 2) "   ·   زەرد: شێوەی تر" else ""
            title.visibility = if (look == 0) View.VISIBLE else View.GONE
            Fonts.fit(title)
            at = at.coerceIn(0, cells.size - 1)
            frame()
            cells[at].box.requestFocus()
        }

        // The keys of the remote along the bottom.
        val hints = LinearLayout(a)
        hints.gravity = Gravity.CENTER
        hints.layoutDirection = View.LAYOUT_DIRECTION_RTL
        val keys = listOf<Pair<Int?, String>>(null to "◀ ▶ ▲ ▼  دەنگ", null to "OK  شاشەی تەواو", 0xFF22BB22.toInt() to "کەناڵی تر", 0xFFE33333.toInt() to "لابردن") +
            (if (max > 2) listOf<Pair<Int?, String>>(GOLD to "شێوە") else emptyList())
        for ((col, s) in keys) {
            val t = TextView(a)
            t.text = s
            t.setTextColor(0xFFDFE6F5.toInt())
            sp(t, 11f)
            t.background = round(0xBF0A1A44.toInt(), 10f, 0x33FFFFFF, 1f)
            t.setPadding(px(10f), px(3f), px(10f), px(3f))
            if (col != null) t.setCompoundDrawablesRelative(round(col, 3f).also { it.setBounds(0, 0, px(10f), px(10f)) }, null, null, null)
            t.compoundDrawablePadding = px(5f)
            Fonts.fit(t)
            hints.addView(t, LinearLayout.LayoutParams(-2, -2).also { it.marginStart = px(4f); it.marginEnd = px(4f) })
        }
        root.addView(hints, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).also { it.bottomMargin = px(8f) })

        d.setContentView(root)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        d.setOnKeyListener { _, k, e ->
            if (e.action != KeyEvent.ACTION_UP) return@setOnKeyListener k == KeyEvent.KEYCODE_PROG_GREEN || k == KeyEvent.KEYCODE_PROG_RED || k == KeyEvent.KEYCODE_PROG_YELLOW || k == KeyEvent.KEYCODE_MENU
            when (k) {
                KeyEvent.KEYCODE_MENU, KeyEvent.KEYCODE_PROG_GREEN -> { choose(cells[at]); true }
                KeyEvent.KEYCODE_PROG_RED -> {
                    start(cells[at], null)
                    // With no picture left, Multi-View closes.
                    if (cells.all { it.ch == null }) d.dismiss()
                    true
                }
                KeyEvent.KEYCODE_PROG_YELLOW -> {
                    if (max > 2) { look = (look + 1) % 3; prefs.edit().putInt("mv_look", look).apply(); build() }
                    true
                }
                else -> false
            }
        }
        d.setOnDismissListener {
            cells.forEach { stop(it) }
            a.hold(false)
        }
        a.hold(true)
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        build()
    }
}
