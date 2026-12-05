package com.uobidah.madridtv.island

import com.uobidah.madridtv.contracts.PrayerTimes
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** The prayer lane: "now" for [NOW_MS] after the published time, "soon" for [SOON_LEAD_MS] before it. Sunrise is not a prayer. */
object PrayerLane {
    const val NOW_MS = 5L * 60_000L
    const val SOON_LEAD_MS = 15L * 60_000L

    private class Slot(val name: String, val time: String)

    private fun slots(t: PrayerTimes) = listOf(
        Slot("الفجر", t.fajr), Slot("الظهر", t.dhuhr), Slot("العصر", t.asr), Slot("المغرب", t.maghrib), Slot("العشاء", t.isha)
    )

    /** An unreadable time is absent: that prayer is skipped, never replaced by a guess. */
    private fun instant(date: LocalDate, hhmm: String, zone: ZoneId): Long? {
        val m = Regex("""^\s*(\d{1,2}):(\d{2})""").find(hhmm) ?: return null
        val h = m.groupValues[1].toInt(); val min = m.groupValues[2].toInt()
        if (h > 23 || min > 59) return null
        return date.atTime(LocalTime.of(h, min)).atZone(zone).toInstant().toEpochMilli()
    }

    fun state(times: PrayerTimes?, nowMs: Long, zone: ZoneId): IslandState? {
        times ?: return null
        val date = java.time.Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        for (s in slots(times)) {
            val at = instant(date, s.time, zone) ?: continue
            val hhmm = s.time.trim().take(5).padStart(5, '0')
            if (nowMs >= at && nowMs < at + NOW_MS) return IslandState.PrayerNow(s.name, hhmm)
            if (nowMs < at && at - nowMs <= SOON_LEAD_MS) return IslandState.PrayerSoon(s.name, hhmm, at - nowMs, SOON_LEAD_MS)
        }
        return null
    }
}
