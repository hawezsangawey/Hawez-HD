package com.hawez.iptv

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import android.webkit.WebView
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// «ڕێگری ڕیکلام» of Hawez Web (Web.kt): a page's requests to the hosts of ads, pop-ups and trackers are answered
// with nothing, so they are never fetched. The hosts are a short list kept in the app and Peter Lowe's list,
// fetched straight from its site once a week and kept on the TV (nothing goes through the app's server).
// After a page loads, the empty places ads leave are hidden by their usual names.
object WebBlock {
    private const val LIST = "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=nohtml&showintro=0&mimetype=plaintext"
    private val BUILT_IN = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com", "google-analytics.com",
        "googletagmanager.com", "googletagservices.com", "adnxs.com", "adsrvr.org", "taboola.com", "outbrain.com", "criteo.com",
        "criteo.net", "pubmatic.com", "rubiconproject.com", "openx.net", "amazon-adsystem.com", "adform.net", "smartadserver.com",
        "popads.net", "popcash.net", "propellerads.com", "exoclick.com", "juicyads.com", "adsterra.com", "mgid.com",
        "revcontent.com", "zedo.com", "teads.tv", "moatads.com", "scorecardresearch.com", "quantserve.com", "hotjar.com",
        "adcash.com", "hilltopads.net", "a-ads.com", "coinzilla.io", "bidvertiser.com", "clickadu.com", "trafficjunky.net",
        "admaven.com", "ad-maven.com", "onclickads.net", "onclkds.com", "adskeeper.com", "yllix.com", "clickaine.com",
        "adsco.re", "popmyads.com", "galaksion.com", "pushame.com", "richpush.co", "evadav.com", "monetag.com")
    private val HOST = Regex("^[a-z0-9][a-z0-9.-]*\\.[a-z]{2,}$")

    @Volatile private var hosts: Set<String> = BUILT_IN.toHashSet()
    @Volatile var count = 0
    @Volatile var size = BUILT_IN.size

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    fun on(c: Context) = prefs(c).getBoolean("web_block", true)
    fun set(c: Context, yes: Boolean) = prefs(c).edit().putBoolean("web_block", yes).apply()
    private fun file(c: Context) = File(c.filesDir, "web_block.txt")

    // Reads the kept list; fetches it again when it is missing or older than a week.
    fun load(c: Context) = Thread {
        val f = file(c)
        if (f.exists()) use(f.readText())
        if (!f.exists() || System.currentTimeMillis() - f.lastModified() > 7 * 86_400_000L) fetch(c)
    }.start()

    // Fetches the list now (the menu's «نوێکردنەوەی لیستی ڕیکلام»); "done" hears how many hosts are blocked.
    fun update(c: Context, done: (Int) -> Unit) = Thread { val ok = fetch(c); done(if (ok) size else -1) }.start()

    private fun fetch(c: Context): Boolean = try {
        val u = URL(LIST).openConnection() as HttpURLConnection
        u.connectTimeout = 10_000; u.readTimeout = 15_000
        val text = u.inputStream.bufferedReader().use { r -> r.readText().take(3_000_000) }
        if (text.lines().count { HOST.matches(it.trim()) } > 500) { file(c).writeText(text); use(text); true } else false
    } catch (_: Exception) { false }

    private fun use(text: String) {
        val s = HashSet<String>(BUILT_IN)
        for (l in text.lineSequence()) { val h = l.trim().lowercase(); if (HOST.matches(h)) s.add(h) }
        hosts = s
        size = s.size
    }

    // Whether a request goes to a blocked host, or to a name under one (ads.example.com under example.com).
    fun blocked(c: Context, u: Uri?): Boolean {
        if (!on(c)) return false
        var h = u?.host?.lowercase() ?: return false
        while (true) {
            if (h in hosts) { count++; return true }
            val i = h.indexOf('.')
            if (i < 0 || h.indexOf('.', i + 1) < 0) return false
            h = h.substring(i + 1)
        }
    }

    fun empty() = WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))

    private const val CSS = "ins.adsbygoogle,.adsbygoogle,[id^=google_ads],[id^=div-gpt-ad],[id*=taboola],[class*=taboola]," +
        "[id*=outbrain],[class*=outbrain],iframe[src*=doubleclick],iframe[src*=googlesyndication],.ad-slot,.ad-container," +
        ".ad-banner,.ad-wrapper,[aria-label=Advertisement]{display:none!important}"

    fun hide(c: Context, w: WebView) {
        if (!on(c)) return
        w.evaluateJavascript("(function(){var s=document.createElement('style');s.textContent='$CSS';" +
            "(document.head||document.documentElement).appendChild(s);})()", null)
    }
}
