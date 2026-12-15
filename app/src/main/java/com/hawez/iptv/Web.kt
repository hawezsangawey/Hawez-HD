package com.hawez.iptv

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.webkit.URLUtil
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import java.net.URLEncoder

// «Hawez Web»: the app's own browser for the TV, in the receiver's blue (samples B1–B5). The bar on top; the page,
// moved through with a yellow pointer the arrows move (OK clicks, CH± scrolls, 0 gives the page the arrows);
// the colour keys: red back, green tabs, yellow favourite, blue menu (WebMenu.kt). Ads are stopped (WebBlock.kt).
class WebActivity : AppCompatActivity() {
    val y = Color.parseColor("#FFD400")
    val ink = Color.parseColor("#0A1A44")
    val dp by lazy { resources.displayMetrics.density }
    fun px(v: Float) = (v * dp).toInt()
    val tabs = ArrayList<WebView>()
    var cur = -1
    val web get() = tabs.getOrNull(cur)
    var mouse = true
    val desktop = HashSet<WebView>()
    private var inPage = false
    private lateinit var bar: LinearLayout
    private lateinit var addr: TextView
    private lateinit var lock: HomeIcon
    private lateinit var count: TextView
    private lateinit var box: FrameLayout
    private lateinit var start: ScrollView
    private lateinit var cursor: WebPointer
    private lateinit var line: View
    private lateinit var full: FrameLayout
    private var fullCb: WebChromeClient.CustomViewCallback? = null

    companion object {
        const val DESKTOP = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"
        fun zoom(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getInt("web_zoom", 100)
    }

    fun word(s: String, sp: Float, col: Int = Color.WHITE, bold: Boolean = false) = TextView(this).also {
        it.text = s; it.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); it.setTextColor(col); it.maxLines = 1
        if (bold) it.typeface = Typeface.DEFAULT_BOLD; Fonts.fit(it)
    }

