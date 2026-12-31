package com.hawez.iptv

import android.content.Context
import android.graphics.Color
import android.view.KeyEvent
import android.widget.TextView
import android.widget.Toast

// Edit mode (the yellow key), as on a satellite receiver. OK on a channel opens what can be done to it
// (EditUi.kt): move it, favourite, lock by PIN, hide, choose several, put it at a number, the first order back.
// «جوڵاندن» (MOVE): ▲ ▼ carry the channel, OK sets it down, BACK puts all back as it was.
// «چەند کەناڵ» (MULTI): OK ticks channels; red hides them, green makes them favourites, yellow moves them,
// blue locks them. A remote without colour keys uses 1–4 (MainActivity.kt). Channels pinned in the panel (📌)
// never move. Hidden channels are left out of the list outside Edit mode; locked ones ask for the PIN.
// On a TV and in a car it all has a screen of its own (EditScreen.kt); EditUi.kt is for a phone and a tablet.
class Editor(private val a: MainActivity) {
    enum class Mode { PICK, MOVE, MULTI }

    var mode = Mode.PICK
        private set
    // The order before «جوڵاندن», for BACK.
    private var before: List<Channel>? = null
    private val ui by lazy { EditUi(a, this) }
    private val full by lazy { EditScreen(a, this) }

    private fun prefs() = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    private fun toast(s: String) = Toast.makeText(a, Lang.tr(a, s), Toast.LENGTH_SHORT).show()

    fun hidden(): Set<String> = prefs().getStringSet(Profiles.key(a, "hidden"), null)?.toSet() ?: emptySet()

    private fun setHidden(s: Set<String>) = prefs().edit().putStringSet(Profiles.key(a, "hidden"), HashSet(s)).apply()

    // The channels to list: the hidden ones only while editing.
    fun keep(l: List<Channel>): List<Channel> {
        if (a.editMode) return l
        val h = hidden()
        return if (h.isEmpty()) l else l.filter { it.url !in h }
    }

    // The yellow key: in, out, or (with channels ticked) move them.
    fun toggle() = when {
        !a.editMode -> enter()
        mode == Mode.MULTI -> startMove(null)
        else -> exit()
    }

    private fun enter() {
        a.endSearch()
        if (a.shown.isEmpty()) return
        a.editMode = true
        mode = Mode.PICK
        a.setFullscreen(false)
        a.selected.clear()
        refill()
        if (!PhoneLook.phone(a)) full.open()
        ui()
        if (!full.isOpen) toast("دۆخی دەستکاری: OK لەسەر کەناڵێک دابگرە")
    }

    fun exit() {
        if (mode == Mode.MOVE) before = null
        mode = Mode.PICK
        a.editMode = false
        a.selected.clear()
        save()
        refill()
        a.regroup()
        ui()
        toast(a.getString(R.string.edit_off))
    }

    // BACK while editing: a move undone, the ticks let go, or out of Edit mode.
    fun back() = when (mode) {
        Mode.MOVE -> cancelMove()
        Mode.MULTI -> { mode = Mode.PICK; a.selected.clear(); changed() }
        else -> exit()
    }

    private fun refill() {
        a.all = keep(a.master.filter { isRadio(it) == a.radioMode })
        a.shown = a.computeShown()
        a.adapter.hidden = if (a.editMode) hidden() else emptySet()
        a.adapter.locked = if (a.editMode) Lock.chans(a) else emptySet()
        a.adapter.submit(a.shown)
    }

    private fun ui() {
        a.updateChips()
        chips()
        a.tvGroup.setTextColor(if (a.editMode) Color.parseColor("#FFE066") else Color.WHITE)
        if (a.editMode) a.tvInfo.text = info()
        else if (a.shown.isNotEmpty()) a.updateFooter(0) else a.tvInfo.text = ""
        show()
    }

    // The screen of Edit mode as it now is; at its end the channel list again (or the skin's own).
    private fun show() {
        if (!full.isOpen) return ui.banner()
        if (a.editMode) return full.render()
        full.close()
        a.setFullscreen(false)
    }

