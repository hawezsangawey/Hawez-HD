package com.hawez.iptv

import android.content.Context
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

// The five prayer times of the city chosen (City.kt), worked out on the TV from where the city is and the day:
// nothing is asked of any server. The way of counting (the sun's angle for dawn and night) and a few minutes
// earlier or later for each prayer are chosen in Settings → کاتی بانگ (SettingsPrayer.kt). Used by the home screen (HomeSky.kt).
object Prayer {
    val NAMES = listOf("بەیانی", "نیوەڕۆ", "عەسر", "ئێوارە", "خەوتنان")

    // The ways of counting: the name shown, the sun's angle for dawn, and for night an angle or minutes after sunset.
    class Way(val key: String, val name: String, val fajr: Double, val isha: Double, val ishaMinutes: Int = 0)
    val WAYS = listOf(
        Way("mwl", "Muslim World League", 18.0, 17.0),
        Way("umm", "Umm al-Qura", 18.5, 0.0, 90),
        Way("egypt", "Egypt", 19.5, 17.5),
        Way("karachi", "Karachi", 18.0, 18.0))

    private fun prefs(c: Context) = c.getSharedPreferences("kurdtv", Context.MODE_PRIVATE)
    fun way(c: Context) = WAYS.firstOrNull { it.key == prefs(c).getString("prayer_way", "mwl") } ?: WAYS[0]
    // Minutes earlier or later for each prayer (0 fajr … 4 isha), set in Settings → کاتی بانگ. The one shift of
    // older versions ("prayer_shift", for all five) is where each starts.
    fun shift(c: Context, i: Int) = prefs(c).getInt("prayer_shift_$i", prefs(c).getInt("prayer_shift", 0))
    fun setShift(c: Context, i: Int, m: Int) = prefs(c).edit().putInt("prayer_shift_$i", m.coerceIn(-30, 30)).apply()
    fun resetShifts(c: Context) = prefs(c).edit().also { e -> e.remove("prayer_shift"); for (i in 0..4) e.putInt("prayer_shift_$i", 0) }.apply()
    // The five times as counted, before any shift.
    fun counted(c: Context, day: Calendar): List<Int> {
        val p = prefs(c)
        val lat = p.getFloat("city_lat", 0f).let { if (it == 0f) 36.19 else it.toDouble() }
        val lon = p.getFloat("city_lon", 0f).let { if (it == 0f) 44.01 else it.toDouble() }
        val zone = TimeZone.getDefault().getOffset(day.timeInMillis) / 3_600_000.0
        return count(lat, lon, zone, day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH), way(c))
            .map { Math.round(it * 60).toInt() }
    }

    // The five times of a day, as minutes from that day's midnight (fajr, dhuhr, asr, maghrib, isha), each with its shift.
    fun times(c: Context, day: Calendar): List<Int> = counted(c, day).mapIndexed { i, m -> m + shift(c, i) }

    // The next prayer from now: its place in NAMES and the time in milliseconds.
    fun next(c: Context, now: Long = System.currentTimeMillis()): Pair<Int, Long> {
        for (add in 0..1) {
            val d = Calendar.getInstance().also { it.timeInMillis = now; it.add(Calendar.DAY_OF_MONTH, add) }
            d.set(Calendar.HOUR_OF_DAY, 0); d.set(Calendar.MINUTE, 0); d.set(Calendar.SECOND, 0); d.set(Calendar.MILLISECOND, 0)
            times(c, d).forEachIndexed { i, m -> val at = d.timeInMillis + m * 60_000L; if (at > now) return i to at }
        }
        return 0 to now
    }

    fun hm(min: Int) = String.format(java.util.Locale.US, "%02d:%02d", ((min / 60) % 24 + 24) % 24, ((min % 60) + 60) % 60)

    // The well-known way of counting (as praytimes.org): the sun's place on the day, then the hour at which it
    // stands at each angle. Gives hours of the local clock.
    private fun count(lat: Double, lon: Double, zone: Double, y: Int, m: Int, d: Int, w: Way): List<Double> {
        val jd = julian(y, m, d) - lon / (15 * 24.0)
        fun rad(x: Double) = x * Math.PI / 180
        fun deg(x: Double) = x * 180 / Math.PI
        fun fixA(a: Double) = a - 360 * floor(a / 360)
        fun fixH(a: Double) = a - 24 * floor(a / 24)
        fun sun(t: Double): Pair<Double, Double> {
            val dd = jd + t - 2451545.0
            val g = fixA(357.529 + 0.98560028 * dd)
            val q = fixA(280.459 + 0.98564736 * dd)
            val l = fixA(q + 1.915 * sin(rad(g)) + 0.020 * sin(rad(2 * g)))
            val e = 23.439 - 0.00000036 * dd
            val ra = fixH(deg(atan2(cos(rad(e)) * sin(rad(l)), cos(rad(l)))) / 15)
            return deg(asin(sin(rad(e)) * sin(rad(l)))) to (q / 15 - ra)
        }
        fun noon(t: Double) = fixH(12 - sun(t).second)
        fun at(angle: Double, t: Double, before: Boolean): Double {
            val decl = sun(t).first
            val x = (-sin(rad(angle)) - sin(rad(decl)) * sin(rad(lat))) / (cos(rad(decl)) * cos(rad(lat)))
            val h = deg(acos(x.coerceIn(-1.0, 1.0))) / 15
            return noon(t) + if (before) -h else h
        }
        fun asr(t: Double): Double {
            val decl = sun(t).first
            return at(-deg(atan(1 / (1 + tan(rad(abs(lat - decl)))))), t, false)
        }
        var h = doubleArrayOf(5.0, 12.0, 13.0, 18.0, 18.0)
        repeat(2) {
            val fajr = at(w.fajr, h[0] / 24, true)
            val dhuhr = noon(h[1] / 24)
            val asrT = asr(h[2] / 24)
            val sunset = at(0.833, h[3] / 24, false)
            val isha = if (w.ishaMinutes > 0) sunset + w.ishaMinutes / 60.0 else at(w.isha, h[4] / 24, false)
            h = doubleArrayOf(fajr, dhuhr, asrT, sunset, isha)
        }
        return h.map { fixH(it + zone - lon / 15) }
    }

    private fun julian(year: Int, month: Int, day: Int): Double {
        var y = year; var m = month
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }
}
