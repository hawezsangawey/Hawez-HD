package com.hawez.iptv

import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.TelephonyManager
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import kotlin.math.ln
import kotlin.math.roundToInt

// What the S and Q bars show.
// S: how well this device reaches its network. On Wi-Fi it follows the distance to the router.
// Q: how fast the internet brings the stream, as the player measures it while it plays.
object Meters {
    // A Wi-Fi signal (in dBm) as a percentage: -50 or better is full, -100 is nothing.
    fun wifiPercent(rssi: Int): Int = ((rssi + 100) * 2).coerceIn(0, 100)

    // A speed (in bits a second) as a percentage: 25 Mbit or more is full, and the steps
    // are wider at low speeds, where a little more speed matters most.
    fun speedPercent(bitsPerSecond: Long): Int {
        if (bitsPerSecond <= 0) return 0
        val mbit = bitsPerSecond / 1_000_000.0
        return (100 * ln(1 + mbit) / ln(26.0)).roundToInt().coerceIn(1, 100)
    }

    // S, from 0 (no network) to 100.
    @Suppress("DEPRECATION")
    fun signal(ctx: Context): Int = try {
        val app = ctx.applicationContext
        val net = (app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).activeNetworkInfo
        if (net == null || !net.isConnected) 0
        else when (net.type) {
            ConnectivityManager.TYPE_WIFI ->
                wifiPercent((app.getSystemService(Context.WIFI_SERVICE) as WifiManager).connectionInfo.rssi)
            ConnectivityManager.TYPE_MOBILE -> mobilePercent(app)
            // A cable, or a link whose signal cannot be read.
            else -> 100
        }
    } catch (_: Exception) { 0 }

    // The phone network's own bars (0 to 4) as a percentage. Before Android 9 they cannot be read here.
    private fun mobilePercent(app: Context): Int {
        if (Build.VERSION.SDK_INT < 28) return 60
        val level = (app.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager).signalStrength?.level ?: return 60
        return (level * 25).coerceIn(10, 100)
    }

    // Q, from 0 to 100. With no network (S = 0) it is 0 too.
    @OptIn(UnstableApi::class)
    fun quality(ctx: Context, signal: Int): Int =
        if (signal == 0) 0 else speedPercent(DefaultBandwidthMeter.getSingletonInstance(ctx.applicationContext).bitrateEstimate)
}
