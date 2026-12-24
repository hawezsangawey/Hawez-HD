package com.hawez.iptv

import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.hardware.Sensor
import android.hardware.SensorManager
import android.media.MediaDrm
import android.net.Uri
import android.os.Build
import android.provider.Settings
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID

// Thrown when the server refuses the code (wrong, expired, used on another device, or not allowed on this kind of device).
class CodeException(message: String, val number: String? = null) : Exception(message)

// Whether a device is a television ("tv": a TV set, or a box or stick for one) or a mobile one ("mobile":
// a phone or a tablet). A television says so itself, or has no touch screen. A box that claims a touch screen
// all the same has neither a motion sensor nor a phone in it, and every phone and tablet has one of the two.
fun deviceKind(television: Boolean, touch: Boolean, motion: Boolean, phone: Boolean): String =
    if (television || !touch || (!motion && !phone)) "tv" else "mobile"

// Asks the Hawez HD server for the channel list. The server checks the code and the device.
object Access {
    private var device: String? = null
    private var api = ""
    @Volatile
    private var app: Context? = null
    private var refused = ""
    // What an app that was opened, changed and signed again is told, instead of getting the list (Seal.kt).
    private const val CHANGED = "ئەم ئەپە دەستکاری کراوە. تکایە ئەپی ڕەسمی Hawez HD دابەزێنە"

    // When the code ends, as the server said with the last list: a date like 2027-12-05,
    // "none" for a code that never ends, or null when the server did not say.
    @Volatile
    var expires: String? = null
        private set
    // Whether the code is a paying customer's, as the server last said with the list (Trial.kt); null: not said.
    @Volatile
    var paid: Boolean? = null
        private set

    // What the welcome page says when /join made a new code (Gift.kt): how many months were given, and the
    // Telegram channel to join. Null when the server did not ask for that page.
    @Volatile
    var gift: Pair<Int, String>? = null

    // Builds the address that asks the server for the list with this code on this device. The server is also
    // told what the device is: only a code allowed for it works on a mobile one, and the admin page shows it.
    // And it is told which build of the app asks ("v"), so that it can tell the builds apart.
    fun resolve(ctx: Context, code: String): String {
        // The list is not asked for while a VPN, a proxy or a capture app is there (Guard.kt): the screen says why.
        if (Guard.found(ctx) != null) throw IOException("guard")
        api = ctx.getString(R.string.api_url).trimEnd('/')
        refused = ctx.getString(R.string.code_invalid)
        app = ctx.applicationContext
        if (!Seal.genuine(ctx)) throw CodeException(CHANGED)
        return api + "/list?code=" + URLEncoder.encode(code.trim(), "UTF-8") + "&" + who(ctx)
    }

