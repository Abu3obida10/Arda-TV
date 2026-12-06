package com.uobidah.madridtv.dataprayerweather

import com.uobidah.madridtv.contracts.PrayerTimes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The "prayer is near" alert is the PRE_REMINDER alarm: these hold it to the published time, once, never in the past. */
class PrayerApproachTimingTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val dec31 = LocalDate.parse("2026-12-31")
    private val jan1 = LocalDate.parse("2027-01-01")
    private val t31 = PrayerTimes("05:12", "06:43", "11:56", "14:44", "17:05", "18:27", "Africa/Cairo", null, null)
    private val t1 = PrayerTimes("05:13", "06:43", "11:57", "14:45", "17:06", "18:28", "Africa/Cairo", null, null)
    private val days = mapOf(dec31 to t31, jan1 to t1)
    private val lead = AdhanSettings(Prayer.values().associateWith { PrayerSetting(adhanEnabled = false, preReminderMinutes = 15) })
    private fun at(d: LocalDate, h: Int, m: Int, s: Int = 0): Instant = d.atTime(h, m, s).atZone(zone).toInstant()
    private fun pre(now: Instant) = AdhanPlanner.plan(now, zone, days, lead).filter { it.kind == AlarmKind.PRE_REMINDER }

    @Test fun firesExactlyTheSetMinutesBeforeTheComputedTime() {
        val a = pre(at(dec31, 0, 0)).first { it.prayer == Prayer.DHUHR && it.date == dec31 }
        assertEquals(at(dec31, 11, 41), a.at)
    }
    @Test fun followsTheTimeAcrossTheYearBoundaryNotAStoredOffset() {
        val p = pre(at(dec31, 20, 0))
        assertEquals(listOf(at(jan1, 4, 58), at(jan1, 11, 42), at(jan1, 14, 30), at(jan1, 16, 51), at(jan1, 18, 13)), p.map { it.at })
    }
    @Test fun nothingForAPrayerAlreadyPassedOrInsideTheLead() {
        val p = pre(at(dec31, 11, 50)) // dhuhr 11:56, reminder was 11:41
        assertTrue(p.none { it.date == dec31 && it.prayer == Prayer.FAJR })
        assertTrue(p.none { it.date == dec31 && it.prayer == Prayer.DHUHR })
        assertTrue(p.any { it.date == dec31 && it.prayer == Prayer.ASR })
    }
    @Test fun exactlyAtTheReminderInstantItIsNotPlannedAgain() {
        assertTrue(pre(at(dec31, 11, 41)).none { it.date == dec31 && it.prayer == Prayer.DHUHR })
        assertTrue(pre(at(dec31, 11, 40, 59)).any { it.date == dec31 && it.prayer == Prayer.DHUHR })
    }
    @Test fun replanningAcrossMidnightNeverDuplicatesACode() {
        val a = pre(at(dec31, 23, 59, 59)); val b = pre(at(jan1, 0, 0, 1))
        assertEquals(a.map { it.requestCode }, b.map { it.requestCode })
        assertEquals(a.size, a.map { it.requestCode }.toSet().size)
    }
    @Test fun fridayDhuhrIsFlaggedSoTheJumuahLineCanBeChosen() {
        val fri = LocalDate.parse("2026-12-04")
        val p = AdhanPlanner.plan(at(fri, 0, 0), zone, mapOf(fri to t31), lead).first { it.prayer == Prayer.DHUHR }
        assertTrue(p.jumuah)
        assertTrue(pre(at(dec31, 0, 0)).none { it.date == dec31 && it.jumuah }) // Dec 31 2026 is a Thursday
        assertTrue(pre(at(dec31, 0, 0)).any { it.date == jan1 && it.prayer == Prayer.DHUHR && it.jumuah }) // Jan 1 2027 is a Friday
    }
}
