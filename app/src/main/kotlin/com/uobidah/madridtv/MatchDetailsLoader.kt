package com.uobidah.madridtv

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.MatchDetails
import com.uobidah.madridtv.contracts.MatchStatsEntry
import com.uobidah.madridtv.datafeed.CardJoin
import com.uobidah.madridtv.datafeed.FeedRepository

/**
 * One match, assembled for the details screen. Runs off the main thread; the card the user pressed carries the header,
 * the score, the venue and the referee, and match_stats.json adds the stats block and the previous meetings. Nothing
 * is invented: a field the published files do not carry is absent, and the page draws nothing in its place.
 *
 * The lineups are not published in a shape this app maps yet, so they are null and the page shows its own absent note.
 */
class MatchDetailsLoader(private val repo: FeedRepository) {

    /** [statsAsOfMs] is when the stats file was read, so the screen can say a number is behind. */
    class Loaded(val details: DataResult<MatchDetails>, val statsAsOfMs: Long?)

    fun load(card: MatchCard): Loaded {
        val stats = repo.matchStats()
        val entry: MatchStatsEntry? = when (stats) {
            is DataResult.Ok -> stats.value[card.matchKey]
            is DataResult.Failure -> stats.fallback?.value?.get(card.matchKey)
        }
        val asOf = when (stats) {
            is DataResult.Ok -> stats.sourceUpdatedMs
            is DataResult.Failure -> stats.fallback?.sourceUpdatedMs
        }
        val details = MatchDetails(
            matchKey = card.matchKey,
            kickoffUtcMs = card.kickoffUtcMs,
            venueAr = card.live?.stadiumAr,
            refereeAr = card.live?.refereeAr,
            scoreHome = card.live?.scoreHome,
            scoreAway = card.live?.scoreAway,
            goals = card.goals,
            home = null,
            away = null,
            studio = null,
            stats = entry?.stats ?: emptyList(),
            homeNameEn = null,
            awayNameEn = null,
            h2h = entry?.h2h ?: emptyList(),
            teamInfo = entry?.teamInfo
        )
        // The card's own half of the page is never old: it is the copy the user just pressed. So the old-copy banner is
        // shown only when the stats part really came from the repository's last good read.
        val result: DataResult<MatchDetails> = when (stats) {
            is DataResult.Ok -> DataResult.Ok(details, stats.servedFromCache, asOf, stats.ageMs)
            is DataResult.Failure -> {
                val old = stats.fallback
                if (old != null) DataResult.Failure(stats.reason, stats.detail, stats.httpStatus, DataResult.Ok(details, true, asOf, old.ageMs))
                else DataResult.Ok(details)
            }
        }
        return Loaded(result, asOf)
    }

    /**
     * The live lane: one read of the live file, merged onto the card the page was opened with, so the score and the minute
     * move without reading the stats again. Null when the read did not land, so the page keeps the score it is showing
     * instead of losing it to a failed read.
     */
    fun liveCard(card: MatchCard): MatchCard? {
        val read = repo.matchLive()
        val fresh = when (read) {
            is DataResult.Ok -> read.value
            is DataResult.Failure -> read.fallback?.value ?: return null
        }
        val row = fresh.firstOrNull { it.matchKey == card.matchKey } ?: return card
        // The same merge the home makes, for the same reason: the repo copy of match_live.json can lag the kickoff by
        // hours, while the lane knows the match is in play and what the score is. Without this the page fell back to the
        // file's row and lost the score the card on the home was already showing.
        val laneRead = repo.liveTicks()
        val lane = when (laneRead) {
            is DataResult.Ok -> laneRead.value
            is DataResult.Failure -> laneRead.fallback?.value
        }
        val laneRow = lane?.takeIf { !it.paused }?.matches?.get(card.matchKey)
        val merged = CardJoin.fresherOf(row, laneRow, liveLaneFresh = repo.liveTicksFromWorker() == true) ?: row
        // The goals follow the same lane: the page opened on a card whose goals were empty (the scorers file lags) would
        // otherwise never get the goals the lane lists, however often it refreshed.
        val laneStatus = lane?.takeIf { !it.paused }?.matches?.get(card.matchKey)?.status
        val events = when (val e = repo.liveTickEvents()) {
            is DataResult.Ok -> e.value[card.matchKey]
            is DataResult.Failure -> e.fallback?.value?.get(card.matchKey)
        }
        return card.copy(live = merged, goals = CardJoin.goalsOf(card.goals, events, laneStatus))
    }
}
