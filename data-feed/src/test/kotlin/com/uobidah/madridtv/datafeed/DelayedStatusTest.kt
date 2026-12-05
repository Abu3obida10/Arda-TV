package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.LiveStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A match that is called off after its time was published.
 *
 * The publisher writes status "delayed" in match_live.json and leaves kickoff_utc at the time the match was scheduled
 * for, because match_key embeds that time and the favourite cards join on the key. The app has to read that as its own
 * state and not as UNKNOWN: UNKNOWN draws the old clock exactly like an ordinary fixture, which is the failure this
 * covers. His match of 2026-12-05 is the case: Manchester United v Coventry was called off at about 14:18Z with no new
 * time, and every published file still said 15:00Z.
 *
 * The row below is the published row for that match (ys 5795551) with one field changed, status, to the value the
 * publisher will write once the DELAYED state lands. Nothing else in the row is invented.
 */
class DelayedStatusTest {
    private fun real(name: String): String = javaClass.classLoader!!.getResource("real/$name")!!.readText()

    /**
     * The published row for ys 5795551, verbatim, from match_live.json of 2026-12-05T14:11:32Z. Only the status value
     * is replaced, with the one the publisher will write once the DELAYED state lands. Nothing else is touched.
     */
    private fun publishedRow(status: String): List<LiveMatch> =
        FeedParsers.matchLive(real("match_live_5795551.json").replace("\"not_started\"", "\"" + status + "\"")).value!!

    /** The value the publisher writes must reach the contract as DELAYED, with the scheduled time still on the row. */
    @Test fun aDelayedMatchReadsAsDelayedAndNotAsUnknown() {
        val rows = publishedRow("delayed")
        val row = rows.single()
        assertEquals(MatchStatus.Delayed, row.status)
        assertEquals("delayed", row.statusRaw)
        // The scheduled time stays: match_key embeds it and the favourites join on the key, so dropping it would take
        // the match off his card instead of marking it delayed.
        assertNotNull(row.kickoffUtcMs)
        val mapped = Mapping.liveScores(rows).value.single()
        assertEquals(LiveStatus.DELAYED, mapped.status)
        assertNotNull(mapped.kickoffUtcMs)
        // Delayed is not started: no score and no minute, absent rather than zero.
        assertNull(mapped.scoreHome)
        assertNull(mapped.scoreAway)
        assertNull(mapped.minute)
    }

    /** Any other string is still UNKNOWN, so the new value cannot become a catch-all for statuses nobody has written. */
    @Test fun aStringWeDoNotKnowStaysUnknown() {
        val row = publishedRow("abandoned").single()
        assertEquals(MatchStatus.Unknown, row.status)
        assertEquals(LiveStatus.UNKNOWN, Mapping.liveScores(listOf(row)).value.single().status)
    }

    /** The real published copy maps exactly as it did before the new value existed. */
    @Test fun theRealPublishedCopyMapsExactlyAsBefore() {
        val rows = FeedParsers.matchLive(real("match_live.json")).value!!
        val mapped = Mapping.liveScores(rows).value
        assertEquals(0, mapped.count { it.status == LiveStatus.DELAYED })
        assertEquals(rows.count { it.status == MatchStatus.Finished }, mapped.count { it.status == LiveStatus.FINISHED })
        assertEquals(rows.count { it.status == MatchStatus.NotStarted }, mapped.count { it.status == LiveStatus.NOT_STARTED })
        assertEquals(rows.count { it.status == MatchStatus.Live }, mapped.count { it.status == LiveStatus.LIVE })
        assertTrue(rows.none { it.status == MatchStatus.Unknown })
    }
}
