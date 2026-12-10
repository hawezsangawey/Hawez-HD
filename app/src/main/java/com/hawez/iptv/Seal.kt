package com.hawez.iptv

import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.IOException
import java.net.URLConnection
import java.security.MessageDigest
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

// Keeping the channel list to our own app (the server's seal.js). The build puts in the app's key (the
// repository's secret APP_KEY on GitHub, copied from the panel), mixed so that it is not there as it is
// (BuildConfig.K; build.gradle.kts mixes it the same way), and the fingerprint of our signing certificate
// (BuildConfig.CERT). With the key the app signs what it asks the server for, and opens the list the server
// sends locked. A build without a key asks as before, and gets the list as before while the panel allows it.
object Seal {
    // How far the device's clock is from the server's, in seconds: learnt when the server says the time is off.
    @Volatile
    var skew = 0L

    private val key: ByteArray? by lazy { unmix(BuildConfig.K) }

    // The same seed as in build.gradle.kts.
    private fun pad() = MessageDigest.getInstance("SHA-256").digest("Hawez HD - Kurdistan".toByteArray(Charsets.UTF_8))

    private fun unmix(m: String): ByteArray? {
        if (m.length != 64) return null
        val p = pad()
        return ByteArray(32) { i -> (m.substring(2 * i, 2 * i + 2).toInt(16) xor (p[i].toInt() and 0xff)).toByte() }
    }

    private fun hmac(k: ByteArray, text: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(k, "HmacSHA256"))
        return mac.doFinal(text.toByteArray(Charsets.UTF_8))
    }

    private fun hex(b: ByteArray) = b.joinToString("") { String.format(Locale.US, "%02x", it) }

    fun has() = key != null

    // Signs a question to our server ("/list" with its code, "/join" with none) on this device, in the headers
    // "x-t" and "x-s". The time it signed with, or null when the build has no key.
    fun sign(c: URLConnection, path: String, code: String, device: String): String? {
        val k = key ?: return null
        val t = (System.currentTimeMillis() / 1000 + skew).toString()
        c.setRequestProperty("x-t", t)
        c.setRequestProperty("x-s", hex(hmac(k, path + "\n" + code + "\n" + device + "\n" + t)))
        return t
    }

    // Opens a list the server locked for this device and that time: 12 bytes of IV, then AES-GCM.
    fun open(body: ByteArray, device: String, t: String): String {
        val k = key ?: throw IOException("key")
        if (body.size < 28) throw IOException("sealed")
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, SecretKeySpec(hmac(k, "seal\n$device\n$t"), "AES"), GCMParameterSpec(128, body, 0, 12))
        return String(c.doFinal(body, 12, body.size - 12), Charsets.UTF_8)
    }

    // Whether this app is ours as it was built: signed with our certificate. An app that was opened, changed and
    // signed again (with an APK editor) is not. A build that does not know our fingerprint says yes.
    fun genuine(ctx: Context): Boolean {
        val want = BuildConfig.CERT
        if (want.length != 64) return true
        return try {
            certs(ctx).any { hex(MessageDigest.getInstance("SHA-256").digest(it.toByteArray())) == want }
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun certs(ctx: Context): Array<Signature> {
        val pm = ctx.packageManager
        if (Build.VERSION.SDK_INT >= 28) {
            val s = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
            return s?.apkContentsSigners ?: emptyArray()
        }
        return pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures ?: emptyArray()
    }
}
