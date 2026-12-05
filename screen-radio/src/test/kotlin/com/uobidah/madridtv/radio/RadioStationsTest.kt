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

    @Test
    fun noUrlIsALookalikeOfAnother() {
        val all = RadioStations.ALL.flatMap { it.urls }
        assertEquals(all.size, all.toSet().size)
    }
}
