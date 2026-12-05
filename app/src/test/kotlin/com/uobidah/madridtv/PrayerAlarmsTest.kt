package com.uobidah.madridtv

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.dataprayerweather.AdhanPlanner
import com.uobidah.madridtv.dataprayerweather.AlarmKind
import com.uobidah.madridtv.dataprayerweather.Prayer
import com.uobidah.madridtv.dataprayerweather.PrayerSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The prayer alarms, on the four things that fail silently. An alarm that never fires looks exactly like one that fired
 * correctly until the moment it should have rung, so these assert the wiring rather than trusting it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrayerAlarmsTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private val zone: ZoneId = ZoneId.of("Africa/Cairo")
    private val today: LocalDate = LocalDate.now(zone)

    /** Times a few hours from now, so the planner keeps them: an alarm in the past is never planned. */
    private fun timesLater(hours: Long): PrayerTimes {
        val t = java.time.LocalTime.now(zone).plusHours(hours).withSecond(0).withNano(0)
        fun at(plus: Long): String {
            val v = t.plusMinutes(plus)
            return (if (v.hour < 10) "0" else "") + v.hour + ":" + (if (v.minute < 10) "0" else "") + v.minute
        }
        return PrayerTimes(at(0), at(1), at(2), at(3), at(4), at(5), zone.id, null, null)
    }

    private fun alarms(): List<Long> {
        val am = ctx.getSystemService(AlarmManager::class.java)
        return shadowOf(am).scheduledAlarms.map { it.triggerAtTime }.sorted()
    }

    private fun planned(days: Map<LocalDate, PrayerTimes>): List<Long> =
        AdhanPlanner.plan(Instant.now(), zone, days, PrayerAlarmStore(ctx).settings()).map { it.at.toEpochMilli() }.sorted()

    @Test
    fun theStoreRoundTripsTheTimesAndTheSwitches() {
        val store = PrayerAlarmStore(ctx)
        val times = timesLater(2)
        store.saveTimes(mapOf(today to times), zone.id)
        val back = store.times()[today]
        assertEquals("the five published clocks come back unchanged", times.fajr, back?.fajr)
        assertEquals(times.isha, back?.isha)
        store.saveSetting(Prayer.FAJR, PrayerSetting(adhanEnabled = false, preReminderMinutes = 15, iqamaDelayMinutes = 10))
        val s = store.settings().of(Prayer.FAJR)
        assertEquals(false, s.adhanEnabled)
        assertEquals(15, s.preReminderMinutes)
        assertEquals(10, s.iqamaDelayMinutes)
    }

    @Test
    fun aSecondPlanReplacesTheFirstAndNeverAddsToIt() {
        val alarms = PrayerAlarms(ctx)
        val first = mapOf(today to timesLater(2))
        alarms.plan(first, zone)
        val afterFirst = alarms()
        assertTrue("the first plan must set something", afterFirst.isNotEmpty())
        val second = mapOf(today to timesLater(5), today.plusDays(1) to timesLater(30))
        alarms.plan(second, zone)
        // A stale alarm that survives a re-plan is the worst version of this bug: it rings for a time that has moved.
        assertEquals("the device holds exactly the second plan", planned(second), alarms())
        assertTrue("the second plan is not a superset of the first", alarms() != (afterFirst + planned(second)).sorted())
    }

    @Test
    fun theAdhanRingsOnASilentChannelAndPlaysTheRecordingOnce() {
        var played = 0
        val before = AdhanAudio.play
        AdhanAudio.play = { _, _ -> played++ }
        try {
            PrayerAlarms(ctx).ring(Prayer.MAGHRIB, AlarmKind.ADHAN, false)
        } finally {
            AdhanAudio.play = before
        }
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val posted = shadowOf(nm).allNotifications
        assertTrue("the notification is posted whatever the sound does", posted.isNotEmpty())
        // The channel owns the sound on Android 8 and up: the recording is the sound, never the TV's own tone under it.
        val channel = nm.getNotificationChannel("prayer_alarms_silent")
        assertTrue("the adhan channel exists", channel != null)
        assertNull("the adhan channel must be silent", channel?.sound)
        assertEquals("the recording is played exactly once", 1, played)
    }

    @Test
    fun aBootReplansFromTheStoredTimesWithoutReadingAnything() {
        val store = PrayerAlarmStore(ctx)
        store.saveTimes(mapOf(today to timesLater(3)), zone.id)
        // A fresh device has no alarms at all; the boot receiver must set them from what the app already stored.
        assertEquals(emptyList<Long>(), alarms())
        PrayerBootReceiver().onReceive(ctx, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertTrue("a boot sets the alarms again", alarms().isNotEmpty())
        assertEquals("from the stored times, nothing else", planned(mapOf(today to store.times().getValue(today))), alarms())
    }
}
