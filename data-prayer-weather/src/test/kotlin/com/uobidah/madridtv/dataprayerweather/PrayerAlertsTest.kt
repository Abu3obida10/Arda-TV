package com.uobidah.madridtv.dataprayerweather

import com.uobidah.madridtv.contracts.PrayerTimes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A stored setting is only worth anything if an alarm is registered for it. These tests go through the same binder the
 * settings screen and the host use, and read what reached the alarm clock.
 */
class PrayerAlertsTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val date = LocalDate.parse("2026-12-04")
    private val today = PrayerTimes("05:04", "06:35", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", null, null)
    private val tomorrow = today.copy(fajr = "05:05")
    private var now: Instant = date.atTime(5, 30).atZone(zone).toInstant()
    private var days: Map<LocalDate, PrayerTimes> = mapOf(date to today, date.plusDays(1) to tomorrow)

    private class RecordingSink : PrayerAlarmSink {
        val set = LinkedHashMap<Int, PlannedAlarm>()
        val cancelled = LinkedHashSet<Int>()
        override fun set(alarm: PlannedAlarm) { set[alarm.requestCode] = alarm }
        override fun cancel(requestCode: Int) { cancelled += requestCode; set.remove(requestCode) }
    }

    private fun binder(store: PrayerSettingsStore = MemoryPrayerSettingsStore(), sink: RecordingSink = RecordingSink()) =
        PrayerAlertBinder(store, sink, { now }, zone, { days })

    private fun dhuhrAt(h: Int, m: Int) = date.atTime(h, m).atZone(zone).toInstant()

    @Test fun aStoredSettingBecomesARegisteredAlarmWithNoScreenInvolved() {
        val sink = RecordingSink()
        val b = binder(MemoryPrayerSettingsStore(PrayerSettings(leadMinutes = 15, iqamaMinutes = 10)), sink)
        b.refresh()
        assertEquals(dhuhrAt(11, 47), b.alarmAt(Prayer.DHUHR, AlarmKind.ADHAN)!!.at)
        assertEquals(dhuhrAt(11, 32), b.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER)!!.at)
        assertEquals(dhuhrAt(11, 57), b.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA)!!.at)
        assertTrue(sink.set.isNotEmpty())
        assertTrue("nothing should be cancelled on a first refresh", sink.cancelled.isEmpty())
    }

    @Test fun theMinuteHeSetsMovesTheAlarmHeAlreadyHas() {
        val sink = RecordingSink()
        val b = binder(sink = sink)
        b.refresh()
        val code = b.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER)!!.requestCode
        assertEquals("his default ten minutes", dhuhrAt(11, 37), sink.set[code]!!.at)
        b.change(b.settings().copy(leadMinutes = 30))
        assertEquals("the same alarm code must now hold the new time", dhuhrAt(11, 17), sink.set[code]!!.at)
        assertEquals(dhuhrAt(11, 17), b.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER)!!.at)
        assertTrue("re-planning replaces, it never leaves a duplicate behind", sink.cancelled.isEmpty())
        b.change(b.settings().copy(leadMinutes = null))
        assertNull(b.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER))
        assertTrue("turning the reminder off must cancel its alarm", sink.cancelled.contains(code))
        assertFalse(sink.set.containsKey(code))
    }

    @Test fun switchingOnePrayersAdhanOffCancelsThatAlarmAndNoOther() {
        val sink = RecordingSink()
        val b = binder(sink = sink)
        b.refresh()
        val dhuhrAdhan = b.alarmAt(Prayer.DHUHR, AlarmKind.ADHAN)!!.requestCode
        val asrAdhan = b.alarmAt(Prayer.ASR, AlarmKind.ADHAN)!!.requestCode
        b.change(b.settings().withAdhan(Prayer.DHUHR, false))
        assertNull(b.alarmAt(Prayer.DHUHR, AlarmKind.ADHAN))
        assertTrue(sink.cancelled.contains(dhuhrAdhan))
        assertNotNull(b.alarmAt(Prayer.ASR, AlarmKind.ADHAN))
        assertFalse(sink.cancelled.contains(asrAdhan))
        b.change(b.settings().withAdhan(Prayer.DHUHR, true))
        assertEquals(dhuhrAt(11, 47), b.alarmAt(Prayer.DHUHR, AlarmKind.ADHAN)!!.at)
    }

    @Test fun theIqamaArrivesAtTheMinuteHeSetAndLeavesWhenHeTurnsItOff() {
        val sink = RecordingSink()
        val b = binder(sink = sink)
        b.refresh()
        assertEquals("his default five minutes", dhuhrAt(11, 52), b.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA)!!.at)
        b.change(b.settings().copy(iqamaMinutes = 5))
        assertEquals(dhuhrAt(11, 52), b.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA)!!.at)
        b.change(b.settings().copy(iqamaMinutes = 20))
        assertEquals(dhuhrAt(12, 7), b.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA)!!.at)
        b.change(b.settings().copy(iqamaMinutes = null))
        assertNull(b.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA))
    }

    /** The recording is stored, so the alarm the host plays is the one he chose and not a constant in the app. */
    @Test fun theRecordingHeChoseReachesTheStoredSettingsTheHostReads() {
        val store = MemoryPrayerSettingsStore()
        val b = binder(store)
        b.refresh()
        assertEquals(PrayerAudioCatalog.DEFAULT_ID, b.settings().adhanVoice)
        b.change(b.settings().copy(adhanVoice = "murattal"))
        assertEquals("murattal", store.read().adhanVoice)
        assertEquals("murattal", binder(store).settings().adhanVoice)
    }

    /** Every alarm in the plan carries the file of its own slot, and a prayer's own file reaches only that prayer. */
    @Test fun theSoundOfEachAlarmReachesThePlan() {
        val sink = RecordingSink()
        val store = MemoryPrayerSettingsStore(PrayerSettings(alertSound = "bell", iqamaSound = "gong"))
        val b = binder(store, sink)
        b.refresh()
        assertEquals("bell", b.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER)!!.sound)
        assertEquals(PrayerSoundCatalog.DEFAULT_ADHAN, b.alarmAt(Prayer.DHUHR, AlarmKind.ADHAN)!!.sound)
        assertEquals("gong", b.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA)!!.sound)

        // The panel's own API: one prayer gets a file of its own, and only its alarm moves.
        b.change(b.settings().withSound(Prayer.ASR, PrayerSoundSlot.ADHAN, "murattal"))
        assertEquals("murattal", b.alarmAt(Prayer.ASR, AlarmKind.ADHAN)!!.sound)
        assertEquals("murattal", sink.set[b.alarmAt(Prayer.ASR, AlarmKind.ADHAN)!!.requestCode]!!.sound)
        assertEquals(PrayerSoundCatalog.DEFAULT_ADHAN, b.alarmAt(Prayer.MAGHRIB, AlarmKind.ADHAN)!!.sound)
        assertEquals("the default did not move", PrayerSoundCatalog.DEFAULT_ADHAN, b.settings().adhanVoice)
        assertEquals("murattal", binder(store).settings().soundFor(Prayer.ASR, PrayerSoundSlot.ADHAN))
    }

    /** A device that changes timezone re-plans: the same stored settings, the same codes, the new zone's instants. */
    @Test fun aTimezoneChangeMovesTheAlarmsToTheNewZone() {
        val sink = RecordingSink()
        val b = binder(sink = sink)
        b.refresh()
        val code = b.alarmAt(Prayer.DHUHR, AlarmKind.ADHAN)!!.requestCode
        val cairo = b.alarmAt(Prayer.DHUHR, AlarmKind.ADHAN)!!.at
        b.onTimeZoneChanged(ZoneId.of("Asia/Riyadh"))
        val riyadh = b.alarmAt(Prayer.DHUHR, AlarmKind.ADHAN)!!.at
        assertEquals("11:47 in Riyadh is an hour before 11:47 in Cairo", cairo.minusSeconds(3600), riyadh)
        assertEquals("the same alarm code must hold the new instant", riyadh, sink.set[code]!!.at)
        assertTrue("nothing became stale, so nothing is cancelled", sink.cancelled.isEmpty())
        assertEquals("the zone the binder plans in moved", ZoneId.of("Asia/Riyadh"), b.zone)
    }

    @Test fun aRefreshWithTheSameSettingsKeepsTheSameAlarmsAndCancelsNothing() {
        val sink = RecordingSink()
        val b = binder(sink = sink)
        val first = b.refresh()
        val second = b.refresh()
        assertEquals(first, second)
        assertEquals(first.size, sink.set.size)
        assertTrue(sink.cancelled.isEmpty())
    }

    @Test fun aDayThatIsNoLongerReadLeavesNoAlarmBehind() {
        val sink = RecordingSink()
        val b = binder(sink = sink)
        b.refresh()
        assertTrue(sink.set.isNotEmpty())
        days = emptyMap()
        b.refresh()
        assertTrue("no days means no alarms", sink.set.isEmpty())
        assertTrue("every old code must be cancelled", sink.cancelled.isNotEmpty())
    }

    @Test fun aPastPrayerIsNotScheduledAndTheNextOneIs() {
        val sink = RecordingSink()
        now = date.atTime(15, 0).atZone(zone).toInstant()
        val b = binder(sink = sink)
        b.refresh()
        assertTrue("today's passed prayer is not scheduled",
            b.lastPlan.none { it.date == date && it.prayer == Prayer.DHUHR && it.kind == AlarmKind.ADHAN })
        assertEquals(dhuhrAt(17, 0), b.lastPlan.first { it.date == date && it.prayer == Prayer.MAGHRIB && it.kind == AlarmKind.ADHAN }.at)
    }
}
