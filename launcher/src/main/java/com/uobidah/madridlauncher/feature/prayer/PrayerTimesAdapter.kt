package com.uobidah.madridlauncher.feature.prayer

import com.uobidah.madridlauncher.data.PrayerTimes
import java.time.LocalDate

/**
 * The launcher's own calculation, in this feature's shape.
 *
 * This is the fallback, and only the fallback: it is what the screens use when the file is
 * missing, stale, for another place, or missing today's row. It is the same arithmetic the
 * home strip already uses, so the fallback and the strip cannot disagree.
 */
object PrayerTimesAdapter {
    fun forDate(date: LocalDate): PrayerDay {
        val day = PrayerTimes.forDate(date)
        return PrayerDay(
            date = date,
            fajr = day.fajr,
            sunrise = day.sunrise,
            dhuhr = day.dhuhr,
            asr = day.asr,
            maghrib = day.maghrib,
            isha = day.isha
        )
    }
}
