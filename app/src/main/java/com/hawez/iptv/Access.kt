package com.hawez.iptv

import android.content.Context
import android.media.MediaDrm
import android.os.Build
import android.provider.Settings
import org.json.JSONObject
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

// "number" is set when this device still has to be activated in codes.json.
class CodeException(message: String, val number: String? = null) : Exception(message)

// Decides whether a code may open the playlist on this device.
object Access {
    private var device: String? = null

    fun fetch(u: String): String {
        val c = URL(u).openConnection()
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("User-Agent", "Mozilla/5.0")
        return c.getInputStream().bufferedReader().use { it.readText() }
    }

    // Returns the playlist address for this code on this device.
    fun resolve(ctx: Context, code: String): String {
        val json = JSONObject(fetch(ctx.getString(R.string.codes_url)))
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        val number = number(ctx, code)

        // 1) This device was activated: its number is listed under "devices".
        val devices = json.optJSONObject("devices")
        val listed = devices?.keys()?.asSequence()?.firstOrNull { clean(it) == number }
        if (devices != null && listed != null) {
            val item = devices.getJSONObject(listed)
            checkDate(ctx, item, today)
            val own = item.optString("url", "")
            return if (own.isNotEmpty()) own else json.getString("url")
        }

        // 2) An open code that works on every device (the old way).
        val key = json.keys().asSequence().firstOrNull {
            it != "devices" && it != "url" && it.equals(code, ignoreCase = true)
        }
        val item = (if (key == null) null else json.optJSONObject(key))
            ?: throw CodeException(ctx.getString(R.string.not_activated), pretty(number))
        checkDate(ctx, item, today)
        return item.getString("url")
    }

    private fun checkDate(ctx: Context, item: JSONObject, today: String) {
        val exp = item.optString("expires", "")
        if (exp.isNotEmpty() && today > exp) throw CodeException(ctx.getString(R.string.code_expired))
    }

    // The activation number of this device for this code: 12 letters and digits.
    private fun number(ctx: Context, code: String): String {
        val text = "hawez-hd|" + code.trim().uppercase(Locale.US) + "|" + deviceId(ctx)
        val hash = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return hash.joinToString("") { String.format(Locale.US, "%02X", it) }.substring(0, 12)
    }

    private fun clean(s: String) = s.filter { it.isLetterOrDigit() }.uppercase(Locale.US)

    private fun pretty(n: String) = n.chunked(4).joinToString("-")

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