    // Anything the remote stops on: yellow, with dark words and icons, while on it.
    fun focusable(v: View, r: Float, words: List<TextView>, icons: List<HomeIcon> = emptyList(), bg: Int = 0x12FFFFFF, go: () -> Unit) {
        val s = StateListDrawable()
        s.addState(intArrayOf(android.R.attr.state_focused), GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(y, Color.parseColor("#F5B800"))).also { it.cornerRadius = r * dp })
        s.addState(intArrayOf(), v.background ?: GradientDrawable().also { it.cornerRadius = r * dp; it.setColor(bg); it.setStroke(px(1f), 0x4078AAFF) })
        v.background = s
        v.isFocusable = true
        v.isClickable = true
        val cols = words.map { it.currentTextColor }
        val ics = icons.map { it.color }
        v.setOnFocusChangeListener { _, has ->
            words.forEachIndexed { i, t -> t.setTextColor(if (has) ink else cols[i]) }
            icons.forEachIndexed { i, ic -> ic.color = if (has) ink else ics[i]; ic.invalidateSelf() }
        }
        v.setOnClickListener { go() }
    }

    private fun button(kind: String, go: () -> Unit): FrameLayout {
        val f = FrameLayout(this)
        val ic = HomeIcon(kind, Color.WHITE)
        f.addView(ImageView(this).also { it.setImageDrawable(ic) }, FrameLayout.LayoutParams(px(20f), px(20f), Gravity.CENTER))
        focusable(f, 10f, emptyList(), listOf(ic), go = go)
        bar.addView(f, LinearLayout.LayoutParams(px(38f), px(38f)).also { it.leftMargin = px(8f) })
        return f
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val root = FrameLayout(this)
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.background = GradientDrawable(GradientDrawable.Orientation.TR_BL, intArrayOf(Color.parseColor("#163A9A"), Color.parseColor("#0A1638"), Color.parseColor("#040810")))
        root.addView(col, FrameLayout.LayoutParams(-1, -1))

        // The bar: the mark, back, forward, again, start page, the address, the tabs and the menu.
        bar = LinearLayout(this)
        bar.layoutDirection = View.LAYOUT_DIRECTION_LTR
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(px(18f), 0, px(18f), 0)
        bar.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#2A5BD7"), Color.parseColor("#173A9A")))
        bar.addView(ImageView(this).also { it.setImageResource(R.drawable.logo_h) }, LinearLayout.LayoutParams(px(26f), px(24f)))
        bar.addView(word("Hawez ", 14f, Color.WHITE, true), LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = px(8f) })
        bar.addView(word("Web", 14f, y, true))
        button("back") { web?.let { if (it.canGoBack()) it.goBack() } }
        button("fwd") { web?.let { if (it.canGoForward()) it.goForward() } }
        button("reload") { web?.reload() }
        button("home") { home() }
        val a = LinearLayout(this)
        a.gravity = Gravity.CENTER_VERTICAL
        a.setPadding(px(12f), 0, px(12f), 0)
        lock = HomeIcon("search", Color.WHITE)
        a.addView(ImageView(this).also { it.setImageDrawable(lock) }, LinearLayout.LayoutParams(px(16f), px(16f)))
        addr = word("", 15f)
        addr.textDirection = View.TEXT_DIRECTION_LTR
        a.addView(addr, LinearLayout.LayoutParams(-1, -2).also { it.leftMargin = px(8f) })
        a.background = GradientDrawable().also { it.cornerRadius = 10 * dp; it.setColor(0x59000000); it.setStroke(px(1f), 0x4D78AAFF) }
        focusable(a, 10f, listOf(addr), listOf(lock)) { askAddress() }
        bar.addView(a, LinearLayout.LayoutParams(0, px(38f), 1f).also { it.leftMargin = px(8f) })
        val t = LinearLayout(this)
        t.gravity = Gravity.CENTER
        val tic = HomeIcon("tabs", Color.WHITE)
        t.addView(ImageView(this).also { it.setImageDrawable(tic) }, LinearLayout.LayoutParams(px(18f), px(18f)))
        count = word("1", 15f, Color.WHITE, true)
        t.addView(count, LinearLayout.LayoutParams(-2, -2).also { it.leftMargin = px(5f) })
        focusable(t, 10f, listOf(count), listOf(tic)) { WebMenu.tabs(this) }
        bar.addView(t, LinearLayout.LayoutParams(px(56f), px(38f)).also { it.leftMargin = px(8f) })
        button("menu") { WebMenu.show(this) }
        col.addView(bar, LinearLayout.LayoutParams(-1, px(60f)))
        col.addView(View(this).also { it.setBackgroundColor(y) }, LinearLayout.LayoutParams(-1, px(2f)))

        // The page, the start page over it, the pointer, and the line that shows a page coming.
        val page = FrameLayout(this)
        box = FrameLayout(this)
        page.addView(box, FrameLayout.LayoutParams(-1, -1))
        start = WebStart.make(this)
        page.addView(start, FrameLayout.LayoutParams(-1, -1))
        cursor = WebPointer(this)
        cursor.visibility = View.GONE
        page.addView(cursor, FrameLayout.LayoutParams(-1, -1))
        line = View(this)
        line.setBackgroundColor(y)
        line.pivotX = 0f
        line.visibility = View.GONE
        page.addView(line, FrameLayout.LayoutParams(-1, px(3f), Gravity.TOP))
        col.addView(page, LinearLayout.LayoutParams(-1, 0, 1f))

        // The colour keys.
        val keys = LinearLayout(this)
        keys.gravity = Gravity.CENTER
        keys.setBackgroundColor(0xD9040810.toInt())
        for ((c, s) in listOf("#E11D48" to "گەڕانەوە", "#22C55E" to "تابەکان", "#FFD400" to "دڵخواز ★", "#2563EB" to "مێنیو", "#80FFFFFF" to "OK کلیک · CH± سکڕۆڵ · 0 ماوس/دوگمە")) {
            keys.addView(View(this).also { it.background = GradientDrawable().also { g -> g.cornerRadius = 3 * dp; g.setColor(Color.parseColor(c)) } },
                LinearLayout.LayoutParams(px(11f), px(11f)).also { it.leftMargin = px(16f); it.rightMargin = px(6f) })
            keys.addView(word(s, 12f))
        }
        col.addView(keys, LinearLayout.LayoutParams(-1, px(30f)))

        // Videos on the whole screen.
        full = FrameLayout(this)
        full.setBackgroundColor(Color.BLACK)
        full.visibility = View.GONE
        root.addView(full, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)

        WebBlock.load(this)
        newTab(intent?.dataString)
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        i.dataString?.let { newTab(it) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun make(): WebView {
        val w = WebView(this)
        w.setBackgroundColor(Color.WHITE)
        w.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = true
            displayZoomControls = false
            mediaPlaybackRequiresUserGesture = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            textZoom = zoom(this@WebActivity)
        }
        w.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(v: WebView, r: WebResourceRequest): WebResourceResponse? =
                if (WebBlock.blocked(this@WebActivity, r.url)) WebBlock.empty() else null

            @Deprecated("Deprecated in Java")
            override fun shouldOverrideUrlLoading(v: WebView, url: String): Boolean = outside(url)

            override fun onPageStarted(v: WebView, url: String?, fav: android.graphics.Bitmap?) {
                if (v === web) { if (url != null && url.startsWith("http")) start.visibility = View.GONE; showBar() }
            }

            override fun onPageFinished(v: WebView, url: String?) {
                WebBlock.hide(this@WebActivity, v)
                WebStore.visit(this@WebActivity, v.title, url)
                if (v === web) showBar()
            }
        }
        w.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView, p: Int) {
                if (v !== web) return
                line.visibility = if (p in 1..99) View.VISIBLE else View.GONE
                line.scaleX = p / 100f
            }

            override fun onShowCustomView(v: View, cb: CustomViewCallback) {
                if (fullCb != null) { cb.onCustomViewHidden(); return }
                full.addView(v, FrameLayout.LayoutParams(-1, -1))
                full.visibility = View.VISIBLE
                fullCb = cb
            }

            override fun onHideCustomView() = hideFull()
        }
        w.setDownloadListener { url, ua, cd, mime, _ -> download(url, ua, cd, mime) }
        return w
    }

    // Links to apps (intent:, market:) open the app, if there is one.
    private fun outside(url: String): Boolean {
        if (url.startsWith("http") || url.startsWith("about:") || url.startsWith("data:")) return false
        try { startActivity(Intent.parseUri(url, Intent.URI_INTENT_SCHEME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        return true
    }

    private fun download(url: String, ua: String?, cd: String?, mime: String?) {
        val name = URLUtil.guessFileName(url, cd, mime)
        try {
            val r = DownloadManager.Request(Uri.parse(url)).setMimeType(mime).addRequestHeader("User-Agent", ua ?: "")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            try { r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name) }
            catch (_: Exception) { r.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, name) }
            (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(r)
            Toastish.say(this, "داونلۆد دەستی پێکرد: $name")
        } catch (_: Exception) { Toastish.say(this, "داونلۆد نەکرا") }
    }

    private fun hideFull() {
        full.removeAllViews()
        full.visibility = View.GONE
        fullCb?.onCustomViewHidden()
        fullCb = null
    }

    fun newTab(url: String?) {
        val w = make()
        tabs.add(w)
        box.addView(w, FrameLayout.LayoutParams(-1, -1))
        show(tabs.size - 1)
        if (url.isNullOrBlank()) home() else go(url)
    }

    fun show(i: Int) {
        cur = i
        tabs.forEachIndexed { k, w -> w.visibility = if (k == i) View.VISIBLE else View.GONE; if (k == i) w.onResume() else w.onPause() }
        val blank = web?.url.let { it == null || !it.startsWith("http") }
        if (blank) home() else { start.visibility = View.GONE; showBar(); enterPage() }
    }

    fun closeTab(i: Int) {
        val w = tabs.getOrNull(i) ?: return
        tabs.removeAt(i)
        desktop.remove(w)
        box.removeView(w)
        w.destroy()
        if (tabs.isEmpty()) newTab(null) else show(minOf(i, tabs.size - 1))
    }

    fun closeAll() { while (tabs.size > 1) closeTab(tabs.size - 1); closeTab(0) }

    fun showBar() {
        val u = web?.url
        val page = u != null && u.startsWith("http")
        addr.text = if (page) u!!.removePrefix("https://").removePrefix("http://") else "گەڕان یان ناونیشانی ماڵپەڕ"
        lock.color = if (u?.startsWith("https") == true) Color.parseColor("#22C55E") else Color.WHITE
        lock.invalidateSelf()
        count.text = tabs.size.toString()
    }

    fun home() {
        web?.stopLoading()
        web?.loadUrl("about:blank")
        start.visibility = View.VISIBLE
        leavePage(false)
        WebStart.fill(this, start)
        showBar()
    }

    // Goes to what was written: an address, or else a search.
    fun go(text: String) {
        val t = text.trim()
        if (t.isEmpty()) return
        val url = when {
            t.startsWith("http://") || t.startsWith("https://") -> t
            !t.contains(' ') && t.contains('.') -> "https://$t"
            else -> "https://www.google.com/search?q=" + URLEncoder.encode(t, "UTF-8")
        }
        start.visibility = View.GONE
        web?.loadUrl(url)
        enterPage()
    }

    fun askAddress() = WebMenu.address(this, web?.url?.takeIf { it.startsWith("http") } ?: "")

    fun markThis() {
        val w = web ?: return
        val u = w.url ?: return
        if (!u.startsWith("http")) return
        Toastish.say(this, if (WebStore.mark(this, w.title ?: "", u)) "★ زیادکرا بۆ دڵخوازەکان" else "لە دڵخوازەکان لابرا")
    }

    fun mouseMode(on: Boolean) {
        mouse = on
        cursor.visibility = if (on && inPage) View.VISIBLE else View.GONE
        Toastish.say(this, if (on) "دۆخی ماوس" else "دۆخی دوگمە · 0 بۆ ماوس")
    }

    private fun enterPage() {
        inPage = true
        web?.requestFocus()
        cursor.visibility = if (mouse) View.VISIBLE else View.GONE
    }

    private fun leavePage(focusBar: Boolean = true) {
        inPage = false
        cursor.visibility = View.GONE
        if (focusBar) (addr.parent as View).requestFocus()
    }

    private fun back() {
        val w = web
        when {
            fullCb != null -> hideFull()
            w != null && w.canGoBack() && start.visibility != View.VISIBLE -> w.goBack()
            start.visibility != View.VISIBLE -> home()
            else -> finish()
        }
    }

    // The pointer: moves faster while an arrow is held; at the top of a page that cannot go up, it goes to the bar.
    private fun move(k: Int, rep: Int) {
        val w = web ?: return
        val st = px(6f + minOf(rep, 12) * 2.5f).toFloat()
        val (dx, dy) = when (k) {
            KeyEvent.KEYCODE_DPAD_UP -> 0f to -st
            KeyEvent.KEYCODE_DPAD_DOWN -> 0f to st
            KeyEvent.KEYCODE_DPAD_LEFT -> -st to 0f
            else -> st to 0f
        }
        val nx = cursor.cx + dx
        val ny = cursor.cy + dy
        val edge = px(12f).toFloat()
        if (ny < edge && dy < 0) { if (w.canScrollVertically(-1)) w.scrollBy(0, (dy * 3).toInt()) else leavePage(); return }
        if (ny > cursor.height - edge && dy > 0) { w.scrollBy(0, (dy * 3).toInt()); return }
        if (nx < edge && dx < 0) { w.scrollBy((dx * 3).toInt(), 0); return }
        if (nx > cursor.width - edge && dx > 0) { w.scrollBy((dx * 3).toInt(), 0); return }
        cursor.cx = nx; cursor.cy = ny; cursor.invalidate()
    }

    private fun click() {
        val w = web ?: return
        val t = SystemClock.uptimeMillis()
        for ((a, at) in listOf(MotionEvent.ACTION_DOWN to t, MotionEvent.ACTION_UP to t + 60)) {
            val e = MotionEvent.obtain(t, at, a, cursor.cx, cursor.cy, 0)
            e.source = InputDevice.SOURCE_TOUCHSCREEN
            w.dispatchTouchEvent(e)
            e.recycle()
        }
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val k = e.keyCode
        val down = e.action == KeyEvent.ACTION_DOWN
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_PROG_RED) { if (!down) back(); return true }
        if (fullCb != null) return super.dispatchKeyEvent(e)
        val colour = when (k) {
            KeyEvent.KEYCODE_PROG_GREEN -> { { WebMenu.tabs(this) } }
            KeyEvent.KEYCODE_PROG_YELLOW -> { { markThis() } }
            KeyEvent.KEYCODE_PROG_BLUE, KeyEvent.KEYCODE_MENU -> { { WebMenu.show(this) } }
            else -> null
        }
        if (colour != null) { if (down && e.repeatCount == 0) colour(); return true }
        val page = inPage && start.visibility != View.VISIBLE
        if (page && down) when (k) {
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_PAGE_UP -> { web?.pageUp(false); return true }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_PAGE_DOWN -> { web?.pageDown(false); return true }
            KeyEvent.KEYCODE_0 -> { if (e.repeatCount == 0) mouseMode(!mouse); return true }
        }
        if (page && mouse) when (k) {
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (down) move(k, e.repeatCount); return true
            }
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> { if (!down) click(); return true }
        }
        // From the bar, down goes into the page.
        if (down && k == KeyEvent.KEYCODE_DPAD_DOWN && bar.hasFocus() && start.visibility != View.VISIBLE) { enterPage(); return true }
        return super.dispatchKeyEvent(e)
    }

    override fun onPause() { super.onPause(); web?.onPause() }
    override fun onResume() { super.onResume(); web?.onResume(); tabs.forEach { it.settings.textZoom = zoom(this) } }
    override fun onDestroy() { tabs.forEach { it.destroy() }; super.onDestroy() }
}
