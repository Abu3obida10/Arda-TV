package com.uobidah.madridtv.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The station list is data, and data can be wrong in ways a screen cannot fix. */
class RadioStationsTest {

    @Test
    fun everyStationHasAnIdANameAndAtLeastOneHttpsUrl() {
        assertTrue(RadioStations.ALL.isNotEmpty())
        for (s in RadioStations.ALL) {
            assertTrue("${s.id} has an id", s.id.isNotBlank())
            assertTrue("${s.id} has a name", s.name.isNotBlank())
            assertTrue("${s.id} has a url", s.urls.isNotEmpty())
            for (u in s.urls) assertTrue("${s.id}: $u is https", u.startsWith("https://"))
        }
    }

    @Test
    fun idsAreUniqueSoTwoRowsNeverMeanTheSameStation() {
        val ids = RadioStations.ALL.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun theStationTheOwnerAskedForIsTheOneThatIsListed() {
        val cairo = RadioStations.ALL.first { it.id == RadioStations.CAIRO_QURAN.id }
        assertEquals("إذاعة القرآن الكريم من القاهرة", cairo.name)
        assertTrue(cairo.urls.first().startsWith("https://"))
    }

    /**
     * A picker over one station is a control that cannot do anything. The list has to hold more than the default
     * before the bar's chip can be a switcher, and the default has to stay first so a fresh install plays it.
     */
    @Test
    fun theListIsLongEnoughToSwitchAndStartsOnTheStationHeNamed() {
        assertTrue("a switcher needs more than one station, had ${RadioStations.ALL.size}", RadioStations.ALL.size >= 2)
        assertEquals(RadioStations.CAIRO_QURAN.id, RadioStations.ALL.first().id)
    }

    /**
     * A station that answers `500` half the time is a control that does nothing, so every station carries a second
     * edge: the host that failed on 2026-12-05 is only ever the fallback.
     */
    @Test
    fun everyRecitationHasTwoEdgesAndNeverLeadsWithTheOneThatFails() {
        for (s in RadioStations.ALL) {
            if (s.id == RadioStations.CAIRO_QURAN.id) continue
            assertEquals("${s.id} has a fallback edge", 2, s.urls.size)
            assertTrue("${s.id} leads with the host that answered 500 half the time", !s.urls.first().contains("backup.qurango.net"))
            assertTrue("${s.id} keeps the catalogue's own url as the fallback", s.urls[1].contains("backup.qurango.net"))
        }
    }

    @Test
    fun noUrlIsALookalikeOfAnother() {
        val all = RadioStations.ALL.flatMap { it.urls }
        assertEquals(all.size, all.toSet().size)
    }
}
