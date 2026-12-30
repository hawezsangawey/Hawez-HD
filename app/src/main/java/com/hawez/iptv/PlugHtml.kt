package com.hawez.iptv

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.Window
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import org.json.JSONArray
import java.io.File
import java.lang.ref.WeakReference

// The plugins the owner writes in the panel («🧩 پلاگینی HTML», words.js), each a page of its own: they come with /status (Live.kt),
// are kept on the device, and stand in the list of the plugins with the app's own (Plug.kt), with no new version of the app.
// A page has the whole screen, and the arrows and OK of the remote; BACK closes it. It is a page and no more: it is given nothing
// of the app (no code, no channels, no files), it cannot lead to another page, and what it keeps is apart from the others'.
object PlugHtml {
    private class Page(val id: String, val name: String, val about: String, val html: String)

    private var pages: List<Page>? = null
    private var open: WeakReference<Dialog>? = null

    private fun file(c: Context) = File(c.filesDir, "plugs.json")

    private fun read(s: String): List<Page> {
        val l = try { JSONArray(s) } catch (_: Exception) { return emptyList() }
        return (0 until l.length()).mapNotNull { l.optJSONObject(it) }
            .map { Page(it.optString("id"), it.optString("n"), it.optString("a"), it.optString("h")) }
            .filter { it.id.isNotEmpty() && it.id.all { x -> x in 'a'..'z' || x in '0'..'9' } && it.name.isNotEmpty() && it.html.isNotEmpty() }
    }

    private fun all(c: Context) = pages ?: read(try { file(c).readText() } catch (_: Exception) { "[]" }).also { pages = it }

    // As the server has them now; null from a server that knows none of this.
    fun keep(c: Context, l: JSONArray?) {
        val s = (l ?: return).toString()
        val app = c.applicationContext
        pages = read(s)
        Thread {
            synchronized(this) { try { if (!file(app).exists() || file(app).readText() != s) file(app).writeText(s) } catch (_: Exception) {} }
        }.start()
    }

    // For the list of the plugins.
    fun items(c: Context): List<Plug.One> = all(c).map { p ->
        Plug.One("h_" + p.id, "plug c", p.name, p.about.ifEmpty { p.name }, true, sub = { p.about }) { show(it, p) }
    }

    // The app is left: the page does not go on behind it.
    fun leave() { open?.get()?.let { try { it.dismiss() } catch (_: Exception) {} }; open = null }

    @SuppressLint("SetJavaScriptEnabled")
    private fun show(a: Activity, p: Page) {
        // Some boxes have no WebView, or it is being updated.
        val w = try { WebView(a) } catch (_: Exception) { Toastish.say(a, "ئەم ئامێرە WebView ـی نییە"); return }
        val d = Dialog(a)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        w.setBackgroundColor(0xFF0A1636.toInt())
        w.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            mediaPlaybackRequiresUserGesture = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
        }
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = r.isForMainFrame
            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(v: WebView, url: String) = true
            // A page too heavy for the box closes, and the app goes on.
            override fun onRenderProcessGone(v: WebView, detail: RenderProcessGoneDetail): Boolean {
                try { d.dismiss() } catch (_: Exception) {}
                return true
            }
        }
        val box = FrameLayout(a)
        box.addView(w, FrameLayout.LayoutParams(-1, -1))
        d.setContentView(box)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.setOnKeyListener { _, k, e ->
            if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) { if (e.action == KeyEvent.ACTION_UP) d.dismiss(); true } else false
        }
        d.setOnDismissListener { box.removeView(w); w.destroy(); open = null }
        // An address of its own to each, that leads nowhere: what one keeps the others do not see.
        w.loadDataWithBaseURL("https://${p.id}.hawez.invalid/", p.html, "text/html", "utf-8", null)
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        w.requestFocus()
        open = WeakReference(d)
    }
}
