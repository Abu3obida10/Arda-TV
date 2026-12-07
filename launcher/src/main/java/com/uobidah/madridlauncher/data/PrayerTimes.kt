package com.uobidah.madridlauncher.data

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.tan

/**
 * Prayer times computed on the device: no network, no API key.
 *
 * Method verified on 2026-12-06 against the owner's current launcher for
 * Saqula / Beni Mazar: Egyptian General Authority of Survey (Fajr 19.5,
 * Isha 17.5), Shafi Asr (shadow factor 1). Five of six times matched to the
 * minute; Isha was 1 minute out.
 */
object PrayerTimes {
    // The place is written once, in PrayerLocation: reading it here keeps the
    // calculation and the weather on the same coordinates.
    private val place get() = com.uobidah.madridlauncher.feature.prayer.PrayerLocation.current
    private val LAT get() = place.latitude
    private val LNG get() = place.longitude
    private const val FAJR_ANGLE = 19.5
    private const val ISHA_ANGLE = 17.5
    private const val ASR_FACTOR = 1.0

    data class Day(
        val fajr: LocalTime,
        val sunrise: LocalTime,
        val dhuhr: LocalTime,
        val asr: LocalTime,
        val maghrib: LocalTime,
        val isha: LocalTime,
    )

    data class Next(
        val name: String,
        val at: LocalDateTime,
        val remaining: LocalTime,
        val progress: Float,
    )

    fun forDate(date: LocalDate): Day {
        val tz = CairoZone.rules.getOffset(date.atStartOfDay()).totalSeconds / 3600.0
        val jd = julian(date) - LNG / (15 * 24)
        val decl = declination(jd)
        val eqt = equationOfTime(jd)
        val dhuhrH = 12 + tz - LNG / 15.0 - eqt

        fun hourAngle(altitudeDeg: Double): Double {
            val num = sin(Math.toRadians(altitudeDeg)) -
                sin(Math.toRadians(decl)) * sin(Math.toRadians(LAT))
            val den = cos(Math.toRadians(decl)) * cos(Math.toRadians(LAT))
            return Math.toDegrees(acos(max(-1.0, min(1.0, num / den)))) / 15.0
        }

        val rise = hourAngle(-0.833)
        val asrAltitude = Math.toDegrees(
            atan(1.0 / (ASR_FACTOR + tan(Math.toRadians(abs(LAT - decl))))),
        )
        return Day(
            fajr = timeOf(dhuhrH - hourAngle(-FAJR_ANGLE)),
            sunrise = timeOf(dhuhrH - rise),
            dhuhr = timeOf(dhuhrH),
            asr = timeOf(dhuhrH + hourAngle(asrAltitude)),
            maghrib = timeOf(dhuhrH + rise),
            isha = timeOf(dhuhrH + hourAngle(-ISHA_ANGLE)),
        )
    }

    fun next(now: LocalDateTime): Next {
        val date = now.toLocalDate()
        val today = forDate(date)
        val yesterday = forDate(date.minusDays(1))
        val tomorrow = forDate(date.plusDays(1))

        val points = listOf(
            Triple("الفجر", today.fajr, date),
            Triple("الظهر", today.dhuhr, date),
            Triple("العصر", today.asr, date),
            Triple("المغرب", today.maghrib, date),
            Triple("العشاء", today.isha, date),
        )
        val before = listOf(Triple("العشاء", yesterday.isha, date.minusDays(1))) + points
        val after = points + listOf(Triple("الفجر", tomorrow.fajr, date.plusDays(1)))

        val upcoming = after.first { LocalDateTime.of(it.third, it.second).isAfter(now) }
        val previous = before.last { LocalDateTime.of(it.third, it.second).isBefore(now) }
        val at = LocalDateTime.of(upcoming.third, upcoming.second)
        val from = LocalDateTime.of(previous.third, previous.second)

        val total = java.time.Duration.between(from, at).seconds.coerceAtLeast(1)
        val left = java.time.Duration.between(now, at).seconds.coerceAtLeast(0)
        return Next(
            name = upcoming.first,
            at = at,
            remaining = LocalTime.of(
                ((left / 3600) % 24).toInt(),
                ((left % 3600) / 60).toInt(),
                (left % 60).toInt(),
            ),
            progress = (1.0 - left.toDouble() / total).toFloat().coerceIn(0f, 1f),
        )
    }

    private fun julian(date: LocalDate): Double {
        var y = date.year
        var m = date.monthValue
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + date.dayOfMonth + b - 1524.5
    }

    private fun sunLongitude(jd: Double): Double {
        val d = jd - 2451545.0
        val g = Math.toRadians(357.529 + 0.98560028 * d)
        val q = (280.459 + 0.98564736 * d) % 360
        return Math.toRadians((q + 1.915 * sin(g) + 0.020 * sin(2 * g)) % 360)
    }

    private fun declination(jd: Double): Double {
        val d = jd - 2451545.0
        val e = Math.toRadians(23.439 - 0.00000036 * d)
        return Math.toDegrees(asin(sin(e) * sin(sunLongitude(jd))))
    }

    private fun equationOfTime(jd: Double): Double {
        val d = jd - 2451545.0
        val q = (280.459 + 0.98564736 * d) % 360
        val l = sunLongitude(jd)
        val e = Math.toRadians(23.439 - 0.00000036 * d)
        // Normalise to [0,24): Java's % keeps the sign of the dividend, and a
        // negative right ascension here throws the equation of time a day out.
        val raRaw = Math.toDegrees(atan2(cos(e) * sin(l), cos(l))) / 15.0
        val ra = ((raRaw % 24.0) + 24.0) % 24.0
        return q / 15.0 - ra
    }

    private fun timeOf(hours: Double): LocalTime {
        val total = round(hours * 60).toInt()
        return LocalTime.of(((total / 60) % 24 + 24) % 24, ((total % 60) + 60) % 60)
    }
}
