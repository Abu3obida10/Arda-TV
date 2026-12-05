package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.BroadcastRow
import com.uobidah.madridtv.contracts.ChannelPair
import com.uobidah.madridtv.contracts.CommentatorState
import com.uobidah.madridtv.contracts.Goal
import com.uobidah.madridtv.contracts.GoalState
import com.uobidah.madridtv.contracts.LiveScore
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.LiveTickMatch
import com.uobidah.madridtv.contracts.LiveTickEvent
import com.uobidah.madridtv.contracts.LiveTicks
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.MatchDay
import com.uobidah.madridtv.contracts.Origin
import com.uobidah.madridtv.contracts.ScorerMatch
import com.uobidah.madridtv.contracts.Side
import java.util.TimeZone

object BroadcastParser {
    private fun origin(s: String?): Origin? = when (s) { "ys" -> Origin.YS; "telegram" -> Origin.TELEGRAM; "other" -> Origin.OTHER; else -> null }

    /** Published states map one to one. "confirmed" is read as ANNOUNCED only when a pair names a commentator; otherwise UNKNOWN. */
    fun commentatorState(raw: String?, hasCommentator: Boolean): CommentatorState = when (raw) {
        "announced" -> CommentatorState.ANNOUNCED
        "not_announced_yet" -> CommentatorState.NOT_ANNOUNCED_YET
        "confirmed" -> if (hasCommentator) CommentatorState.ANNOUNCED else CommentatorState.UNKNOWN
        else -> CommentatorState.UNKNOWN
    }

    fun parse(text: String): Parsed<Pair<List<BroadcastRow>, Long?>> {
        val issues = ArrayList<ParseIssue>()
        val root = try { (Json.parse(text) as? JsonObj)?.let { Obj(it, "$", issues) } } catch (e: JsonException) { issues.add(ParseIssue("$", "invalid JSON: ${e.message}")); null }
            ?: return Parsed(null, issues)
        if ((root.entries()["schema"] as? JsonNum)?.raw != "2") { issues.add(ParseIssue("$.schema", "unsupported schema, expected 2")); return Parsed(null, issues) }
        val rows = root.objs("matches") ?: run { issues.add(ParseIssue("$.matches", "missing")); return Parsed(null, issues) }
        val seen = HashSet<String>()
        val out = rows.mapNotNull { o ->
            val key = o.str("match_key"); val date = o.str("date"); val gmt = o.str("kickoff_gmt"); val ko = o.time("kickoff_utc")
            val home = o.str("home"); val away = o.str("away"); // match_channels "status" (confirmed / single-source / no-source / conflict) describes the CHANNEL pairs' sources. It says nothing about the kickoff.
            // BroadcastRow.status carries it; read it as "channel source status". Kickoff agreement exists only for favourites (FavoriteState).
            val status = o.str("status"); val cs = o.str("commentator_state")
            if (key == null || date == null || gmt == null || ko == null || home == null || away == null || status == null || cs == null) {
                o.drop("needs match_key, date, kickoff_gmt, kickoff_utc, home, away, status, commentator_state"); return@mapNotNull null
            }
            if (!seen.add(key)) { o.drop("duplicate match_key, first kept"); return@mapNotNull null }
            val pairs = (o.objs("pairs") ?: emptyList()).mapNotNull { p ->
                val ch = p.str("channel") ?: run { p.drop("pair without channel"); return@mapNotNull null }
                val set = (p.strings("origin_set") ?: emptyList()).mapNotNull { origin(it) }.toSet()
                ChannelPair(ch, p.str("commentator"), p.str("platform"), origin(p.str("origin")), set, p.str("source_label"), p.strings("sources")?.size ?: 0)
            }
            BroadcastRow(
                matchKey = key, date = date, kickoffGmt = gmt, kickoffUtcMs = ko, competitionAr = o.str("competition"), roundAr = o.str("round_ar"),
                home = home, away = away, homeEn = o.str("home_en"), awayEn = o.str("away_en"), homeNameAr = o.str("home_name_ar"), awayNameAr = o.str("away_name_ar"),
                homeSlug = o.str("home_slug"), awaySlug = o.str("away_slug"),
                homeAliases = o.strings("home_aliases") ?: emptyList(), awayAliases = o.strings("away_aliases") ?: emptyList(),
                fotmobMatchId = o.str("fotmob_match_id"), fotmobHomeId = o.str("fotmob_home_id"), fotmobAwayId = o.str("fotmob_away_id"),
                filgoalId = o.str("filgoal_id"), ysMatchId = o.str("ys_match_id"), ysChampionshipId = o.str("ys_championship_id"),
                status = status, commentatorState = commentatorState(cs, pairs.any { it.commentator != null }), commentatorNote = o.str("commentator_note"),
                venueAr = o.str("venue_ar"), refereeAr = o.str("referee_ar"), pairs = pairs,
            )
        }
        return Parsed(out to (root.time("updated_at") ?: root.time("updated")), issues)
    }
}