    // The four keys on the list's card say what they do in this mode.
    private fun chips() {
        if (!a.editMode) return
        val words = when (mode) {
            Mode.MOVE -> listOf("سەرەوە", "خوارەوە", "—", "—")
            Mode.MULTI -> listOf("شاردنەوە", "دڵخواز", "جوڵاندن", "قوفڵ")
            else -> listOf("—", "—", "تەواو", "—")
        }
        for ((i, id) in listOf(R.id.lblRed, R.id.lblGreen, R.id.lblYellow, R.id.lblBlue).withIndex())
            a.findViewById<TextView?>(id)?.let { it.text = words[i]; Fonts.fit(it) }
    }

    fun info(): String = when (mode) {
        Mode.MOVE -> "▲▼ جوڵاندن  •  OK دانان  •  BACK پاشگەزبوونەوە"
        Mode.MULTI -> "دیاریکراو: ${a.selected.size}  •  OK = ✓"
        else -> "OK لەسەر کەناڵ = هەڵبژاردنەکان  •  زەرد = تەواو"
    }

    fun clear() {
        if (a.selected.isEmpty()) return
        a.selected.clear()
        changed()
    }

    // OK on a row of the list.
    fun pick(c: Channel) {
        when (mode) {
            Mode.MOVE -> finishMove()
            Mode.MULTI -> {
                if (c.pin) return toast("📌 ئەم کەناڵە جێگیرە و ناجووڵێت")
                if (!a.selected.remove(c.url)) a.selected.add(c.url)
                changed()
            }
            else -> ui.menu(c, a.shown.indexOfFirst { it.url == c.url } + 1)
        }
    }

    private fun changed() {
        a.adapter.refresh()
        a.tvInfo.text = info()
        chips()
        show()
    }

    // The colour keys while editing (or 2, 3, 1 on a remote without them).
    fun red() = when (mode) { Mode.MOVE -> move(-1); Mode.MULTI -> hide(); else -> Unit }
    fun green() = when (mode) { Mode.MOVE -> move(1); Mode.MULTI -> fav(); else -> Unit }
    fun blue() = if (mode == Mode.MULTI) lock() else Unit

    // «جوڵاندن»: the channel given (or those ticked) is carried with ▲ ▼.
    fun startMove(c: Channel?) {
        if (c != null) {
            if (c.pin) return toast("📌 ئەم کەناڵە جێگیرە و ناجووڵێت")
            a.selected.clear()
            a.selected.add(c.url)
        }
        if (a.selected.isEmpty()) return need()
        before = a.master
        mode = Mode.MOVE
        changed()
        val t = a.shown.indexOfFirst { it.url in a.selected }
        if (t >= 0) a.recycler.post { a.recycler.findViewHolderForAdapterPosition(t)?.itemView?.requestFocus() }
    }

    private fun finishMove() {
        before = null
        mode = Mode.PICK
        a.selected.clear()
        save()
        changed()
        toast("دانرا")
    }

    private fun cancelMove() {
        val anchor = a.shown.firstOrNull { it.url in a.selected }
        before?.let { a.master = it }
        before = null
        mode = Mode.PICK
        a.selected.clear()
        reshow(anchor, true)
        changed()
    }

    // «هەڵبژاردنی چەند کەناڵ», starting with the channel given.
    fun startMulti(c: Channel) {
        mode = Mode.MULTI
        a.selected.clear()
        if (!c.pin) a.selected.add(c.url)
        changed()
    }

    // Does "f" to one channel alone, as if only it were chosen.
    fun one(c: Channel, f: () -> Unit) {
        val keep = a.selected.toSet()
        a.selected.clear()
        a.selected.add(c.url)
        f()
        a.selected.clear()
        a.selected.addAll(keep)
        changed()
    }

    fun toNumber(c: Channel) {
        if (c.pin) return toast("📌 ئەم کەناڵە جێگیرە و ناجووڵێت")
        ui.number(a.shown.size) { at -> one(c) { place(at) } }
    }

