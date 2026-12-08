package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import java.text.SimpleDateFormat
import java.util.Locale

// One reminder: a programme of a channel, by the time it starts.
class Reminder(val start: Long, val url: String, val title: String, val ch: String)

// Reminders as kept in Settings: one a line, "start<TAB>link<TAB>title<TAB>channel".
fun readReminders(s: String): List<Reminder> = s.split("\n").mapNotNull { l ->
    val p = l.split("\t")
    val t = p.getOrNull(0)?.toLongOrNull()
    if (p.size < 4 || t == null) null else Reminder(t, p[1], p[2], p[3])
}
fun writeReminders(l: List<Reminder>): String =
    l.joinToString("\n") { it.start.toString() + "\t" + it.url + "\t" + it.title.replace('\t', ' ').replace('\n', ' ') + "\t" + it.ch.replace('\t', ' ') }

// Those whose programme starts within a minute (or started in the last ten), and those still to come.
fun splitReminders(l: List<Reminder>, now: Long): Pair<List<Reminder>, List<Reminder>> {
    val due = l.filter { it.start <= now + 60_000L && it.start > now - 10 * 60_000L }
    val keep = l.filter { it.start > now + 60_000L }
    return Pair(due, keep)
}

// "Remind me": a programme of the guide that is still to come is marked, and when it starts a window asks
// whether to watch it (Live.kt). Settings can turn reminders off.
object Reminders {
    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    fun on(c: Context) = prefs(c).getBoolean("remind_on", true)
    fun all(c: Context) = readReminders(prefs(c).getString("reminders", "") ?: "")
    fun save(c: Context, l: List<Reminder>) = prefs(c).edit().putString("reminders", writeReminders(l.take(50))).apply()
    fun has(c: Context, url: String, start: Long) = all(c).any { it.url == url && it.start == start }

    // True when the programme is to be reminded of now.
    fun toggle(c: Context, ch: Channel, p: Prog): Boolean {
        val l = all(c)
        val had = l.any { it.url == ch.url && it.start == p.start }
        save(c, if (had) l.filter { !(it.url == ch.url && it.start == p.start) } else l + Reminder(p.start, ch.url, p.title, ch.name))
        return !had
    }

    // The reminders that are due now; they are taken out of the list.
    fun take(c: Context, now: Long): List<Reminder> {
        val (due, keep) = splitReminders(all(c), now)
        if (due.isNotEmpty() || keep.size != all(c).size) save(c, keep)
        return due
    }
}

// The full programme guide: the channels that have one on the right, the programmes of the one the remote
// stands on beside them. OK on the programme on air plays the channel; OK on one to come marks a reminder.
object Guide {
    fun show(a: Activity, all: List<Channel>, play: (Channel) -> Unit) {
        val now = System.currentTimeMillis()
        val chans = all.filter { !isRadio(it) && Epg.all(it).any { p -> p.stop > now } }
        val body = LinearLayout(a)
        body.layoutDirection = View.LAYOUT_DIRECTION_RTL
        if (chans.isEmpty()) {
            body.addView(Look.text(a, "خشتەی بەرنامەکان هێشتا نەهاتووە. لە پانێڵ لینکی EPG دابنێ یان دواتر هەوڵ بدەوە.", 18f, "#CFD8EE"))
            Look.screen(a, "📅 خشتەی بەرنامەکان", body)
            return
        }
        val left = LinearLayout(a)
        left.orientation = LinearLayout.VERTICAL
        val leftScroll = ScrollView(a)
        leftScroll.addView(left)
        val right = LinearLayout(a)
        right.orientation = LinearLayout.VERTICAL
        val rightScroll = ScrollView(a)
        rightScroll.addView(right)
        body.addView(leftScroll, LinearLayout.LayoutParams(Look.px(a, 250f), -1))
        body.addView(rightScroll, LinearLayout.LayoutParams(0, -1, 1f).also { it.marginStart = Look.px(a, 14f) })
        val d = Look.screen(a, "📅 خشتەی بەرنامەکان", body)
        val clock = SimpleDateFormat("HH:mm", Locale.US)
        var first: View? = null
        for (c in chans) {
            val r = LinearLayout(a)
            r.orientation = LinearLayout.VERTICAL
            r.setPadding(Look.px(a, 12f), Look.px(a, 8f), Look.px(a, 12f), Look.px(a, 8f))
            Look.focusable(r)
            r.addView(Look.text(a, c.name, 17f, "#FFFFFF", true).also { it.maxLines = 1 })
            r.addView(Look.text(a, Epg.of(c).first?.title ?: "—", 13f, "#AAB6D3").also { it.maxLines = 1 })
            r.setOnFocusChangeListener { _, has -> if (has) progs(a, right, c, clock) { d.dismiss(); play(c) } }
            r.setOnClickListener { d.dismiss(); play(c) }
            left.addView(r, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = Look.px(a, 5f) })
            if (first == null) first = r
        }
        first?.requestFocus()
    }

    // The programmes of one channel, from the one on air on.
    private fun progs(a: Activity, box: LinearLayout, c: Channel, clock: SimpleDateFormat, watch: () -> Unit) {
        box.removeAllViews()
        val now = System.currentTimeMillis()
        box.addView(Look.text(a, c.name, 20f, "#FFE066", true))
        for (p in Epg.all(c).filter { it.stop > now }.take(40)) {
            val on = p.start <= now
            val r = LinearLayout(a)
            r.gravity = Gravity.CENTER_VERTICAL
            r.setPadding(Look.px(a, 12f), Look.px(a, 9f), Look.px(a, 12f), Look.px(a, 9f))
            Look.focusable(r)
            val t = Look.text(a, clock.format(p.start) + " – " + clock.format(p.stop), 15f, if (on) "#FFD400" else "#CFD8EE", on)
            t.textDirection = View.TEXT_DIRECTION_LTR
            r.addView(t, LinearLayout.LayoutParams(Look.px(a, 120f), -2))
            val name = Look.text(a, p.title, 17f, "#FFFFFF", on)
            r.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
            val mark = Look.text(a, mark(a, c, p, on), 15f, if (on) "#FF8A8A" else "#FFD400", true)
            r.addView(mark)
            r.setOnClickListener {
                when {
                    on -> watch()
                    !Reminders.on(a) -> Toastish.say(a, "بیرخستنەوە لە Settings کوژاوەتەوە")
                    else -> {
                        val now2 = Reminders.toggle(a, c, p)
                        mark.text = mark(a, c, p, false)
                        Toastish.say(a, if (now2) "⏰ لە کاتی خۆیدا ئاگادارت دەکەینەوە" else "بیرخستنەوە لابرا")
                    }
                }
            }
            box.addView(r, LinearLayout.LayoutParams(-1, -2).also { it.topMargin = Look.px(a, 4f) })
        }
    }

    private fun mark(a: Activity, c: Channel, p: Prog, on: Boolean) = when {
        on -> "● ئێستا"
        Reminders.has(a, c.url, p.start) -> "⏰"
        else -> ""
    }
}
