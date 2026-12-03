package com.hawez.iptv

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import java.io.File
import java.net.URL

class MainActivity : AppCompatActivity() {
    private lateinit var channelsView: RecyclerView
    private val groupAdapter = GroupAdapter { selectGroup(it) }
    private val channelAdapter = ChannelAdapter { list, pos -> play(list, pos) }
    private var all: List<Channel> = emptyList()
    private val cacheFile by lazy { File(filesDir, "playlist.m3u") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        val groupsView = findViewById<RecyclerView>(R.id.groups)
        groupsView.layoutManager = LinearLayoutManager(this)
        groupsView.adapter = groupAdapter

        channelsView = findViewById(R.id.channels)
        channelsView.layoutManager = GridLayoutManager(this, 4)
        channelsView.adapter = channelAdapter

        findViewById<Button>(R.id.btnRefresh).setOnClickListener { load() }
        findViewById<Button>(R.id.btnSettings).setOnClickListener { askUrl() }

        if (cacheFile.exists()) {
            try { setData(M3u.parse(cacheFile.readText(), getString(R.string.other_group))) } catch (_: Exception) {}
        }
        if (url().isEmpty()) askUrl() else load()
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
                val list = M3u.parse(text, getString(R.string.other_group))
                runOnUiThread {
                    setData(list)
                    toast(getString(R.string.loaded, list.size))
                }
            } catch (e: Exception) {
                runOnUiThread { toast(getString(R.string.load_failed)) }
            }
        }.start()
    }

    private fun setData(list: List<Channel>) {
        all = list
        val groups = listOf(getString(R.string.all_channels)) + list.map { it.group }.distinct()
        groupAdapter.submit(groups)
        selectGroup(groups[0])
    }

    private fun selectGroup(g: String) {
        val l = if (g == getString(R.string.all_channels)) all else all.filter { it.group == g }
        channelAdapter.submit(l)
    }

    private fun play(list: List<Channel>, pos: Int) {
        Store.list = list
        Store.index = pos
        startActivity(Intent(this, PlayerActivity::class.java))
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}

class GroupAdapter(private val onClick: (String) -> Unit) : RecyclerView.Adapter<GroupAdapter.VH>() {
    private var items = listOf<String>()
    private var sel = 0

    class VH(v: View) : RecyclerView.ViewHolder(v) { val t = v as TextView }

    fun submit(l: List<String>) { items = l; sel = 0; notifyDataSetChanged() }

    override fun onCreateViewHolder(p: ViewGroup, v: Int) =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_group, p, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        h.t.text = items[pos]
        h.t.isSelected = pos == sel
        h.t.setOnClickListener {
            val p = h.bindingAdapterPosition
            if (p == RecyclerView.NO_POSITION) return@setOnClickListener
            val old = sel
            sel = p
            notifyItemChanged(old)
            notifyItemChanged(sel)
            onClick(items[p])
        }
    }
}

class ChannelAdapter(private val onClick: (List<Channel>, Int) -> Unit) : RecyclerView.Adapter<ChannelAdapter.VH>() {
    private var items = listOf<Channel>()

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val logo: ImageView = v.findViewById(R.id.logo)
        val name: TextView = v.findViewById(R.id.name)
    }

    fun submit(l: List<Channel>) { items = l; notifyDataSetChanged() }

    override fun onCreateViewHolder(p: ViewGroup, v: Int) =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_channel, p, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val c = items[pos]
        h.name.text = c.name
        if (c.logo.isEmpty()) h.logo.setImageDrawable(null) else h.logo.load(c.logo)
        h.itemView.setOnClickListener {
            val p = h.bindingAdapterPosition
            if (p != RecyclerView.NO_POSITION) onClick(items, p)
        }
    }
}
