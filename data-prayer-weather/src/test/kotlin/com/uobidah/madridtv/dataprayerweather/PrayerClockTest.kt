package com.uobidah.madridtv.dataprayerweather

import com.uobidah.madridtv.contracts.PrayerTimes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The countdown, the card's prayer time and the adhan alarm are one reading of the published time. These tests hold
 * the three together: the instant the bar counts down to is the instant the card prints and the instant the alarm is
 * registered for.
 */
class PrayerClockTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val date = LocalDate.parse("2026-12-04") // Friday
    private val today = PrayerTimes("05:04", "06:35", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", null, null)
    private val tomorrow = today.copy(fajr = "05:05")
    private val yesterday = today.copy(isha = "18:20")
    private val days = mapOf(date to today, date.plusDays(1) to tomorrow)
    private fun at(h: Int, m: Int): Instant = date.atTime(h, m).atZone(zone).toInstant()
    private fun next(now: Instant) = PrayerClock.next(now, zone, date, today, yesterday, tomorrow)

    /** The card's reading of a published time: twelve hours with the Arabic meridiem, as the home screen prints it. */
    private val card = mapOf(
        Prayer.FAJR to "5:04 ص", Prayer.DHUHR to "11:47 ص", Prayer.ASR to "2:41 م",
        Prayer.MAGHRIB to "5:00 م", Prayer.ISHA to "6:21 م",
    )

    private fun plan(now: Instant, settings: PrayerSettings = PrayerSettings()): List<PlannedAlarm> =
        AdhanPlanner.plan(now, zone, days, settings.effective())

    @Test fun theNextPrayerIsTheOneTheCardNames() {
        val n = next(at(5, 30))!!
        assertEquals(Prayer.DHUHR, n.prayer)
        assertEquals(AdhanPlanner.instantOf(date, "11:47", zone), n.at)
        assertEquals(6L * 3600 + 17 * 60, n.remainingSeconds)
        assertEquals("06:17:00", PrayerClock.countdown(n.remainingSeconds))
        assertTrue(!n.isTomorrow)
    }

    /** The bar reaches 00:00:00 exactly when the adhan alarm is registered to fire, and the card prints that same instant. */
    @Test fun theCountdownReachesZeroWhenTheAdhanAlarmFires() {
        listOf(at(5, 30), at(11, 47), at(13, 0), at(16, 59), at(20, 0), at(23, 59)).forEach { now ->
            val n = next(now) ?: return@forEach
            val alarm = plan(now).firstOrNull { it.kind == AlarmKind.ADHAN }
            assertNotNull("no adhan alarm planned at $now", alarm)
            assertEquals("the first adhan alarm is not the prayer the card names at $now", n.prayer, alarm!!.prayer)
            assertEquals("the alarm and the countdown disagree at $now", n.at, alarm.at)
            assertEquals("the countdown does not land on the alarm at $now", alarm.at, now.plusSeconds(n.remainingSeconds))
            assertEquals("00:00:00", PrayerClock.countdown(0))
            assertEquals("the card prints the published time", if (n.isTomorrow) "5:05 ص" else card.getValue(n.prayer), PrayerClock.clock(n.at, zone))
        }
    }

    @Test fun theReminderIsTheSameInstantMinusTheLeadHeSet() {
        val now = at(5, 30)
        val n = next(now)!!
        val alarm = plan(now, PrayerSettings(leadMinutes = 20)).first { it.kind == AlarmKind.PRE_REMINDER }
        assertEquals(Prayer.DHUHR, alarm.prayer)
        assertEquals(n.at.minusSeconds(20 * 60L), alarm.at)
        assertEquals("05:57:00", PrayerClock.countdown(n.remainingSeconds - 20 * 60L))
        assertTrue("the reminder must come before the adhan", alarm.at.isBefore(n.at))
    }

    @Test fun theIqamaIsTheSameInstantPlusTheMinutesHeSet() {
        val now = at(5, 30)
        val n = next(now)!!
        val alarm = plan(now, PrayerSettings(iqamaMinutes = 10)).first { it.kind == AlarmKind.IQAMA }
        assertEquals(Prayer.DHUHR, alarm.prayer)
        assertEquals(n.at.plusSeconds(10 * 60L), alarm.at)
        assertEquals("06:27:00", PrayerClock.countdown(n.remainingSeconds + 10 * 60L))
    }

    @Test fun theClockReadsTwelveHoursWithTheArabicMeridiemInEveryLocale() {
        val saved = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale("ar", "EG"))
            assertEquals("5:04 ص", PrayerClock.clock(5, 4))
            assertEquals("12:05 ص", PrayerClock.clock(0, 5))
            assertEquals("12:00 م", PrayerClock.clock(12, 0))
            assertEquals("2:41 م", PrayerClock.clock(14, 41))
            assertEquals("11:47 ص", PrayerClock.clock(11, 47))
        } finally {
            java.util.Locale.setDefault(saved)
        }
    }

    @Test fun afterIshaTheNextPrayerIsTomorrowsFajr() {
        val n = next(at(20, 0))!!
        assertEquals(Prayer.FAJR, n.prayer)
        assertTrue(n.isTomorrow)
        assertEquals(AdhanPlanner.instantOf(date.plusDays(1), "05:05", zone), n.at)
        assertNotNull(n.progress)
        val alarm = plan(at(20, 0)).first { it.kind == AlarmKind.ADHAN }
        assertEquals(n.at, alarm.at)
        assertEquals(date.plusDays(1), alarm.date)
    }

    @Test fun beforeFajrTheWaitStartsAtYesterdaysIsha() {
        val n = next(at(1, 0))!!
        assertEquals(Prayer.FAJR, n.prayer)
        assertNotNull(n.progress)
        assertNull(PrayerClock.next(at(1, 0), zone, date, today, null, tomorrow)!!.progress)
    }

    @Test fun aDayThatWasNotReadIsAbsentAndNeverEstimated() {
        assertNull(PrayerClock.next(at(5, 0), zone, date, null, null, null))
        assertNull(PrayerClock.next(at(20, 0), zone, date, today, yesterday, null))
        // With the iqama switched off there is no iqama alarm to be found: the absent day never invents one.
        assertEquals(emptyList<PlannedAlarm>(), plan(at(5, 0), PrayerSettings(iqamaMinutes = null)).filter { it.kind == AlarmKind.IQAMA })
        val badDhuhr = PrayerClock.next(at(11, 0), zone, date, today.copy(dhuhr = "zz"), yesterday, tomorrow)!!
        assertEquals(Prayer.ASR, badDhuhr.prayer)
    }

    @Test fun aSwitchedOffAdhanLeavesNoAdhanAlarmButKeepsTheReminder() {
        val now = at(5, 30)
        val s = PrayerSettings(adhanOff = setOf(Prayer.DHUHR))
        val p = plan(now, s)
        assertTrue(p.none { it.prayer == Prayer.DHUHR && it.kind == AlarmKind.ADHAN })
        assertEquals(1, p.count { it.date == date && it.prayer == Prayer.DHUHR && it.kind == AlarmKind.PRE_REMINDER })
    }
}
