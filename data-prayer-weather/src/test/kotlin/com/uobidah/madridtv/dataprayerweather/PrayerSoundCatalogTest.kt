package com.uobidah.madridtv.dataprayerweather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The catalog is what a picker offers and what the player opens, so its own shape has to hold: a licence and a source
 * for every file, every slot with more than one real choice, a default that is one of them, and no file offered for a
 * slot it does not belong to.
 */
class PrayerSoundCatalogTest {
    @Test fun everySoundCarriesItsLicenceItsSourceAndTheSlotsItMayPlay() {
        assertTrue("nothing would ship", PrayerSoundCatalog.sounds.isNotEmpty())
        PrayerSoundCatalog.sounds.forEach { s ->
            assertTrue("${s.id}: no label", s.labelAr.isNotBlank())
            assertTrue("${s.id}: no short label", s.shortAr.isNotBlank())
            assertTrue("${s.id}: no licence", s.licence.isNotBlank())
            assertTrue("${s.id}: no licence url", s.licenceUrl.startsWith("https://"))
            assertTrue("${s.id}: no item page", s.sourceUrl.startsWith("https://"))
            assertTrue("${s.id}: no attribution", s.attribution.isNotBlank())
            assertTrue("${s.id}: no asset path", s.asset.endsWith(".ogg"))
            assertTrue("${s.id}: a real length", s.seconds > 0.0)
            assertTrue("${s.id}: a real file", s.bytes > 1_000L)
            assertTrue("${s.id}: offered for no slot at all", s.slots.isNotEmpty())
        }
        assertEquals("ids are the stored keys", PrayerSoundCatalog.sounds.size, PrayerSoundCatalog.sounds.map { it.id }.toSet().size)
    }

    /** Each slot ships a real choice, not one entry with nothing to pick from. */
    @Test fun everySlotOffersMoreThanOneFileAndShipsOnOneOfThem() {
        PrayerSoundSlot.values().forEach { slot ->
            val pool = PrayerSoundCatalog.forSlot(slot)
            assertTrue("the $slot picker has only ${pool.size} file(s)", pool.size >= 2)
            assertEquals("the $slot default is not in its own picker", 1, pool.count { it.id == PrayerSoundCatalog.defaultId(slot) })
            assertEquals(PrayerSoundCatalog.defaultId(slot), PrayerSoundCatalog.defaults.getValue(slot))
            assertEquals(PrayerSoundCatalog.default(slot).id, PrayerSoundCatalog.resolve(slot, null).id)
        }
        assertEquals(PrayerSoundCatalog.DEFAULT_ALERT, PrayerSettings.DEFAULT.alertSound)
        assertEquals(PrayerSoundCatalog.DEFAULT_ADHAN, PrayerSettings.DEFAULT.adhanVoice)
        assertEquals(PrayerSoundCatalog.DEFAULT_IQAMA, PrayerSettings.DEFAULT.iqamaSound)
    }

    /** An adhan is a call to prayer: it is never offered as a marker, and a marker is never offered as the adhan. */
    @Test fun theSlotsDoNotShareTheirFiles() {
        val adhans = PrayerSoundCatalog.forSlot(PrayerSoundSlot.ADHAN).map { it.id }.toSet()
        listOf(PrayerSoundSlot.ALERT, PrayerSoundSlot.IQAMA).forEach { slot ->
            PrayerSoundCatalog.forSlot(slot).forEach { s ->
                assertFalse("${s.id} is offered for $slot", s.id in adhans)
                assertFalse(PrayerSoundCatalog.allows(slot, PrayerSoundCatalog.DEFAULT_ADHAN))
            }
        }
        PrayerSoundCatalog.forSlot(PrayerSoundSlot.ADHAN).forEach { a ->
            assertTrue(PrayerSoundCatalog.allows(PrayerSoundSlot.ADHAN, a.id))
            assertFalse("${a.id} is offered for the iqama", PrayerSoundCatalog.allows(PrayerSoundSlot.IQAMA, a.id))
        }
    }

    /** An id nothing ships under is absent, and asking for it answers the slot's default rather than silence. */
    @Test fun anIdNothingShipsUnderIsAbsentAndResolvesToTheDefault() {
        assertNull(PrayerSoundCatalog.byId("nothing-ships-here"))
        assertNull(PrayerSoundCatalog.byId(null))
        assertFalse(PrayerSoundCatalog.allows(PrayerSoundSlot.IQAMA, "nothing-ships-here"))
        PrayerSoundSlot.values().forEach { slot ->
            assertEquals(PrayerSoundCatalog.default(slot), PrayerSoundCatalog.resolve(slot, "nothing-ships-here"))
            assertNotNull(PrayerSoundCatalog.byId(PrayerSoundCatalog.defaultId(slot)))
        }
        assertEquals(PrayerSoundCatalog.default(PrayerSoundSlot.IQAMA), PrayerSoundCatalog.resolve(PrayerSoundSlot.IQAMA, PrayerSoundCatalog.DEFAULT_ADHAN))
    }
}
