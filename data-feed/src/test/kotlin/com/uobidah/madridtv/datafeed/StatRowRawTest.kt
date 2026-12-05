package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.StatStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StatRowRawTest {
    private val feed = FeedParsers.matchStats(java.io.File("src/test/resources/real/match_stats.json").readText()).value!!

    @Test fun aParenthesisValueKeepsItsRawTextAndNoNumber() {
        val rows = Mapping.statsEntries(feed).values.flatMap { it.stats }
        val r = rows.first { it.homeText?.contains("(") == true }
        assertNull(r.home)
        assertTrue(r.homeText!!.contains("%"))
    }

    @Test fun realStatusesAreCarriedAndConflictsExist() {
        val rows = Mapping.statsEntries(feed).values.flatMap { it.stats }
        assertTrue(rows.any { it.status == StatStatus.CONFLICT })
        assertTrue(rows.any { it.status == StatStatus.VERIFIED })
        assertEquals(0, rows.count { it.status == StatStatus.UNKNOWN })
    }
}
