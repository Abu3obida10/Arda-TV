package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.FormEntry
import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.H2hMeeting
import com.uobidah.madridtv.contracts.LiveScore
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.LiveTickEvent
import com.uobidah.madridtv.contracts.LiveTickMatch
import com.uobidah.madridtv.contracts.LiveTicks
import com.uobidah.madridtv.contracts.MatchStatsEntry
import com.uobidah.madridtv.contracts.PlayerStat
import com.uobidah.madridtv.contracts.Side
import com.uobidah.madridtv.contracts.StatRow
import com.uobidah.madridtv.contracts.TeamRating
import com.uobidah.madridtv.contracts.TeamInfoPair
import com.uobidah.madridtv.contracts.TeamSideInfo
import com.uobidah.madridtv.contracts.TeamTable

/** Raw parsed rows to core-contracts DTOs. A row missing a field the contract requires is dropped and reported. */
object Mapping {
    class Mapped<T>(val value: T, val issues: List<ParseIssue>)

    fun liveScores(rows: List<LiveMatch>): Mapped<List<LiveScore>> {
        val issues = ArrayList<ParseIssue>()
        val out = rows.mapNotNull { r ->
            val date = r.date; val k = r.kickoffUtcMs; val st = r.state; val rd = r.readAtUtcMs
            if (date == null || k == null || st == null || rd == null) {
                issues.add(ParseIssue("match_live[${r.matchKey}]", "row dropped: needs date, kickoff_utc, state and read_at_utc")); return@mapNotNull null
            }
            LiveScore(
                matchKey = r.matchKey, ysMatchId = r.ysMatchId, date = date, kickoffUtcMs = k, homeAr = r.homeAr, awayAr = r.awayAr,
                competitionAr = r.competitionAr,
                status = when (r.status) { MatchStatus.NotStarted -> LiveStatus.NOT_STARTED; MatchStatus.Live -> LiveStatus.LIVE; MatchStatus.Finished -> LiveStatus.FINISHED; MatchStatus.Delayed -> LiveStatus.DELAYED; MatchStatus.Unknown -> LiveStatus.UNKNOWN },
                minute = r.minuteText, scoreHome = r.scoreHome, scoreAway = r.scoreAway, stadiumAr = r.stadiumAr, refereeAr = r.refereeAr,
                channelAr = r.channelAr, commentatorAr = r.commentatorAr, state = st, sourceUrl = r.sourceUrl, readAtMs = rd,
                ysHomeTeamId = r.ysHomeTeamId?.toString(), ysAwayTeamId = r.ysAwayTeamId?.toString(),
            )
        }
        return Mapped(out, issues)
    }

    private fun goalState(s: String?): GoalState? = when (s) { "confirmed" -> GoalState.CONFIRMED; "unconfirmed" -> GoalState.UNCONFIRMED; "cancelled" -> GoalState.CANCELLED; else -> null }
    private fun side(s: RawSide) = when (s) { RawSide.Home -> Side.HOME; RawSide.Away -> Side.AWAY; RawSide.Unknown -> Side.UNKNOWN }

    fun liveTicks(feed: LiveTickFeed): Mapped<LiveTicks> {
        val issues = ArrayList<ParseIssue>()
        val paused = feed.paused ?: run { issues.add(ParseIssue("live_ticks.paused", "absent, treated as unusable")); return Mapped(LiveTicks(true, emptyMap()), issues) }
        val m = LinkedHashMap<String, LiveTickMatch>()
        for (t in feed.matches) {
            val status = t.statusRaw; val held = t.heldEvents; val stale = t.stale
            if (status == null || held == null || stale == null) { issues.add(ParseIssue("live_ticks[${t.matchKey}]", "row dropped: needs status, held_events and stale")); continue }
            m[t.matchKey] = LiveTickMatch(t.matchKey, status, stale, held, t.minute, t.minuteText, t.minuteAtUtcMs, t.statusText, t.homeGoals, t.awayGoals, t.confidenceScore)
        }
        return Mapped(LiveTicks(paused, m), issues)
    }

