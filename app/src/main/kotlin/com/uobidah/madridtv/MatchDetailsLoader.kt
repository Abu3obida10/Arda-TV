package com.uobidah.madridtv

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.MatchDetails
import com.uobidah.madridtv.contracts.LineupRow
import com.uobidah.madridtv.datafeed.CenterHeader
import com.uobidah.madridtv.contracts.MatchStatsEntry
import com.uobidah.madridtv.contracts.StatsState
import com.uobidah.madridtv.datafeed.FeedRepository

/**
 * One match, assembled for the details screen. Runs off the main thread; the card the user pressed carries the header,
 * the score, the venue and the referee, and match_stats.json adds the stats block and the previous meetings. Nothing
 * is invented: a field the published files do not carry is absent, and the page draws nothing in its place.
 *
 * The lineups come from ys_lineups.json, joined on the ys match id the live row carries and never on the names.
 */
class MatchDetailsLoader(private val repo: FeedRepository) {

    /** [statsAsOfMs] is when the stats file was read, so the screen can say a number is behind. */
    class Loaded(val details: DataResult<MatchDetails>, val statsAsOfMs: Long?)

    /**
     * The page as the card alone draws it, before any file is read. The header, the score the card carries, its goals,
     * and every block in the state its own data puts it in: a match that has not kicked off says what it is waiting for
     * rather than showing a skeleton. The fetch below replaces it with the same page plus the stats when it lands.
     */
    fun cardOnly(card: MatchCard): Loaded = Loaded(DataResult.Ok(detailsOf(card, null, null, null)), null)

    fun load(card: MatchCard): Loaded {
        val stats = repo.matchStats()
        val entry: MatchStatsEntry? = when (stats) {
            is DataResult.Ok -> entryFor(stats.value, card)
            is DataResult.Failure -> stats.fallback?.value?.let { entryFor(it, card) }
        }
        val asOf = when (stats) {
            is DataResult.Ok -> stats.sourceUpdatedMs
            is DataResult.Failure -> stats.fallback?.sourceUpdatedMs
        }
        val details = detailsOf(card, entry, lineupFor(card), headerFor(card))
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
     * The page after a read that threw: the failure the repository would have reported, never an exception. The header
     * and the card's own facts are still on screen, and the one line says the read failed instead of leaving the page
     * waiting on an answer that is never coming.
     */
    fun failed(t: Throwable): Loaded {
        val detail = t.javaClass.simpleName + (t.message?.let { ": " + it } ?: "")
        return Loaded(DataResult.Failure(FailureReason.HTTP_ERROR, "match_stats.json: " + detail), null)
    }

    /** One match, from the card and whatever of it the published files carry. Nothing is invented for a field they lack. */
    private fun detailsOf(card: MatchCard, entry: MatchStatsEntry?, lineup: LineupRow?, center: CenterHeader?): MatchDetails = MatchDetails(
        matchKey = card.matchKey,
        kickoffUtcMs = card.kickoffUtcMs,
        // The live row is the freshest thing on the card; when the live file has no row for this fixture, match_center's
        // header is the last thing the source said about it, and it is used rather than leaving the header blank.
        venueAr = card.live?.stadiumAr ?: center?.stadiumAr,
        refereeAr = card.live?.refereeAr ?: center?.refereeAr,
        scoreHome = card.live?.scoreHome ?: center?.scoreHome,
        scoreAway = card.live?.scoreAway ?: center?.scoreAway,
        goals = card.goals,
        home = lineup?.home,
        away = lineup?.away,
        studio = null,
        stats = entry?.stats ?: emptyList(),
        homeNameEn = null,
        awayNameEn = null,
        h2h = entry?.h2h ?: emptyList(),
        teamInfo = entry?.teamInfo,
        // The source's own state travels with the numbers: it is what tells a finished match's page that the rows it
        // has were taken before kickoff.
        statsState = entry?.state ?: StatsState.UNKNOWN
    )

    /**
     * match_center.json's header for this fixture: the fallback for the 116 cards the live file has no row for. Null when
     * the read did not land, so the page keeps whatever the card carries instead of losing it to a failed read.
     */
    private fun headerFor(card: MatchCard): CenterHeader? = when (val feed = repo.matchCenter()) {
        is DataResult.Ok -> feed.value.headers[card.matchKey]
        is DataResult.Failure -> feed.fallback?.value?.headers?.get(card.matchKey)
    }

    /**
     * The stats row for this card. The direct key first: when the two files agree on the key there is nothing to guess.
     * Otherwise the FotMob id, which is the one exact value both files hold, and only when exactly one row claims it -
     * a wrong match on the page is worse than no stats, so an id two rows share links to nothing.
     */
    private fun entryFor(stats: Map<String, MatchStatsEntry>, card: MatchCard): MatchStatsEntry? {
        stats[card.matchKey]?.let { return it }
        for (key in card.legacyKeys) stats[key]?.let { return it }
        val id = card.fotmobMatchId ?: return null
        return stats.values.filter { it.fotmobMatchId != null && it.fotmobMatchId == id }.singleOrNull()
    }

    /**
     * The lineup file, joined the one way it can be joined: LineupRow.id is the ys match id, and the live row carries it.
     * A match the live file does not carry has no id here, so it gets no lineup rather than another match's. A side the
     * file has not confirmed is null and the page shows its own absent note, never an empty eleven.
     */
    private fun lineupFor(card: MatchCard): LineupRow? {
        val ysId = card.live?.ysMatchId ?: return null
        val rows = when (val feed = repo.lineups()) {
            is DataResult.Ok -> feed.value.rows
            is DataResult.Failure -> feed.fallback?.value?.rows ?: return null
        }
        return rows.firstOrNull { it.id == ysId }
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
        return fresh.firstOrNull { it.matchKey == card.matchKey }?.let { card.copy(live = it) } ?: card
    }
}
