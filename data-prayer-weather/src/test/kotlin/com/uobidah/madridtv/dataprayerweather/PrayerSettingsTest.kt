package com.uobidah.madridtv.dataprayerweather

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrayerSettingsTest {
    /** The owner's own numbers: ten minutes before the adhan, five to the iqama, and a bundled recording selected. */
    @Test fun theDefaultsAreTheNumbersHeSet() {
        val d = PrayerSettings.DEFAULT
        assertEquals(10, d.leadMinutes)
        assertEquals(5, d.iqamaMinutes)
        assertEquals(PrayerAudioCatalog.DEFAULT_ID, d.adhanVoice)
        Prayer.values().forEach { assertTrue(it.name, d.adhanOn(it)) }
    }

    /** Each minute row has its own ceiling, and the ceiling is the one he set: sixty before, thirty after. */
    @Test fun theTwoMinuteRowsHaveTheirOwnCeilings() {
        assertEquals(60, PrayerSettings.LEAD_MAX)
        assertEquals(30, PrayerSettings.IQAMA_MAX)
        assertEquals(60, PrayerSettings.step(55, up = true))
        assertEquals(60, PrayerSettings.step(60, up = true))
        assertEquals(30, PrayerSettings.step(25, up = true, max = PrayerSettings.IQAMA_MAX))
        assertEquals(30, PrayerSettings.step(30, up = true, max = PrayerSettings.IQAMA_MAX))
        assertEquals(PrayerSettings.LEAD_MAX, PrayerSettings.maxFor("lead"))
        assertEquals(PrayerSettings.IQAMA_MAX, PrayerSettings.maxFor("iqama"))
    }

    /** The chosen recording survives the store, and an id nothing ships under answers the bundled default. */
    @Test fun theRecordingRoundTripsAndAnUnknownOneIsTheDefault() {
        val s = PrayerSettings(adhanVoice = "murattal")
        val map = PrayerSettingsCodec.encode(s)
        assertEquals(s, PrayerSettingsCodec.decode { map[it] })
        assertEquals("murattal", map[PrayerSettingsCodec.KEY_VOICE])
        assertEquals(PrayerAudioCatalog.DEFAULT_ID, PrayerSettingsCodec.decode { "nope" }.adhanVoice)
        assertEquals(PrayerAudioCatalog.DEFAULT_ID, PrayerSettingsCodec.decode { null }.adhanVoice)
    }

    @Test fun theStoredValueRoundTrips() {
        val s = PrayerSettings(adhanOff = setOf(Prayer.ASR, Prayer.FAJR), leadMinutes = 25, iqamaMinutes = 10)
        val map = PrayerSettingsCodec.encode(s)
        assertEquals(s, PrayerSettingsCodec.decode { map[it] })
        assertEquals("FAJR,ASR", map[PrayerSettingsCodec.KEY_ADHAN_OFF])
        val off = PrayerSettings(adhanOff = Prayer.values().toSet(), leadMinutes = null, iqamaMinutes = null)
        val m2 = PrayerSettingsCodec.encode(off)
        assertEquals(off, PrayerSettingsCodec.decode { m2[it] })
    }

    @Test fun unreadableTextAnswersTheDefaultAndNeverAGuess() {
        val empty = PrayerSettingsCodec.decode { null }
        assertEquals(PrayerSettings.DEFAULT, empty)
        val junk = mapOf(
            PrayerSettingsCodec.KEY_ADHAN_OFF to "ASR,NOPE, ,fajr",
            PrayerSettingsCodec.KEY_LEAD to "كثير",
            PrayerSettingsCodec.KEY_IQAMA to "999",
        )
        val s = PrayerSettingsCodec.decode { junk[it] }
        assertEquals(setOf(Prayer.ASR, Prayer.FAJR), s.adhanOff)
        assertEquals(PrayerSettings.DEFAULT_LEAD_MINUTES, s.leadMinutes)
        assertEquals("an out of range minute falls back to his number, not a guess", PrayerSettings.DEFAULT_IQAMA_MINUTES, s.iqamaMinutes)
        assertEquals(null, PrayerSettingsCodec.decode { if (it == PrayerSettingsCodec.KEY_LEAD) "0" else null }.leadMinutes)
    }

    @Test fun theStepWalksUpToTheCapAndDownToOff() {
        assertEquals(20, PrayerSettings.step(15, up = true))
        assertEquals(10, PrayerSettings.step(15, up = false))
        assertEquals(PrayerSettings.MINUTES_STEP, PrayerSettings.step(null, up = true))
        assertNull(PrayerSettings.step(PrayerSettings.MINUTES_STEP, up = false))
        assertEquals(PrayerSettings.LEAD_MAX, PrayerSettings.step(PrayerSettings.LEAD_MAX, up = true))
        assertNull(PrayerSettings.step(null, up = false))
    }

    @Test fun everyPrayerGetsTheSameTwoMinutesAndItsOwnSwitch() {
        val e = PrayerSettings(adhanOff = setOf(Prayer.ISHA), leadMinutes = 20, iqamaMinutes = 5).effective()
        Prayer.values().forEach { p ->
            val s = e.of(p)
            assertEquals("the lead on $p", 20, s.preReminderMinutes)
            assertEquals("the iqama on $p", 5, s.iqamaDelayMinutes)
            assertEquals("the switch on $p", p != Prayer.ISHA, s.adhanEnabled)
        }
    }

    @Test fun theSwitchIsTheOnlyThingThatMovesWhenHeFlipsOne() {
        val before = PrayerSettings(leadMinutes = 20, iqamaMinutes = 10)
        val after = before.withAdhan(Prayer.MAGHRIB, false)
        assertFalse(after.adhanOn(Prayer.MAGHRIB))
        assertEquals(before.leadMinutes, after.leadMinutes)
        assertEquals(before.iqamaMinutes, after.iqamaMinutes)
        assertTrue(after.withAdhan(Prayer.MAGHRIB, true).adhanOn(Prayer.MAGHRIB))
    }

    /** The value a control wrote is the value the next reader gets: the store, not the screen, is what the host reads. */
    @Test fun theRealStoreKeepsTheValueForTheNextReader() {
        val context = RuntimeEnvironment.getApplication()
        val written = PrayerSettings(adhanOff = setOf(Prayer.DHUHR), leadMinutes = 30, iqamaMinutes = 15, adhanVoice = "murattal")
        PrefsPrayerSettingsStore(context).write(written)
        assertEquals(written, PrefsPrayerSettingsStore(context).read())
        assertEquals("30", context.getSharedPreferences("madrid_prayer_settings", Context.MODE_PRIVATE).getString(PrayerSettingsCodec.KEY_LEAD, null))
    }
}
