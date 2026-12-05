package com.hawez.iptv

import android.graphics.Color
import android.os.Bundle
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.io.File

// The channel list side of the screen. The video side is in PlayerScreen.kt.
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
    private var groups: List<String> = emptyList()
    private var shown: List<Channel> = emptyList()
    private var gi = 0
    private val cacheFile by lazy { File(filesDir, "playlist.m3u") }
    private val orderFile by lazy { File(filesDir, "order.txt") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)
        bindPlayerViews()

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

        // Kurdish writing takes the app's own font: on this screen, and in each row of the list as it is made.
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
                else if (!fullscreen && playing != null) setFullscreen(true)
                else finish()
            }
        })

        fullscreen = hasSource()
        panel.visibility = if (fullscreen) View.GONE else View.VISIBLE

        if (cacheFile.exists()) {
            try { setData(M3u.parse(cacheFile.readText(), getString(R.string.other_group))) } catch (_: Exception) {}
        }
        if (hasSource()) load() else askCode()
    }

    override fun onPlayerReady() = autoPlay()

    // The list's S and Q bars show what the network reading says.
    override fun onMeters(s: Int, q: Int) {
        barS.progress = s
        barQ.progress = q
        tvS.text = "$s%"
        tvQ.text = "$q%"
    }

    override fun onStop() {
        if (editMode) saveOrder()
        super.onStop()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN) {
            when (e.keyCode) {
                KeyEvent.KEYCODE_PROG_RED -> { onRed(); return true }
                KeyEvent.KEYCODE_PROG_GREEN -> { onGreen(); return true }
                KeyEvent.KEYCODE_PROG_YELLOW -> { toggleEdit(); return true }
                KeyEvent.KEYCODE_PROG_BLUE -> { onBlue(); return true }
            }
            if (fullscreen) {
                when (e.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> { step(-1); return true }
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> { step(1); return true }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { setFullscreen(false); return true }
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

    private fun askCode() {
        if (fullscreen) setFullscreen(false)
        val input = EditText(this)
        input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        input.setText(prefs().getString("code", "") ?: "")
        input.hint = "XXXX-XXXX"
        AlertDialog.Builder(this)
            .setTitle(R.string.enter_code)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                val v = input.text.toString().trim()
                val ed = prefs().edit()
                if (v.startsWith("http", ignoreCase = true)) {
                    ed.putString("url", v).putString("code", "")
                } else {
                    ed.putString("code", v).putString("url", "")
                }
                ed.apply()
                load()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
            .also { Fonts.watch(it.window?.decorView) }
    }

    // This device is not in codes.json yet: show the number the owner has to add.
    private fun showActivation(number: String) {
        if (isFinishing || isDestroyed) return
        AlertDialog.Builder(this)
            .setTitle(R.string.not_activated)
            .setMessage(getString(R.string.not_activated_msg, number))
            .setPositiveButton(R.string.refresh) { _, _ -> load() }
            .setNeutralButton(R.string.playlist_link) { _, _ -> askCode() }
            .setNegativeButton(R.string.cancel, null)
            .show()
            .also { Fonts.watch(it.window?.decorView) }
    }

    // Red: Category (in edit mode: move up)
    private fun onRed() {
        if (editMode) moveSelected(-1) else showPackages()
    }

    // Green: Radio & TV (in edit mode: move down)
    private fun onGreen() {
        if (editMode) moveSelected(1) else toggleRadio()
    }

    // Blue: Settings (in edit mode: clear the selection)
    private fun onBlue() {
        if (editMode) clearSelection() else showSettings()
    }

    private fun updateChips() {
        lblRed.setText(if (editMode) R.string.move_up else R.string.packages)
        lblGreen.setText(if (editMode) R.string.move_down else R.string.radio_tv)
        lblYellow.setText(if (editMode) R.string.edit_done else R.string.edit)
        lblBlue.setText(if (editMode) R.string.clear_selection else R.string.settings)
    }

    private fun showPackages() {
        if (groups.isEmpty()) return
        val perGroup = all.groupingBy { it.group }.eachCount()
        val counts = groups.mapIndexed { i, g -> if (i == 0) all.size else perGroup[g] ?: 0 }
        val mode = getString(if (radioMode) R.string.mode_radio else R.string.mode_tv)
        CategoryScreen(this, groups, counts, gi, mode) { which ->
            if (editMode) exitEdit()
            setFullscreen(false)
            gi = which
            applyGroup()
        }.show()
    }

    private fun showSettings() {
        SettingsScreen(this, prefs(), { load() }, { askCode() }, { resetOrder() }, { showResolution() }).show()
    }

    private fun toggleRadio() {
        val target = !radioMode
        if (target && master.none { isRadio(it) }) {
            toast(getString(R.string.no_radio))
            return
        }
        if (editMode) exitEdit()
        radioMode = target
        setFullscreen(false)
        rebuild()
        toast(getString(if (radioMode) R.string.mode_radio else R.string.mode_tv))
    }

    private fun toggleEdit() {
        if (editMode) {
            exitEdit()
            return
        }
        if (shown.isEmpty()) return
        setFullscreen(false)
        editMode = true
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

    // Moves every selected channel one step up (d = -1) or down (d = 1).
    private fun moveSelected(d: Int) {
        if (!editMode) return
        val focusedView = recycler.focusedChild
        val focused = if (focusedView == null) null
        else shown.getOrNull(recycler.getChildAdapterPosition(focusedView))

        master = ChannelOrder.move(master, shown, selected, d) ?: return
        all = master.filter { isRadio(it) == radioMode }
        shown = computeShown()
        adapter.reorder(shown)

        // Keep the moving channels in view.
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
        toast(getString(R.string.loading))
        Thread {
            try {
                val playlistUrl = if (code.isNotEmpty()) Access.resolve(this, code) else direct
                val text = Access.fetch(playlistUrl)
                // When the code ends: kept for the Settings window.
                prefs().edit().putString("expires", Access.expires).apply()
                cacheFile.writeText(text)
                val parsed = M3u.parse(text, getString(R.string.other_group))
                runOnUiThread {
                    setData(parsed)
                    toast(getString(R.string.loaded, parsed.size))
                }
            } catch (e: CodeException) {
                runOnUiThread {
                    cacheFile.delete()
                    playing = null
                    player?.stop()
                    adapter.setPlaying(null)
                    setData(emptyList())
                    val number = e.number
                    if (number != null) showActivation(number)
                    else toast(e.message ?: getString(R.string.code_invalid))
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
        master = ChannelOrder.apply(orderFile, ch)
        // The channel on air takes its new details from the new list (for one, its logo over the picture).
        playing?.let { old ->
            val now = ch.firstOrNull { it.url == old.url }
            if (now != null && now != old) {
                playing = now
                updateRadioBox(now)
            }
        }
        rebuild()
        if (ch.isEmpty() && fullscreen) setFullscreen(false)
    }

    private fun rebuild() {
        all = master.filter { isRadio(it) == radioMode }
        groups = listOf(getString(if (radioMode) R.string.all_radios else R.string.all_channels)) +
            all.map { it.group }.distinct()
        gi = 0
        applyGroup()
    }

    private fun computeShown(): List<Channel> =
        if (gi == 0) all else all.filter { it.group == groups[gi] }

    private fun changeGroup(d: Int) {
        if (groups.size < 2) return
        gi = (gi + d + groups.size) % groups.size
        applyGroup()
    }

    private fun applyGroup() {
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
        if (playing == null && player != null && shown.isNotEmpty()) playChannel(shown[0])
    }

    // The place of a channel in the list on screen (0 when it is not there).
    private fun placeOf(c: Channel): Int =
        shown.indexOfFirst { it.url == c.url }.let { if (it < 0) 0 else it }

    private fun playChannel(c: Channel) {
        playing = c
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
        fullscreen = b
        panel.visibility = if (b) View.GONE else View.VISIBLE
        if (b) {
            playing?.let { showInfo(it, placeOf(it)) }
        } else {
            hideInfoNow()
            val i = shown.indexOfFirst { it.url == playing?.url }.let { if (it < 0) 0 else it }
            recycler.scrollToPosition(i)
            recycler.post {
                recycler.post { recycler.findViewHolderForAdapterPosition(i)?.itemView?.requestFocus() }
            }
        }
    }

    private fun step(d: Int) {
        if (shown.isEmpty()) return
        val n = shown.size
        val cur = shown.indexOfFirst { it.url == playing?.url }
        val next = if (cur < 0) 0 else (cur + d + n) % n
        playChannel(shown[next])
    }

    private fun updateFooter(pos: Int) {
        if (pos !in shown.indices) return
        val c = shown[pos]
        tvInfo.text = if (editMode) editInfo()
        else "${c.name}  |  ${groups[gi]}  |  ${pos + 1}/${shown.size}"
    }
}
