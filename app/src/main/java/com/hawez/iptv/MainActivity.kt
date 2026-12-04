package com.hawez.iptv

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

class CodeException(message: String) : Exception(message)

fun isRadio(c: Channel): Boolean {
    val t = c.group + " " + c.name
    return t.contains("radio", ignoreCase = true) ||
        t.contains("ڕادیۆ") || t.contains("رادیو") || t.contains("ڕادیو")
}

@OptIn(UnstableApi::class)
class MainActivity : AppCompatActivity() {
    private lateinit var recycler: RecyclerView
    private lateinit var tvGroup: TextView
    private lateinit var tvInfo: TextView
    private lateinit var barS: ProgressBar
    private lateinit var barQ: ProgressBar
    private lateinit var tvS: TextView
    private lateinit var tvQ: TextView
    private lateinit var panel: View
    private lateinit var playerView: PlayerView
    private lateinit var infoBar: View
    private lateinit var infoNum: TextView
    private lateinit var infoLogo: ImageView
    private lateinit var infoName: TextView
    private lateinit var infoGroup: TextView
    private lateinit var infoBarS: ProgressBar
    private lateinit var infoBarQ: ProgressBar
    private lateinit var infoTvS: TextView
    private lateinit var infoTvQ: TextView
    private lateinit var infoBrand: TextView
    private lateinit var radioBox: View
    private lateinit var radioLogo: ImageView
    private lateinit var radioName: TextView
    private lateinit var lblRed: TextView
    private lateinit var lblGreen: TextView
    private lateinit var lblYellow: TextView
    private lateinit var lblBlue: TextView
    private var player: ExoPlayer? = null
    private var playing: Channel? = null
    private var fullscreen = false
    private var radioMode = false
    private var editMode = false
    private val selected = HashSet<String>()
    private val hideInfo = Runnable {
        infoBar.animate().alpha(0f).setDuration(300).withEndAction { infoBar.visibility = View.GONE }.start()
    }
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

        recycler = findViewById(R.id.list)
        tvGroup = findViewById(R.id.tvGroup)
        tvInfo = findViewById(R.id.tvInfo)
        barS = findViewById(R.id.barS)
        barQ = findViewById(R.id.barQ)
        tvS = findViewById(R.id.tvS)
        tvQ = findViewById(R.id.tvQ)
        panel = findViewById(R.id.panel)
        playerView = findViewById(R.id.player)
        infoBar = findViewById(R.id.infoBar)
        infoNum = findViewById(R.id.infoNum)
        infoLogo = findViewById(R.id.infoLogo)
        infoName = findViewById(R.id.infoName)
        infoGroup = findViewById(R.id.infoGroup)
        infoBarS = findViewById(R.id.infoBarS)
        infoBarQ = findViewById(R.id.infoBarQ)
        infoTvS = findViewById(R.id.infoTvS)
        infoTvQ = findViewById(R.id.infoTvQ)
        infoBrand = findViewById(R.id.infoBrand)
        radioBox = findViewById(R.id.radioBox)
        radioLogo = findViewById(R.id.radioLogo)
        radioName = findViewById(R.id.radioName)
        lblRed = findViewById(R.id.lblRed)
        lblGreen = findViewById(R.id.lblGreen)
        lblYellow = findViewById(R.id.lblYellow)
        lblBlue = findViewById(R.id.lblBlue)
        updateChips()

        val fontId = resources.getIdentifier("my_font", "font", packageName)
        if (fontId != 0) {
            try {
                ResourcesCompat.getFont(this, fontId)?.let { infoBrand.setTypeface(it, Typeface.BOLD) }
            } catch (_: Exception) {}
        }

        recycler.layoutManager = LinearLayoutManager(this)
        recycler.itemAnimator = null
        recycler.adapter = adapter

        findViewById<View>(R.id.chipRed).setOnClickListener { onRed() }
        findViewById<View>(R.id.chipGreen).setOnClickListener { onGreen() }
        findViewById<View>(R.id.chipYellow).setOnClickListener { toggleEdit() }
        findViewById<View>(R.id.chipBlue).setOnClickListener { onBlue() }
        findViewById<View>(R.id.videoBox).setOnClickListener { setFullscreen(!fullscreen) }

        val wmImage = findViewById<ImageView>(R.id.watermark)
        val wmText = findViewById<TextView>(R.id.watermarkText)
        val logoId = resources.getIdentifier("my_logo", "drawable", packageName)
        if (logoId != 0) {
            wmImage.setImageResource(logoId)
            wmImage.visibility = View.VISIBLE
            wmText.visibility = View.GONE
        } else {
            wmImage.visibility = View.GONE
            wmText.visibility = View.VISIBLE
        }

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