    // A new app, with no code yet, asks the server for one of this device's own (the server's /join). The answer
    // is the code; a CodeException carries the server's word when it gives none (it may be closed for this).
    // The question is signed (Seal.kt); when the device's clock is far off, it is asked once more with the server's.
    fun join(ctx: Context, again: Boolean = false): String {
        if (Guard.found(ctx) != null) throw IOException("guard")
        api = ctx.getString(R.string.api_url).trimEnd('/')
        refused = ctx.getString(R.string.code_invalid)
        if (!Seal.genuine(ctx)) throw CodeException(CHANGED)
        val c = URL(api + "/join?" + who(ctx)).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 20000
        Seal.sign(c, "/join", "", deviceKey(ctx))
        try {
            val status = c.responseCode
            val body = try {
                (if (status < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            } catch (_: Exception) { "" }
            val o = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
            if (status == 401 && !again && o.has("now")) {
                Seal.skew = o.optLong("now") - System.currentTimeMillis() / 1000
                return join(ctx, true)
            }
            val code = o.optString("code", "")
            gift = o.optJSONObject("gift")?.let { Pair(it.optInt("months", 24), it.optString("tg", "")) }
            if (status == 200 && code.isNotEmpty()) return code
            if (o.optString("error") == "frozen") { Ice.take(ctx, o); throw IOException("guard") }
            if (status in 400..499) throw CodeException(o.optString("message", "").ifEmpty { refused })
            throw IOException("HTTP $status")
        } finally {
            c.disconnect()
        }
    }

    // The number of this build of the app (0 if the device does not say).
    @Suppress("DEPRECATION")
    private fun build(ctx: Context): Int =
        try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionCode } catch (_: Exception) { 0 }

    // What this device is, from what it says of itself. If it cannot be asked, it counts as a television.
    fun kind(ctx: Context): String = try {
        val pm = ctx.packageManager
        val mode = (ctx.getSystemService(Context.UI_MODE_SERVICE) as? UiModeManager)?.currentModeType
        val television = mode == Configuration.UI_MODE_TYPE_TELEVISION ||
            pm.hasSystemFeature("android.software.leanback") ||
            pm.hasSystemFeature("android.hardware.type.television") ||
            pm.hasSystemFeature("amazon.hardware.fire_tv")
        val motion = (ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)
            ?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
        deviceKind(television, pm.hasSystemFeature("android.hardware.touchscreen"), motion, pm.hasSystemFeature("android.hardware.telephony"))
    } catch (_: Exception) {
        "tv"
    }

    // Downloads a text. When our server refuses the code, its message becomes a CodeException.
    // Our list is asked for signed, and comes locked for this device (Seal.kt); when the device's clock is far off,
    // it is asked once more with the server's time.
    fun fetch(u: String, again: Boolean = false): String {
        val c = URL(u).openConnection()
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        val ours = api.isNotEmpty() && u.startsWith(api)
        val q = if (ours) Uri.parse(u) else null
        val dev = q?.getQueryParameter("device") ?: ""
        val t = if (q?.path?.endsWith("/list") == true)
            Seal.sign(c, "/list", (q.getQueryParameter("code") ?: "").trim().uppercase(Locale.ROOT), dev) else null
        if (ours && c is HttpURLConnection) {
            val status = c.responseCode
            if (status == 401 || status == 403) {
                val body = try {
                    c.errorStream?.bufferedReader()?.use { it.readText() } ?: ""
                } catch (_: Exception) { "" }
                val o = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
                if (status == 401 && !again && o.has("now")) {
                    Seal.skew = o.optLong("now") - System.currentTimeMillis() / 1000
                    return fetch(u, true)
                }
                val message = o.optString("message", "")
                // Frozen for a VPN or a capture app (Ice.kt): the notice over the screen says so, the code stays.
                if (o.optString("error") == "frozen") { app?.let { Ice.take(it, o) }; throw IOException("guard") }
                // Only our server's own word ({"error": …}) refuses the code. Anything else, such as Cloudflare's page
                // when the day's requests are used up (error 1027), is a failure for now: the list kept stays.
                if (status == 403 && o.has("error")) throw CodeException(if (message.isNotEmpty()) message else refused)
                if (status == 403) throw IOException("HTTP 403")
            }
        }
        val text = if (ours && t != null && c.getHeaderField("x-sealed") == "1") Seal.open(c.getInputStream().use { it.readBytes() }, dev, t)
        else c.getInputStream().bufferedReader().use { it.readText() }
        // A page in place of a list (an error page from Cloudflare, say) is not kept over the list the app has.
        if (ours && !text.trimStart('\uFEFF', ' ', '\r', '\n', '\t').startsWith("#EXTM3U") && !text.contains("#EXTINF")) throw IOException("not a list")
        expires = if (ours) c.getHeaderField("x-expires")?.trim()?.ifEmpty { null } else null
        // The server knows this device by the number it asked with: the app stays with it (deviceKey).
        if (t != null && dev.isNotEmpty()) app?.let { a ->
            val p = a.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
            if (p.getString("dev_key", "") != dev) p.edit().putString("dev_key", dev).apply()
        }
        if (ours) c.getHeaderField("x-paid")?.let { paid = it.trim() == "1" }
        return text
    }

    // The first letters of this device's key. The admin page shows the same letters for a code in use.
    fun deviceTag(ctx: Context): String = deviceKey(ctx).substring(0, 8)

    // What the server remembers this device by: 32 letters and digits, not the raw device id. Once the server gave the
    // list for it, it stays the same for as long as the app is on the device.
    fun deviceKey(ctx: Context): String =
        ctx.getSharedPreferences("kurdtv", Context.MODE_PRIVATE).getString("dev_key", null)?.takeIf { it.length == 32 } ?: hashed(deviceId(ctx))

    private fun hashed(id: String): String {
        val hash = MessageDigest.getInstance("SHA-256").digest(("hawez-hd|" + id).toByteArray(Charsets.UTF_8))
        return hash.joinToString("") { String.format(Locale.US, "%02x", it) }.substring(0, 32)
    }

    // The device in a question to the server: its number, what it is, the build, and ("also") its other number. On some
    // devices the first is another one after the app was deleted and put on again; the other stays, and by it the server
    // gives back the code the device had (ice.js).
    fun who(ctx: Context): String {
        val key = deviceKey(ctx)
        val model = (Build.MANUFACTURER + " " + Build.MODEL).trim().take(40)
        val android = try { Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID) ?: "" } catch (_: Exception) { "" }
        // Not one that is empty, or known to be the same on many devices.
        val also = (listOf(deviceId(ctx)) + listOf(android).filter { it.length >= 12 && it != "9774d56d682e549c" }).filter { it.isNotEmpty() }.map { hashed(it) }.distinct() - key
        return "device=" + key + "&kind=" + kind(ctx) + "&model=" + URLEncoder.encode(model, "UTF-8") + "&v=" + build(ctx) +
            (if (also.isEmpty()) "" else "&also=" + also.joinToString("%2C"))
    }

    @Suppress("DEPRECATION")
    private fun deviceId(ctx: Context): String {
        device?.let { return it }
        var id = ""
        // From Android 8 the Android ID changes when the app is signed with another key,
        // so the DRM device id is used there: it stays the same after an app update.
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                val drm = MediaDrm(UUID.fromString("edef8ba9-79d6-4ace-a3c8-27dcd51d21ed"))
                try {
                    id = drm.getPropertyByteArray(MediaDrm.PROPERTY_DEVICE_UNIQUE_ID)
                        .joinToString("") { String.format(Locale.US, "%02x", it) }
                } finally {
                    if (Build.VERSION.SDK_INT >= 28) drm.close() else drm.release()
                }
            } catch (_: Throwable) {}
        }
        if (id.isEmpty()) {
            id = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ANDROID_ID) ?: ""
        }
        device = id
        return id
    }
}