object ScorersParser {
    /**
     * A goal the source marks "disallowed" is CANCELLED, one flagged unverified is UNCONFIRMED, the rest CONFIRMED.
     * A goal with no scorer name is dropped (the contract needs a name, none is invented). A missing type becomes "unknown".
     */
    fun parse(text: String): Parsed<Pair<List<ScorerMatch>, Long?>> {
        val issues = ArrayList<ParseIssue>()
        val root = try { (Json.parse(text) as? JsonObj)?.let { Obj(it, "$", issues) } } catch (e: JsonException) { issues.add(ParseIssue("$", "invalid JSON: ${e.message}")); null }
            ?: return Parsed(null, issues)
        if ((root.entries()["schema"] as? JsonNum)?.raw != "1") { issues.add(ParseIssue("$.schema", "unsupported schema, expected 1")); return Parsed(null, issues) }
        val rows = root.objs("rows") ?: run { issues.add(ParseIssue("$.rows", "missing")); return Parsed(null, issues) }
        val seen = HashSet<String>()
        val out = rows.mapNotNull { o ->
            val key = o.str("match_key"); val date = o.str("date"); val ko = o.time("kickoff_utc"); val comp = o.str("competition")
            val h = o.str("home_name_ar"); val a = o.str("away_name_ar")
            if (key == null || date == null || ko == null || comp == null || h == null || a == null) { o.drop("needs match_key, date, kickoff_utc, competition, home_name_ar, away_name_ar"); return@mapNotNull null }
            if (!seen.add(key)) { o.drop("duplicate match_key, first kept"); return@mapNotNull null }
            val score = o.arr("final_score")?.map { (it as? JsonNum)?.toIntOrNull() }
            val goals = (o.objs("scorers") ?: emptyList()).mapNotNull { g ->
                val name = g.str("player_name_ar"); val minute = g.int("minute")
                val side = when (g.str("side")) { "home" -> Side.HOME; "away" -> Side.AWAY; else -> Side.UNKNOWN }
                if (name == null || minute == null) { g.drop("goal without scorer name or minute"); return@mapNotNull null }
                val type = g.str("type")
                val state = when { type == "disallowed" -> GoalState.CANCELLED; g.bool("unverified") == true -> GoalState.UNCONFIRMED; else -> GoalState.CONFIRMED }
                Goal(name, side, minute, g.int("added"), type ?: "unknown", null, null, state)
            }
            ScorerMatch(
                matchKey = key, date = date, kickoffUtcMs = ko, competition = comp, homeNameAr = h, awayNameAr = a,
                homeSlug = o.str("home_slug"), awaySlug = o.str("away_slug"), filgoalId = o.str("filgoal_id"),
                scoreHome = score?.getOrNull(0), scoreAway = score?.getOrNull(1), matchStatusAr = null, scorersState = null, goals = goals,
            )
        }
        return Parsed(out to (root.time("updated_at") ?: root.time("updated")), issues)
    }
}

