package com.hawez.iptv

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

// Hawez VOD's films and series, as the server gives them to this code (GET /vod?code=, vod.js on the server), and
// what has been watched of them. The list is kept on the TV and asked for again only after half an hour, so that
// opening VOD costs the free server almost nothing. A «💎 Premium» item comes to a Free code with the locked link
// in place of its own (Premium.locked, Trial.kt): it is shown, and asks for Premium when it is opened.
class VodEp(val t: String, val src: String, val s: Int = 1)

// One film of «کەناڵی ٩٠٠» (N6): from "at" (ms) for "mins" minutes; "ep", the episode of a series.
class VodSlot(val at: Long, val id: String, val ep: Int, val mins: Int) { val end get() = at + mins * 60_000L }

// N11: what comes out when, in «خشتەی ئەم هەفتەیە» ("t": «ئەڵقەی ٥»). N12: one of the actors or the people behind it.
class VodRel(val at: Long, val id: String, val t: String)
class VodPerson(val n: String, val r: String, val p: String)

class VodItem(
    val id: String, val series: Boolean, val title: String, val poster: String, val desc: String,
    val cat: String, val year: Int, val pay: Boolean, val src: String, val eps: List<VodEp>,
    // VF3 of the panel: «Skip Intro» from and to (seconds), a subtitle file, a trailer, its collections, the next
    // episode by itself, and when it was added (for «نوێ», the last seven days).
    val intro: Pair<Int, Int>? = null, val sub: String = "", val trailer: String = "", val coll: List<String> = emptyList(),
    val next: Boolean = true, val added: Long = 0L,
    // N5: for Premium first, until the day "early" (YYYY-MM-DD); "soon" while that day has not come.
    val soon: Boolean = false, val early: String = "", val cast: List<VodPerson> = emptyList()
) {
    val fresh get() = added > 0 && System.currentTimeMillis() - added < 7 * 86_400_000L
    // The link of the film, or of episode "i" of a series.
    fun link(i: Int) = if (series) eps.getOrNull(i)?.src ?: "" else src
    fun locked(i: Int) = Premium.locked(link(i))
    // The key its watched minutes are kept under.
    fun key(i: Int) = if (series) "$id#$i" else id
}

// A category: its name, and a short one for the menu of VOD (VodRail.kt).
class VodCat(val id: String, val name: String, val short: String)

object VodData {
    // The categories, in their order, as the server sends them with the films (vodcats.js); these until it has.
    @Volatile var cats = listOf(VodCat("kurdi", "فیلمی کوردی", "فیلمی کوردی"), VodCat("dub", "فیلمی دۆبلاژی کوردی", "فیلمی دۆبلاژ"),
        VodCat("series", "زنجیرە", "زنجیرە"), VodCat("kids", "منداڵان", "منداڵان"), VodCat("doc", "دۆکیۆمێنتاری", "دۆکیۆمێنتاری"))
        private set
    fun catName(k: String) = cats.firstOrNull { it.id == k }?.name ?: ""
    // A child's profile has the children's alone (shown).
    fun catsOf(c: Context) = if (Profiles.now(c).kids) cats.filter { it.id == "kids" } else cats

