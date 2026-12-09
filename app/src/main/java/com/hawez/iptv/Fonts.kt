package com.hawez.iptv

import android.content.Context
import android.graphics.Typeface
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import java.util.WeakHashMap

// The app's own font for Kurdish writing: the first .ttf or .otf file found in app/src/main/assets/fonts
// (or in assets itself). Only writing in Kurdish letters takes it; English words and numbers keep the font
// they had. With no font file there, nothing changes.
object Fonts {
    private var looked = false
    private var face: Typeface? = null

    // The font each text had before, to give it back when its writing is no longer Kurdish.
    private val before = WeakHashMap<TextView, Typeface?>()

    private fun face(ctx: Context): Typeface? {
        if (!looked) {
            looked = true
            for (dir in listOf("fonts", "")) {
                if (face != null) break
                face = try {
                    val name = ctx.assets.list(dir)?.sorted()
                        ?.firstOrNull { it.endsWith(".ttf", true) || it.endsWith(".otf", true) }
                    if (name == null) null else Typeface.createFromAsset(ctx.assets, if (dir.isEmpty()) name else "$dir/$name")
                } catch (_: Exception) { null }
            }
        }
        return face
    }

    // True when the text has a letter of the Arabic script, in which Kurdish (Sorani) is written.
    fun isKurdish(s: CharSequence): Boolean {
        for (ch in s) {
            val c = ch.code
            if (c in 0x0600..0x06FF || c in 0x0750..0x077F || c in 0xFB50..0xFDFF || c in 0xFE70..0xFEFF) return true
        }
        return false
    }

    // Gives a text the font that suits what is written in it now. Bold stays bold.
    // First its words are put into the language chosen in Settings (Lang.kt).
    fun fit(t: TextView) {
        Lang.apply(t)
        val f = face(t.context) ?: return
        if (!before.containsKey(t)) before[t] = t.typeface
        val own = before[t]
        val style = own?.style ?: Typeface.NORMAL
        if (isKurdish(t.text)) t.setTypeface(f, style) else t.setTypeface(own, style)
    }

    // Fits every text under "root" now, and again each time its writing changes.
    fun watch(root: View?) {
        if (root == null || (face(root.context) == null && Lang.code(root.context) == "ku")) return
        if (root is TextView) {
            if (before.containsKey(root)) return
            fit(root)
            root.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) = fit(root)
            })
        } else if (root is ViewGroup) {
            for (i in 0 until root.childCount) watch(root.getChildAt(i))
        }
    }
}
