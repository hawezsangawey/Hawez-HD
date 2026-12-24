package com.hawez.iptv

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import java.util.Locale

// The place of the car, its speed and this trip, from the GPS, for the car's launcher (CarHome.kt) while it is in front.
class CarTrip(private val a: Activity, private val prefs: SharedPreferences) {
    var last: Location? = null
        private set
    private var fixAt = 0L
    private var gps = false
    private var told: (Int, String) -> Unit = { _, _ -> }
    private var grown: () -> Unit = {}
    // Nothing heard for five seconds.
    val silent get() = SystemClock.elapsedRealtime() - fixAt > 5000

    // The trip: metres and when it began, kept; three hours without driving, and the next one begins. While the map's app
    // is in front nothing is heard here: the straight way between is added when the launcher comes back.
    private var metres = prefs.getFloat("car_trip_m", 0f)
    private var began = prefs.getLong("car_trip_from", 0L)
    private var drove = prefs.getLong("car_trip_last", 0L)
    private var from: Location? = if (prefs.contains("car_trip_lat")) Location("kept").also {
        it.latitude = prefs.getFloat("car_trip_lat", 0f).toDouble()
        it.longitude = prefs.getFloat("car_trip_lon", 0f).toDouble()
    } else null

    private fun allowed() = Build.VERSION.SDK_INT < 23 || a.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    // "fix": the speed and, while driving, the heading; "trip": that the trip has grown.
    fun start(fix: (Int, String) -> Unit, trip: () -> Unit) {
        told = fix
        grown = trip
        if (gps) return
        if (!allowed()) {
            if (Build.VERSION.SDK_INT >= 23 && !prefs.getBoolean("car_home_asked", false)) {
                prefs.edit().putBoolean("car_home_asked", true).apply()
                a.requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 79)
            }
            return
        }
        try {
            val m = a.getSystemService(Context.LOCATION_SERVICE) as LocationManager
            if (LocationManager.GPS_PROVIDER !in m.allProviders) return
            if (last == null) last = m.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            m.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, ear, a.mainLooper)
            gps = true
        } catch (_: SecurityException) {} catch (_: Exception) {}
    }

    fun stop() {
        try { (a.getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(ear) } catch (_: Exception) {}
        gps = false
        keep()
    }

    // Every one of its methods is written: older Androids call them all.
    private val ear = object : LocationListener {
        override fun onLocationChanged(l: Location) {
            fixAt = SystemClock.elapsedRealtime()
            val v = if (l.hasSpeed()) (l.speed * 3.6f + .5f).toInt() else 0
            last = l
            moved(l, v)
            // Standing still, the GPS still says one or two.
            told(if (v < 3) 0 else v, if (v > 5 && l.hasBearing()) listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")[((l.bearing + 22.5f) / 45).toInt() % 8] else "")
        }
        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(p: String?, s: Int, b: Bundle?) {}
        override fun onProviderEnabled(p: String) {}
        override fun onProviderDisabled(p: String) {}
    }

    private fun moved(l: Location, v: Int) {
        if (l.hasAccuracy() && l.accuracy > 40) return
        val now = System.currentTimeMillis()
        if (drove != 0L && now - drove > 3 * 3_600_000L) fresh()
        val f = from
        if (f == null) { from = l; return }
        val d = l.distanceTo(f)
        if (d < 25 || v < 3 && d < 150) return
        if (began == 0L) began = now
        metres += d
        drove = now
        from = l
        grown()
    }

    fun fresh() { metres = 0f; began = 0L; drove = 0L; from = null }

    fun far(): String = if (metres < 10_000) String.format(Locale.US, "%.1f km", metres / 1000) else "${(metres / 1000).toInt()} km"

    fun long(): String {
        val m = if (began == 0L) 0 else ((drove - began) / 60_000).toInt()
        return String.format(Locale.US, "%d:%02d", m / 60, m % 60)
    }

    private fun keep() {
        val e = prefs.edit().putFloat("car_trip_m", metres).putLong("car_trip_from", began).putLong("car_trip_last", drove)
        val f = from
        if (f == null) e.remove("car_trip_lat").remove("car_trip_lon")
        else e.putFloat("car_trip_lat", f.latitude.toFloat()).putFloat("car_trip_lon", f.longitude.toFloat())
        e.apply()
    }
}