    /**
     * Events per match key. A goal event with an unknown state is dropped, never shown as confirmed.
     *
     * The name is chosen Arabic first: the telegram text in player is Arabic, and player_name is the worker's 365
     * resolution, which comes in English. A card that mixed the two scripts read badly, so an Arabic name wins wherever
     * one exists and the 365 name is the fallback that fills a goal the telegram posts never named.
     */
    fun tickEvents(feed: LiveTickFeed): Mapped<Map<String, List<LiveTickEvent>>> {
        val issues = ArrayList<ParseIssue>()
        val out = LinkedHashMap<String, List<LiveTickEvent>>()
        for (t in feed.matches) {
            val evs = t.events.mapNotNull { e ->
                val gs = goalState(e.state) ?: run { issues.add(ParseIssue("live_ticks[${t.matchKey}].events", "event dropped: unknown state '${e.state ?: "absent"}'")); return@mapNotNull null }
                LiveTickEvent(t.matchKey, e.type, e.minute, side(e.side), arabicFirst(e.player, e.playerName), gs, e.stateAr, e.cancelledAtUtcMs, e.assistName?.takeIf { it.isNotBlank() })
            }
            if (evs.isNotEmpty()) out[t.matchKey] = evs
        }
        return Mapped(out, issues)
    }

    /**
     * The first of these names that is written in Arabic script, else the first that is not blank. The card is Arabic and
     * the two sources spell the same scorer in two scripts; this picks one name per goal and keeps the script consistent.
     */
    private fun arabicFirst(vararg names: String?): String? {
        val clean = names.mapNotNull { it?.trim()?.takeIf { n -> n.isNotEmpty() } }
        return clean.firstOrNull { s -> s.any { it in '\u0600'..'\u06FF' } } ?: clean.firstOrNull()
    }

    /** The contract keeps numbers only. Text such as "34%" or an xG string becomes a number only when the whole text is one. */
    fun raw(v: StatValue): String? = v.display().takeIf { it.isNotBlank() }

    fun number(v: StatValue): Double? = when (v) {
        is StatValue.Num -> v.value.toDouble()
        is StatValue.Text -> v.value.trim().removeSuffix("%").trim().let { if (Regex("-?\\d+(\\.\\d+)?").matches(it)) it.toDouble() else null }
    }

    private fun side(i: TeamInfo?): TeamSideInfo? = i?.let {
        TeamSideInfo(
            name = it.name, nameLatin = it.nameLatin,
            topScorer = it.topScorer?.let { p -> PlayerStat(p.player, null, p.count) },
            assistsLeader = it.assistsLeader?.let { p -> PlayerStat(p.player, null, p.count) },
            table = it.table?.let { t -> TeamTable(t.competition, null, t.position, t.points, t.played, t.goalDifference) },
            form = it.formLast5?.map { f -> FormEntry(f.result, f.score) } ?: emptyList(),
            rating = it.teamRating?.let { r -> TeamRating(r.value, r.rank, r.competition) },
            goalsPerMatch = it.goalsPerMatch, goalsConcededPerMatch = it.goalsConcededPerMatch,
        )
    }

    fun statsEntries(feed: MatchStatsFeed): Map<String, MatchStatsEntry> = feed.matches.associate { m ->
        m.matchKey to MatchStatsEntry(
            state = com.uobidah.madridtv.contracts.StatsState.parse(m.state),
            stats = m.stats.map { StatRow(it.key, it.labelAr, number(it.home), number(it.away), homeText = raw(it.home), awayText = raw(it.away), status = com.uobidah.madridtv.contracts.StatStatus.parse(it.status)) },
            h2h = m.h2h?.meetings?.mapNotNull { h ->
                val d = h.dateUtcMs ?: return@mapNotNull null
                H2hMeeting(IsoTime.format(d), h.competition, h.home, h.away, h.homeGoals, h.awayGoals)
            } ?: emptyList(),
            teamInfo = if (m.home == null && m.away == null) null else TeamInfoPair(side(m.home), side(m.away)),
        )
    }
}
