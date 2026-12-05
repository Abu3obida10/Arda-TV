package com.uobidah.madridtv.screenprayer

import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.dataprayerweather.NextPrayer
import com.uobidah.madridtv.dataprayerweather.Prayer
import com.uobidah.madridtv.dataprayerweather.PrayerClock
import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** SUNRISE is listed but is not a prayer: no adhan switch, never "next prayer". */
enum class Slot(val isPrayer: Boolean) { FAJR(true), SUNRISE(false), DHUHR(true), ASR(true), MAGHRIB(true), ISHA(true) }

/** The planner's own name for this slot, or null for sunrise, which has no prayer and therefore no adhan. */
fun Slot.prayer(): Prayer? = when (this) {
    Slot.FAJR -> Prayer.FAJR
    Slot.SUNRISE -> null
    Slot.DHUHR -> Prayer.DHUHR
    Slot.ASR -> Prayer.ASR
    Slot.MAGHRIB -> Prayer.MAGHRIB
    Slot.ISHA -> Prayer.ISHA
}

/** Times of the days around [date]. Any day may be absent (null): then nothing is invented for it. */
data class PrayerScreenInput(
    val now: Instant,
    val zone: ZoneId,
    val date: LocalDate,
    val today: PrayerTimes?,
    val yesterday: PrayerTimes?,
    val tomorrow: PrayerTimes?,
    /** The owner's own switches and minutes, as stored. */
    val settings: PrayerSettings = PrayerSettings.DEFAULT,
    /**
     * Whether the iqama alarm will make a sound, as the host reports it from the app's own iqama setting. This module
     * does not own that switch, so it prints what the host says instead of assuming either way.
     */
    val iqamaSound: Boolean = false,
)

data class PrayerRow(
    val slot: Slot,
    /** The published time as the app reads it, "5:04 ص", null when absent. */
    val clock: String?,
    val isNext: Boolean,
    val isPast: Boolean,
    val adhanOn: Boolean,
    val showSwitch: Boolean,
    val isJumuah: Boolean,
)

data class PrayerScreenState(val rows: List<PrayerRow>, val next: NextPrayer?)

object PrayerScreenModel {
    private val CLOCK = Regex("""^\s*(\d{1,2}):(\d{2})""")

    /** The published text as an hour and a minute, or null when it is not a clock time: absent, never guessed. */
    private fun minutes(raw: String?): Pair<Int, Int>? {
        val m = raw?.let { CLOCK.find(it) } ?: return null
        val h = m.groupValues[1].toInt()
        val mi = m.groupValues[2].toInt()
        return if (h > 23 || mi > 59) null else h to mi
    }

    private fun PrayerTimes.at(s: Slot): Pair<Int, Int>? = minutes(
        when (s) {
            Slot.FAJR -> fajr; Slot.SUNRISE -> sunrise; Slot.DHUHR -> dhuhr
            Slot.ASR -> asr; Slot.MAGHRIB -> maghrib; Slot.ISHA -> isha
        }
    )

    private fun instant(date: LocalDate, hm: Pair<Int, Int>?, zone: ZoneId): Instant? =
        hm?.let { date.atTime(it.first, it.second).atZone(zone).toInstant() }

    /** The rows and the next prayer. The next prayer and its wait come from the planner's own clock, so card, bar and alarm agree. */
    fun build(i: PrayerScreenInput): PrayerScreenState {
        val next = PrayerClock.next(i.now, i.zone, i.date, i.today, i.yesterday, i.tomorrow)
        val friday = i.date.dayOfWeek == DayOfWeek.FRIDAY
        val rows = Slot.values().map { s ->
            val hm = i.today?.at(s)
            val t = instant(i.date, hm, i.zone)
            val prayer = s.prayer()
            PrayerRow(
                s,
                clock = hm?.let { PrayerClock.clock(it.first, it.second) },
                isNext = next != null && !next.isTomorrow && prayer == next.prayer,
                isPast = t != null && !t.isAfter(i.now),
                adhanOn = prayer != null && i.settings.adhanOn(prayer),
                showSwitch = s.isPrayer,
                isJumuah = s == Slot.DHUHR && friday,
            )
        }
        return PrayerScreenState(rows, next)
    }

    /** "02:05:09" with Latin digits. Negative input shows 00:00:00. */
    fun countdown(seconds: Long): String = PrayerClock.countdown(seconds)
}
