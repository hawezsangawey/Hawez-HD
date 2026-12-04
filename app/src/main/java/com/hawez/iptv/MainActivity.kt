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
    private lateinit var lblGreen: TextView
    private lateinit var lblYellow: TextView
    private var player: ExoPlayer? = null
    private var playing: Channel? = null
    private var fullscreen = false
    private var radioMode = false
    private var editMode = false
    private var grabbed: String? = null
    private val hideInfo = Runnable {
        infoBar.animate().alpha(0f).setDuration(300).withEndAction { infoBar.visibility = View.GONE }.start()
    }
    private val adapter = ChannelAdapter({ updateFooter(it) }, { onRowClick(it) })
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
        lblGreen = findViewById(R.id.lblGreen)
        lblYellow = findViewById(R.id.lblYellow)

        val fontId = resources.getIdentifier("my_font", "font", packageName)
        if (fontId != 0) {
            try {
                ResourcesCompat.getFont(this, fontId)?.let { infoBrand.setTypeface(it, Typeface.BOLD) }
            } catch (_: Exception) {}
        }

        recycler.layoutManager = LinearLayoutManager(this)
        recycler.itemAnimator = null
        recycler.adapter = adapter

        findViewById<View>(R.id.chipRed).setOnClickListener { showPackages() }
        findViewById<View>(R.id.chipGreen).setOnClickListener { toggleEdit() }
        findViewById<View>(R.id.chipYellow).setOnClickListener { toggleRadio() }
        findViewById<View>(R.id.chipBlue).setOnClickListener { showSettings() }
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
        playerView.player = null
        player?.release()
        player = null
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN) {
            when (e.keyCode) {
                KeyEvent.KEYCODE_PROG_RED -> { showPackages(); return true }
                KeyEvent.KEYCODE_PROG_GREEN -> { toggleEdit(); return true }
                KeyEvent.KEYCODE_PROG_YELLOW -> { toggleRadio(); return true }
                KeyEvent.KEYCODE_PROG_BLUE -> { showSettings(); return true }
            }
            if (fullscreen) {
                when (e.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> { step(-1); return true }
                    KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> { step(1); return true }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { setFullscreen(false); return true }
                }
            } else if (editMode) {
                if (grabbed != null) {
                    when (e.keyCode) {
                        KeyEvent.KEYCODE_DPAD_UP -> { moveGrabbed(-1); return true }
                        KeyEvent.KEYCODE_DPAD_DOWN -> { moveGrabbed(1); return true }
                        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> return true
                    }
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
        lblYellow.setText(if (radioMode) R.string.mode_tv else R.string.mode_radio)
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
        setGrabbed(null)
        updateEditUi()
        toast(getString(R.string.edit_on))
    }

    private fun exitEdit() {
        editMode = false
        setGrabbed(null)
        saveOrder()
        updateEditUi()
        toast(getString(R.string.edit_off))
    }

    private fun updateEditUi() {
        lblGreen.setText(if (editMode) R.string.edit_done else R.string.edit)
        tvGroup.setTextColor(if (editMode) Color.parseColor("#FFE066") else Color.WHITE)
        if (editMode) tvInfo.text = getString(R.string.edit_hint)
        else if (shown.isNotEmpty()) updateFooter(0)
        else tvInfo.text = ""
    }

    private fun setGrabbed(u: String?) {
        grabbed = u
        adapter.setGrabbed(u)
    }

    private fun moveGrabbed(d: Int) {
        val gu = grabbed ?: return
        val i = shown.indexOfFirst { it.url == gu }
        val j = i + d
        if (i < 0 || j < 0 || j >= shown.size) return
        val a = shown[i]
        val b = shown[j]
        val m = master.toMutableList()
        val ia = m.indexOfFirst { it === a }
        val ib = m.indexOfFirst { it === b }
        if (ia < 0 || ib < 0) return
        m[ia] = b
        m[ib] = a
        master = m
        all = master.filter { isRadio(it) == radioMode }
        shown = computeShown()
        adapter.move(shown, i, j)
        recycler.scrollToPosition(j)
        recycler.post { recycler.findViewHolderForAdapterPosition(j)?.itemView?.requestFocus() }
        updateFooter(j)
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

    private fun startStream(c: Channel) {
        player?.apply {
            setMediaItem(MediaItem.fromUri(c.url))
            prepare()
            playWhenReady = true
        }
    }

    private fun playChannel(c: Channel) {
        playing = c
        startStream(c)
        adapter.setPlaying(c.url)
        updateRadioBox(c)
        if (fullscreen) showInfo(c)
    }

    private fun updateRadioBox(c: Channel) {
        if (isRadio(c)) {
            radioBox.visibility = View.VISIBLE
            radioName.text = c.name
            if (c.logo.isEmpty()) radioLogo.setImageDrawable(null) else radioLogo.load(c.logo)
        } else {
            radioBox.visibility = View.GONE
        }
    }

    private fun showInfo(c: Channel) {
        val idx = shown.indexOfFirst { it.url == c.url }.let { if (it < 0) 0 else it }
        infoNum.text = String.format(Locale.US, "%04d", idx + 1)
        infoName.text = c.name
        infoGroup.text = c.group
        if (c.logo.isEmpty()) infoLogo.setImageDrawable(null) else infoLogo.load(c.logo)
        val s = Random.nextInt(92, 100)
        val q = Random.nextInt(78, 96)
        infoBarS.progress = s
        infoBarQ.progress = q
        infoTvS.text = "$s%"
        infoTvQ.text = "$q%"
        infoBar.removeCallbacks(hideInfo)
        infoBar.animate().cancel()
        infoBar.visibility = View.VISIBLE
        infoBar.alpha = 0f
        infoBar.animate().alpha(1f).setDuration(250).start()
        infoBar.postDelayed(hideInfo, 4500)
    }

    private fun hideInfoNow() {
        infoBar.removeCallbacks(hideInfo)
        infoBar.animate().cancel()
        infoBar.visibility = View.GONE
    }

    private fun onRowClick(pos: Int) {
        val c = shown.getOrNull(pos) ?: return
        if (editMode) {
            if (grabbed == c.url) {
                setGrabbed(null)
                saveOrder()
            } else {
                setGrabbed(c.url)
            }
            return
        }
        if (playing?.url == c.url) setFullscreen(true) else playChannel(c)
    }

    private fun setFullscreen(b: Boolean) {
        fullscreen = b
        panel.visibility = if (b) View.GONE else View.VISIBLE
        if (b) {
            playing?.let { showInfo(it) }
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
        tvInfo.text = if (editMode) getString(R.string.edit_hint)
        else "${c.name}  |  ${groups[gi]}  |  ${pos + 1}/${shown.size}"
        val s = Random.nextInt(92, 100)
        val q = Random.nextInt(78, 96)
        barS.progress = s
        barQ.progress = q
        tvS.text = "$s%"
        tvQ.text = "$q%"
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}

class ChannelAdapter(
    private val onFocus: (Int) -> Unit,
    private val onClick: (Int) -> Unit
) : RecyclerView.Adapter<ChannelAdapter.VH>() {
    private var items = listOf<Channel>()
    private var playingUrl: String? = null
    private var grabbedUrl: String? = null

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val num: TextView = v.findViewById(R.id.num)
        val logo: ImageView = v.findViewById(R.id.logo)
        val name: TextView = v.findViewById(R.id.name)
        val badge: TextView = v.findViewById(R.id.badge)
    }

    fun submit(l: List<Channel>) { items = l; notifyDataSetChanged() }

    fun move(l: List<Channel>, from: Int, to: Int) {
        items = l
        notifyItemMoved(from, to)
        notifyItemChanged(from)
        notifyItemChanged(to)
    }

    fun setPlaying(u: String?) {
        val old = items.indexOfFirst { it.url == playingUrl }
        playingUrl = u
        val new = items.indexOfFirst { it.url == u }
        if (old >= 0) notifyItemChanged(old)
        if (new >= 0) notifyItemChanged(new)
    }

    fun setGrabbed(u: String?) {
        val old = items.indexOfFirst { it.url == grabbedUrl }
        grabbedUrl = u
        val new = items.indexOfFirst { it.url == u }
        if (old >= 0) notifyItemChanged(old)
        if (new >= 0) notifyItemChanged(new)
    }

    override fun onCreateViewHolder(p: ViewGroup, v: Int) =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_channel, p, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val c = items[pos]
        val isGrabbed = c.url == grabbedUrl
        h.num.text = if (isGrabbed) "↕" else String.format(Locale.US, "%04d", pos + 1)
        h.name.text = c.name
        h.name.setTextColor(
            when {
                isGrabbed -> Color.parseColor("#7CFFB2")
                c.url == playingUrl -> Color.parseColor("#FFE066")
                else -> Color.WHITE
            }
        )
        if (c.logo.isEmpty()) h.logo.setImageDrawable(null) else h.logo.load(c.logo)
        h.badge.text = if (c.name.contains("HD", ignoreCase = true)) "\$HD" else "\$"
        h.itemView.setOnFocusChangeListener { _, has ->
            if (has) {
                val p = h.bindingAdapterPosition
                if (p != RecyclerView.NO_POSITION) onFocus(p)
            }
        }
        h.itemView.setOnClickListener {
            val p = h.bindingAdapterPosition
            if (p != RecyclerView.NO_POSITION) onClick(p)
        }
    }
}
