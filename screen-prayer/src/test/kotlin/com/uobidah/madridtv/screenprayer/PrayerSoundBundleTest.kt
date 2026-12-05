package com.uobidah.madridtv.screenprayer

import com.uobidah.madridtv.dataprayerweather.PrayerSettings
import com.uobidah.madridtv.dataprayerweather.PrayerSoundCatalog
import com.uobidah.madridtv.dataprayerweather.PrayerSoundSlot
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Every sound the picker offers has to be in the package, whole, and reachable through the player that will play it.
 * A picker entry whose file is missing is a control that fails at 4 a.m., so this reads the files that ship.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrayerSoundBundleTest {
    private val ctx = RuntimeEnvironment.getApplication()

    @Test fun everySoundThePickerOffersIsAWholeFileInThePackage() {
        PrayerSoundSlot.values().forEach { slot ->
            assertTrue("the $slot picker would have nothing to offer", PrayerSoundCatalog.forSlot(slot).size >= 2)
            PrayerSoundCatalog.forSlot(slot).forEach { s ->
                val f = File("src/main/assets/" + s.asset)
                assertTrue("${s.id}: ${s.asset} is not in the module's assets", f.isFile)
                assertEquals("${s.id}: the bundled file is not the file whose licence was checked", s.bytes, f.length())
                val head = f.inputStream().use { input -> ByteArray(4).also { input.read(it) } }
                assertEquals("${s.id}: not an Ogg stream", "OggS", String(head, Charsets.US_ASCII))
                assertEquals("${s.id}: the player would not open the bundled file", s.asset, AdhanAudio.assetPath(s.id))
            }
        }
    }

    /**
     * A file that will not open falls back to its slot's default before anything gives up: one corrupt recording must
     * not leave Fajr silent while a good one of the same kind is in the APK.
     */
    @Test fun aFileThatWillNotOpenFallsBackToItsSlotsDefault() {
        val tried = ArrayList<String>()
        val before = AdhanAudio.openAsset
        try {
            // The chosen file fails, the slot's default opens: the alarm must still sound, on the default.
            AdhanAudio.openAsset = { _, path -> tried += path; path == PrayerSoundCatalog.default(PrayerSoundSlot.ADHAN).asset }
            assertTrue("a chosen file that will not open did not fall back", AdhanAudio.play(ctx, "murattal"))
            assertEquals("the chosen file was not tried first", AdhanAudio.candidates("murattal"), tried)
            assertEquals("the default was not the second file tried", PrayerSoundCatalog.default(PrayerSoundSlot.ADHAN).asset, tried.last())

            // Neither opens: only then is it silent, and it says so rather than claiming to play.
            tried.clear()
            AdhanAudio.openAsset = { _, path -> tried += path; false }
            assertFalse("nothing opened but the player claimed to play", AdhanAudio.play(ctx, "murattal"))
            assertEquals("both candidates were not tried", 2, tried.size)
        } finally {
            AdhanAudio.openAsset = before
            AdhanAudio.stop()
        }
    }

    /** Every slot's default is one of the files that slot offers, so the shipped state is a real choice. */
    @Test fun everySlotShipsOnAFileItCanPlay() {
        PrayerSoundSlot.values().forEach { slot ->
            val default = PrayerSoundCatalog.default(slot)
            assertTrue("the $slot default is not in its own picker", PrayerSoundCatalog.forSlot(slot).any { it.id == default.id })
            assertEquals(default.asset, AdhanAudio.assetPath(default.id))
        }
        assertEquals(PrayerSoundCatalog.DEFAULT_ADHAN, PrayerSettings.DEFAULT.adhanVoice)
        assertEquals(PrayerSoundCatalog.DEFAULT_ALERT, PrayerSettings.DEFAULT.alertSound)
        assertEquals(PrayerSoundCatalog.DEFAULT_IQAMA, PrayerSettings.DEFAULT.iqamaSound)
    }

    /** The three slots are not the same pool: an adhan is a call to prayer and is never offered as a marker. */
    @Test fun anAdhanIsNeverOfferedForTheAlertOrTheIqama() {
        val adhanIds = PrayerSoundCatalog.forSlot(PrayerSoundSlot.ADHAN).map { it.id }.toSet()
        listOf(PrayerSoundSlot.ALERT, PrayerSoundSlot.IQAMA).forEach { slot ->
            PrayerSoundCatalog.forSlot(slot).forEach { s ->
                assertTrue("${s.id} is offered for $slot", s.id !in adhanIds)
                assertTrue("${s.id} is longer than a marker", s.seconds <= 10.0)
            }
        }
    }

    /** A stored id that names no file, or one this slot may not play, opens the slot's default rather than silence. */
    @Test fun anUnknownIdOpensTheSlotsDefault() {
        PrayerSoundSlot.values().forEach { slot ->
            val fallback = PrayerSoundCatalog.default(slot)
            assertNotNull(PrayerSoundCatalog.byId(fallback.id))
            assertEquals(fallback.asset, AdhanAudio.assetPath(PrayerSoundCatalog.resolve(slot, "nothing-ships-here").id))
        }
        assertEquals(PrayerSoundCatalog.default(PrayerSoundSlot.IQAMA).asset,
            AdhanAudio.assetPath(PrayerSoundCatalog.resolve(PrayerSoundSlot.IQAMA, PrayerSoundCatalog.DEFAULT_ADHAN).id))
    }
}
