package com.uobidah.madridtv

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The poll cadence is a cost, not a preference: three seconds for a whole day of matches is about 1,200 worker requests
 * and 1,200 Durable Object requests per hour, per device, and the live lane runs on the free tier.
 *
 * The assertion that matters most is [aScreenWithNoLiveScoreReadsNothing]: a screen that draws no live score must make no
 * request at all, while its timer keeps running so the loop resumes on the way back.
 */
class LivePollTest {

    @Test
    fun aLiveMatchOnTheHomeIsReadEveryThreeSeconds() {
        assertEquals(LivePoll.Read.HOME_LIVE, LivePoll.read(onHome = true, onDetails = false, liveNow = true))
        assertEquals(3_000L, LivePoll.delayMs(LivePoll.Read.HOME_LIVE))
    }

    @Test
    fun noLiveMatchOnTheHomeIsReadOnTheMinute() {
        assertEquals(LivePoll.Read.HOME, LivePoll.read(onHome = true, onDetails = false, liveNow = false))
        assertEquals(60_000L, LivePoll.delayMs(LivePoll.Read.HOME))
    }

    @Test
    fun aLiveMatchOnItsDetailsPageIsReadEveryThreeSeconds() {
        assertEquals(LivePoll.Read.DETAILS, LivePoll.read(onHome = false, onDetails = true, liveNow = true))
        assertEquals(3_000L, LivePoll.delayMs(LivePoll.Read.DETAILS))
    }

    @Test
    fun aDetailsPageOfAMatchThatIsNotLiveIsNotRead() {
        assertEquals(LivePoll.Read.NONE, LivePoll.read(onHome = false, onDetails = true, liveNow = false))
    }

    @Test
    fun aScreenWithNoLiveScoreReadsNothing() {
        assertEquals(LivePoll.Read.NONE, LivePoll.read(onHome = false, onDetails = false, liveNow = true))
        assertEquals(LivePoll.Read.NONE, LivePoll.read(onHome = false, onDetails = false, liveNow = false))
        // Its tick is the local timer, not a read: nothing is requested from this screen.
        assertEquals(2_000L, LivePoll.delayMs(LivePoll.Read.NONE))
    }
}
