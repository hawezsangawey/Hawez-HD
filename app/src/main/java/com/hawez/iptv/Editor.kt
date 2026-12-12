package com.hawez.iptv

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.InputFilter
import android.text.InputType
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import coil.load

// Edit mode (the yellow button). OK picks channels in the list and they go into a second list beside it,
// «هەڵبژێردراوەکان», with what can be done to them under it. Red / green (and CH+ / CH−) move them up and
// down; ▶ goes over to the second list, ◀ comes back. Channels pinned in the admin panel (📌) cannot be
// picked or moved. Hidden channels are left out of the list outside Edit mode; locked ones ask for the PIN.
class Editor(private val a: MainActivity) {
    private val dp = a.resources.displayMetrics.density
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val fill = ViewGroup.LayoutParams.MATCH_PARENT
    private var side: LinearLayout? = null
    private var rows: LinearLayout? = null
    private var count: TextView? = null
    private var firstAct: View? = null
    // The list row to go back to with ◀.
    private var back = 0

    private fun px(v: Int) = (v * dp).toInt()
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

    fun toggle() = if (a.editMode) exit() else enter()

    private fun enter() {
        a.endSearch()
        if (a.shown.isEmpty()) return
        a.editMode = true
        a.setFullscreen(false)
        a.selected.clear()
        refill()
        ui()
        toast("دۆخی دەستکاری: بە OK کەناڵەکان دیاری بکە")
    }

    fun exit() {
        a.editMode = false
        a.selected.clear()
        save()
        refill()
        a.regroup()
        ui()
        toast(a.getString(R.string.edit_off))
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
        a.tvGroup.setTextColor(if (a.editMode) Color.parseColor("#FFE066") else Color.WHITE)
        if (a.editMode) {
            a.tvInfo.text = info()
            showSide()
        } else {
            side?.visibility = View.GONE
            if (a.shown.isNotEmpty()) a.updateFooter(0) else a.tvInfo.text = ""
        }
    }

    fun info(): String = (if (a.selected.isEmpty()) "OK دیاریکردن" else "دیاریکراو: ${a.selected.size}") +
        "  •  سوور ▲  سەوز ▼  •  ▶ کردارەکان"

    fun clear() {
        if (a.selected.isEmpty()) return
        a.selected.clear()
        changed()
    }

    // OK on a row of the list.
    fun pick(c: Channel) {
        if (c.pin) {
            toast("📌 ئەم کەناڵە جێگیرە و ناجووڵێت")
            return
        }
        if (!a.selected.remove(c.url)) a.selected.add(c.url)
        changed()
    }

    private fun changed() {
        a.adapter.refresh()
        a.tvInfo.text = info()
        fillSide()
    }

    // Moves the selected channels up (-1) or down (1).
    fun move(d: Int) {
        if (!a.editMode) return
        val fv = a.recycler.focusedChild
        val focused = if (fv == null) null else a.shown.getOrNull(a.recycler.getChildAdapterPosition(fv))
        a.master = ChannelOrder.move(a.master, a.shown, a.selected, d) ?: return
        val anchor = if (focused != null && focused.url in a.selected) focused
        else if (d < 0) a.shown.firstOrNull { it.url in a.selected }
        else a.shown.lastOrNull { it.url in a.selected }
        reshow(anchor, fv != null)
    }

    private fun place(at: Int) {
        if (a.selected.isEmpty()) return need()
        val first = a.shown.firstOrNull { it.url in a.selected }
        a.master = ChannelOrder.place(a.master, a.shown, a.selected, at) ?: return
        reshow(first, false)
        toast("گوازرایەوە")
    }

    private fun reshow(anchor: Channel?, focus: Boolean) {
        a.all = keep(a.master.filter { isRadio(it) == a.radioMode })
        a.shown = a.computeShown()
        a.adapter.reorder(a.shown)
        val t = a.shown.indexOfFirst { it.url == anchor?.url }
        if (t >= 0) {
            back = t
            a.recycler.scrollToPosition(t)
            if (focus) a.recycler.post { a.recycler.findViewHolderForAdapterPosition(t)?.itemView?.requestFocus() }
        }
        fillSide()
    }

    fun save() = ChannelOrder.save(a.orderFile, a.master)

    fun reset() {
        if (a.editMode) {
            a.editMode = false
            a.selected.clear()
            ui()
        }
        a.orderFile.delete()
        a.master = ChannelOrder.apply(a.orderFile, Profiles.allowed(a, a.original))
        a.rebuild()
        toast(a.getString(R.string.order_reset))
    }

    private fun need() = toast("سەرەتا لە لیستەکە بە OK کەناڵ دیاری بکە")

