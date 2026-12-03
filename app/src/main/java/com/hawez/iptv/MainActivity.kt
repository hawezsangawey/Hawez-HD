package com.hawez.iptv

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import java.io.File
import java.net.URL
import java.util.Locale
import kotlin.random.Random

class MainActivity : AppCompatActivity() {
    private lateinit var recycler: RecyclerView
    private lateinit var tvGroup: TextView
    private lateinit var tvInfo: TextView
    private lateinit var barS: ProgressBar
    private lateinit var barQ: ProgressBar
    private lateinit var tvS: TextView
    private lateinit var tvQ: TextView
    private val adapter = ChannelAdapter({ updateFooter(it) }, { play(it) })
    private var all: List<Channel> = emptyList()
    private var groups: List<String> = emptyList()
    private var shown: List<Channel> = emptyList()
    private var gi = 0
    private val cacheFile by lazy { File(filesDir, "playlist.m3u") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        recycler = findViewById(R.id.list)
        tvGroup = findViewById(R.id.tvGroup)
        tvInfo = findViewById(R.id.tvInfo)
        barS = findViewById(R.id.barS)
        barQ = findViewById(R.id.barQ)
        tvS = findViewById(R.id.tvS)
        tvQ = findViewById(R.id.tvQ)

        recycler.layoutManager = LinearLayoutManager(this)
        recycler.itemAnimator = null
        recycler.adapter = adapter

        findViewById<Button>(R.id.btnRefresh).setOnClickListener { load() }
        findViewById<Button>(R.id.btnSettings).setOnClickListener { askUrl() }

        if (cacheFile.exists()) {
            try { setData(M3u.parse(cacheFile.readText(), getString(R.string.other_group))) } catch (_: Exception) {}
        }
        if (url().isEmpty()) askUrl() else load()
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.action == KeyEvent.ACTION_DOWN) {
            when (e.keyCode) {
                KeyEvent.KEYCODE_PROG_RED -> { load(); return true }
                KeyEvent.KEYCODE_PROG_GREEN -> { askUrl(); return true }
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    val f = currentFocus
                    if (f != null && recycler.findContainingViewHolder(f) != null) {
                        changeGroup(if (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1)
                        return true
                    }
                }
            }
        }
        return super.dispatchKeyEvent(e)
    }

    private fun prefs() = getSharedPreferences("kurdtv", MODE_PRIVATE)
    private fun url(): String = prefs().getString("url", getString(R.string.default_url)) ?: ""

    private fun askUrl() {
        val input = EditText(this)
        input.inputType = InputType.TYPE_TEXT_VARIATION_URI
        input.setText(url())
        input.hint = "https://.../list.m3u8"
        AlertDialog.Builder(this)
            .setTitle(R.string.enter_url)
            .setView(input)
            .setPositiveButton(R.string.save) { _, _ ->
                prefs().edit().putString("url", input.text.toString().trim()).apply()
                load()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    private fun load() {
        val u = url()
        if (u.isEmpty()) return
        toast(getString(R.string.loading))
        Thread {
            try {
                val c = URL(u).openConnection()
                c.connectTimeout = 15000
                c.readTimeout = 30000
                c.setRequestProperty("User-Agent", "Mozilla/5.0")
                val text = c.getInputStream().bufferedReader().use { it.readText() }
                cacheFile.writeText(text)
                val parsed = M3u.parse(text, getString(R.string.other_group))
                runOnUiThread {
                    setData(parsed)
                    toast(getString(R.string.loaded, parsed.size))
                }
            } catch (e: Exception) {
                runOnUiThread { toast(getString(R.string.load_failed)) }
            }
        }.start()
    }

    private fun setData(ch: List<Channel>) {
        all = ch
        groups = listOf(getString(R.string.all_channels)) + ch.map { it.group }.distinct()
        gi = 0
        applyGroup()
    }

    private fun changeGroup(d: Int) {
        if (groups.size < 2) return
        gi = (gi + d + groups.size) % groups.size
        applyGroup()
    }

    private fun applyGroup() {
        val g = groups[gi]
        shown = if (gi == 0) all else all.filter { it.group == g }
        tvGroup.text = g
        adapter.submit(shown)
        if (shown.isNotEmpty()) updateFooter(0) else tvInfo.text = ""
        recycler.post {
            recycler.scrollToPosition(0)
            recycler.post { recycler.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus() }
        }
    }

    private fun updateFooter(pos: Int) {
        if (pos !in shown.indices) return
        val c = shown[pos]
        tvInfo.text = "${c.name}  |  ${groups[gi]}  |  ${pos + 1}/${shown.size}"
        val s = Random.nextInt(92, 100)
        val q = Random.nextInt(78, 96)
        barS.progress = s
        barQ.progress = q
        tvS.text = "$s%"
        tvQ.text = "$q%"
    }

    private fun play(pos: Int) {
        Store.list = shown
        Store.index = pos
        startActivity(Intent(this, PlayerActivity::class.java))
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}

class ChannelAdapter(
    private val onFocus: (Int) -> Unit,
    private val onClick: (Int) -> Unit
) : RecyclerView.Adapter<ChannelAdapter.VH>() {
    private var items = listOf<Channel>()

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val num: TextView = v.findViewById(R.id.num)
        val logo: ImageView = v.findViewById(R.id.logo)
        val name: TextView = v.findViewById(R.id.name)
        val badge: TextView = v.findViewById(R.id.badge)
    }

    fun submit(l: List<Channel>) { items = l; notifyDataSetChanged() }

    override fun onCreateViewHolder(p: ViewGroup, v: Int) =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_channel, p, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val c = items[pos]
        h.num.text = String.format(Locale.US, "%04d", pos + 1)
        h.name.text = c.name
        if (c.logo.isEmpty()) h.logo.setImageDrawable(null) else h.logo.load(c.logo)
        h.badge.visibility = if (c.name.contains("HD", ignoreCase = true)) View.VISIBLE else View.GONE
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