    override fun onStart() {
        super.onStart()
        val ds = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .setUserAgent("Mozilla/5.0")
        val p = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(ds))
            .build()
        p.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                toast(getString(R.string.stream_error))
            }
        })
        playerView.player = p
        player = p
        val c = playing
        if (c != null) startStream(c) else autoPlay()
    }

    override fun onStop() {
        super.onStop()
        if (editMode) saveOrder()
        playerView.player = null
        player?.release()
        player = null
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

    private fun prefs() = getSharedPreferences("kurdtv", MODE_PRIVATE)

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
        val labels = groups.mapIndexed { i, g ->
            val n = if (i == 0) all.size else all.count { it.group == g }
            "$g  ($n)"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(R.string.packages)
            .setSingleChoiceItems(labels, gi) { d, which ->
                d.dismiss()
                if (editMode) exitEdit()
                setFullscreen(false)
                gi = which
                applyGroup()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun showSettings() {
        val items = arrayOf(
            getString(R.string.refresh),
            getString(R.string.playlist_link),
            getString(R.string.reset_order)
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.settings)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> load()
                    1 -> askCode()
                    2 -> resetOrder()
                }
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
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
    // Selected channels keep their order among themselves.
    private fun moveSelected(d: Int) {
        if (!editMode || selected.isEmpty() || shown.size < 2) return

        // Where each shown channel sits inside the full list.
        val slots = IntArray(shown.size)
        var k = 0
        for (i in master.indices) {
            if (k < shown.size && master[i] === shown[k]) {
                slots[k] = i
                k++
            }
        }
        if (k != shown.size) return

        val focusedView = recycler.focusedChild
        val focused = if (focusedView == null) null
        else shown.getOrNull(recycler.getChildAdapterPosition(focusedView))

        val list = shown.toMutableList()
        var moved = false
        if (d < 0) {
            for (i in 1 until list.size) {
                if (list[i].url in selected && list[i - 1].url !in selected) {
                    val t = list[i - 1]
                    list[i - 1] = list[i]
                    list[i] = t
                    moved = true
                }
            }
        } else {
            for (i in list.size - 2 downTo 0) {
                if (list[i].url in selected && list[i + 1].url !in selected) {
                    val t = list[i + 1]
                    list[i + 1] = list[i]
                    list[i] = t
                    moved = true
                }
            }
        }
        if (!moved) return

        val m = master.toMutableList()
        for (i in list.indices) m[slots[i]] = list[i]
        master = m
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

    private fun saveOrder() {
        val snap = master.map { it.url }
        Thread {
            try { orderFile.writeText(snap.joinToString("\n")) } catch (_: Exception) {}
        }.start()
    }

    private fun applyOrder(list: List<Channel>): List<Channel> {
        if (!orderFile.exists()) return list
        return try {
            val idx = HashMap<String, Int>()
            orderFile.readLines().forEachIndexed { i, u -> if (!idx.containsKey(u)) idx[u] = i }
            list.sortedBy { idx[it.url] ?: Int.MAX_VALUE }
        } catch (e: Exception) {
            list
        }
    }

    private fun resetOrder() {
        orderFile.delete()
        if (editMode) exitEdit()
        master = original
        rebuild()
        toast(getString(R.string.order_reset))
    }

    private fun fetch(u: String): String {
        val c = URL(u).openConnection()
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        return c.getInputStream().bufferedReader().use { it.readText() }
    }

    private fun resolve(code: String): String {
        val json = JSONObject(fetch(getString(R.string.codes_url)))
        val key = json.keys().asSequence().firstOrNull { it.equals(code, ignoreCase = true) }
            ?: throw CodeException(getString(R.string.code_invalid))
        val item = json.getJSONObject(key)
        val exp = item.optString("expires", "")
        if (exp.isNotEmpty()) {
            val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            if (today > exp) throw CodeException(getString(R.string.code_expired))
        }
        return item.getString("url")
    }

    private fun load() {
        val code = prefs().getString("code", "") ?: ""
        val direct = prefs().getString("url", "") ?: ""
        if (code.isEmpty() && direct.isEmpty()) return
        toast(getString(R.string.loading))
        Thread {
            try {
                val playlistUrl = if (code.isNotEmpty()) resolve(code) else direct
                val text = fetch(playlistUrl)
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
                    toast(e.message ?: getString(R.string.code_invalid))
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
        master = applyOrder(ch)
        r
