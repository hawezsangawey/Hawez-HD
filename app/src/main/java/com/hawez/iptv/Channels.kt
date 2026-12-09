package com.hawez.iptv

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.load
import java.io.File
import java.util.Locale

// Radio is its own playlist: a station is radio only when the list marks it radio="true".
// The admin panel does that for everything in its radio list. Names and categories never decide.
fun isRadio(c: Channel): Boolean = c.radio

// The order of the channels chosen in Edit mode (one stream address per line).
object ChannelOrder {
    fun apply(file: File, list: List<Channel>): List<Channel> {
        if (!file.exists()) return list
        return try {
            val idx = HashMap<String, Int>()
            file.readLines().forEachIndexed { i, u -> if (!idx.containsKey(u)) idx[u] = i }
            list.sortedBy { idx[it.url] ?: Int.MAX_VALUE }
        } catch (e: Exception) {
            list
        }
    }

    fun save(file: File, master: List<Channel>) {
        val snap = master.map { it.url }
        Thread {
            try { file.writeText(snap.joinToString("\n")) } catch (_: Exception) {}
        }.start()
    }

    // Moves every selected channel of "shown" one step up (d = -1) or down (d = 1).
    // Returns the new full list, or null when nothing can move.
    fun move(master: List<Channel>, shown: List<Channel>, selected: Set<String>, d: Int): List<Channel>? {
        if (selected.isEmpty() || shown.size < 2) return null

        // Where each shown channel sits inside the full list.
        val slots = IntArray(shown.size)
        var k = 0
        for (i in master.indices) {
            if (k < shown.size && master[i] === shown[k]) {
                slots[k] = i
                k++
            }
        }
        if (k != shown.size) return null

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
        if (!moved) return null

        val m = master.toMutableList()
        for (i in list.indices) m[slots[i]] = list[i]
        return m
    }
}

class ChannelAdapter(
    private val selected: Set<String>,
    private val onFocus: (Int) -> Unit,
    private val onClick: (Int) -> Unit
) : RecyclerView.Adapter<ChannelAdapter.VH>() {
    private var items = listOf<Channel>()
    private var playingUrl: String? = null

    // What is typed in the search field: drawn yellow in the names (SearchBar.kt).
    var hit = ""

    // A long press of OK on a row (a favourite is added or taken away), and the favourites, marked ★.
    var onLong: ((Int) -> Unit)? = null
    var favs: Set<String> = emptySet()

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val num: TextView = v.findViewById(R.id.num)
        val logo: ImageView = v.findViewById(R.id.logo)
        val name: TextView = v.findViewById(R.id.name)
        val badge: TextView = v.findViewById(R.id.badge)
    }

    fun submit(l: List<Channel>) { items = l; notifyDataSetChanged() }

    // Same channels in a new order: rebind the rows in place.
    fun reorder(l: List<Channel>) {
        items = l
        notifyItemRangeChanged(0, l.size)
    }

    fun refresh() = notifyItemRangeChanged(0, items.size)

    fun setPlaying(u: String?) {
        val old = items.indexOfFirst { it.url == playingUrl }
        playingUrl = u
        val new = items.indexOfFirst { it.url == u }
        if (old >= 0) notifyItemChanged(old)
        if (new >= 0) notifyItemChanged(new)
    }

    override fun onCreateViewHolder(p: ViewGroup, v: Int) =
        VH(LayoutInflater.from(p.context).inflate(R.layout.item_channel, p, false))

    override fun getItemCount() = items.size

    override fun onBindViewHolder(h: VH, pos: Int) {
        val c = items[pos]
        // The row in the colours of the look chosen in Settings (Looks.kt).
        h.itemView.background = Looks.row(h.itemView.context)
        val isSelected = c.url in selected
        h.num.text = if (isSelected) "✓" else String.format(Locale.US, "%04d", pos + 1)
        h.name.text = marked(c.name, hit)
        h.name.setTextColor(
            when {
                isSelected -> Color.parseColor("#7CFFB2")
                c.url == playingUrl -> Looks.now(h.itemView.context).accent
                else -> Color.WHITE
            }
        )
        if (c.logo.isEmpty()) h.logo.setImageDrawable(null) else h.logo.load(c.logo)
        val mark = if (c.url in favs) "★ " else ""
        h.badge.text = mark + if (c.name.contains("HD", ignoreCase = true)) "\$HD" else "\$"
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
        h.itemView.setOnLongClickListener {
            val p = h.bindingAdapterPosition
            val l = onLong
            if (p != RecyclerView.NO_POSITION && l != null) { l(p); true } else false
        }
    }
}
