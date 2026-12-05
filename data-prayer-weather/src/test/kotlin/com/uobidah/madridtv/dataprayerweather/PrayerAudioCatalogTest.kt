package com.uobidah.madridtv.dataprayerweather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The catalog is what the settings row cycles and what the player opens, so its own shape has to hold: a licence and a
 * source written down for every file, a real length, one default that is in the list, and a cycle that comes back.
 */
class PrayerAudioCatalogTest {
    @Test fun everyBundledRecordingCarriesItsLicenceAndItsSource() {
        assertTrue("no recording would ship a silent adhan", PrayerAudioCatalog.voices.isNotEmpty())
        PrayerAudioCatalog.voices.forEach { v ->
            assertTrue("${v.id}: no label", v.labelAr.isNotBlank())
            assertTrue("${v.id}: no licence", v.licence.isNotBlank())
            assertTrue("${v.id}: no licence url", v.licenceUrl.startsWith("https://"))
            assertTrue("${v.id}: no item page", v.sourceUrl.startsWith("https://"))
            assertTrue("${v.id}: no attribution", v.attribution.isNotBlank())
            assertTrue("${v.id}: no asset path", v.asset.startsWith("adhan/") && v.asset.endsWith(".ogg"))
            assertTrue("${v.id}: too small to be a whole adhan", v.bytes > 500_000)
            assertTrue("${v.id}: too short to be a whole adhan", v.seconds > 60)
        }
        assertEquals("ids are the stored keys", PrayerAudioCatalog.voices.size, PrayerAudioCatalog.voices.map { it.id }.toSet().size)
        assertEquals("the default is one of the list", 1, PrayerAudioCatalog.voices.count { it.id == PrayerAudioCatalog.DEFAULT_ID })
        assertEquals("the first entry is what ships selected", PrayerAudioCatalog.voices.first().id, PrayerAudioCatalog.DEFAULT_ID)
    }

    @Test fun anIdNothingShipsUnderIsTheDefaultAndTheCycleComesBack() {
        assertEquals(PrayerAudioCatalog.default, PrayerAudioCatalog.byId("nothing"))
        assertEquals(PrayerAudioCatalog.default, PrayerAudioCatalog.byId(null))
        val first = PrayerAudioCatalog.byId(PrayerAudioCatalog.DEFAULT_ID)
        var at = first
        repeat(PrayerAudioCatalog.voices.size) { at = PrayerAudioCatalog.next(at.id) }
        assertEquals("a full cycle must return to the recording it started on", first, at)
        if (PrayerAudioCatalog.voices.size > 1) {
            assertNotEquals(first, PrayerAudioCatalog.next(first.id))
        }
    }
}
