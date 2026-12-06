package com.uobidah.madridtv.adhkar

import com.uobidah.madridtv.contracts.PrayerTimes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AdhkarReminderTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val d = LocalDate.parse("2026-12-04")
    private val times = PrayerTimes("05:04", "06:35", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", null, null)
    private val days = mapOf(d.minusDays(1) to times, d to times, d.plusDays(1) to times)
    private val s = AdhkarSettings()
    private class Log : AdhkarShownLog {
        val set = HashSet<String>()
        val seenSet = HashSet<String>()
        override fun done(key: String) = key in set
        override fun mark(key: String) { set += key }
        override fun seen(key: String) = key in seenSet
        override fun markSeen(key: String) { seenSet += key }
    }
    private fun at(day: LocalDate, h: Int, m: Int, sec: Int = 0): Instant = day.atTime(h, m, sec).atZone(zone).toInstant()
    private fun due(i: Instant, st: AdhkarSettings = s, log: AdhkarShownLog = Log(), map: Map<LocalDate, PrayerTimes> = days) =
        AdhkarReminder.due(i, zone, map, st, log)

    @Test fun defaultsAreOneHourAfterFajrAndTwentyBeforeMaghribNotAfterAsr() {
        assertEquals(60, s.morningAfterFajrMin); assertEquals(20, s.eveningBeforeMaghribMin)
        val w = AdhkarReminder.windows(d, times, zone, s)
        assertEquals(at(d, 6, 4), w.first { it.kind == AdhkarKind.MORNING }.start)
        assertEquals(at(d, 16, 40), w.first { it.kind == AdhkarKind.EVENING }.start)
        assertEquals(at(d, 17, 0), w.first { it.kind == AdhkarKind.EVENING }.end)
    }

    @Test fun morningBoundary() {
        assertNull(due(at(d, 6, 3, 59)))
        assertEquals(AdhkarKind.MORNING, due(at(d, 6, 4))!!.kind)
        assertEquals(AdhkarKind.MORNING, due(at(d, 6, 48, 59))!!.kind)
        assertNull(due(at(d, 6, 49)))          // 45 minute cap, end exclusive
    }

    @Test fun eveningBoundaryEndsAtMaghrib() {
        assertNull(due(at(d, 16, 39, 59)))
        assertEquals(AdhkarKind.EVENING, due(at(d, 16, 40))!!.kind)
        assertEquals(AdhkarKind.EVENING, due(at(d, 16, 59, 59))!!.kind)
        assertNull(due(at(d, 17, 0)))          // the prayer time has come: reminder gone
    }

    @Test fun nothingBetweenOrAtNight() {
        assertNull(due(at(d, 12, 0))); assertNull(due(at(d, 22, 0))); assertNull(due(at(d, 3, 0)))
    }

    @Test fun editedTimesMoveTheWindows() {
        val st = AdhkarSettings(morningAfterFajrMin = 30, eveningBeforeMaghribMin = 45)
        assertNull(due(at(d, 5, 33), st)); assertNotNull(due(at(d, 5, 34), st))
        assertNull(due(at(d, 16, 14), st)); assertNotNull(due(at(d, 16, 15), st))
    }

    @Test fun windowFollowsThePrayerTimesThroughTheYear() {
        val summer = times.copy(fajr = "03:10", maghrib = "19:50")
        val j = LocalDate.parse("2026-06-21")
        val map = mapOf(j to summer)
        assertNull(due(at(j, 4, 9), map = map)); assertNotNull(due(at(j, 4, 10), map = map))
        assertNotNull(due(at(j, 19, 30), map = map)); assertNull(due(at(j, 19, 50), map = map))
    }

    @Test fun doneWindowNeverReturns() {
        val log = Log()
        val w = due(at(d, 6, 10), log = log)!!
        log.mark(w.key)
        assertNull(due(at(d, 6, 11), log = log))
        assertNotNull(due(at(d, 16, 50), log = log)) // evening is its own key
    }

    @Test fun disabledShowsNothing() { assertNull(due(at(d, 6, 10), AdhkarSettings(enabled = false))) }

    @Test fun acrossMidnightEveningDoesNotLeakIntoNextDayAndMorningKeepsItsOwnDate() {
        // evening of Dec 4 gone at 00:00 Dec 5, morning of Dec 5 keyed to Dec 5
        assertNull(due(at(d.plusDays(1), 0, 0)))
        assertNull(due(at(d, 23, 59, 59)))
        assertEquals("2026-12-05|MORNING", due(at(d.plusDays(1), 6, 10))!!.key)
        // done evening of Dec 4 does not suppress Dec 5's
        val log = Log(); log.mark("2026-12-04|EVENING")
        assertNotNull(due(at(d.plusDays(1), 16, 50), log = log))
    }

    @Test fun aWindowThatCrossesMidnightIsFoundFromBothSides() {
        // Maghrib 23:50 with 30 min lead: window 23:20-23:50 is fine; a late fajr edge: Fajr 23:40 + 60 min lands after midnight
        val odd = times.copy(fajr = "23:40", dhuhr = "23:59")
        val map = mapOf(d to odd, d.plusDays(1) to odd.copy(fajr = "23:41"))
        val w = AdhkarReminder.windows(d, odd, zone, s)
        assertTrue(w.none { it.kind == AdhkarKind.MORNING }) // 00:40 start is past dhuhr 23:59 end: no window, never inverted
        assertNull(due(at(d.plusDays(1), 0, 45), map = map))
    }

    @Test fun midnightCrossingEveningWindowIsSeenAfterMidnight() {
        val late = times.copy(maghrib = "23:50")
        val st = AdhkarSettings(eveningBeforeMaghribMin = 20)
        val map = mapOf(d to late, d.plusDays(1) to late)
        assertNotNull(due(at(d, 23, 40), st, map = map))
        assertNull(due(at(d.plusDays(1), 0, 0), st, map = mapOf(d to late)))
    }

    @Test fun dstSpringForwardUsesWallClock() {
        // Egypt moved clocks at midnight on 2026-04-24 (00:00 -> 01:00); wall times still mean what they print
        val day = LocalDate.parse("2026-04-24")
        val t = times.copy(fajr = "04:00")
        val i = AdhkarReminder.windows(day, t, zone, s).first().start
        assertEquals(day.atTime(5, 0).atZone(zone).toInstant(), i)
    }

    @Test fun badTimeStringYieldsNoReminderNotACrash() {
        val bad = times.copy(fajr = "--:--", maghrib = "")
        assertTrue(AdhkarReminder.windows(d, bad, zone, s).isEmpty())
    }

    @Test fun outOfRangeSettingsAreClamped() {
        val c = AdhkarSettings(morningAfterFajrMin = -5, eveningBeforeMaghribMin = 9999).clamped()
        assertEquals(0, c.morningAfterFajrMin); assertEquals(180, c.eveningBeforeMaghribMin)
    }

    private fun missed(i: Instant, log: AdhkarShownLog = Log()) = AdhkarReminder.missed(i, zone, days, s, log)

    @Test fun missedReminderIsReportedAfterItsWindowEndedWhileElsewhere() {
        assertEquals(emptyList(), missed(at(d, 6, 48, 59)))                 // window still open: due(), not missed
        assertEquals(listOf("2026-12-04|MORNING"), missed(at(d, 6, 49)).map { it.key })
        assertEquals(listOf("2026-12-04|MORNING"), missed(at(d, 12, 48)).map { it.key })
        assertEquals(emptyList(), missed(at(d, 12, 50)))                    // older than six hours: stale, say nothing
    }

    @Test fun seenOrDoneIsNeverReportedMissed() {
        val log = Log(); log.markSeen("2026-12-04|MORNING")
        assertEquals(emptyList(), missed(at(d, 7, 30), log))
        val log2 = Log(); log2.mark("2026-12-04|MORNING")
        assertEquals(emptyList(), missed(at(d, 7, 30), log2))
    }

    @Test fun missedEveningIsReportedUntilSixHoursAfterItsEndAndNotAcrossMidnight() {
        assertEquals(listOf("2026-12-04|EVENING"), missed(at(d, 22, 59)).map { it.key })
        assertEquals(emptyList(), missed(at(d, 23, 0)))
        assertEquals(emptyList(), missed(at(d.plusDays(1), 0, 30)))
    }
}
