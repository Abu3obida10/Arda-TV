package com.uobidah.madridtv

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.MatchDay
import java.time.Instant
import java.time.ZoneId

/**
 * One flat card list to the day tabs the screens want. The card's own kickoff decides which day it belongs to, in
 * [zone], and each day is in kickoff order. The home and the all-matches screen both group this way, so the rule
 * lives here once instead of once per host.
 */
object MatchDays {
    fun of(r: DataResult<List<MatchCard>>, zone: ZoneId): DataResult<List<MatchDay>> = when (r) {
        is DataResult.Ok -> DataResult.Ok(group(r.value, zone), r.servedFromCache, r.sourceUpdatedMs, r.ageMs)
        is DataResult.Failure -> DataResult.Failure(
            r.reason, r.detail, r.httpStatus,
            r.fallback?.let { DataResult.Ok(group(it.value, zone), true, it.sourceUpdatedMs, it.ageMs) }
        )
    }

    fun group(cards: List<MatchCard>, zone: ZoneId): List<MatchDay> =
        cards.groupBy { Instant.ofEpochMilli(it.kickoffUtcMs).atZone(zone).toLocalDate().toString() }
            .toSortedMap()
            .map { (date, day) -> MatchDay(date, day.sortedBy { it.kickoffUtcMs }) }
}
