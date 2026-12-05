package com.uobidah.madridtv.screenprayer

import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.dataprayerweather.AlarmKind
import com.uobidah.madridtv.dataprayerweather.MemoryPrayerSettingsStore
import com.uobidah.madridtv.dataprayerweather.Prayer
import com.uobidah.madridtv.dataprayerweather.PrayerAlarmSink
import com.uobidah.madridtv.dataprayerweather.PrayerAlertBinder
import com.uobidah.madridtv.dataprayerweather.PrayerClock
import com.uobidah.madridtv.dataprayerweather.PlannedAlarm
import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The panel's rows say what the settings do. Each row that owns a time prints the clock its stored value produces, and
 * that clock is the clock the same value schedules, so a row cannot show one time while the alarm fires at another.
 */
class PrayerSettingsPanelTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val date = LocalDate.parse("2026-12-04")
    private val today = PrayerTimes("05:04", "06:35", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", null, null)
    private val tomorrow = today.copy(fajr = "05:05")
    private val days = mapOf(date to today, date.plusDays(1) to tomorrow)
    private fun at(h: Int, m: Int): Instant = date.atTime(h, m).atZone(zone).toInstant()
    private fun input(s: PrayerSettings, now: Instant = at(5, 30), t: PrayerTimes? = today, tm: PrayerTimes? = tomorrow) =
        PrayerScreenInput(now, zone, date, t, null, tm, s)

    private class Recorder : PrayerAlarmSink {
        val set = LinkedHashMap<Int, PlannedAlarm>()
        override fun set(alarm: PlannedAlarm) { set[alarm.requestCode] = alarm }
        override fun cancel(requestCode: Int) { set.remove(requestCode) }
    }

    private fun binder(s: PrayerSettings, sink: Recorder = Recorder()) =
        PrayerAlertBinder(MemoryPrayerSettingsStore(s), sink, { at(5, 30) }, zone) { days }

    /** The rows as the panel builds them: the stored settings plus the plan the binder has registered. */
    private fun state(s: PrayerSettings, now: Instant = at(5, 30), t: PrayerTimes? = today, tm: PrayerTimes? = tomorrow): PrayerSettingsState {
        // The plan comes from the days the screen was given: a day nobody read is not planned either.
        val read = if (t == null && tm == null) emptyMap() else days
        val b = PrayerAlertBinder(MemoryPrayerSettingsStore(s), Recorder(), { now }, zone) { read }
        return PrayerSettingsModel.build(input(s, now, t, tm), b.plan())
    }

    @Test fun theRowsAreTheSettingsHeAskedForInOneOrder() {
        val rows = state(PrayerSettings()).rows
        assertEquals(
            listOf("lead") + Prayer.values().map { PrayerSettingsModel.adhanRowId(it) } + listOf("iqama", "voice"),
            rows.map { it.id },
        )
        assertEquals(8, rows.size)
        assertEquals(SettingKind.MINUTES, rows.first().kind)
        assertEquals(SettingKind.MINUTES, rows.first { it.id == PrayerSettingsModel.IQAMA }.kind)
        assertEquals(SettingKind.CHOICE, rows.last().kind)
        assertTrue(rows.drop(1).drop(5).dropLast(2).all { it.kind == SettingKind.SWITCH })
        assertTrue(rows.drop(1).drop(5).dropLast(2).all { it.on })
    }

    /** The recording row prints the file's own licence and length, so a bundled adhan is never unlabelled. */
    @Test fun theVoiceRowNamesTheRecordingAndItsLicence() {
        val row = state(PrayerSettings()).rows.first { it.id == PrayerSettingsModel.VOICE }
        assertEquals(PrayerSettingsModel.VOICE_LABEL, row.labelAr)
        assertEquals("أذان هادئ", row.valueAr)
        assertEquals("أذان هادئ · CC0 1.0", row.detailAr)
        val second = state(PrayerSettings(adhanVoice = "murattal")).rows.first { it.id == PrayerSettingsModel.VOICE }
        assertEquals("أذان مرتل", second.valueAr)
        assertEquals("أذان مرتل · CC BY-SA 4.0", second.detailAr)
    }

    @Test fun theLeadRowPrintsTheAlarmItProduces() {
        val s = PrayerSettings(leadMinutes = 20)
        val row = state(s).rows.first()
        assertEquals("20 دقيقة · التنبيه 11:27 ص", row.detailAr)
        assertEquals("20 دقيقة", row.valueAr)
        val b = binder(s).also { it.refresh() }
        assertEquals("11:27 ص", PrayerClock.clock(b.alarmAt(Prayer.DHUHR, AlarmKind.PRE_REMINDER)!!.at, zone))
    }

    @Test fun theIqamaRowPrintsTheAlarmItProduces() {
        val s = PrayerSettings(iqamaMinutes = 10)
        val row = state(s).rows.first { it.id == PrayerSettingsModel.IQAMA }
        assertEquals("10 دقيقة · الإقامة 11:57 ص", row.detailAr)
        val b = binder(s).also { it.refresh() }
        assertEquals("11:57 ص", PrayerClock.clock(b.alarmAt(Prayer.DHUHR, AlarmKind.IQAMA)!!.at, zone))
    }

    @Test fun everyAdhanRowPrintsItsPublishedClockAndItsOwnSwitch() {
        val s = PrayerSettings(adhanOff = setOf(Prayer.ASR))
        val rows = state(s).rows
        fun row(p: Prayer) = rows.first { it.id == PrayerSettingsModel.adhanRowId(p) }
        assertEquals("5:04 ص", row(Prayer.FAJR).detailAr)
        assertEquals("2:41 م", row(Prayer.ASR).detailAr)
        assertEquals(PrayerSettingsModel.ON, row(Prayer.FAJR).valueAr)
        assertEquals(PrayerSettingsModel.OFF, row(Prayer.ASR).valueAr)
        assertFalse(row(Prayer.ASR).on)
        assertEquals("أذان العصر", row(Prayer.ASR).labelAr)
    }

    @Test fun theOffWordReplacesTheNumberAndNoTimeIsClaimed() {
        val rows = state(PrayerSettings(leadMinutes = null, iqamaMinutes = null)).rows
        assertEquals(PrayerSettingsModel.OFF_MINUTES, rows.first().valueAr)
        assertEquals(PrayerSettingsModel.OFF_MINUTES, rows.first().detailAr)
        assertEquals(PrayerSettingsModel.OFF_MINUTES, rows.first { it.id == PrayerSettingsModel.IQAMA }.detailAr)
        assertFalse(rows.first().on)
    }

    @Test fun aDayThatWasNotReadIsAbsentAndNeverAZero() {
        val st = state(PrayerSettings(), t = null, tm = null)
        assertTrue(st.rows.drop(1).drop(5).dropLast(2).all { it.detailAr == PrayerSettingsModel.ABSENT })
        assertNull(st.nextAr)
        assertEquals("10 دقيقة", st.rows.first().detailAr)
        assertEquals("5 دقيقة", st.rows.first { it.id == PrayerSettingsModel.IQAMA }.detailAr)
    }

    @Test fun theHeaderNamesTheSamePrayerTheAlarmIsFor() {
        val st = state(PrayerSettings())
        assertEquals("الظهر 11:47 ص", st.nextAr)
        val b = binder(PrayerSettings()).also { it.refresh() }
        val next = b.lastPlan.filter { it.kind == AlarmKind.ADHAN }.minByOrNull { it.at }!!
        assertEquals(Prayer.DHUHR, next.prayer)
        assertEquals("11:47 ص", PrayerClock.clock(next.at, zone))
    }
}
