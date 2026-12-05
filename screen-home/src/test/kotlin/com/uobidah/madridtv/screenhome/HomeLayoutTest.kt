package com.uobidah.madridtv.screenhome

import org.junit.Assert.assertEquals
import org.junit.Test

/** The stored layout id maps to a layout, and nothing unknown can leave the home without one. */
class HomeLayoutTest {
    @Test fun storedIdMapsToItsLayout() {
        assertEquals(HomeLayout.MATCH_CARDS, HomeLayout.of("match_cards"))
        assertEquals(HomeLayout.CINEMATIC, HomeLayout.of("cinematic"))
    }

    @Test fun anythingUnknownFallsBackToTheShippedLayout() {
        for (stored in listOf(null, "", "   ", "cinema", "MATCH_CARDS", "gold-navy", "match_cards extra")) {
            assertEquals("stored \"$stored\"", HomeLayout.MATCH_CARDS, HomeLayout.of(stored))
        }
    }

    @Test fun idsAreTheOnesTheHostStores() {
        assertEquals("match_cards", HomeLayout.DEFAULT.id)
        assertEquals(listOf("match_cards", "cinematic"), HomeLayout.entries.map { it.id })
    }
}
