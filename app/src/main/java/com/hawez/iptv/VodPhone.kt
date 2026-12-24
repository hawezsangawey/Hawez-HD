package com.hawez.iptv

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.concurrent.Executors

// N16: the rest of a film on the phone, by a QR code on the TV, from the same minute. A film of YouTube opens in YouTube
// itself, anywhere. One of its own link (mp4) is handed on by the TV over the home network: the phone's browser gets
// it from the TV and never sees where it comes from, so both must be on the same Wi-Fi and the TV left on. Each code has
// a new secret, one film at a time; the small server closes after half an hour with nobody asking. What the phone
// has watched is kept on the TV as the film's place. A stream of pieces (m3u8, mpd) is not offered.
object VodPhone {
    // Its key in the player's bar (VodBar.kt): white, as none of the remote's four.
    const val KEY = 0xFFF2F5FF.toInt()
    private class Film(val app: Context, val url: String, val title: String, val key: String, val from: Int, val secret: String)
    @Volatile private var server: ServerSocket? = null
    @Volatile private var film: Film? = null
    @Volatile private var asked = 0L
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "vod-phone").also { it.isDaemon = true } }

    fun can(link: String): Boolean {
        if (link.startsWith("yt:")) return true
        val u = link.substringBefore('?').lowercase()
        return u.startsWith("http") && !Premium.locked(link) && listOf(".m3u8", ".mpd", ".ism", ".mkv", ".avi", ".ts").none { u.endsWith(it) || "$it/" in u }
    }

    private fun address(): String? = try {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }.firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
    } catch (_: Exception) { null }

    // The address the QR code holds; null when there is no home network.
    private fun link(c: Context, it: VodItem, ep: Int, at: Double): String? {
        val src = it.link(ep)
        if (src.startsWith("yt:")) return "https://youtu.be/" + src.removePrefix("yt:") + "?t=" + at.toInt()
        val ip = address() ?: return null
        val r = SecureRandom()
        val name = it.title + if (it.series) " · " + it.eps[ep].t.ifEmpty { "${ep + 1}" } else ""
        val f = Film(c.applicationContext, src, name, it.key(ep), at.toInt(), (1..12).map { "abcdefghjkmnpqrstuvwxyz23456789"[r.nextInt(31)] }.joinToString(""))
        film = f
        asked = SystemClock.elapsedRealtime()
        val s = server ?: open() ?: return null
        return "http://$ip:${s.localPort}/?t=${f.secret}"
    }

    private fun open(): ServerSocket? {
        for (port in 8781..8786) try {
            val s = ServerSocket(port, 8, InetAddress.getByName("0.0.0.0"))
            s.soTimeout = 60_000
            server = s
            pool.execute {
                while (server === s) {
                    val k = try { s.accept() } catch (_: java.net.SocketTimeoutException) { null } catch (_: Exception) { break }
                    if (k != null) pool.execute { try { answer(k) } catch (_: Exception) {} finally { try { k.close() } catch (_: Exception) {} } }
                    else if (SystemClock.elapsedRealtime() - asked > 30 * 60_000L) break
                }
                try { s.close() } catch (_: Exception) {}
                if (server === s) { server = null; film = null }
            }
            return s
        } catch (_: Exception) {}
        return null
    }

    private fun answer(k: Socket) {
        k.soTimeout = 15_000
        val inp = k.getInputStream().bufferedReader(Charsets.UTF_8)
        val first = (inp.readLine() ?: return).split(' ')
        var range = ""
        while (true) { val l = inp.readLine() ?: break; if (l.isEmpty()) break; if (l.startsWith("range:", true)) range = l.substringAfter(':').trim() }
        val target = first.getOrNull(1) ?: "/"
        val q = target.substringAfter('?', "").split('&').mapNotNull {
            val i = it.indexOf('='); if (i <= 0) null else it.substring(0, i) to try { URLDecoder.decode(it.substring(i + 1), "UTF-8") } catch (_: Exception) { "" }
        }.toMap()
        val out = k.getOutputStream()
        fun say(code: String, type: String, body: String) {
            val b = body.toByteArray(Charsets.UTF_8)
            out.write(("HTTP/1.1 $code\r\nContent-Type: $type; charset=utf-8\r\nContent-Length: ${b.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII))
            out.write(b)
            out.flush()
        }
        val f = film
        if (f == null || q["t"] != f.secret) { say("403 Forbidden", "text/plain", "QR ـەکە لەسەر تیڤییەکە دووبارە بخوێنەوە"); return }
        asked = SystemClock.elapsedRealtime()
        when (target.substringBefore('?')) {
            "/" -> say("200 OK", "text/html", page(f))
            "/v" -> give(f, range, first[0] == "HEAD", out)
            "/p" -> {
                val s = q["s"]?.toDoubleOrNull() ?: 0.0
                val e = q["d"]?.toDoubleOrNull() ?: 0.0
                if (s > 5 && e > 0) Handler(Looper.getMainLooper()).post { VodData.save(f.app, f.key, (s * 1000).toLong(), (e * 1000).toLong()) }
                say("200 OK", "text/plain", "ok")
            }
            else -> say("404 Not Found", "text/plain", "")
        }
    }

    // The film itself, the part of it the phone asks for, passed on as it comes.
    private fun give(f: Film, range: String, head: Boolean, out: OutputStream) {
        if (Guard.found(f.app) != null) return
        var u = URL(f.url)
        var c: HttpURLConnection
        var hops = 0
        while (true) {
            c = u.openConnection() as HttpURLConnection
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", "Mozilla/5.0")
            c.setRequestProperty("Accept-Encoding", "identity")
            if (range.isNotEmpty()) c.setRequestProperty("Range", range)
            val to = if (c.responseCode in 300..399) c.getHeaderField("Location") else null
            if (to == null || ++hops > 5) break
            c.disconnect()
            u = URL(u, to)
        }
        try {
            val code = c.responseCode
            val h = StringBuilder("HTTP/1.1 $code ${if (code == 206) "Partial Content" else if (code == 200) "OK" else "Error"}\r\n")
            val type = (c.contentType ?: "").substringBefore(';')
            h.append("Content-Type: ").append(if (type.startsWith("video/")) type else "video/mp4").append("\r\n")
            for (n in listOf("Content-Length", "Content-Range")) c.getHeaderField(n)?.let { h.append(n).append(": ").append(it).append("\r\n") }
            h.append("Accept-Ranges: bytes\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n")
            out.write(h.toString().toByteArray(Charsets.US_ASCII))
            if (head || code !in 200..299) { out.flush(); return }
            c.inputStream.use { s ->
                val b = ByteArray(64 * 1024)
                while (true) {
                    val n = s.read(b)
                    if (n < 0) break
                    out.write(b, 0, n)
                    asked = SystemClock.elapsedRealtime()
                }
            }
            out.flush()
        } finally { c.disconnect() }
    }

    private fun page(f: Film): String {
        val name = f.title.replace("&", "&amp;").replace("<", "&lt;")
        return """<!doctype html><html lang="ckb" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="theme-color" content="#0E1E48"><title>Hawez VOD</title><style>
body{margin:0;min-height:100vh;background:linear-gradient(180deg,#0E1E48,#060E26);color:#fff;font-family:system-ui,Tahoma,sans-serif}
video{width:100%;max-height:78vh;background:#000;display:block}.w{padding:16px}h1{font-size:19px;margin:0 0 6px}p{font-size:14px;color:#B9C7EA;margin:0}
b{color:#FFD400}</style></head><body><video id="v" src="/v?t=${f.secret}" controls autoplay playsinline></video>
<div class="w"><h1>$name</h1><p id="s"><b>Hawez VOD</b> · مۆبایل لە Wi-Fi ـی ماڵەوە بێت و تیڤییەکە مەکوژێنەوە</p></div><script>
var v=document.getElementById('v'),at=${f.from},set=false;
v.addEventListener('loadedmetadata',function(){if(!set){set=true;if(at>0&&at<v.duration-5)v.currentTime=at}});
v.addEventListener('error',function(){document.getElementById('s').textContent='ڤیدیۆکە نەکرایەوە. دڵنیابە تیڤییەکە کراوەیە و هەردووکیان لە یەک Wi-Fi ـن.'});
function tell(){if(set&&v.duration)fetch('/p?t=${f.secret}&s='+Math.floor(v.currentTime)+'&d='+Math.floor(v.duration),{cache:'no-store'}).catch(function(){})}
setInterval(function(){if(!v.paused)tell()},10000);v.addEventListener('pause',tell);
</script></body></html>"""
    }

    fun show(a: Activity, it: VodItem, ep: Int, at: Double, all: Double) {
        val url = link(a, it, ep, at)
        val m = url?.let { u -> Qr.make(u) }
        val w = RxWin(a, "📱 لە مۆبایل بەردەوام بە", "Hawez VOD", .62f, listOf(RxWin.NONE to "BACK گەڕانەوە بۆ فیلمەکە"))
        if (m == null) {
            w.body.addView(w.word("تیڤییەکە بە Wi-Fi یان کێبڵ بە ئینتەرنێتی ماڵەوە پەیوەست نییە.", 16f))
            w.show()
            return
        }
        val yt = it.link(ep).startsWith("yt:")
        val row = w.line()
        val q = ImageView(a)
        q.setImageDrawable(QrDrawable(m))
        q.setPadding(w.px(8f), w.px(8f), w.px(8f), w.px(8f))
        q.background = w.box(0xFFFFFFFF.toInt(), 12f)
        row.addView(q, LinearLayout.LayoutParams(w.px(180f), w.px(180f)))
        val col = LinearLayout(a)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER_VERTICAL
        val name = w.word(it.title, 20f, bold = true)
        name.maxLines = 2
        col.addView(name)
        val time = w.word((if (it.series) it.eps[ep].t.ifEmpty { "ئەڵقەی " + kurdishDigits("${ep + 1}") } + "  ·  " else "") + VodBar.clock(at) + if (all > 0) " / " + VodBar.clock(all) else "", 14f, RxWin.YELLOW)
        col.addView(time, LinearLayout.LayoutParams(-1, -2).also { p -> p.topMargin = w.px(4f) })
        val says = if (yt) listOf("بە کامێرای مۆبایل QR ـەکە بخوێنەوە", "لە YouTube لە هەمان خولەکەوە دەکرێتەوە")
            else listOf("مۆبایل و تیڤی لە یەک Wi-Fi بن", "بە کامێرای مۆبایل QR ـەکە بخوێنەوە", "لە هەمان خولەکەوە دەست پێدەکات", "تیڤییەکە مەکوژێنەوە، فیلمەکە لەوێوە دێت")
        for (s in says) col.addView(w.word("•  $s", 14f), LinearLayout.LayoutParams(-1, -2).also { p -> p.topMargin = w.px(7f) })
        row.addView(col, LinearLayout.LayoutParams(0, -2, 1f).also { p -> p.marginStart = w.px(20f) })
        w.body.addView(row)
        w.show()
    }
}
