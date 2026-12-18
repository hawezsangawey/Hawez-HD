package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import coil.load
import java.util.Calendar

// «خشتەی ئەم هەفتەیە» (N11): seven days from today, each with what comes out in Hawez VOD that day (set in the
// panel's «خشتە»), its poster, what it is («ئەڵقەی ٥») and the hour. OK on one asks to be told when it comes out:
// a window then says so (wherever the viewer is in the app), and «بڕۆ بۆ VOD» opens it. Opened from the menu of VOD.
object VodWeek {
    private const val Y = 0xFFFFD400.toInt()
    private const val INK = 0xFF0A1A44.toInt()
    private val DAYS = arrayOf("", "یەکشەممە", "دووشەممە", "سێشەممە", "چوارشەممە", "پێنجشەممە", "هەینی", "شەممە")
    private val GR = intArrayOf(0xFF7C2D12.toInt(), 0xFF1E3A8A.toInt(), 0xFF064E3B.toInt(), 0xFF4C1D95.toInt(), 0xFF7F1D1D.toInt(), 0xFF334155.toInt())

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    // The ones asked for: a line each, «id|at|title|what».
    private fun asked(c: Context) = (prefs(c).getString("vod_rem", "") ?: "").split("\n").filter { it.count { ch -> ch == '|' } >= 3 }
    private fun key(r: VodRel) = r.id + "|" + r.at + "|"
    private fun isAsked(c: Context, r: VodRel) = asked(c).any { it.startsWith(key(r)) }
    private fun toggle(c: Context, r: VodRel, title: String): Boolean {
        val l = asked(c).toMutableList()
        val on = l.removeAll { it.startsWith(key(r)) }.not()
        if (on) l.add(key(r) + title.replace('|', ' ').replace('\n', ' ') + "|" + r.t.replace('|', ' ').replace('\n', ' '))
        prefs(c).edit().putString("vod_rem", l.takeLast(40).joinToString("\n")).apply()
        return on
    }

    // Called with the match alerts (MatchAlert.kt): one that has come out in the last two hours is told, once.
    fun check(a: Activity) {
        val l = asked(a)
        if (l.isEmpty()) return
        val now = System.currentTimeMillis()
        val due = l.firstOrNull { val at = it.split("|")[1].toLongOrNull() ?: 0L; at <= now + 60_000L } ?: return
        prefs(a).edit().putString("vod_rem", (l - due).filter { (it.split("|")[1].toLongOrNull() ?: 0L) > now - 2 * 3_600_000L }.joinToString("\n")).apply()
        val p = due.split("|")
        if ((p[1].toLongOrNull() ?: 0L) < now - 2 * 3_600_000L) return
        Ask.box(a, "Hawez VOD · " + p[2], (if (p[3].isNotBlank()) p[3] + " · " else "") + "ئێستا بەردەستە، سەیری بکە.", null, "بڕۆ بۆ VOD") { VodActivity.open(a) }
    }

