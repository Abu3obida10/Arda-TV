package com.uobidah.madridtv.dataprayerweather

import com.uobidah.madridtv.contracts.PrayerTimes
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * The next prayer and the wait to it, read from the days that were actually published. The screen's card, the bar's
 * countdown and the adhan alarm all come from this one function, so they cannot name different prayers or different
 * instants: the countdown reaching 00:00:00 and the alarm firing are the same moment by construction.
 */
data class NextPrayer(
    val prayer: Prayer,
    /** The published time as an instant: exactly what the card prints, not a second reading of it. */
    val at: Instant,
    val remainingSeconds: Long,
    /** 0 right after the previous prayer, 1 at this one. Null when the previous time was not read. */
    val progress: Float?,
    val isTomorrow: Boolean,
)

object PrayerClock {
    /** [date] is the local date of [now]. A day that was not read contributes nothing: no time is estimated. */
    fun next(
        now: Instant,
        zone: ZoneId,
        date: LocalDate,
        today: PrayerTimes?,
        yesterday: PrayerTimes?,
        tomorrow: PrayerTimes?,
    ): NextPrayer? {
        val todayAt = Prayer.values().mapNotNull { p ->
            today?.let { AdhanPlanner.instantOf(date, it.of(p), zone) }?.let { p to it }
        }
        val upcoming = todayAt.firstOrNull { it.second.isAfter(now) }
        val tomorrowFajr = tomorrow?.let { AdhanPlanner.instantOf(date.plusDays(1), it.fajr, zone) }
        val prayer: Prayer
        val at: Instant
        val isTomorrow: Boolean
        if (upcoming != null) {
            prayer = upcoming.first; at = upcoming.second; isTomorrow = false
        } else if (tomorrowFajr != null && tomorrowFajr.isAfter(now)) {
            prayer = Prayer.FAJR; at = tomorrowFajr; isTomorrow = true
        } else {
            return null
        }
        val previous: Instant? = when {
            isTomorrow -> todayAt.lastOrNull()?.second
            else -> todayAt.lastOrNull { !it.second.isAfter(now) }?.second
                ?: if (prayer == Prayer.FAJR) yesterday?.let { AdhanPlanner.instantOf(date.minusDays(1), it.isha, zone) } else null
        }
        val remaining = Duration.between(now, at).seconds
        val progress = previous?.let {
            val total = Duration.between(it, at).seconds.toFloat()
            if (total <= 0f) null else (Duration.between(it, now).seconds / total).coerceIn(0f, 1f)
        }
        return NextPrayer(prayer, at, remaining, progress, isTomorrow)
    }

    /** "02:05:09" with Latin digits in every locale. Negative input shows 00:00:00. */
    fun countdown(seconds: Long): String {
        val s = seconds.coerceAtLeast(0)
        return String.format(Locale.ROOT, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
    }

    /** ص before noon, م after it, the same two words the home screen prints. */
    const val AM = "ص"
    const val PM = "م"

    /**
     * The wall clock of an instant the way the app reads it everywhere: "5:04 ص". Twelve hours, no leading zero on the
     * hour, Latin digits in every locale, and the meridiem read from the same hour the digits come from. This is the one
     * formatter for a prayer time on screen.
     */
    fun clock(instant: Instant, zone: ZoneId): String {
        val t = instant.atZone(zone).toLocalTime()
        return clock(t.hour, t.minute)
    }

    fun clock(hour: Int, minute: Int): String {
        val h12 = when {
            hour == 0 -> 12
            hour > 12 -> hour - 12
            else -> hour
        }
        return String.format(Locale.ROOT, "%d:%02d %s", h12, minute, if (hour < 12) AM else PM)
    }
}