object CardJoin {
    /**
     * One card per broadcast row. Live score and goals are joined by exact match_key only.
     * Goals: the published scorers row when there is one; otherwise, for a match the live lane reports in play,
     * its goal events that name a scorer. The commentator state is shown as of [nowMs].
     */
    fun cards(rows: List<BroadcastRow>, live: List<LiveScore>, scorers: List<ScorerMatch>, ticks: LiveTicks?, tickEvents: Map<String, List<LiveTickEvent>>, nowMs: Long, liveLaneFresh: Boolean = false, center: MatchCenter = MatchCenter()): List<MatchCard> {
        val liveBy = live.associateBy { it.matchKey }
        val tickBy = ticks?.takeIf { !it.paused }?.matches.orEmpty()
        val scBy = scorers.associateBy { it.matchKey }
        return rows.map { r ->
            val goals = goalsOf(scBy[r.matchKey]?.goals, tickEvents[r.matchKey], ticks?.takeIf { !it.paused }?.matches?.get(r.matchKey)?.status)
            MatchCard(
                matchKey = r.matchKey, kickoffUtcMs = r.kickoffUtcMs, competitionAr = r.competitionAr, roundAr = r.roundAr,
                homeNameAr = r.homeNameAr, awayNameAr = r.awayNameAr, homeSlug = r.homeSlug, awaySlug = r.awaySlug,
                homeFotmobId = r.fotmobHomeId, awayFotmobId = r.fotmobAwayId,
                // The crest key comes from match_center.json, which does not carry every fixture; a match it has no row for
                // keeps the ids match_live.json publishes, so a club the crest file knows still gets its crest.
                homeYsId = center.teamIds[r.matchKey]?.home ?: liveBy[r.matchKey]?.ysHomeTeamId,
                awayYsId = center.teamIds[r.matchKey]?.away ?: liveBy[r.matchKey]?.ysAwayTeamId,
                live = fresherOf(liveBy[r.matchKey], tickBy[r.matchKey], liveLaneFresh), goals = withFaces(goals, center.goals[r.matchKey]), pairs = r.pairs,
                commentatorState = r.commentatorState.shownAt(r.kickoffUtcMs, nowMs), commentatorNote = r.commentatorNote, sourceStatus = r.status,
            )
        }.sortedWith(compareBy({ it.kickoffUtcMs }, { it.matchKey }))
    }

    /**
     * The goals of one match: the published scorers row, unless the live lane (for a match it reports in play or just
     * finished) lists more goals than that row does. The published file lags the match, and an empty scorers row used to
     * hide the lane's goals completely. A lane goal whose scorer is not named yet is kept with an empty name, so the page
     * shows the goal and its minute and says the name is not available, instead of showing fewer goals than the score.
     */
    fun goalsOf(published: List<Goal>?, events: List<LiveTickEvent>?, laneStatus: String?): List<Goal> {
        val base = published ?: emptyList()
        val laneOn = laneStatus == "LIVE" || laneStatus == "HT" || laneStatus == "FT"
        if (!laneOn || events.isNullOrEmpty()) return base
        val lane = events.filter { it.type == "goal" && it.minute != null }
            .map { Goal(it.playerNameAr ?: "", it.side, it.minute!!, null, "unknown", null, null, it.state, it.stateAr, it.cancelledAtMs, assistAr = it.assistNameAr) }
        fun live(l: List<Goal>) = l.count { it.state != GoalState.CANCELLED }
        return if (live(lane) > live(base)) lane else base
    }

    /**
     * The scorers' faces and the kind of each goal, from match_center's own scorers block.
     *
     * The side and the minute come first, because those two are the same fact in both files. The name is a spelling, and
     * the two files are written by two different reads of two different sites: a name that differs by one letter used to
     * lose the face and the goal's kind silently. So a row at the same side and minute takes the goal when it prints the
     * same name, and also when it is the only row at that side and minute. When two rows share a minute and neither
     * prints the name, nothing is taken: a photo on the wrong row is worse than no photo.
     */
    internal fun withFaces(goals: List<Goal>, center: List<CenterGoal>?): List<Goal> {
        if (center.isNullOrEmpty() || goals.isEmpty()) return goals
        return goals.map { g ->
            val c = if (g.side == Side.UNKNOWN) null else {
                val atSideAndMinute = center.filter { it.home == (g.side == Side.HOME) && it.minute == g.minute }
                atSideAndMinute.firstOrNull { it.player == g.playerNameAr } ?: atSideAndMinute.singleOrNull()
            }
            if (c == null) g else g.copy(type = goalKind(c.type) ?: g.type, scorerImage = c.photo ?: g.scorerImage)
        }
    }

