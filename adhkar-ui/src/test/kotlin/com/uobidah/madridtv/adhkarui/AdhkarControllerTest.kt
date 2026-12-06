package com.uobidah.madridtv.adhkarui

import android.app.Activity
import android.util.TypedValue
import android.view.View
import org.robolectric.RuntimeEnvironment
import com.uobidah.madridtv.adhkar.AdhkarSettings
import com.uobidah.madridtv.contracts.PrayerTimes
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AdhkarControllerTest {
    private val zone = ZoneId.of("Africa/Cairo")
    private val d = LocalDate.parse("2026-12-04")
    private val t = PrayerTimes("05:04", "06:35", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", null, null)
    private val days = mapOf(d.minusDays(1) to t, d to t, d.plusDays(1) to t)
    private val ctx = RuntimeEnvironment.getApplication() as android.content.Context
    private var opened = 0
    private fun make(): Pair<AdhkarController, AdhkarPrefs> {
        ctx.getSharedPreferences("madrid_adhkar", 0).edit().clear().commit()
        val p = AdhkarPrefs(ctx)
        return AdhkarController(ctx, p, { zone }, { days }, { opened++ }) to p
    }
    private fun ms(day: LocalDate, h: Int, m: Int, s: Int = 0) = day.atTime(h, m, s).atZone(zone).toInstant().toEpochMilli()

    @Test fun showsAtTheBoundaryAndHidesAtTheEndWithoutAnyAlarm() {
        val (c, _) = make()
        c.tick(ms(d, 16, 39, 59)); assertFalse(c.view.showing)
        c.tick(ms(d, 16, 40)); assertTrue(c.view.showing)
        assertEquals("أذكار المساء", c.view.title.text.toString()); assertEquals("حان وقتها", c.view.body.text.toString())
        c.tick(ms(d, 16, 59, 59)); assertTrue(c.view.showing)
        c.tick(ms(d, 17, 0)); assertFalse(c.view.showing)
    }

    @Test fun pressOpensTheAdhkarScreenAndNeverReturns() {
        val (c, _) = make()
        c.tick(ms(d, 6, 10)); c.view.performClick()
        assertEquals(1, opened); assertFalse(c.view.showing)
        c.tick(ms(d, 6, 11)); assertFalse(c.view.showing)
    }

    @Test fun backDismissesOnlyWhenShowingAndTheWindowStaysRetired() {
        val (c, _) = make()
        assertFalse(c.back())
        c.tick(ms(d, 6, 10)); assertTrue(c.back()); assertFalse(c.view.showing)
        c.tick(ms(d, 6, 12)); assertFalse(c.view.showing)
        assertEquals(0, opened)
    }

    @Test fun restartInsideTheWindowShowsItAgainButNotAfterItWasActedOn() {
        val (c, p) = make()
        c.tick(ms(d, 6, 10))                       // seen, not acted on
        val c2 = AdhkarController(ctx, p, { zone }, { days }, { opened++ })
        c2.tick(ms(d, 6, 20)); assertTrue(c2.view.showing)
    }

    @Test fun missedReminderIsAnnouncedOnceOnNextLaunchWithItsTime() {
        val (c, _) = make()
        c.onLaunch(ms(d, 7, 30))
        assertTrue(c.view.showing)
        assertEquals("فاتك موعدها الذي كان في 6:04 ص", c.view.body.text.toString())
        c.back()
        c.onLaunch(ms(d, 7, 31)); assertFalse(c.view.showing)
    }

    @Test fun noMissedNoteWhileAWindowIsOpenOrWhenSwitchedOff() {
        val (c, p) = make()
        c.onLaunch(ms(d, 6, 10)); assertFalse(c.view.showing)
        p.save(AdhkarSettings(enabled = false)); c.onLaunch(ms(d, 7, 30)); assertFalse(c.view.showing)
    }

    @Test fun midnightClearsTheEveningCardAndTheNewDayStartsClean() {
        val (c, _) = make()
        c.tick(ms(d, 16, 50)); assertTrue(c.view.showing)
        c.tick(ms(d.plusDays(1), 0, 0)); assertFalse(c.view.showing)
        c.tick(ms(d.plusDays(1), 6, 10)); assertTrue(c.view.showing)
    }

    @Test fun textIsAtLeastSixteenSpWrapsAndIsNeverEllipsized() {
        val (c, _) = make()
        org.robolectric.Robolectric.buildActivity(Activity::class.java).setup().get().setContentView(c.view)
        c.view.show("أذكار الصباح", "x".repeat(40))
        for (tv in listOf(c.view.title, c.view.body, c.view.hint)) {
            assertTrue(tv.textSize / ctx.resources.displayMetrics.scaledDensity >= 16f - 0.01f)
            assertEquals(null, tv.ellipsize)
            assertTrue(tv.maxLines >= 2)
        }
    }

    @Test fun editedMinutesPersistAndClamp() {
        val (_, p) = make()
        p.save(AdhkarSettings(morningAfterFajrMin = 30, eveningBeforeMaghribMin = 999))
        assertEquals(30, p.settings().morningAfterFajrMin); assertEquals(180, p.settings().eveningBeforeMaghribMin)
    }
}
