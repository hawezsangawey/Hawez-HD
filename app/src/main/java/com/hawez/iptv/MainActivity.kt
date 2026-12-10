package com.hawez.iptv

import android.graphics.Color
import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File

// The channel list side; the video side is PlayerScreen.kt.
class MainActivity : PlayerScreen() {
    private lateinit var recycler: RecyclerView
    private lateinit var tvGroup: TextView
    private lateinit var tvInfo: TextView
    private lateinit var barS: ProgressBar
    private lateinit var barQ: ProgressBar
    private lateinit var tvS: TextView
    private lateinit var tvQ: TextView
    private lateinit var panel: View
    private lateinit var lblRed: TextView
    private lateinit var lblGreen: TextView
    private lateinit var lblYellow: TextView
    private lateinit var lblBlue: TextView
    private var fullscreen = false
    private var radioMode = false
    private var editMode = false
    private val selected = HashSet<String>()
    private val adapter = ChannelAdapter(selected, { updateFooter(it) }, { onRowClick(it) })
    private var original: List<Channel> = emptyList()
    private var master: List<Channel> = emptyList()
    private var all: List<Channel> = emptyList()
    var groups: List<String> = emptyList()
    var shown: List<Channel> = emptyList()
    var gi = 0
    private lateinit var search: SearchBar
    private var query = ""
    // VolumeBar.kt, Remote.kt, IconeList.kt, PhoneLook.kt.
    private val volume by lazy { VolumeBar(this) }
    var prev: Channel? = null
    private val remote by lazy { Remote(this, { shown }, { playChannel(it) }, { prev?.let { playChannel(it) } }, { TrackMenu.show(this, player) }) }
    private val live by lazy { Live(this, { master }, { playChannel(it); setFullscreen(true) }, { askCode(it) }) }
    private val preview by lazy { Preview(this) }
    private val icone by lazy { IconeList(this, { shown }, { playing }, { playChannel(it) }, { changeGroup(it) }, { "${tvGroup.text}" }) }
    private val phone by lazy { PhoneLook(this) }
    private val cacheFile by lazy { File(filesDir, "playlist.m3u") }
    private val orderFile by lazy { File(filesDir, "order.txt") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)
        bindPlayerViews()
        if (savedInstanceState == null) { Splash.show(this); Profiles.ask(this) }

        recycler = findViewById(R.id.list)
        tvGroup = findViewById(R.id.tvGroup)
        tvInfo = findViewById(R.id.tvInfo)
        barS = findViewById(R.id.barS)
        barQ = findViewById(R.id.barQ)
        tvS = findViewById(R.id.tvS)
        tvQ = findViewById(R.id.tvQ)
        panel = findViewById(R.id.panel)
        lblRed = findViewById(R.id.lblRed)
        lblGreen = findViewById(R.id.lblGreen)
        lblYellow = findViewById(R.id.lblYellow)
        lblBlue = findViewById(R.id.lblBlue)
        updateChips()
        roundListPanel(panel)

        recycler.layoutManager = LinearLayoutManager(this)
        recycler.itemAnimator = null
        recycler.adapter = adapter
        adapter.onLong = { fav(it) }
        search = SearchBar(this, recycler, { query = it; showFound() }) {
            recycler.post { recycler.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() }
        }

