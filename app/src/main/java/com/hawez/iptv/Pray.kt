package com.hawez.iptv

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

// The six prayer times of a day at a place, worked out from the sun (as praytimes.org does it, by the Muslim
// World League: fajr at 18° below the horizon, isha at 17°, asr when a shadow is its length and once more).
// In hours of the day, in the time of "tz" (hours from UTC): fajr, sunrise, dhuhr, asr, maghrib, isha.
object Pray {
    private fun rad(d: Double) = d * Math.PI / 180
    private fun deg(r: Double) = r * 180 / Math.PI
    private fun fixAngle(a: Double) = a - 360 * floor(a / 360)
    private fun fixHour(a: Double) = a - 24 * floor(a / 24)

    fun julian(y0: Int, m0: Int, d: Int): Double {
        var y = y0
        var m = m0
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + d + b - 1524.5
    }

    // The sun's declination and the equation of time on a Julian day.
    private fun sun(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sin(rad(g)) + 0.020 * sin(rad(2 * g)))
        val e = 23.439 - 0.00000036 * d
        val ra = deg(atan2(cos(rad(e)) * sin(rad(l)), cos(rad(l)))) / 15
        return Pair(deg(asin(sin(rad(e)) * sin(rad(l)))), q / 15 - fixHour(ra))
    }

    fun times(y: Int, m: Int, d: Int, lat: Double, lon: Double, tz: Double): DoubleArray {
        val jd = julian(y, m, d) - lon / (15 * 24)
        fun noon(t: Double) = fixHour(12 - sun(jd + t).second)
        fun angle(a: Double, t: Double, before: Boolean): Double {
            val decl = sun(jd + t).first
            val c = ((-sin(rad(a)) - sin(rad(decl)) * sin(rad(lat))) / (cos(rad(decl)) * cos(rad(lat)))).coerceIn(-1.0, 1.0)
            val h = deg(acos(c)) / 15
            return if (before) noon(t) - h else noon(t) + h
        }
        fun asr(t: Double): Double {
            val decl = sun(jd + t).first
            return angle(-deg(atan(1 / (1 + tan(rad(abs(lat - decl)))))), t, false)
        }
        var g = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0)
        repeat(2) {
            val t = DoubleArray(6) { g[it] / 24 }
            g = doubleArrayOf(angle(18.0, t[0], true), angle(0.833, t[1], true), noon(t[2]), asr(t[3]), angle(0.833, t[4], false), angle(17.0, t[5], false))
        }
        return DoubleArray(6) { fixHour(g[it] + tz - lon / 15) }
    }

    // The Hijri date of a day (the tabular reckoning, the "Kuwaiti algorithm"): year, month (1–12), day.
    fun hijri(y: Int, m: Int, d: Int): IntArray {
        val jd = floor(julian(y, m, d) + 0.5).toLong()
        var l = jd - 1948440 + 10632
        val n = (l - 1) / 10631
        l = l - 10631 * n + 354
        val j = ((10985 - l) / 5316) * ((50 * l) / 17719) + (l / 5670) * ((43 * l) / 15238)
        l = l - ((30 - j) / 15) * ((17719 * j) / 50) - (j / 16) * ((15238 * j) / 43) + 29
        val mo = (24 * l) / 709
        val da = l - (709 * mo) / 24
        return intArrayOf((30 * n + j - 30).toInt(), mo.toInt(), da.toInt())
    }

    val MONTHS = listOf("محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة")
}
