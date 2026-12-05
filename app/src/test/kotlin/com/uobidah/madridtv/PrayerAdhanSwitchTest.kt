package com.uobidah.madridtv

import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.dataprayerweather.AdhanPlanner
import com.uobidah.madridtv.dataprayerweather.AdhanSettings
import com.uobidah.madridtv.dataprayerweather.AlarmKind
import com.uobidah.madridtv.dataprayerweather.Prayer
import com.uobidah.madridtv.screensettings.PrefsStore
import com.uobidah.madridtv.screensettings.SettingKey
import com.uobidah.madridtv.screensettings.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * The settings screen used to draw three prayer switches and the alarm side read none of them, so turning the adhan off
 * changed nothing and it rang anyway. One switch is now wired through to the store the alarm side reads; the other two
 * were minutes in disguise and are gone from the screen until the redesign gives them a picker.
 *
 * Written as the absence it must prove, not as an exception it must not throw: with the switch on, the plan carries one
 * adhan alarm for each of the five prayers - so the off case below cannot pass by planning nothing at all - and with it
 * off, the plan carries no adhan for any of them, and the store still says so after a reload.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class PrayerAdhanSwitchTest {
    private val ctx = RuntimeEnvironment.getApplication()
    private val cairo = ZoneId.of("Africa/Cairo")
    private val day = LocalDate.of(2026, 12, 5)

    private fun days(): Map<LocalDate, PrayerTimes> = mapOf(
        day to PrayerTimes("05:04", "06:33", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", null, null)
    )

    private fun adhans(settings: AdhanSettings): Int =
        AdhanPlanner.plan(Instant.parse("2026-12-04T23:00:00Z"), cairo, days(), settings).count { it.kind == AlarmKind.ADHAN }

    @Test
    fun theAdhanSwitchReachesThePlanAndSurvivesAReload() {
        val settings = Settings(PrefsStore(ctx))
        PrayerAlarms(ctx).followSettings(settings)

        assertEquals("the default is on, so five prayers must plan five adhan alarms", 5, adhans(PrayerAlarmStore(ctx).settings()))

        settings[SettingKey.PRAYER_ADHAN] = false
        assertEquals("the switch did not reach the plan", 0, adhans(PrayerAlarmStore(ctx).settings()))

        val reloaded = PrayerAlarmStore(ctx).settings()
        for (p in Prayer.values()) assertFalse("$p still rings after the switch was turned off and the store reloaded", reloaded.of(p).adhanEnabled)
    }

    @Test
    fun theTwoMinuteSwitchesAreGoneRatherThanHidden() {
        val ids = SettingKey.values().map { it.id }
        assertFalse("a minutes switch is back on the screen without a minutes control behind it", "prayer.pre_adhan" in ids)
        assertFalse("a minutes switch is back on the screen without a minutes control behind it", "prayer.iqama" in ids)
    }
}
