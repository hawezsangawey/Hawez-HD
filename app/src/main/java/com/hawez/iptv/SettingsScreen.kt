package com.hawez.iptv

import android.app.Activity
import android.app.Dialog
import android.content.SharedPreferences
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

// Days from today to the day a code ends (a date like 2027-12-05), counted in UTC as the server does.
// 0 = it ends today, below 0 = it has ended. Null when the text is not such a date.
fun daysLeft(expires: String, nowMs: Long): Int? {
    if (expires.length != 10) return null
    val f = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    f.timeZone = TimeZone.getTimeZone("UTC")
    f.isLenient = false
    val end = try { f.parse(expires) } catch (_: Exception) { null }
    if (end == null) return null
    val today = nowMs - nowMs % 86_400_000L
    return ((end.time - today) / 86_400_000L).toInt()
}

// The Settings window (blue button): the code and when it ends, how the resolution is written
// in the info bar, and the list's actions. It is built here in code, in the look of the channel list.
class SettingsScreen(
    private val a: Activity,
    private val prefs: SharedPreferences,
    private val onRefresh: () -> Unit,
    private val onCode: () -> Unit,
    private val onResetOrder: () -> Unit,
    private val onLook: () -> Unit
) {
    private val dp = a.resources.displayMetrics.density
    private val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
    private val fill = ViewGroup.LayoutParams.MATCH_PARENT

    private fun px(v: Int) = (v * dp).toInt()

    private fun text(s: String, sp: Float, color: String, bold: Boolean = false): TextView {
        val t = TextView(a)
        t.text = s
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        t.setTextColor(Color.parseColor(color))
        if (bold) t.typeface = Typeface.DEFAULT_BOLD
        // Kurdish writing takes the app's own font.
        Fonts.fit(t)
        return t
    }

    fun show() {
        val width = minOf(a.resources.displayMetrics.widthPixels - px(32), px(720))
        // Side by side on a TV or a phone lying down; one under the other on a narrow screen.
        val wide = width >= px(520)
        val dialog = Dialog(a)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val card = LinearLayout(a)
        card.orientation = LinearLayout.VERTICAL
        card.layoutDirection = View.LAYOUT_DIRECTION_RTL
        card.setPadding(px(20), px(14), px(20), px(12))
        val back = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#07163A"), Color.parseColor("#0B2F7A"), Color.parseColor("#0E5A8F"))
        )
        back.cornerRadius = 26 * dp
        back.setStroke(px(2), Color.parseColor("#55FFFFFF"))
        card.background = back

        val head = LinearLayout(a)
        head.orientation = LinearLayout.HORIZONTAL
        head.setGravity(Gravity.CENTER_VERTICAL)
        head.addView(text(a.getString(R.string.settings), 22f, "#FFFFFF", true), LinearLayout.LayoutParams(0, wrap, 1f))
        val brand = text(a.getString(R.string.watermark_text), 13f, "#B3FFFFFF")
        brand.typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        brand.letterSpacing = 0.14f
        head.addView(brand, LinearLayout.LayoutParams(wrap, wrap))
        card.addView(head, LinearLayout.LayoutParams(fill, wrap))

        val body = LinearLayout(a)
        body.orientation = if (wide) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        val bodyAt = LinearLayout.LayoutParams(fill, wrap)
        bodyAt.topMargin = px(10)
        card.addView(body, bodyAt)

        val rows = LinearLayout(a)
        rows.orientation = LinearLayout.VERTICAL
        if (wide) {
            body.addView(expiryBox(), LinearLayout.LayoutParams(0, fill, 1f))
            val rowsAt = LinearLayout.LayoutParams(0, wrap, 1.25f)
            rowsAt.marginStart = px(14)
            body.addView(rows, rowsAt)
        } else {
            body.addView(expiryBox(), LinearLayout.LayoutParams(fill, wrap))
            val rowsAt = LinearLayout.LayoutParams(fill, wrap)
            rowsAt.topMargin = px(10)
            body.addView(rows, rowsAt)
        }

        // How the resolution is written in the info bar: a press changes between "1080p" and "FHD".
        var style = prefs.getString("res_style", "p") ?: "p"
        val sample = text(resolutionLabel(1920, 1080, style), 15f, "#FFE066", true)
        sample.setBackgroundResource(R.drawable.badge)
        sample.setPadding(px(10), px(2), px(10), px(2))
        val first = row(a.getString(R.string.set_resolution), sample) {
            style = if (style == "p") "name" else "p"
            prefs.edit().putString("res_style", style).apply()
            sample.text = resolutionLabel(1920, 1080, style)
            onLook()
        }
        rows.addView(first, LinearLayout.LayoutParams(fill, wrap))
        val actions = listOf(
            Pair(R.string.refresh, onRefresh),
            Pair(R.string.playlist_link, onCode),
            Pair(R.string.reset_order, onResetOrder)
        )
        for ((label, action) in actions) {
            val at = LinearLayout.LayoutParams(fill, wrap)
            at.topMargin = px(4)
            rows.addView(row(a.getString(label), null) { dialog.dismiss(); action() }, at)
        }

        // The device's letters are the ones the admin page shows for a code in use.
        val version = try { a.packageManager.getPackageInfo(a.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
        val about = text(a.getString(R.string.set_about, Access.deviceTag(a), version), 12f, "#99FFFFFF")
        about.gravity = Gravity.CENTER
        val aboutAt = LinearLayout.LayoutParams(fill, wrap)
        aboutAt.topMargin = px(8)
        card.addView(about, aboutAt)

        val scroll = ScrollView(a)
        scroll.addView(card, ViewGroup.LayoutParams(fill, wrap))
        dialog.setContentView(scroll)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        dialog.show()
        dialog.window?.setLayout(width, wrap)
        first.requestFocus()
    }

    // The box that tells when the code ends: green while there is time, yellow in the last month, red in the last week.
    private fun expiryBox(): LinearLayout {
        val box = LinearLayout(a)
        box.orientation = LinearLayout.VERTICAL
        box.setGravity(Gravity.CENTER_VERTICAL)
        box.setPadding(px(16), px(12), px(16), px(12))
        val back = GradientDrawable()
        back.setColor(Color.parseColor("#1FFFFFFF"))
        back.cornerRadius = 18 * dp
        back.setStroke(px(1), Color.parseColor("#40FFFFFF"))
        box.background = back

        val code = prefs.getString("code", "") ?: ""
        val expires = (if (code.isEmpty()) null else prefs.getString("expires", null)) ?: ""
        val days = daysLeft(expires, System.currentTimeMillis())
        var state = "—"
        var color = "#FFFFFF"
        var until = ""
        if (expires == "none") {
            state = a.getString(R.string.set_no_expiry)
            color = "#2ED47A"
        } else if (days != null) {
            state = when {
                days < 0 -> a.getString(R.string.set_expired)
                days == 0 -> a.getString(R.string.set_ends_today)
                else -> a.getString(R.string.set_days_left, days)
            }
            color = if (days <= 7) "#FF4D4D" else if (days <= 30) "#FFD400" else "#2ED47A"
            until = a.getString(
                R.string.set_until,
                expires.substring(8, 10) + "/" + expires.substring(5, 7) + "/" + expires.substring(0, 4)
            )
        }

        box.addView(text(a.getString(R.string.set_expiry), 14f, "#CCFFFFFF"), LinearLayout.LayoutParams(fill, wrap))
        val stateAt = LinearLayout.LayoutParams(fill, wrap)
        stateAt.topMargin = px(2)
        box.addView(text(state, 24f, color, true), stateAt)
        if (until.isNotEmpty()) box.addView(text(until, 16f, "#FFFFFF"), LinearLayout.LayoutParams(fill, wrap))
        if (code.isNotEmpty()) {
            val line = LinearLayout(a)
            line.orientation = LinearLayout.HORIZONTAL
            line.setGravity(Gravity.CENTER_VERTICAL)
            line.addView(text(a.getString(R.string.set_code), 14f, "#CCFFFFFF"), LinearLayout.LayoutParams(wrap, wrap))
            val value = text(code, 15f, "#FFE066", true)
            value.typeface = Typeface.MONOSPACE
            value.textDirection = View.TEXT_DIRECTION_LTR
            val valueAt = LinearLayout.LayoutParams(wrap, wrap)
            valueAt.marginStart = px(8)
            line.addView(value, valueAt)
            val lineAt = LinearLayout.LayoutParams(fill, wrap)
            lineAt.topMargin = px(8)
            box.addView(line, lineAt)
        }
        return box
    }

    // One line of the window: a label, a value at its end when there is one, and what a press does.
    // The remote's focus is shown by the same glass as the rows of the channel list.
    private fun row(label: String, value: View?, onClick: () -> Unit): LinearLayout {
        val r = LinearLayout(a)
        r.orientation = LinearLayout.HORIZONTAL
        r.setGravity(Gravity.CENTER_VERTICAL)
        r.setBackgroundResource(R.drawable.glass_row)
        r.isFocusable = true
        r.isClickable = true
        r.minimumHeight = px(42)
        r.setPadding(px(14), px(4), px(14), px(4))
        r.addView(text(label, 17f, "#FFFFFF"), LinearLayout.LayoutParams(0, wrap, 1f))
        if (value != null) {
            val at = LinearLayout.LayoutParams(wrap, wrap)
            at.marginStart = px(10)
            r.addView(value, at)
        }
        r.setOnClickListener { onClick() }
        return r
    }
}
