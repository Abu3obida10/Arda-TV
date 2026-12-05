package com.uobidah.madridtv.dataprayerweather

import com.uobidah.madridtv.contracts.PrayerTimes
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class Prayer { FAJR, DHUHR, ASR, MAGHRIB, ISHA }
enum class AlarmKind { PRE_REMINDER, ADHAN, IQAMA }

/** Per-prayer switches and the file each of its three alarms plays. Null minutes means the reminder or the iqama is off. */
data class PrayerSetting(
    val adhanEnabled: Boolean = true,
    val preReminderMinutes: Int? = null,
    val iqamaDelayMinutes: Int? = null,
    val alertSound: String = PrayerSoundCatalog.DEFAULT_ALERT,
    val adhanSound: String = PrayerSoundCatalog.DEFAULT_ADHAN,
    val iqamaSound: String = PrayerSoundCatalog.DEFAULT_IQAMA,
) {
    /** The bundled file the alarm of this kind plays, so the sound travels with the alarm and not with the app. */
    fun soundFor(kind: AlarmKind): String = when (kind) {
        AlarmKind.PRE_REMINDER -> alertSound
        AlarmKind.ADHAN -> adhanSound
        AlarmKind.IQAMA -> iqamaSound
    }
}

data class AdhanSettings(val perPrayer: Map<Prayer, PrayerSetting> = emptyMap()) {
    fun of(p: Prayer): PrayerSetting = perPrayer[p] ?: PrayerSetting()
    fun with(p: Prayer, s: PrayerSetting) = AdhanSettings(perPrayer + (p to s))
}

/**
 * One exact alarm. [requestCode] is stable per (date, prayer, kind), so re-planning replaces and never duplicates.
 * [sound] is the bundled file this alarm plays: the prayer's own choice, or the default it follows.
 */
data class PlannedAlarm(
    val at: Instant,
    val date: LocalDate,
    val prayer: Prayer,
    val kind: AlarmKind,
    val requestCode: Int,
    val jumuah: Boolean,
    val sound: String? = null,
)

fun PrayerTimes.of(p: Prayer): String = when (p) {
    Prayer.FAJR -> fajr; Prayer.DHUHR -> dhuhr; Prayer.ASR -> asr; Prayer.MAGHRIB -> maghrib; Prayer.ISHA -> isha
}

object AdhanPlanner {
    /** Android allows 500 alarms per app. Stay far below. */
    const val MAX_ALARMS = 60

    fun requestCode(date: LocalDate, p: Prayer, k: AlarmKind): Int =
        (date.year * 10000 + date.monthValue * 100 + date.dayOfMonth) * 100 + p.ordinal * 10 + k.ordinal

    /** Wall-clock "HH:mm" on [date] in [zone] as an instant. Null when the text is not a clock time. */
    fun instantOf(date: LocalDate, clock: String, zone: ZoneId): Instant? {
        val t = cleanClock(clock) ?: return null
        return date.atTime(LocalTime.parse(t)).atZone(zone).toInstant()
    }

    /**
     * Alarms after [now] for the days present in [days]. A day with no entry produces nothing, it is never
     * estimated. Sorted by time, capped at [MAX_ALARMS] keeping the earliest.
     */
    fun plan(now: Instant, zone: ZoneId, days: Map<LocalDate, PrayerTimes>, settings: AdhanSettings): List<PlannedAlarm> {
        val out = ArrayList<PlannedAlarm>()
        for ((date, times) in days) for (p in Prayer.values()) {
            val t = instantOf(date, times.of(p), zone) ?: continue
            val s = settings.of(p)
            val jumuah = p == Prayer.DHUHR && date.dayOfWeek == DayOfWeek.FRIDAY
            fun add(at: Instant, k: AlarmKind) {
                if (at.isAfter(now)) out += PlannedAlarm(at, date, p, k, requestCode(date, p, k), jumuah, s.soundFor(k))
            }
            s.preReminderMinutes?.takeIf { it > 0 }?.let { add(t.minusSeconds(it * 60L), AlarmKind.PRE_REMINDER) }
            if (s.adhanEnabled) add(t, AlarmKind.ADHAN)
            s.iqamaDelayMinutes?.takeIf { it > 0 }?.let { add(t.plusSeconds(it * 60L), AlarmKind.IQAMA) }
        }
        return out.sortedBy { it.at }.take(MAX_ALARMS)
    }

    /** Request codes in [old] that [new] no longer has: cancel these after registering [new]. */
    fun staleCodes(old: List<PlannedAlarm>, new: List<PlannedAlarm>): Set<Int> =
        old.map { it.requestCode }.toSet() - new.map { it.requestCode }.toSet()
}