    private fun fav() {
        val sel = a.selected.toList()
        if (sel.isEmpty()) return need()
        val f = Lists.favs(a)
        val add = sel.any { it !in f }
        sel.forEach { if ((it in f) != add) Lists.toggleFav(a, it) }
        a.adapter.favs = Lists.favs(a)
        a.adapter.refresh()
        toast(if (add) "★ زیادکرا بۆ دڵخوازەکان" else "لە دڵخوازەکان لابرا")
    }

    private fun lock() {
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
                toast(if (add) "🔒 داخرا" else "کرایەوە")
            }
            ok
        }
    }

    private fun hide() {
        val sel = a.selected.toList()
        if (sel.isEmpty()) return need()
        val h = hidden()
        val add = sel.any { it !in h }
        setHidden(if (add) h + sel else h - sel.toSet())
        a.adapter.hidden = hidden()
        a.adapter.refresh()
        toast(if (add) "شاردرایەوە: لە دەرەوەی دۆخی دەستکاری دیار نابێت" else "دەرخرایەوە")
    }

    // ◀ ▶ and CH+ / CH− while editing.
    fun key(e: KeyEvent): Boolean {
        val f = a.currentFocus
        val row = if (f == null) null else a.recycler.findContainingViewHolder(f)
        val s = side
        val inSide = f != null && s != null && inside(f, s)
        when (e.keyCode) {
            KeyEvent.KEYCODE_CHANNEL_UP -> { move(-1); return true }
            KeyEvent.KEYCODE_CHANNEL_DOWN -> { move(1); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (row != null) {
                    back = row.bindingAdapterPosition.coerceAtLeast(0)
                    firstAct?.requestFocus()
                    return true
                }
                if (inSide) return true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (inSide) {
                    val i = back.coerceIn(0, (a.shown.size - 1).coerceAtLeast(0))
                    a.recycler.scrollToPosition(i)
                    a.recycler.post { a.recycler.findViewHolderForAdapterPosition(i)?.itemView?.requestFocus() }
                    return true
                }
                if (row != null) return true
            }
        }
        return false
    }

    private fun inside(v: View, p: View): Boolean {
        var x: Any? = v
        while (x is View) {
            if (x === p) return true
            x = x.parent
        }
        return false
    }

    // ---- the second list
    private fun text(s: String, sp: Float, color: String, bold: Boolean = false): TextView {
        val t = TextView(a)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(Color.parseColor(color))
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        Fonts.fit(t)
        return t
    }

    private fun pill(c: String) = GradientDrawable().apply { setColor(Color.parseColor(c)); cornerRadius = 14 * dp }

    // Yellow while it has the focus.
    private fun focusable(v: View, label: TextView) {
        v.isFocusable = true
        v.isClickable = true
        v.background = pill("#1AFFFFFF")
        v.setOnFocusChangeListener { _, has ->
            v.background = pill(if (has) "#FFE066" else "#1AFFFFFF")
            label.setTextColor(Color.parseColor(if (has) "#0A1A44" else "#FFFFFF"))
        }
    }

    private fun line() = View(a).apply { setBackgroundColor(Color.parseColor("#59FFE066")) }

    private fun showSide() {
        if (side == null) build()
        side?.visibility = View.VISIBLE
        fillSide()
        sit()
    }

    // Beside the channel list, on the picture.
    private fun sit() {
        val s = side ?: return
        val list = a.findViewById<View>(R.id.panel)
        list.post {
            val at = IntArray(2)
            list.getLocationInWindow(at)
            val lp = s.layoutParams as FrameLayout.LayoutParams
            lp.leftMargin = at[0] + list.width + px(10)
            s.layoutParams = lp
        }
    }

    private fun build() {
        val s = LinearLayout(a)
        s.orientation = LinearLayout.VERTICAL
        s.layoutDirection = View.LAYOUT_DIRECTION_RTL
        s.setPadding(px(14), px(12), px(14), px(12))
        val bg = GradientDrawable(GradientDrawable.Orientation.TL_BR, Looks.now(a).screen)
        bg.cornerRadius = 26 * dp
        bg.setStroke(px(2), Color.parseColor("#FFE066"))
        s.background = bg

        val head = LinearLayout(a)
        head.gravity = Gravity.CENTER_VERTICAL
        head.addView(text("✎  هەڵبژێردراوەکان", 17f, "#FFFFFF", true), LinearLayout.LayoutParams(0, wrap, 1f))
        val n = text("0", 13f, "#0A1A44", true)
        n.background = pill("#FFE066")
        n.setPadding(px(10), px(2), px(10), px(2))
        head.addView(n)
        count = n
        s.addView(head)
        val l1 = LinearLayout.LayoutParams(fill, px(1))
        l1.topMargin = px(8)
        l1.bottomMargin = px(8)
        s.addView(line(), l1)

        val sc = ScrollView(a)
        val r = LinearLayout(a)
        r.orientation = LinearLayout.VERTICAL
        sc.addView(r)
        rows = r
        s.addView(sc, LinearLayout.LayoutParams(fill, 0, 1f))
        val l2 = LinearLayout.LayoutParams(fill, px(1))
        l2.topMargin = px(8)
        l2.bottomMargin = px(8)
        s.addView(line(), l2)

        val acts = listOf<Pair<String, () -> Unit>>(
            "⇡   بۆ سەرەوەی لیست" to { place(0) },
            "#   بۆ ژمارەیەک" to { askNumber() },
            "★   دڵخواز" to { fav() },
            "🔒   قفڵ بە PIN" to { lock() },
            "👁   شاردنەوە" to { hide() },
            "↺   گەڕاندنەوەی ڕیزبەندی" to { reset() }
        )
        for ((label, act) in acts) {
            val t = text(label, 14f, "#FFFFFF", true)
            t.setPadding(px(12), px(8), px(12), px(8))
            focusable(t, t)
            t.setOnClickListener { act() }
            val lp = LinearLayout.LayoutParams(fill, wrap)
            lp.bottomMargin = px(5)
            s.addView(t, lp)
            if (firstAct == null) firstAct = t
        }
        val hint = text("OK لێرە = لابردن  •  ◀ گەڕانەوە بۆ لیست", 11f, "#B3FFFFFF")
        hint.gravity = Gravity.CENTER
        s.addView(hint, LinearLayout.LayoutParams(fill, wrap))

        val lp = FrameLayout.LayoutParams(px(250), fill)
        lp.gravity = Gravity.LEFT or Gravity.TOP
        lp.topMargin = px(16)
        lp.bottomMargin = px(16)
        a.findViewById<ViewGroup>(android.R.id.content).addView(s, lp)
        side = s
    }

    private fun fillSide() {
        val r = rows ?: return
        val lost = r.findFocus() != null
        r.removeAllViews()
        val sel = a.master.filter { it.url in a.selected }
        count?.text = sel.size.toString()
        if (sel.isEmpty()) {
            r.addView(text("هێشتا هیچ کەناڵێک دیاری نەکراوە. لە لیستەکە OK دابگرە.", 13f, "#CCFFFFFF"))
        }
        for (c in sel) {
            val row = LinearLayout(a)
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(px(8), px(6), px(8), px(6))
            val img = ImageView(a)
            img.scaleType = ImageView.ScaleType.FIT_CENTER
            if (c.logo.isNotEmpty()) img.load(c.logo)
            row.addView(img, LinearLayout.LayoutParams(px(34), px(22)))
            val t = text(c.name, 14f, "#FFFFFF")
            t.setSingleLine()
            t.ellipsize = TextUtils.TruncateAt.END
            t.setPadding(px(8), 0, px(4), 0)
            row.addView(t, LinearLayout.LayoutParams(0, wrap, 1f))
            focusable(row, t)
            row.setOnClickListener {
                a.selected.remove(c.url)
                changed()
            }
            val lp = LinearLayout.LayoutParams(fill, wrap)
            lp.bottomMargin = px(4)
            r.addView(row, lp)
        }
        if (lost) (r.getChildAt(0)?.takeIf { it.isFocusable } ?: firstAct)?.requestFocus()
    }

    private fun askNumber() {
        if (a.selected.isEmpty()) return need()
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.gravity = Gravity.CENTER_HORIZONTAL
        box.setPadding(px(22), px(18), px(22), px(18))
        val bg = GradientDrawable(GradientDrawable.Orientation.TL_BR, Looks.now(a).screen)
        bg.cornerRadius = 24 * dp
        bg.setStroke(px(2), Color.parseColor("#FFE066"))
        box.background = bg
        box.addView(text("بۆ ژمارەی چەند؟ (1 تا ${a.shown.size})", 17f, "#FFE066", true))
        val f = EditText(a)
        f.inputType = InputType.TYPE_CLASS_NUMBER
        f.filters = arrayOf(InputFilter.LengthFilter(4))
        f.setTextColor(Color.WHITE)
        f.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28f)
        f.gravity = Gravity.CENTER
        f.imeOptions = EditorInfo.IME_ACTION_DONE
        box.addView(f, LinearLayout.LayoutParams(px(200), wrap))
        fun go() {
            val n = f.text.toString().toIntOrNull() ?: return
            if (n < 1) return
            d.dismiss()
            place(n - 1)
        }
        f.setOnEditorActionListener { _, _, _ -> go(); true }
        val ok = text("OK", 16f, "#FFFFFF", true)
        ok.gravity = Gravity.CENTER
        ok.setPadding(px(30), px(8), px(30), px(8))
        focusable(ok, ok)
        ok.setOnClickListener { go() }
        val lp = LinearLayout.LayoutParams(wrap, wrap)
        lp.topMargin = px(10)
        box.addView(ok, lp)
        d.setContentView(box)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.show()
        f.requestFocus()
    }
}