    fun show(a: Activity) {
        val d = Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val m = a.resources.displayMetrics.density
        fun dp(v: Float) = (v * m).toInt()
        fun round(c: Int, r: Float, sw: Int = 0, sc: Int = 0) = GradientDrawable().also { g -> g.setColor(c); g.cornerRadius = r * m; if (sw > 0) g.setStroke(sw, sc) }
        fun text(s: String, sp: Float, c: Int, bold: Boolean = false) = TextView(a).also { t -> t.text = s; t.setTextColor(c); t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); if (bold) t.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(t) }
        val root = LinearLayout(a)
        root.orientation = LinearLayout.VERTICAL
        root.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.setPadding(dp(32f), dp(26f), dp(32f), dp(22f))
        root.background = GradientDrawable(GradientDrawable.Orientation.TR_BL, intArrayOf(0xFF1E3A8A.toInt(), 0xFF0B1638.toInt(), 0xFF050A1C.toInt()))
        root.addView(text("خشتەی ئەم هەفتەیە", 28f, Color.WHITE, true))
        root.addView(text("ئەڵقە و فیلمی نوێ · OK لەسەر هەر دانەیەک بۆ ئاگادارکردنەوە", 14f, 0xFFA9B8E0.toInt()), LinearLayout.LayoutParams(-2, -2).also { it.bottomMargin = dp(18f) })
        val row = LinearLayout(a)
        row.layoutDirection = View.LAYOUT_DIRECTION_RTL
        root.addView(row, LinearLayout.LayoutParams(-1, 0, 1f))
        val wait = text("…", 18f, 0xFFC9D3EE.toInt())
        row.addView(wait)
        d.setContentView(root)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
        d.show()
        VodData.cal(a) { all ->
            row.removeAllViews()
            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            val shown = VodData.shown(a)
            var first: View? = null
            for (i in 0 until 7) {
                val from = cal.timeInMillis
                val dayName = DAYS[cal.get(Calendar.DAY_OF_WEEK)]
                val date = cal.get(Calendar.DAY_OF_MONTH).toString() + "/" + (cal.get(Calendar.MONTH) + 1)
                cal.add(Calendar.DAY_OF_MONTH, 1)
                val to = cal.timeInMillis
                val col = LinearLayout(a)
                col.orientation = LinearLayout.VERTICAL
                col.setPadding(dp(12f), dp(12f), dp(12f), dp(12f))
                col.background = round(if (i == 0) 0x22FFFFFF else 0x12FFFFFF, 16f, dp(1f), 0x3378AAFF)
                col.addView(text(dayName, 16f, if (i == 0) Y else Color.WHITE, true))
                col.addView(text(date, 13f, 0xFF8EA2D6.toInt(), true), LinearLayout.LayoutParams(-2, -2).also { it.bottomMargin = dp(10f) })
                val day = all.filter { it.at in from until to }.mapNotNull { r -> shown.firstOrNull { it.id == r.id }?.let { r to it } }.take(3)
                if (day.isEmpty()) {
                    val n = text("—", 22f, 0x668EA2D6, true)
                    n.gravity = Gravity.CENTER
                    col.addView(n, LinearLayout.LayoutParams(-1, 0, 1f))
                }
                day.forEachIndexed { j, (r, x) ->
                    val b = LinearLayout(a)
                    b.orientation = LinearLayout.VERTICAL
                    b.isFocusable = true
                    b.setPadding(dp(4f), dp(4f), dp(4f), dp(6f))
                    val img = ImageView(a)
                    img.scaleType = ImageView.ScaleType.CENTER_CROP
                    img.background = round(GR[(i + j) % GR.size], 10f)
                    img.clipToOutline = true
                    if (x.poster.isNotEmpty()) img.load(x.poster)
                    b.addView(img, LinearLayout.LayoutParams(-1, 0, 1f))
                    b.addView(text(x.title, 15f, Color.WHITE, true).also { t -> t.maxLines = 1 }, LinearLayout.LayoutParams(-2, -2).also { m2 -> m2.topMargin = dp(6f) })
                    if (r.t.isNotBlank()) b.addView(text(r.t, 12f, 0xFFC9D3EE.toInt()).also { t -> t.maxLines = 1 })
                    val c = Calendar.getInstance().also { k -> k.timeInMillis = r.at }
                    b.addView(text(String.format(java.util.Locale.US, "%02d:%02d", c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE)), 16f, Y, true))
                    val bell = text("ئاگادار دەکرێیتەوە ✓", 11f, INK, true)
                    bell.background = round(Y, 6f)
                    bell.setPadding(dp(6f), dp(1f), dp(6f), dp(1f))
                    bell.visibility = if (isAsked(a, r)) View.VISIBLE else View.GONE
                    b.addView(bell, LinearLayout.LayoutParams(-2, -2).also { m2 -> m2.topMargin = dp(4f) })
                    b.setOnFocusChangeListener { v, has -> v.background = if (has) round(0x22FFFFFF, 12f, dp(3f), Y) else null }
                    b.setOnClickListener { bell.visibility = if (toggle(a, r, x.title)) View.VISIBLE else View.GONE }
                    col.addView(b, LinearLayout.LayoutParams(-1, 0, 1f).also { m2 -> if (j > 0) m2.topMargin = dp(6f) })
                    if (first == null) first = b
                }
                row.addView(col, LinearLayout.LayoutParams(0, -1, 1f).also { it.marginStart = if (i > 0) dp(10f) else 0 })
            }
            if (all.isEmpty()) {
                val n = text("هێشتا هیچ شتێک لە خشتەی ئەم هەفتەیەدا نییە", 16f, 0xFFC9D3EE.toInt())
                root.addView(n)
            }
            (first ?: row).let { v -> v.isFocusable = true; v.post { v.requestFocus() } }
        }
    }
}
