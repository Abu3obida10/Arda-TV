package com.uobidah.madridtv.screendetails

import com.uobidah.madridtv.contracts.DataResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 116 of the cards have no match_live row, and their header used to be blank. match_channels now carries the publisher's
 * own default state and its own sentence about the row, and the page prints those instead of nothing.
 */
class HeaderStatusFromChannelsTest {

    private fun status(card: com.uobidah.madridtv.contracts.MatchCard): String? =
        DetailsModel.build(card, DataResult.Ok(Fixtures.bareDetails())).header.status

    @Test
    fun aFixtureTheLiveLaneDoesNotCarrySaysItHasNotStarted() {
        assertEquals(Ar.NOT_STARTED, status(Fixtures.card().copy(stateDefault = "not_started")))
    }

    @Test
    fun thePublisherOwnSentenceIsPrintedWhenThatIsAllThereIs() {
        assertEquals("لم يُعلن بعد", status(Fixtures.card().copy(stateDefault = "unknown", statusAr = "لم يُعلن بعد")))
    }

    @Test
    fun aRowThatCarriesNeitherPrintsNothingRatherThanAGuess() {
        assertNull(status(Fixtures.card()))
    }

    @Test
    fun aLiveStatusStillWins() {
        assertEquals(Ar.NOT_STARTED, status(Fixtures.card(Fixtures.live(com.uobidah.madridtv.contracts.LiveStatus.NOT_STARTED, null, null)).copy(statusAr = "الموعد مؤكد من مصدرين")))
    }
}