        Fonts.watch(findViewById(android.R.id.content))
        recycler.addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
            override fun onChildViewAttachedToWindow(view: View) = Fonts.watch(view)
            override fun onChildViewDetachedFromWindow(view: View) {}
        })

        findViewById<View>(R.id.chipRed).setOnClickListener { onRed() }
        findViewById<View>(R.id.chipGreen).setOnClickListener { onGreen() }
        findViewById<View>(R.id.chipYellow).setOnClickListener { toggleEdit() }
        findViewById<View>(R.id.chipBlue).setOnClickListener { onBlue() }
        findViewById<View>(R.id.videoBox).setOnClickListener { setFullscreen(!fullscreen) }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (editMode) exitEdit()
                else if (query.isNotEmpty()) endSearch()
                else if (!fullscreen && playing != null && !phone.on) setFullscreen(true)
                else if (ExitGuard.press(this@MainActivity)) finish()
            }
        })

        fullscreen = !phone.start() && hasSource()
        panel.visibility = if (fullscreen) View.GONE else View.VISIBLE

        if (cacheFile.exists()) {
            try { setData(M3u.parse(cacheFile.readText(), getString(R.string.other_group))) } catch (_: Exception) {}
        }
        if (hasSource()) load() else join()
    }

    // A new app gets its own code first (Join.kt).
    private fun join() = Join(this) { c, why ->
        if (c == null) askCode(why) else { prefs().edit().putString("code", c).putString("url", "").apply(); load() }
    }.show()

    override fun onPlayerReady() = autoPlay()

    override fun onMeters(s: Int, q: Int) {
        barS.progress = s
        barQ.progress = q
        tvS.text = "$s%"
        tvQ.text = "$q%"
    }

    override fun onStop() {
        if (editMode) saveOrder()
        preview.stop()
        super.onStop()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN) {
            if (icone.key(e) || barKey(e)) return true
            when (e.keyCode) {
                KeyEvent.KEYCODE_PROG_RED -> { onRed(); return true }
                KeyEvent.KEYCODE_PROG_GREEN -> { onGreen(); return true }
                KeyEvent.KEYCODE_PROG_YELLOW -> { toggleEdit(); return true }
                KeyEvent.KEYCODE_PROG_BLUE -> { onBlue(); return true }
            }
            if (live.key(e) || !editMode && currentFocus !is EditText && remote.key(e)) return true
            if (fullscreen) {
                val d = zapStep(e.keyCode)
                if (d != 0) { step(d); return true }
                when (e.keyCode) {
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { setFullscreen(false); return true }
                    KeyEvent.KEYCODE_DPAD_LEFT -> { volume.step(-1); return true }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> { volume.step(1); return true }
                    KeyEvent.KEYCODE_MENU -> { TrackMenu.show(this, player); return true }
                }
            } else if (editMode) {
                when (e.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        val f = currentFocus
                        if (f != null && recycler.findContainingViewHolder(f) != null) {
                            moveSelected(if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
                            return true
                        }
                    }
                    KeyEvent.KEYCODE_CHANNEL_UP -> { moveSelected(-1); return true }
                    KeyEvent.KEYCODE_CHANNEL_DOWN -> { moveSelected(1); return true }
                }
            } else {
                when (e.keyCode) {
                    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        val f = currentFocus
                        if (f != null && recycler.findContainingViewHolder(f) != null) {
                            changeGroup(if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
                            return true
                        }
                    }
                }
            }
        }
        return super.dispatchKeyEvent(e)
    }

    private fun hasSource(): Boolean {
        val code = prefs().getString("code", "") ?: ""
        val direct = prefs().getString("url", "") ?: ""
        return code.isNotEmpty() || direct.isNotEmpty()
    }

    private fun askCode(error: String = "") {
        if (isFinishing || isDestroyed) return
        if (fullscreen) setFullscreen(false)
        ActivationScreen(this, prefs().getString("code", "") ?: "", error, shown.isNotEmpty()) { v ->
            val ed = prefs().edit()
            if (v.startsWith("http", ignoreCase = true)) {
                ed.putString("url", v).putString("code", "")
            } else {
                ed.putString("code", v).putString("url", "")
            }
            ed.apply()
            load()
        }.show()
    }

    private fun onRed() {
        if (editMode) moveSelected(-1) else showPackages()
    }

    private fun onGreen() {
        if (editMode) moveSelected(1) else toggleRadio()
    }

    private fun onBlue() {
        if (editMode) clearSelection() else showSettings()
    }

    private fun updateChips() {
        lblRed.setText(if (editMode) R.string.move_up else R.string.packages)
        lblGreen.setText(if (editMode) R.string.move_down else R.string.radio_tv)
        lblYellow.setText(if (editMode) R.string.edit_done else R.string.edit)
        lblBlue.setText(if (editMode) R.string.clear_selection else R.string.settings)
    }

    fun showPackages() {
        if (groups.isEmpty()) return
        val perGroup = all.groupingBy { it.group }.eachCount()
        val counts = groups.mapIndexed { i, g -> if (i == 0) all.size else Lists.pick(this, all, g)?.size ?: perGroup[g] ?: 0 }
        val mode = getString(if (radioMode) R.string.mode_radio else R.string.mode_tv)
        CategoryScreen(this, groups + live.extras, counts + live.counts(), gi, mode) { which ->
            if (live.pick(which - groups.size)) return@CategoryScreen
            if (editMode) exitEdit()
            gi = which
            applyGroup()
            setFullscreen(false)
        }.show()
    }

    fun showSettings() {
        SettingsScreen(this, prefs(), { load() }, { askCode() }, { resetOrder() }, { applySettings(); regroup() }, { master.map { it.group }.distinct() }).show()
    }

    fun toggleRadio() {
        val target = !radioMode
        if (target && master.none { isRadio(it) }) {
            toast(getString(R.string.no_radio))
            return
        }
        if (editMode) exitEdit()
        radioMode = target
        rebuild()
        setFullscreen(false)
        toast(getString(if (radioMode) R.string.mode_radio else R.string.mode_tv))
    }

    private fun toggleEdit() {
        if (editMode) {
            exitEdit()
            return
        }
        endSearch()
        if (shown.isEmpty()) return
        editMode = true
        setFullscreen(false)
        selected.clear()
        adapter.refresh()
        updateEditUi()
        toast(getString(R.string.edit_on))
    }

    private fun exitEdit() {
        editMode = false
        selected.clear()
        adapter.refresh()
        saveOrder()
        updateEditUi()
        toast(getString(R.string.edit_off))
    }

    private fun updateEditUi() {
        updateChips()
        tvGroup.setTextColor(if (editMode) Color.parseColor("#FFE066") else Color.WHITE)
        if (editMode) tvInfo.text = editInfo()
        else if (shown.isNotEmpty()) updateFooter(0)
        else tvInfo.text = ""
    }

    private fun editInfo(): String =
        if (selected.isEmpty()) getString(R.string.edit_hint)
        else getString(R.string.edit_selected, selected.size)

    private fun clearSelection() {
        if (selected.isEmpty()) return
        selected.clear()
        adapter.refresh()
        tvInfo.text = editInfo()
    }

    // Moves the selected channels up (-1) or down (1).
    private fun moveSelected(d: Int) {
        if (!editMode) return
        val focusedView = recycler.focusedChild
        val focused = if (focusedView == null) null
        else shown.getOrNull(recycler.getChildAdapterPosition(focusedView))

        master = ChannelOrder.move(master, shown, selected, d) ?: return
        all = master.filter { isRadio(it) == radioMode }
        shown = computeShown()
        adapter.reorder(shown)

        val anchor = if (focused != null && focused.url in selected) focused
        else if (d < 0) shown.firstOrNull { it.url in selected }
        else shown.lastOrNull { it.url in selected }
        val target = shown.indexOfFirst { it === anchor }
        if (target >= 0) {
            recycler.scrollToPosition(target)
            if (focusedView != null) {
                recycler.post { recycler.findViewHolderForAdapterPosition(target)?.itemView?.requestFocus() }
            }
        }
    }

    private fun saveOrder() = ChannelOrder.save(orderFile, master)

    private fun resetOrder() {
        orderFile.delete()
        if (editMode) exitEdit()
        master = original
        rebuild()
        toast(getString(R.string.order_reset))
    }

    private fun load() {
        val code = prefs().getString("code", "") ?: ""
        val direct = prefs().getString("url", "") ?: ""
        if (code.isEmpty() && direct.isEmpty()) return
        Thread {
            try {
                val playlistUrl = if (code.isNotEmpty()) Access.resolve(this, code) else direct
                val text = Access.fetch(playlistUrl)
                prefs().edit().putString("expires", Access.expires).apply()
                cacheFile.writeText(text)
                val parsed = M3u.parse(text, getString(R.string.other_group))
                runOnUiThread {
                    setData(parsed)
                    live.loaded()
                }
            } catch (e: CodeException) {
                runOnUiThread {
                    cacheFile.delete()
                    playing = null
                    player?.stop()
                    adapter.setPlaying(null)
                    setData(emptyList())
                    askCode(e.message ?: getString(R.string.code_invalid))
                }
            } catch (e: Exception) {
                runOnUiThread {
                    toast(getString(R.string.load_failed))
                    if (shown.isEmpty() && fullscreen) setFullscreen(false)
                }
            }
        }.start()
    }

    private fun setData(ch: List<Channel>) {
        original = ch
        master = ChannelOrder.apply(orderFile, Profiles.allowed(this, ch))
        playing?.let { old ->
            val now = ch.firstOrNull { it.url == old.url }
            if (now != null && now != old) {
                playing = now
                updateRadioBox(now)
            }
        }
        rebuild()
        if (ch.isEmpty() && fullscreen) setFullscreen(false)
        Epg.load(M3u.epgUrl, ch)
    }

    private fun rebuild() {
        all = master.filter { isRadio(it) == radioMode }
        adapter.favs = Lists.favs(this)
        groups = listOf(getString(if (radioMode) R.string.all_radios else R.string.all_channels)) +
            Lists.extra(this, all) + all.map { it.group }.distinct()
        gi = 0
        applyGroup()
    }

    // The open category, or what is searched.
    private fun computeShown(): List<Channel> = when {
        query.isNotEmpty() -> all.filter { found(it.name, query) }
        gi == 0 -> all
        else -> Lists.pick(this, all, groups[gi]) ?: all.filter { it.group == groups[gi] }
    }

    private fun showFound() {
        if (editMode) exitEdit()
        shown = computeShown()
        adapter.hit = query
        adapter.submit(shown)
        search.count(if (query.isEmpty()) -1 else shown.size)
        if (shown.isNotEmpty()) updateFooter(0) else tvInfo.text = ""
    }

    private fun endSearch() {
        if (query.isEmpty()) return
        query = ""
        search.clear(false)
        search.hideKeyboard()
        showFound()
    }

    // A long press of OK: a favourite or not.
    fun fav(pos: Int) {
        val c = shown.getOrNull(pos) ?: return
        if (editMode) return
        toast(if (Lists.toggleFav(this, c.url)) "★ زیادکرا بۆ دڵخوازەکان" else "لە دڵخوازەکان لابرا")
        regroup()
    }

    // The special groups again, in the same category.
    private fun regroup() {
        if (groups.isEmpty()) return
        adapter.favs = Lists.favs(this)
        val cur = groups[gi]
        groups = listOf(groups[0]) + Lists.extra(this, all) + all.map { it.group }.distinct()
        val i = groups.indexOf(cur)
        gi = if (i < 0) 0 else i
        if (i < 0 || cur == Lists.FAV) applyGroup() else adapter.refresh()
    }

    private fun changeGroup(d: Int) {
        if (groups.size < 2) return
        gi = (gi + d + groups.size) % groups.size
        applyGroup()
    }

    fun applyGroup() {
        if (query.isNotEmpty()) {
            query = ""
            search.clear(false)
            adapter.hit = ""
        }
        tvGroup.text = groups[gi]
        selected.clear()
        shown = computeShown()
        adapter.submit(shown)
        if (shown.isNotEmpty()) updateFooter(0) else tvInfo.text = ""
        autoPlay()
        if (!fullscreen) {
            recycler.post {
                recycler.scrollToPosition(0)
                recycler.post { recycler.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() }
            }
        }
    }

    private fun autoPlay() {
        if (playing != null || player == null || shown.isEmpty()) return
        // The channel watched last (Settings); locked categories are passed over.
        val last = if (prefs().getBoolean("resume", true)) prefs().getString("last", "") else ""
        val c = shown.firstOrNull { it.url == last && Lock.lets(this, it.group) } ?: shown.firstOrNull { Lock.lets(this, it.group) }
        if (c != null) playChannel(c)
    }

    private fun placeOf(c: Channel): Int = placeIn(shown, c).let { if (it < 0) 0 else it }

    fun playChannel(c: Channel) {
        if (!Lock.pass(this, c.group) { playChannel(c) }) return
        if (playing != null && playing?.url != c.url) prev = playing
        playing = c
        prefs().edit().putString("last", c.url).apply()
        preview.stop()
        Zap.warm(this, shown, c)
        Lists.played(this, c.url)
        startStream(c)
        adapter.setPlaying(c.url)
        updateRadioBox(c)
        if (fullscreen) showInfo(c, placeOf(c))
    }

    private fun onRowClick(pos: Int) {
        val c = shown.getOrNull(pos) ?: return
        if (editMode) {
            if (!selected.remove(c.url)) selected.add(c.url)
            adapter.refresh()
            tvInfo.text = editInfo()
            return
        }
        if (playing?.url == c.url) setFullscreen(true) else playChannel(c)
    }

    private fun setFullscreen(b: Boolean) {
        if (b) icone.close() else if (!editMode && icone.open()) { fullscreen = true; panel.visibility = View.GONE; return }
        fullscreen = b
        preview.stop()
        panel.visibility = if (b) View.GONE else View.VISIBLE
        if (b) {
            playing?.let { showInfo(it, placeOf(it)) }
        } else {
            hideInfoNow()
            volume.hideNow()
            val i = placeIn(shown, playing).let { if (it < 0) 0 else it }
            recycler.scrollToPosition(i)
            recycler.post {
                recycler.post { recycler.findViewHolderForAdapterPosition(i)?.itemView?.requestFocus() }
            }
        }
    }

    private fun step(d: Int) {
        if (shown.isEmpty()) return
        val n = shown.size
        val cur = placeIn(shown, playing)
        val next = if (cur < 0) 0 else (cur + d + n) % n
        playChannel(shown[next])
    }

    private fun updateFooter(pos: Int) {
        if (pos !in shown.indices) return
        val c = shown[pos]
        if (!editMode) preview.focus(c, playing)
        tvInfo.text = if (editMode) editInfo()
        else "${c.name}  |  ${groups[gi]}  |  ${pos + 1}/${shown.size}"
    }
}
