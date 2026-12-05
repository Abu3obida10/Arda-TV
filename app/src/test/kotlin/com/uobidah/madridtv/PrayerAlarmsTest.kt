package com.uobidah.madridtv

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.dataprayerweather.AdhanPlanner
import com.uobidah.madridtv.dataprayerweather.AlarmKind
import com.uobidah.madridtv.dataprayerweather.Prayer
import com.uobidah.madridtv.dataprayerweather.PrayerSetting
import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import com.uobidah.madridtv.dataprayerweather.PrayerSoundSlot
import com.uobidah.madridtv.dataprayerweather.PrefsPrayerSettingsStore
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

    /** The intent the device would deliver for this prayer and kind, taken from the alarm the planner actually set. */
    private fun deliveredIntent(p: Prayer, k: AlarmKind): Intent {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = shadowOf(am).scheduledAlarms.map { it.operation }.first { candidate ->
            val i = shadowOf(candidate).savedIntent
            i.getIntExtra(PrayerAlarmReceiver.EXTRA_PRAYER, -1) == p.ordinal &&
                i.getIntExtra(PrayerAlarmReceiver.EXTRA_KIND, -1) == k.ordinal
        }
        return shadowOf(pi).savedIntent
    }

    /** What the player was asked to play when the device delivered this alarm. */
    private fun playsWhenDelivered(p: Prayer, k: AlarmKind): List<String?> {
        val intent = deliveredIntent(p, k)
        val played = ArrayList<String?>()
        val before = AdhanAudio.play
        AdhanAudio.play = { _, voice -> played += voice }
        try {
            PrayerAlarmReceiver().onReceive(ctx, intent)
        } finally {
            AdhanAudio.play = before
        }
        return played
    }

    private fun planned(days: Map<LocalDate, PrayerTimes>): List<Long> =
        AdhanPlanner.plan(Instant.now(), zone, days, PrayerAlarms(ctx).plannedSettings()).map { it.at.toEpochMilli() }.sorted()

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

    /**
     * The sound that reaches the player is the one the plan chose for that prayer, delivered through the alarm the
     * device actually holds. Not "the field is set": the id handed to the player is compared with the file he chose, so
     * a plan that carries a sound and a ring that ignores it fails here.
     */
    @Test
    fun theAdhanPlaysTheFileThePlanChoseForThatPrayer() {
        PrefsPrayerSettingsStore(ctx).write(
            PrayerSettings(soundOverrides = mapOf(Prayer.MAGHRIB to mapOf(PrayerSoundSlot.ADHAN to "murattal"))),
        )
        PrayerAlarms(ctx).plan(mapOf(today to timesLater(2)), zone)
        assertEquals("the adhan played something other than the file he chose for المغرب", listOf<String?>("murattal"), playsWhenDelivered(Prayer.MAGHRIB, AlarmKind.ADHAN))
        assertEquals("the default was not kept for a prayer he did not touch", listOf<String?>(PrayerSettings.DEFAULT.adhanVoice), playsWhenDelivered(Prayer.FAJR, AlarmKind.ADHAN))
    }

    /** The iqama is a file of its own now, not the TV's notification tone, and its channel carries no second sound. */
    @Test
    fun theIqamaPlaysItsOwnFileAndTheChannelIsSilent() {
        PrefsPrayerSettingsStore(ctx).write(PrayerSettings(iqamaSound = "gong"))
        PrayerAlarms(ctx).plan(mapOf(today to timesLater(2)), zone)
        assertEquals("the iqama did not play the file he chose", listOf<String?>("gong"), playsWhenDelivered(Prayer.MAGHRIB, AlarmKind.IQAMA))
        val nm = ctx.getSystemService(NotificationManager::class.java)
        assertNull("the iqama channel must not add the system tone under the file", nm.getNotificationChannel("prayer_alarms_silent")?.sound)
    }

    /**
     * The morning after the update, the alarms already in AlarmManager were set by the build he has now: they carry a
     * prayer and a kind and no sound. That path must play the prayer's own file, not silence.
     */
    @Test
    fun anAlarmSetByAnOlderBuildWithNoSoundExtraPlaysThePrayersOwnFile() {
        PrefsPrayerSettingsStore(ctx).write(
            PrayerSettings(soundOverrides = mapOf(Prayer.FAJR to mapOf(PrayerSoundSlot.ADHAN to "murattal"))),
        )
        val old = Intent()
            .putExtra(PrayerAlarmReceiver.EXTRA_PRAYER, Prayer.FAJR.ordinal)
            .putExtra(PrayerAlarmReceiver.EXTRA_KIND, AlarmKind.ADHAN.ordinal)
        val played = ArrayList<String?>()
        val before = AdhanAudio.play
        AdhanAudio.play = { _, voice -> played += voice }
        try {
            PrayerAlarmReceiver().onReceive(ctx, old)
        } finally {
            AdhanAudio.play = before
        }
        assertEquals("an alarm with no sound extra rang something other than the prayer's own file", listOf<String?>("murattal"), played)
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
