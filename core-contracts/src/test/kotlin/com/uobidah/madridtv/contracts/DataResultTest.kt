package com.uobidah.madridtv.contracts

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DataResultTest {
    @Test fun failureKeepsItsStaleFallbackThroughMap() {
        val r: DataResult<Int> = DataResult.Failure(FailureReason.OFFLINE, "no net", fallback = DataResult.Ok(2, servedFromCache = true))
        val m = r.map { it * 10 }
        assertEquals(20, (m as DataResult.Failure).fallback?.value)
        assertNull(m.valueOrNull())
    }

    @Test fun anAbsentStatIsNullNeverZero() {
        val row = StatRow("xg", "xG", null, null)
        assertNull(row.home)
        assertNull(row.away)
    }

    @Test fun aMatchDayKeepsItsCardsInOrder() {
        val c = { k: String -> MatchCard(k, 0L, null, null, null, null, null, null, null, null, null, emptyList(), emptyList(), CommentatorState.values().first(), null) }
        assertEquals(listOf("a", "b"), MatchDay("2026-12-04", listOf(c("a"), c("b"))).cards.map { it.matchKey })
    }
}

class StatsStateTest {
    @kotlin.test.Test fun parsesEveryCollectorValueAndUnknownOtherwise() {
        val m = mapOf("live" to StatsState.LIVE, "finished" to StatsState.FINISHED, "not_started" to StatsState.NOT_STARTED,
            "ys_only" to StatsState.YS_ONLY, "no_fotmob_id" to StatsState.NO_FOTMOB_ID, "fotmob_unreadable" to StatsState.FOTMOB_UNREADABLE)
        m.forEach { (k, v) -> kotlin.test.assertEquals(v, StatsState.parse(k)) }
        kotlin.test.assertEquals(StatsState.UNKNOWN, StatsState.parse(null))
        kotlin.test.assertEquals(StatsState.UNKNOWN, StatsState.parse("whatever"))
    }
}

class StatStatusTest {
    @kotlin.test.Test fun parsesTheThreeCollectorValues() {
        kotlin.test.assertEquals(StatStatus.VERIFIED, StatStatus.parse("verified"))
        kotlin.test.assertEquals(StatStatus.SINGLE_SOURCE, StatStatus.parse("single-source"))
        kotlin.test.assertEquals(StatStatus.CONFLICT, StatStatus.parse("conflict"))
        kotlin.test.assertEquals(StatStatus.UNKNOWN, StatStatus.parse(null))
    }
}