    private const val FRESH_MS = 30 * 60_000L
    @Volatile var items: List<VodItem> = emptyList()
    // N5: the ten most watched of the last seven days, as the server counts them.
    @Volatile var top: List<String> = emptyList()
    @Volatile private var at = 0L
    private val main = Handler(Looper.getMainLooper())

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)

    private fun parse(s: String): List<VodItem> {
        val root = JSONObject(s)
        val a = root.optJSONArray("items") ?: JSONArray()
        val tp = root.optJSONArray("top")
        top = if (tp == null) emptyList() else (0 until tp.length()).map { tp.optString(it) }
        val cs = root.optJSONArray("cats") ?: JSONArray()
        val got = (0 until cs.length()).mapNotNull { cs.optJSONObject(it) }.filter { it.optString("id").isNotEmpty() && it.optString("n").isNotEmpty() }
            .map { VodCat(it.optString("id"), it.optString("n"), it.optString("s").ifEmpty { it.optString("n") }) }
        if (got.isNotEmpty()) cats = got
        val out = ArrayList<VodItem>()
        for (i in 0 until a.length()) {
            val o = a.optJSONObject(i) ?: continue
            val e = o.optJSONArray("eps") ?: JSONArray()
            val eps = (0 until e.length()).mapNotNull { j -> e.optJSONObject(j)?.let { VodEp(it.optString("t"), it.optString("src"), it.optInt("s", 1)) } }
            val ia = o.optJSONArray("intro")
            val co = o.optJSONArray("coll")
            val ca = o.optJSONArray("cast") ?: JSONArray()
            val cast = (0 until ca.length()).mapNotNull { j -> ca.optJSONObject(j)?.let { VodPerson(it.optString("n"), it.optString("r"), it.optString("p")) } }.filter { it.n.isNotBlank() }
            val added = try { java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US).also { f -> f.timeZone = java.util.TimeZone.getTimeZone("UTC") }
                .parse(o.optString("at").take(19))?.time ?: 0L } catch (_: Exception) { 0L }
            out.add(VodItem(o.optString("id"), o.optString("kind") == "series", o.optString("title"), o.optString("poster"),
                o.optString("desc"), o.optString("cat"), o.optInt("year"), o.optBoolean("pay"), o.optString("src"), eps,
                if (ia != null && ia.length() == 2) ia.optInt(0) to ia.optInt(1) else null, o.optString("sub"), o.optString("trailer"),
                if (co == null) emptyList() else (0 until co.length()).map { co.optString(it) }.filter { it.isNotBlank() },
                o.optBoolean("next", true), added, o.optBoolean("soon"), o.optString("early"), cast))
        }
        return out.filter { it.id.isNotEmpty() && (if (it.series) it.eps.isNotEmpty() else it.src.isNotEmpty()) }
    }

    // The list: at once from what is kept, then from the server when it is older than half an hour (or "again").
    // "done" is called on the main thread, once or twice; "err" when nothing at all could be shown.
    fun load(c: Context, again: Boolean, done: (List<VodItem>) -> Unit, err: (String) -> Unit) {
        val p = prefs(c)
        if (items.isEmpty()) {
            try { items = parse(p.getString("vod_list", "") ?: "") ; at = p.getLong("vod_at", 0L) } catch (_: Exception) {}
        }
        if (items.isNotEmpty()) done(items)
        if (!again && items.isNotEmpty() && System.currentTimeMillis() - at < FRESH_MS) return
        if (Guard.found(c) != null) { if (items.isEmpty()) err("VOD لەگەڵ VPN یان ئەپی گرتنی لینک کار ناکات"); return }
        val code = p.getString("code", "") ?: ""
        val u = c.getString(R.string.api_url).trimEnd('/') + "/vod?code=" + URLEncoder.encode(code, "UTF-8") + "&device=" + Access.deviceKey(c)
        val app = c.applicationContext
        Thread {
            try {
                val h = URL(u).openConnection() as HttpURLConnection
                h.connectTimeout = 10_000
                h.readTimeout = 15_000
                val text = try {
                    if (h.responseCode == 403) throw IllegalStateException("code")
                    h.inputStream.bufferedReader().use { it.readText() }
                } finally { h.disconnect() }
                val l = parse(text)
                items = l
                at = System.currentTimeMillis()
                prefs(app).edit().putString("vod_list", text).putLong("vod_at", at).apply()
                main.post { done(l) }
            } catch (e: Exception) {
                val why = if (e.message == "code") "کۆدەکەت بۆ VOD کار ناکات" else "ئینتەرنێت نییە یان سێرڤەر وەڵام نادات"
                main.post { if (items.isEmpty()) err(why) }
            }
        }.start()
    }

    // N6: the films of «کەناڵی ٩٠٠» not yet over, and how far this TV's clock is from the server's (ms to add).
    // "done" on the main thread; an empty list when it could not be had.
    fun sched(c: Context, done: (List<VodSlot>, Long) -> Unit) {
        val code = prefs(c).getString("code", "") ?: ""
        val u = c.getString(R.string.api_url).trimEnd('/') + "/vod?ch=1&code=" + URLEncoder.encode(code, "UTF-8") + "&device=" + Access.deviceKey(c)
        Thread {
            var l = emptyList<VodSlot>()
            var skew = 0L
            try {
                val h = URL(u).openConnection() as HttpURLConnection
                h.connectTimeout = 10_000
                h.readTimeout = 15_000
                val o = try { JSONObject(h.inputStream.bufferedReader().use { it.readText() }) } finally { h.disconnect() }
                if (o.has("now")) skew = o.optLong("now") - System.currentTimeMillis()
                val a = o.optJSONArray("sched") ?: JSONArray()
                l = (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { VodSlot(it.optLong("at"), it.optString("id"), it.optInt("ep"), it.optInt("mins", 120)) } }
            } catch (_: Exception) {}
            main.post { done(l, skew) }
        }.start()
    }

    // N11: the week's calendar, as «sched» above; "done" on the main thread, empty when it could not be had.
    fun cal(c: Context, done: (List<VodRel>) -> Unit) {
        val code = prefs(c).getString("code", "") ?: ""
        val u = c.getString(R.string.api_url).trimEnd('/') + "/vod?cal=1&code=" + URLEncoder.encode(code, "UTF-8") + "&device=" + Access.deviceKey(c)
        Thread {
            var l = emptyList<VodRel>()
            try {
                val h = URL(u).openConnection() as HttpURLConnection
                h.connectTimeout = 10_000
                h.readTimeout = 15_000
                val o = try { JSONObject(h.inputStream.bufferedReader().use { it.readText() }) } finally { h.disconnect() }
                val a = o.optJSONArray("cal") ?: JSONArray()
                l = (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { VodRel(it.optLong("at"), it.optString("id"), it.optString("t")) } }
            } catch (_: Exception) {}
            main.post { done(l) }
        }.start()
    }

    // One small call to the server (vod.js), not waited for: "w" when a film is left or ends (N17), "ask" for a film
    // looked for and not found (N4).
    private fun tell(c: Context, what: String) {
        val code = prefs(c).getString("code", "") ?: ""
        val u = c.getString(R.string.api_url).trimEnd('/') + "/vod?code=" + URLEncoder.encode(code, "UTF-8") + "&device=" + Access.deviceKey(c) + "&" + what
        Thread { try { val h = URL(u).openConnection() as HttpURLConnection; h.connectTimeout = 10_000; h.readTimeout = 10_000; h.responseCode; h.disconnect() } catch (_: Exception) {} }.start()
    }
    fun report(c: Context, it: VodItem, ep: Int, mins: Int, stop: Int, done: Boolean) =
        tell(c, "w=" + URLEncoder.encode(it.id + "|" + ep + "|" + mins + "|" + stop + "|" + (if (done) "1" else "0"), "UTF-8"))
    private val asked = HashSet<String>()
    // False when this film was already asked for from this TV.
    fun ask(c: Context, name: String): Boolean {
        val n = name.trim().take(60)
        if (n.isEmpty() || !asked.add(n.lowercase())) return false
        tell(c, "ask=" + URLEncoder.encode(n, "UTF-8"))
        return true
    }

    // What the profile in use may see (Profiles.kt): a children's profile, only «منداڵان».
    fun shown(c: Context): List<VodItem> = if (Profiles.now(c).kids) items.filter { it.cat == "kids" } else items

    // ---- what has been watched: where each one was left, how long it is, and when (kept on the TV only, for each
    // profile its own: the main profile keeps the old place)
    private fun spot(c: Context) = Profiles.key(c, "vod_seen")
    private fun seen(c: Context) = try { JSONObject(prefs(c).getString(spot(c), "{}") ?: "{}") } catch (_: Exception) { JSONObject() }

    fun save(c: Context, key: String, pos: Long, dur: Long) {
        if (dur <= 0) return
        val o = seen(c)
        if (pos > dur * 95 / 100) { o.remove(key); finished(c, key) }
        else o.put(key, JSONObject().put("p", pos).put("d", dur).put("w", System.currentTimeMillis()))
        // Only the newest hundred are kept.
        if (o.length() > 100) {
            val ks = o.keys().asSequence().toList().sortedBy { o.optJSONObject(it)?.optLong("w") ?: 0L }
            ks.take(o.length() - 100).forEach { o.remove(it) }
        }
        prefs(c).edit().putString(spot(c), o.toString()).apply()
    }

    fun pos(c: Context, key: String): Long = seen(c).optJSONObject(key)?.optLong("p") ?: 0L

    // How much of it was watched, 0 to 1 (0 when never, or watched to the end).
    fun part(c: Context, key: String): Float {
        val o = seen(c).optJSONObject(key) ?: return 0f
        val d = o.optLong("d")
        return if (d <= 0) 0f else (o.optLong("p").toFloat() / d).coerceIn(0f, 1f)
    }

    // How many minutes of it are left; 0 when not known.
    fun left(c: Context, key: String): Int { val o = seen(c).optJSONObject(key) ?: return 0; return ((o.optLong("d") - o.optLong("p")) / 60_000L).toInt() }

    // Those watched to the end, for the ✓ on them (the newest five hundred), and «لیستی من», what the viewer has put
    // by: both kept on the TV only, for each profile its own.
    private fun list(c: Context, k: String): List<String> = (prefs(c).getString(Profiles.key(c, k), "") ?: "").split('\n').filter { it.isNotEmpty() }
    private fun keep(c: Context, k: String, l: List<String>) = prefs(c).edit().putString(Profiles.key(c, k), l.joinToString("\n")).apply()
    private fun finished(c: Context, key: String) { val l = list(c, "vod_done"); if (l.lastOrNull() != key) keep(c, "vod_done", (l.filter { it != key } + key).takeLast(500)) }
    fun done(c: Context): Set<String> = list(c, "vod_done").toHashSet()
    fun isMine(c: Context, id: String) = id in list(c, "vod_mine")
    // Put into the list, or taken out of it: true when it is in it now.
    fun mine(c: Context, id: String): Boolean {
        val l = list(c, "vod_mine")
        keep(c, "vod_mine", if (id in l) l - id else listOf(id) + l)
        return id !in l
    }
    fun myList(c: Context): List<VodItem> { val by = shown(c).associateBy { it.id }; return list(c, "vod_mine").mapNotNull { by[it] } }

    // The episode to go on with: the one left halfway, else the one after the last watched to the end, else the first.
    fun nextEp(c: Context, it: VodItem): Int {
        if (!it.series) return 0
        going(c).firstOrNull { x -> x.first.id == it.id }?.let { x -> if (x.second in it.eps.indices) return x.second }
        val d = done(c)
        val last = it.eps.indices.lastOrNull { i -> it.key(i) in d } ?: return 0
        return if (last + 1 < it.eps.size) last + 1 else 0
    }

    // The wide picture of a film or an episode: YouTube's own of the video, else the poster.
    fun wide(it: VodItem, i: Int): String { val l = it.link(i); return if (l.startsWith("yt:")) "https://i.ytimg.com/vi/" + l.removePrefix("yt:") + "/hqdefault.jpg" else it.poster }

    // «بەردەوامبوون لە سەیرکردن»: the films and series left halfway, the last first; with each, its episode.
    fun going(c: Context): List<Pair<VodItem, Int>> {
        val o = seen(c)
        val out = ArrayList<Triple<VodItem, Int, Long>>()
        for (k in o.keys()) {
            val id = k.substringBefore('#')
            val ep = k.substringAfter('#', "0").toIntOrNull() ?: 0
            val it = shown(c).firstOrNull { x -> x.id == id } ?: continue
            if (out.any { x -> x.first.id == id }) {
                val w = o.optJSONObject(k)?.optLong("w") ?: 0L
                val old = out.indexOfFirst { x -> x.first.id == id }
                if (w > out[old].third) out[old] = Triple(it, ep, w)
                continue
            }
            out.add(Triple(it, ep, o.optJSONObject(k)?.optLong("w") ?: 0L))
        }
        return out.sortedByDescending { it.third }.map { it.first to it.second }
    }
}
