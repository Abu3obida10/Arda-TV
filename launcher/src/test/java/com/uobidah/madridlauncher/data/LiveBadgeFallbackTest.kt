package com.uobidah.madridlauncher.data

import java.time.Instant
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A live match must never show an empty badge.
 *
 * The card's badge does not read `status_label_ar`: it reads this clock. A live
 * fixture whose feed carries no minute and no phase is the case that would leave
 * a blank chip, so that is the case pinned here, fresh and stale.
 */
class LiveBadgeFallbackTest {

    private val now = Instant.parse("2026-12-07T18:00:00Z")

    @Test
    fun aLiveMatchWithNoMinuteAndNoPhaseStillSaysLive() {
        val shown = LiveClock.shown("live", feedMinute = null, phaseAr = null, feedAt = null, now = now)
        assertNotNull("a live match must show a badge", shown)
        val label = shown!!.label
        assertNotNull("the badge text must not be empty", label)
        assertTrue("the badge must say the match is live, was '$label'", label!!.startsWith("مباشر"))
    }

    @Test
    fun aStaleLiveTickStillSaysLive() {
        val old = now.minusSeconds(60L * 60L)
        val shown = LiveClock.shown("live", feedMinute = null, phaseAr = null, feedAt = old, now = now)
        val label = shown!!.label
        assertTrue("a stale live badge must still say live, was '$label'", label!!.startsWith("مباشر"))
        assertTrue("a stale live badge must say it is late", label.contains("متأخر"))
    }

    @Test
    fun aFinishedMatchPrintsNoClock() {
        val shown = LiveClock.shown("finished", feedMinute = 90, phaseAr = null, feedAt = now, now = now)
        assertTrue("a finished match must print no live clock", shown == null || shown.label == null)
    }
}