    // Moves the chosen channels up (-1) or down (1).
    fun move(d: Int) {
        if (!a.editMode || a.selected.isEmpty()) return
        val fv = a.recycler.focusedChild
        val focused = if (fv == null) null else a.shown.getOrNull(a.recycler.getChildAdapterPosition(fv))
        a.master = ChannelOrder.move(a.master, a.shown, a.selected, d) ?: return
        val anchor = if (focused != null && focused.url in a.selected) focused
        else if (d < 0) a.shown.firstOrNull { it.url in a.selected }
        else a.shown.lastOrNull { it.url in a.selected }
        reshow(anchor, true)
        if (full.isOpen) full.render()
    }

    private fun place(at: Int) {
        if (a.selected.isEmpty()) return need()
        val first = a.shown.firstOrNull { it.url in a.selected }
        a.master = ChannelOrder.place(a.master, a.shown, a.selected, at) ?: return
        reshow(first, true)
        save()
        toast("گوازرایەوە")
    }

    private fun reshow(anchor: Channel?, focus: Boolean) {
        a.all = keep(a.master.filter { isRadio(it) == a.radioMode })
        a.shown = a.computeShown()
        a.adapter.reorder(a.shown)
        val t = a.shown.indexOfFirst { it.url == anchor?.url }
        if (t >= 0) {
            a.recycler.scrollToPosition(t)
            if (focus) a.recycler.post { a.recycler.findViewHolderForAdapterPosition(t)?.itemView?.requestFocus() }
        }
    }

    fun save() = ChannelOrder.save(a.orderFile, a.master)

    fun reset() {
        if (a.editMode) {
            a.editMode = false
            mode = Mode.PICK
            a.selected.clear()
            ui()
        }
        a.orderFile.delete()
        a.master = ChannelOrder.apply(a.orderFile, Profiles.allowed(a, a.original))
        a.rebuild()
        toast(a.getString(R.string.order_reset))
    }

    private fun need() = toast("سەرەتا بە OK کەناڵ دیاری بکە")

    fun fav() {
        val sel = a.selected.toList()
        if (sel.isEmpty()) return need()
        val f = Lists.favs(a)
        val add = sel.any { it !in f }
        sel.forEach { if ((it in f) != add) Lists.toggleFav(a, it) }
        a.adapter.favs = Lists.favs(a)
        a.adapter.refresh()
        if (full.isOpen) full.render()
        toast(if (add) "★ زیادکرا بۆ دڵخوازەکان" else "لە دڵخوازەکان لابرا")
    }

    fun lock() {
        val sel = a.selected.toList()
        if (sel.isEmpty()) return need()
        if (Lock.pin(a).isEmpty()) return toast("سەرەتا لە ڕێکخستن PIN دابنێ")
        Lock.ask(a, "PIN بنووسە") { typed ->
            val ok = typed == Lock.pin(a)
            if (ok) {
                val l = Lock.chans(a)
                val add = sel.any { it !in l }
                Lock.setChans(a, if (add) l + sel else l - sel.toSet())
                a.adapter.locked = Lock.chans(a)
                a.adapter.refresh()
                if (full.isOpen) full.render()
                toast(if (add) "🔒 داخرا" else "کرایەوە")
            }
            ok
        }
    }

    fun hide() {
        val sel = a.selected.toList()
        if (sel.isEmpty()) return need()
        val h = hidden()
        val add = sel.any { it !in h }
        setHidden(if (add) h + sel else h - sel.toSet())
        a.adapter.hidden = hidden()
        a.adapter.refresh()
        if (full.isOpen) full.render()
        toast(if (add) "شاردرایەوە: لە دەرەوەی دۆخی دەستکاری دیار نابێت" else "دەرخرایەوە")
    }

    // The remote while editing: ▲ ▼, CH+ / CH− and OK carry and set down a channel in «جوڵاندن»;
    // ◀ ▶ do not change the category.
    fun key(e: KeyEvent): Boolean {
        if (mode == Mode.MOVE) when (e.keyCode) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_CHANNEL_UP -> { move(-1); return true }
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> { move(1); return true }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> { if (e.repeatCount == 0) finishMove(); return true }
        }
        if (full.isOpen) return full.key(e)
        val f = a.currentFocus
        if (f != null && a.recycler.findContainingViewHolder(f) != null &&
            (e.keyCode == KeyEvent.KEYCODE_DPAD_LEFT || e.keyCode == KeyEvent.KEYCODE_DPAD_RIGHT)) return true
        return false
    }
}
