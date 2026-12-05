package com.uobidah.madridtv

import android.app.AlarmManager
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.dataprayerweather.PrayerAlertBinder
import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import com.uobidah.madridtv.dataprayerweather.PrefsPrayerSettingsStore
import com.uobidah.madridtv.screenprayer.PrayerSettingsModel
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * His own ask: the prayer alerts page opens from the settings list, and the minutes he sets there are the minutes
 * AlarmManager holds. Both halves are asserted here, because a panel nobody can open and a stored number nothing
 * schedules look identical to a working feature until the moment it should have rung.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrayerSettingsReachableTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private val zone: ZoneId = ZoneId.of("Africa/Cairo")
    private val today: LocalDate = LocalDate.now(zone)

    /** A day a few hours ahead, so the planner keeps it: an alarm in the past is never planned. */
    private fun dayLater(): PrayerTimes {
        val t = LocalTime.now(zone).plusHours(3).withSecond(0).withNano(0)
        fun at(plus: Long): String {
            val v = t.plusMinutes(plus)
            return (if (v.hour < 10) "0" else "") + v.hour + ":" + (if (v.minute < 10) "0" else "") + v.minute
        }
        return PrayerTimes(at(0), at(1), at(2), at(3), at(4), at(5), zone.id, null, null)
    }

    private fun texts(v: View): List<String> {
        val out = ArrayList<String>()
        fun walk(x: View) {
            if (x is TextView) out += x.text?.toString().orEmpty()
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
        }
        walk(v)
        return out
    }

    private fun alarmTimes(): List<Long> {
        val am = ctx.getSystemService(AlarmManager::class.java)
        return shadowOf(am).scheduledAlarms.map { it.triggerAtTime }.sorted()
    }

    @Test fun thePageTheSettingsListOpensCarriesHisThreeRows() {
        val panel = PrayerSettingsEntry.create(ctx)
        val shown = texts(panel)
        assertTrue("the page did not draw the pre-adhan alert row", shown.any { it == PrayerSettingsModel.LEAD_LABEL })
        assertTrue("the page did not draw the iqama row", shown.any { it == PrayerSettingsModel.IQAMA_LABEL })
        assertTrue(
            "the page drew no adhan switch for any prayer",
            shown.any { it.startsWith("\u0623\u0630\u0627\u0646 ") },
        )
    }

    @Test fun theLeadHeSetsIsTheMinuteTheAlarmHolds() {
        val store = PrefsPrayerSettingsStore(ctx)
        val day = dayLater()
        val days = mapOf(today to day)
        val binder = PrayerAlertBinder(store, PrayerAlarms(ctx), { Instant.now() }, zone, { days })

        binder.change(PrayerSettings(leadMinutes = 20))

        val fajr = java.time.ZonedDateTime.of(today, LocalTime.parse(day.fajr), zone).toInstant().toEpochMilli()
        val wanted = fajr - 20 * 60_000L
        assertTrue("the 20-minute lead he set is not on the alarm clock: " + alarmTimes(), alarmTimes().contains(wanted))
        assertTrue("the alarm the binder set was not written to the store, so a boot would forget it", PrayerAlarmStore(ctx).scheduled().isNotEmpty())
    }

    @Test fun aDayThatWasNotReadLeavesNoAlarmBehind() {
        val store = PrefsPrayerSettingsStore(ctx)
        val alarms = PrayerAlarms(ctx)
        var days: Map<LocalDate, PrayerTimes> = mapOf(today to dayLater())
        val binder = PrayerAlertBinder(store, alarms, { Instant.now() }, zone, { days })

        binder.change(PrayerSettings(leadMinutes = 20))
        val planned = alarmTimes().size
        assertTrue("nothing was planned, so this test cannot show a cancel", planned > 0)

        days = emptyMap()
        binder.refresh()
        assertEquals("a day that was not read still left alarms on the clock", 0, alarmTimes().size)
        assertTrue("the cancelled codes stayed in the store, so a boot would set them again", PrayerAlarmStore(ctx).scheduled().isEmpty())
    }
}
