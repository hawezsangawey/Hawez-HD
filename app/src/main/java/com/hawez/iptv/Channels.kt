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

// The order of the channels chosen in Edit mode (one stream address per line). Pinned channels (hz-pin)
// always come first in their own category, in the list's own order, and nothing moves them. In «هەموو کەناڵەکان»
// they stay among their category's channels: the places of a category are filled with its pinned ones first.
object ChannelOrder {
    fun apply(file: File, list: List<Channel>): List<Channel> {
        var out = list
        if (file.exists()) {
            try {
                val idx = HashMap<String, Int>()
                file.readLines().forEachIndexed { i, u -> if (!idx.containsKey(u)) idx[u] = i }
                out = list.sortedBy { idx[it.url] ?: Int.MAX_VALUE }
            } catch (_: Exception) {}
        }
        val fill = HashMap<String, Iterator<Channel>>()
        for ((g, l) in out.groupBy { it.group }) fill[g] = (list.filter { it.pin && it.group == g } + l.filter { !it.pin }).iterator()
        return out.map { fill.getValue(it.group).next() }
    }

    fun save(file: File, master: List<Channel>) {
        val snap = master.map { it.url }
        Thread {
            try { file.writeText(snap.joinToString("\n")) } catch (_: Exception) {}
        }.start()
    }

    // Where each channel of "shown" sits inside the full list, or null.
    private fun slots(master: List<Channel>, shown: List<Channel>): IntArray? {
        val slots = IntArray(shown.size)
        var k = 0
        for (i in master.indices) {
            if (k < shown.size && master[i] === shown[k]) {
                slots[k] = i
                k++
            }
        }
        return if (k == shown.size) slots else null
    }

    private fun put(master: List<Channel>, slots: IntArray, list: List<Channel>): List<Channel> {
        val m = master.toMutableList()
        for (i in list.indices) m[slots[i]] = list[i]
        return m
    }

    // Moves every selected channel of "shown" one step up (d = -1) or down (d = 1); never past a pinned one.
    // Returns the new full list, or null when nothing can move.
    fun move(master: List<Channel>, shown: List<Channel>, selected: Set<String>, d: Int): List<Channel>? {
        if (selected.isEmpty() || shown.size < 2) return null
        val slots = slots(master, shown) ?: return null
        val list = shown.toMutableList()
        fun free(c: Channel) = c.url !in selected && !c.pin
        var moved = false
        if (d < 0) {
            for (i in 1 until list.size) {
                if (list[i].url in selected && !list[i].pin && free(list[i - 1])) {
                    val t = list[i - 1]; list[i - 1] = list[i]; list[i] = t
                    moved = true
                }
            }
        } else {
            for (i in list.size - 2 downTo 0) {
                if (list[i].url in selected && !list[i].pin && free(list[i + 1])) {
                    val t = list[i + 1]; list[i + 1] = list[i]; list[i] = t
                    moved = true
                }
            }
        }
        return if (moved) put(master, slots, list) else null
    }

    // Puts the selected channels of "shown" together at place "at" (0 = the top), after the pinned ones.
    fun place(master: List<Channel>, shown: List<Channel>, selected: Set<String>, at: Int): List<Channel>? {
        val slots = slots(master, shown) ?: return null
        val sel = shown.filter { it.url in selected && !it.pin }
        if (sel.isEmpty()) return null
        val rest = shown.filter { it !in sel }
        val top = rest.takeWhile { it.pin }.size
        val i = at.coerceIn(top, rest.size)
        return put(master, slots, rest.subList(0, i) + sel + rest.subList(i, rest.size))
    }
}

// Whether a channel's name says HD, also in the small raised letters some lists write it with («ᴴᴰ», «ᶠᴴᴰ», «ᵁᴴᴰ»):
// NFKC turns those into plain ones.
fun saysHd(name: String): Boolean =
    java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFKC).contains("HD", ignoreCase = true)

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
    // In Edit mode: the hidden channels (shown faded) and those locked by PIN (Editor.kt).
    var hidden: Set<String> = emptySet()
    var locked: Set<String> = emptySet()
    // The channels new this week, with how many days ago each came (Fresh.kt); "ages" shows the days too.
    var fresh: Map<String, Int> = emptyMap()
    var ages = false

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val num: TextView = v.findViewById(R.id.num)
        val logo: ImageView = v.findViewById(R.id.logo)
        val name: TextView = v.findViewById(R.id.name)
        val badge: TextView = v.findViewById(R.id.badge)
        val numCol: Int = num.currentTextColor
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
        h.name.text = payName(c, marked(c.name, hit))
        h.name.setTextColor(
            when {
                isSelected -> Color.parseColor("#7CFFB2")
                c.url == playingUrl -> Looks.now(h.itemView.context).accent
                else -> Color.WHITE
            }
        )
        if (c.logo.isEmpty()) h.logo.setImageDrawable(null) else h.logo.load(c.logo)
        val mark = (if (c.url in locked) "🔒 " else "") + (if (c.url in favs) "★ " else "")
        h.itemView.alpha = if (c.url in hidden) 0.4f else 1f
        val b = android.text.SpannableStringBuilder(mark)
        fresh[c.url]?.let { a ->
            b.append("NEW", Pill(h.itemView.resources.displayMetrics.density), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE).append(" ")
            if (ages) b.append(Fresh.ageText(a)).append(" ")
        }
        h.badge.text = b.append(if (saysHd(c.name)) "\$HD" else "\$")
        // In a look whose row under the remote is light (blue), its number and name turn dark there.
        val sk = Looks.now(h.itemView.context)
        val nameCol = h.name.currentTextColor
        val numCol = h.numCol
        val light = Looks.lightOn(sk)
        fun ink(has: Boolean) {
            h.name.setTextColor(if (has && light) sk.ink else nameCol)
            h.num.setTextColor(if (has && light) sk.ink else numCol)
        }
        ink(h.itemView.isFocused)
        h.itemView.setOnFocusChangeListener { _, has ->
            ink(has)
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
