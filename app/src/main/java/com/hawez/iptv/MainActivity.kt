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
    lateinit var recycler: RecyclerView
    lateinit var tvGroup: TextView
    lateinit var tvInfo: TextView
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
    var radioMode = false
    var editMode = false
    val selected = HashSet<String>()
    val adapter = ChannelAdapter(selected, { updateFooter(it) }, { onRowClick(it) })
    var original: List<Channel> = emptyList()
    var master: List<Channel> = emptyList()
    var all: List<Channel> = emptyList()
    var groups: List<String> = emptyList()
    var shown: List<Channel> = emptyList()
    var gi = 0
    private lateinit var search: SearchBar
    private var query = ""
    private val volume by lazy { VolumeBar(this) }
    var prev: Channel? = null
    private val remote by lazy { Remote(this, { shown }, { playChannel(it) }, { prev?.let { playChannel(it) } }, { TrackMenu.show(this, player) }) }
    private val live by lazy { Live(this, { master }, { playChannel(it); setFullscreen(true) }, { askCode(it) }) }
    private val preview by lazy { Preview(this) }
    private val icone by lazy { IconeList(this, { shown }, { playing }, { playChannel(it) }, { changeGroup(it) }, { "${tvGroup.text}" }) }
    private val s2 by lazy { Style2List(this, { shown }, { playing }, { playChannel(it) }, { changeGroup(it) }, { "${tvGroup.text}" }) }
    // The receiver's 9-channel list (RxList.kt).
    private val rx by lazy { RxList(this, { shown }, { playing }, { playChannel(it) }, { "${tvGroup.text}" }) }
    private val phone by lazy { PhoneLook(this) }
    private val cacheFile by lazy { File(filesDir, "playlist.m3u") }
    val orderFile by lazy { File(filesDir, "order.txt") }
    val ed by lazy { Editor(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)
        bindPlayerViews()
        if (savedInstanceState == null) { Setup.show(this); Splash.show(this); Profiles.ask(this) }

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
        search = SearchBar(this, recycler, { query = it; showFound() }, {
            recycler.post { recycler.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() }
        }) { Voice.open(this) }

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
                if (editMode) ed.back()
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
        if (hasSource()) load() else Setup.after(this) { join() }
        Still.start(this)
    }

    // Any key or touch: someone is watching (Still.kt).
    override fun onUserInteraction() {
        super.onUserInteraction()
        Still.touch()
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
        // A line too slow for the picture: a small card (WeakNet.kt).
        WeakNet.check(this, q, player?.videoSize?.height ?: 0, playing?.url)
    }

    override fun onStop() {
        if (editMode) ed.save()
        preview.stop()
        super.onStop()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        // First setup on the screen: the keys are its own (Setup.kt).
        if (Setup.open) return super.dispatchKeyEvent(e)
        // OK held: the colour keys (OkHold.kt).
        if (OkHold.key(this, e, fullscreen && !editMode)) return true
        // Red: short for the categories, held for «ڕاپۆرتی کێشە» (Report.kt).
        if (!editMode && Report.key(this, e) { onRed() }) return true
        // Mic or search key: «گەڕانی دەنگی» (Voice.kt).
        if (e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 && !editMode &&
            (e.keyCode == KeyEvent.KEYCODE_SEARCH || e.keyCode == KeyEvent.KEYCODE_VOICE_ASSIST)) { Voice.open(this); return true }
        if (e.action == KeyEvent.ACTION_DOWN) {
            if (icone.key(e) || rx.key(e) || s2.key(e) || barKey(e)) return true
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
                // No colour keys on the remote: 1 blue, 2 red, 3 green, 4 yellow.
                if (!Setup.colorKeys(this)) when (e.keyCode) {
                    KeyEvent.KEYCODE_1 -> { onBlue(); return true }
                    KeyEvent.KEYCODE_2 -> { onRed(); return true }
                    KeyEvent.KEYCODE_3 -> { onGreen(); return true }
                    KeyEvent.KEYCODE_4 -> { toggleEdit(); return true }
                }
                if (ed.key(e)) return true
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

    override fun onSearchRequested(): Boolean {
        Voice.open(this)
        return true
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        Voice.answered(this, code, res.isNotEmpty() && res[0] == android.content.pm.PackageManager.PERMISSION_GRANTED)
    }

    fun say(s: String) = toast(s)

    // A channel found by voice, played on the whole screen.
    fun playFound(c: Channel) {
        if (query.isNotEmpty()) endSearch()
        if (placeIn(shown, c) < 0) { gi = 0; applyGroup() }
        playChannel(c)
        setFullscreen(true)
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
        if (editMode) ed.red() else showPackages()
    }

    private fun onGreen() {
        if (editMode) ed.green() else toggleRadio()
    }

    private fun onBlue() {
        if (editMode) ed.blue() else showSettings()
    }

    fun updateChips() {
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

    // Blue key: the receiver menu; a phone gets Settings.
    fun showSettings() = if (phone.on) settings(0) else ReceiverMenu(this, { settings(it) }, { load() }, { resetOrder() }).show()

    private fun settings(at: Int) = SettingsScreen(this, prefs(), { load() }, { askCode() }, { resetOrder() },
        { applySettings(); regroup() }, { master.map { it.group }.distinct() }).also { it.start = at }.show()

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

    private fun toggleEdit() = ed.toggle()

    private fun exitEdit() = ed.exit()

    private fun resetOrder() = ed.reset()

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
        Fresh.learn(this, ch)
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

    fun rebuild() {
        all = ed.keep(master.filter { isRadio(it) == radioMode })
        adapter.favs = Lists.favs(this)
        adapter.fresh = Fresh.ages(this, all)
        groups = listOf(getString(if (radioMode) R.string.all_radios else R.string.all_channels)) +
            Lists.extra(this, all) + all.map { it.group }.distinct()
        gi = 0
        applyGroup()
        HomeGo.take(this)
    }

    // The open category, or what is searched.
    fun computeShown(): List<Channel> = when {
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

    fun endSearch() {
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
    fun regroup() {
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
        adapter.ages = groups[gi] == Fresh.NEW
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
        // The channel watched last; locked ones are passed over.
        val last = if (prefs().getBoolean("resume", true)) prefs().getString("last", "") else ""
        val c = shown.firstOrNull { it.url == last && Lock.lets(this, it) } ?: shown.firstOrNull { Lock.lets(this, it) }
        if (c != null) playChannel(c)
    }

    private fun placeOf(c: Channel): Int = placeIn(shown, c).let { if (it < 0) 0 else it }

    fun playChannel(c: Channel) {
        if (!Lock.pass(this, c) { playChannel(c) }) return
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
        Shoulder.place(this, c, fullscreen || !phone.on)
    }

    private fun onRowClick(pos: Int) {
        val c = shown.getOrNull(pos) ?: return
        if (editMode) return ed.pick(c)
        if (playing?.url == c.url) setFullscreen(true) else playChannel(c)
    }

    fun setFullscreen(b: Boolean) {
        if (b) { icone.close(); rx.close(); s2.close() } else if (!editMode && (icone.open() || rx.open() || s2.open())) { fullscreen = true; panel.visibility = View.GONE; return }
        fullscreen = b
        preview.stop()
        panel.visibility = if (b) View.GONE else View.VISIBLE
        if (b) {
            playing?.let { showInfo(it, placeOf(it)); Report.hint(this) }
        } else {
            hideInfoNow()
            volume.hideNow()
            val i = placeIn(shown, playing).let { if (it < 0) 0 else it }
            recycler.scrollToPosition(i)
            recycler.post {
                recycler.post { recycler.findViewHolderForAdapterPosition(i)?.itemView?.requestFocus() }
            }
        }
        // The religious shoulder (Shoulder.kt): not on a phone's own screens.
        Shoulder.place(this, playing, b || !phone.on)
    }

    private fun step(d: Int) {
        if (shown.isEmpty()) return
        val n = shown.size
        val cur = placeIn(shown, playing)
        val next = if (cur < 0) 0 else (cur + d + n) % n
        playChannel(shown[next])
    }

    fun updateFooter(pos: Int) {
        if (pos !in shown.indices) return
        val c = shown[pos]
        if (!editMode) preview.focus(c, playing)
        tvInfo.text = if (editMode) ed.info()
        else "${c.name}  |  ${groups[gi]}  |  ${pos + 1}/${shown.size}"
    }
}
