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

    /** Three sounds, each with a default every prayer follows and a prayer's own file when he wants one different. */
    @Test fun everyPrayerFollowsTheDefaultUntilItIsGivenItsOwnFile() {
        val plain = PrayerSettings(alertSound = "bell", adhanVoice = "murattal", iqamaSound = "gong")
        Prayer.values().forEach { p ->
            assertEquals("bell", plain.soundFor(p, PrayerSoundSlot.ALERT))
            assertEquals("murattal", plain.soundFor(p, PrayerSoundSlot.ADHAN))
            assertEquals("gong", plain.soundFor(p, PrayerSoundSlot.IQAMA))
            assertFalse(plain.hasOwnSound(p, PrayerSoundSlot.ADHAN))
        }
        val own = plain.withSound(Prayer.FAJR, PrayerSoundSlot.ADHAN, "calm")
        assertEquals("calm", own.soundFor(Prayer.FAJR, PrayerSoundSlot.ADHAN))
        assertEquals("the default moved", "murattal", own.adhanVoice)
        assertEquals("murattal", own.soundFor(Prayer.DHUHR, PrayerSoundSlot.ADHAN))
        assertTrue(own.hasOwnSound(Prayer.FAJR, PrayerSoundSlot.ADHAN))
        assertEquals(1, own.overrideCount())
        // Back to the default removes the entry instead of storing the default's own id as an override.
        val back = own.backToDefault(Prayer.FAJR, PrayerSoundSlot.ADHAN)
        assertFalse(back.hasOwnSound(Prayer.FAJR, PrayerSoundSlot.ADHAN))
        assertEquals("murattal", back.soundFor(Prayer.FAJR, PrayerSoundSlot.ADHAN))
        assertEquals(0, back.overrideCount())
        assertEquals(own, own.backToDefaults(Prayer.FAJR).let { own })
    }

    /** Setting the default from the sounds page leaves every prayer that has its own file alone. */
    @Test fun movingTheDefaultDoesNotTouchAPrayerThatHasItsOwnFile() {
        val s = PrayerSettings().withSound(Prayer.ASR, PrayerSoundSlot.ADHAN, "murattal")
            .withSound(null, PrayerSoundSlot.ADHAN, "calm")
        assertEquals("calm", s.adhanVoice)
        assertEquals("murattal", s.soundFor(Prayer.ASR, PrayerSoundSlot.ADHAN))
        assertEquals("calm", s.soundFor(Prayer.MAGHRIB, PrayerSoundSlot.ADHAN))
    }

    /** A file that may not play a slot is not stored for it: an adhan never becomes the iqama sound. */
    @Test fun aFileTheSlotMayNotPlayIsNeverStored() {
        val s = PrayerSettings().withSound(null, PrayerSoundSlot.IQAMA, PrayerSoundCatalog.DEFAULT_ADHAN)
        assertEquals(PrayerSoundCatalog.DEFAULT_IQAMA, s.iqamaSound)
        val t = PrayerSettings().withSound(Prayer.FAJR, PrayerSoundSlot.ALERT, "murattal")
        assertEquals(PrayerSoundCatalog.DEFAULT_ALERT, t.soundFor(Prayer.FAJR, PrayerSoundSlot.ALERT))
    }

    /** The three sounds and every override survive the store, and a key naming a file the slot may not play is ignored. */
    @Test fun theSoundsRoundTripAndAForeignFileIsNotAnOverride() {
        val s = PrayerSettings(alertSound = "bell", iqamaSound = "gong")
            .withSound(Prayer.FAJR, PrayerSoundSlot.ADHAN, "murattal")
            .withSound(Prayer.ISHA, PrayerSoundSlot.IQAMA, "chime")
        val map = PrayerSettingsCodec.encode(s)
        assertEquals(s, PrayerSettingsCodec.decode { map[it] })
        assertEquals("bell", map[PrayerSettingsCodec.KEY_ALERT_SOUND])
        // The default is untouched: only Fajr was given a file of its own.
        assertEquals("calm", map[PrayerSettingsCodec.KEY_ADHAN_SOUND])
        assertEquals("gong", map[PrayerSettingsCodec.KEY_IQAMA_SOUND])
        assertEquals("murattal", map[PrayerSettingsCodec.overrideKey(PrayerSoundSlot.ADHAN, Prayer.FAJR)])
        // An adhan under a prayer's iqama key is not an override: that prayer keeps following the default.
        val foreign = map + (PrayerSettingsCodec.overrideKey(PrayerSoundSlot.IQAMA, Prayer.ASR) to "murattal")
        val read = PrayerSettingsCodec.decode { foreign[it] }
        assertFalse(read.hasOwnSound(Prayer.ASR, PrayerSoundSlot.IQAMA))
        assertEquals("he keeps the default he set", "gong", read.soundFor(Prayer.ASR, PrayerSoundSlot.IQAMA))
        // A file nothing ships under is absent too.
        val junk = map + (PrayerSettingsCodec.overrideKey(PrayerSoundSlot.ADHAN, Prayer.DHUHR) to "nope")
        assertFalse(PrayerSettingsCodec.decode { junk[it] }.hasOwnSound(Prayer.DHUHR, PrayerSoundSlot.ADHAN))
    }

    /** A prayer's own minutes round trip, an off of his own survives as his own, and the plan carries them per prayer. */
    @Test fun aPrayersOwnMinutesRoundTripAndReachThePlannerInput() {
        val s = PrayerSettings()
            .withMinutes(Prayer.FAJR, PrayerMinuteSlot.ALERT, 20)
            .withMinutes(Prayer.ISHA, PrayerMinuteSlot.IQAMA, null)
        val map = PrayerSettingsCodec.encode(s)
        assertEquals(s, PrayerSettingsCodec.decode { map[it] })
        assertEquals("20", map[PrayerSettingsCodec.minuteOverrideKey(PrayerMinuteSlot.ALERT, Prayer.FAJR)])
        assertEquals("0 is off, so his own off survives", "0", map[PrayerSettingsCodec.minuteOverrideKey(PrayerMinuteSlot.IQAMA, Prayer.ISHA)])
        val e = s.effective()
        assertEquals(20, e.of(Prayer.FAJR).preReminderMinutes)
        assertEquals("another prayer moved", 10, e.of(Prayer.DHUHR).preReminderMinutes)
        assertNull(e.of(Prayer.ISHA).iqamaDelayMinutes)
        assertEquals(5, e.of(Prayer.MAGHRIB).iqamaDelayMinutes)
        assertEquals("the defaults did not move", 10, s.leadMinutes)
        assertEquals(5, s.iqamaMinutes)
        // A number above the ceiling is not an override: that prayer follows the default rather than a clamped value.
        val high = map + (PrayerSettingsCodec.minuteOverrideKey(PrayerMinuteSlot.ALERT, Prayer.DHUHR) to "999")
        assertFalse(PrayerSettingsCodec.decode { high[it] }.hasOwnMinutes(Prayer.DHUHR, PrayerMinuteSlot.ALERT))
        // And back to the default removes the entry rather than storing the default's number as an override.
        val back = s.backToMinutesDefault(Prayer.FAJR, PrayerMinuteSlot.ALERT)
        assertFalse(back.hasOwnMinutes(Prayer.FAJR, PrayerMinuteSlot.ALERT))
        assertEquals(10, back.minutesFor(Prayer.FAJR, PrayerMinuteSlot.ALERT))
    }

    /** A store written before the slots existed keeps the adhan he chose, under the key that build wrote. */
    @Test fun anOldStoreKeepsTheAdhanItChose() {
        val old = mapOf(PrayerSettingsCodec.KEY_VOICE to "murattal", PrayerSettingsCodec.KEY_LEAD to "20")
        val read = PrayerSettingsCodec.decode { old[it] }
        assertEquals("murattal", read.adhanVoice)
        assertEquals(20, read.leadMinutes)
        assertEquals(PrayerSoundCatalog.DEFAULT_ALERT, read.alertSound)
        assertEquals(PrayerSoundCatalog.DEFAULT_IQAMA, read.iqamaSound)
    }

    /** The planner's input carries the three files of each prayer, resolved, so the plan cannot disagree with a row. */
    @Test fun thePlannerInputCarriesEachPrayersOwnThreeFiles() {
        val s = PrayerSettings(alertSound = "bell", iqamaSound = "gong")
            .withSound(Prayer.ASR, PrayerSoundSlot.IQAMA, "chime")
        val e = s.effective()
        assertEquals("bell", e.of(Prayer.DHUHR).alertSound)
        assertEquals(PrayerSoundCatalog.DEFAULT_ADHAN, e.of(Prayer.DHUHR).adhanSound)
        assertEquals("gong", e.of(Prayer.DHUHR).iqamaSound)
        assertEquals("chime", e.of(Prayer.ASR).iqamaSound)
        assertEquals("gong", e.of(Prayer.MAGHRIB).iqamaSound)
        assertEquals("bell", e.of(Prayer.ASR).soundFor(AlarmKind.PRE_REMINDER))
        assertEquals("chime", e.of(Prayer.ASR).soundFor(AlarmKind.IQAMA))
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