    /** match_center prints the kind as penalty_goal and own_goal; the details page reads "penalty" and "own_goal". */
    private fun goalKind(t: String?): String? = when (t) { null -> null; "penalty_goal" -> "penalty"; else -> t }

    /**
     * The live row the card shows: the live lane's own clock and score when that read came from the worker and the row is
     * not itself stale, because the lane polls in seconds while the repo copy of match_live.json lags by minutes.
     *
     * Otherwise match_live's row is kept, with its clock marked stale whenever the lane has no fresh word for the match:
     * the score may be minutes old, and every screen already treats minuteStale as "behind" (details prints متأخر, the
     * home and the all-matches list withhold the printed minute) rather than passing an old clock off as the current one.
     */
    fun fresherOf(matchLive: LiveScore?, lane: LiveTickMatch?, liveLaneFresh: Boolean): LiveScore? {
        if (matchLive == null) return null
        val inPlay = matchLive.status == LiveStatus.LIVE
        if (lane == null || !liveLaneFresh || lane.stale) return if (inPlay) matchLive.copy(minuteStale = true) else matchLive
        val live = lane.status == "LIVE" || lane.status == "HT"
        val ended = lane.status == "FT"
        if (!live && !ended) return matchLive
        val score = laneScore(lane, matchLive, overwrite = ended)
        val withScore = matchLive.copy(
            scoreHome = score?.first ?: matchLive.scoreHome,
            scoreAway = score?.second ?: matchLive.scoreAway,
        )
        // A lane that says the match is over ends the card: the file's own row can still read live an hour later, and a
        // card stuck at مباشر on a match that ended is the same lie as a card with no score.
        return if (ended) withScore.copy(status = LiveStatus.FINISHED, minute = null, minuteStale = false)
        else withScore.copy(
            status = LiveStatus.LIVE,
            minute = lane.minuteText ?: lane.minute?.let { "$it'" } ?: matchLive.minute,
            minuteStale = false,
        )
    }

    /**
     * The lane's goal count for this match, when it may be shown. The row is keyed by the same match_key as match_live, so
     * home_goals is the key's home side and there is no side to guess: that was the one reason the count used to be
     * thrown away, and it does not hold for these two fields. Checked against the published file on 2026-12-05: seven
     * live rows, every home count on the file's home side.
     *
     * A confirmed count is fresher than the repo copy, so it replaces it. A single-source count fills a hole, and at full
     * time it also replaces the file's number, because the file's row is then a snapshot of a match that has ended. A
     * disputed or empty count is never shown at all. This is what stops a card sitting at مباشر with no score when
     * match_live.json has not been republished since before kickoff: the lane knew the score minutes before the file did.
     */
    private fun laneScore(lane: LiveTickMatch, matchLive: LiveScore, overwrite: Boolean): Pair<Int, Int>? {
        val home = lane.homeGoals ?: return null
        val away = lane.awayGoals ?: return null
        return when (lane.scoreConfidence) {
            "confirmed" -> home to away
            "single" -> if (overwrite || matchLive.scoreHome == null || matchLive.scoreAway == null) home to away else null
            else -> null
        }
    }

    /** Groups cards by local calendar day (yyyy-MM-dd) in [zone], days ascending. */
    fun days(cards: List<MatchCard>, zone: TimeZone): List<MatchDay> =
        cards.groupBy { IsoTime.format(it.kickoffUtcMs + zone.getOffset(it.kickoffUtcMs)).substring(0, 10) }
            .toSortedMap().map { (d, c) -> MatchDay(d, c) }
}
