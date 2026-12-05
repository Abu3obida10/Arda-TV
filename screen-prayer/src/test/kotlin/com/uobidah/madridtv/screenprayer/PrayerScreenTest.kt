package com.uobidah.madridtv.screenprayer

import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.dataprayerweather.Prayer
import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class PrayerScreenTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val date = LocalDate.parse("2026-12-04") // Friday
    private val today = PrayerTimes("05:04", "06:35", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", null, null)
    private val tomorrow = today.copy(fajr = "05:05")
    private val yesterday = today.copy(isha = "18:20")
    private fun at(h: Int, m: Int) = date.atTime(h, m).atZone(zone).toInstant()
    private fun input(now: Instant, s: PrayerSettings = PrayerSettings(), t: PrayerTimes? = today, tm: PrayerTimes? = tomorrow, y: PrayerTimes? = yesterday) =
        PrayerScreenInput(now, zone, date, t, y, tm, s)

    @Test fun nextSkipsSunriseAndMarksFriday() {
        val s = PrayerScreenModel.build(input(at(5, 30)))
        assertEquals(Prayer.DHUHR, s.next!!.prayer)
        assertEquals(6L * 3600 + 17 * 60, s.next!!.remainingSeconds)
        assertEquals(listOf(Slot.DHUHR), s.rows.filter { it.isNext }.map { it.slot })
        assertTrue(s.rows.single { it.slot == Slot.DHUHR }.isJumuah)
        assertFalse(s.rows.single { it.slot == Slot.SUNRISE }.showSwitch)
        assertTrue(s.rows.single { it.slot == Slot.FAJR }.isPast)
    }

    @Test fun progressBetweenPrayers() {
        val n = PrayerScreenModel.build(input(Instant.parse("2026-12-04T10:00:00Z"))).next!! // 12:00 Cairo
        assertEquals(Prayer.ASR, n.prayer)
        val expected = (12 * 60 - (11 * 60 + 47)).toFloat() / ((14 * 60 + 41) - (11 * 60 + 47))
        assertEquals(expected, n.progress!!, 0.001f)
    }

    @Test fun afterIshaNextIsTomorrowFajr() {
        val s = PrayerScreenModel.build(input(at(20, 0)))
        assertTrue(s.next!!.isTomorrow); assertEquals(Prayer.FAJR, s.next!!.prayer)
        assertTrue(s.rows.none { it.isNext }); assertNotNull(s.next!!.progress)
    }

    @Test fun beforeFajrUsesYesterdayIsha() {
        val n = PrayerScreenModel.build(input(at(1, 0))).next!!
        assertEquals(Prayer.FAJR, n.prayer); assertNotNull(n.progress)
        assertNull(PrayerScreenModel.build(input(at(1, 0), y = null)).next!!.progress)
    }

    @Test fun absentStaysAbsent() {
        val none = PrayerScreenModel.build(input(at(5, 0), t = null, tm = null))
        assertNull(none.next); assertTrue(none.rows.all { it.clock == null })
        val noTomorrow = PrayerScreenModel.build(input(at(20, 0), tm = null))
        assertNull(noTomorrow.next)
        val badAsr = PrayerScreenModel.build(input(at(11, 0), t = today.copy(dhuhr = "zz")))
        assertEquals(Prayer.ASR, badAsr.next!!.prayer); assertNull(badAsr.rows.single { it.slot == Slot.DHUHR }.clock)
    }

    @Test fun theStoredSwitchesReachTheRows() {
        val s = PrayerSettings()
        assertTrue(s.adhanOn(Prayer.ASR))
        val off = s.withAdhan(Prayer.ASR, false)
        assertFalse(off.adhanOn(Prayer.ASR))
        assertFalse(PrayerScreenModel.build(input(at(5, 0), off)).rows.single { it.slot == Slot.ASR }.adhanOn)
        assertTrue(PrayerScreenModel.build(input(at(5, 0), off)).rows.single { it.slot == Slot.FAJR }.adhanOn)
        assertTrue(off.withAdhan(Prayer.ASR, true).adhanOn(Prayer.ASR))
    }

    @Test fun countdownFormat() {
        assertEquals("02:05:09", PrayerScreenModel.countdown(2 * 3600 + 5 * 60 + 9)); assertEquals("00:00:00", PrayerScreenModel.countdown(-5))
    }
}
