package com.sutstudio.numberedapp

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * أوقات الفجر والظهر والعصر للرياض (تقويم أم القرى: الفجر 18.5°، العصر بظل المثل).
 * حساب فلكي تقريبي بدقة دقيقة أو دقيقتين، يكفي لتبديل الأذكار حسب الوقت.
 */
object PrayerTimes {

    private const val LAT = 24.7136
    private const val LON = 46.6753
    private const val TZ = 3.0
    private const val FAJR_ANGLE = 18.5

    val zone: TimeZone = TimeZone.getTimeZone("Asia/Riyadh")

    /** الفجر والظهر والعصر لليوم الذي فيه [millis]، بالدقائق من منتصف الليل (توقيت الرياض). */
    fun minutes(millis: Long): Triple<Int, Int, Int> {
        val c = Calendar.getInstance(zone).apply { timeInMillis = millis }
        val jd = julian(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)) - LON / 360.0
        val (decl, eqt) = sun(jd + 0.5)
        val noon = fix24(12.0 + TZ - LON / 15.0 - eqt)
        val fajr = noon - hourAngle(-FAJR_ANGLE, decl)
        val asrAlt = Math.toDegrees(atan(1.0 / (1.0 + tan(Math.toRadians(abs(LAT - decl))))))
        val asr = noon + hourAngle(asrAlt, decl)
        // الظهر بعد الزوال بدقائق قليلة
        return Triple((fajr * 60).toInt(), (noon * 60).toInt() + 3, (asr * 60).toInt())
    }

    private fun hourAngle(altitude: Double, decl: Double): Double {
        val lat = Math.toRadians(LAT)
        val d = Math.toRadians(decl)
        val v = (sin(Math.toRadians(altitude)) - sin(lat) * sin(d)) / (cos(lat) * cos(d))
        return Math.toDegrees(acos(v.coerceIn(-1.0, 1.0))) / 15.0
    }

    private fun sun(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fix360(357.529 + 0.98560028 * d)
        val q = fix360(280.459 + 0.98564736 * d)
        val l = fix360(q + 1.915 * sin(Math.toRadians(g)) + 0.020 * sin(Math.toRadians(2 * g)))
        val e = 23.439 - 0.00000036 * d
        val ra = Math.toDegrees(atan2(cos(Math.toRadians(e)) * sin(Math.toRadians(l)), cos(Math.toRadians(l)))) / 15.0
        val decl = Math.toDegrees(asin(sin(Math.toRadians(e)) * sin(Math.toRadians(l))))
        val eqt = q / 15.0 - fix24(ra)
        return decl to eqt
    }

    private fun julian(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) { y -= 1; m += 12 }
        val a = y / 100
        val b = 2 - a + a / 4
        return (365.25 * (y + 4716)).toInt() + (30.6001 * (m + 1)).toInt() + day + b - 1524.5
    }

    private fun fix360(a: Double) = ((a % 360.0) + 360.0) % 360.0
    private fun fix24(h: Double) = ((h % 24.0) + 24.0) % 24.0
}
