package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.BroadcastRow
import com.uobidah.madridtv.contracts.ChannelPair
import com.uobidah.madridtv.contracts.FixtureIdentity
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
            // A match is its two clubs, its day and its kickoff. The commentator's state, the publisher's channel source
            // status and the kickoff's display string are details about the broadcast: a row missing one of them is
            // still a match, and dropping the whole row for them hid 17 of the 67 rows published for 2026-12-06. They
            // are left empty and never invented - an empty status is not "finished".
            // kickoff_gmt and kickoff_utc say the same instant in two forms, so either one carries the row. Measured on
            // the published file: of the 367 rows carrying both, 365 have kickoff_gmt exactly equal to the UTC clock of
            // kickoff_utc. So the missing one is computed from the other, and a row carrying neither keeps 0, which
            // every reader already treats as "kickoff not known".
            if (key == null || date == null || home == null || away == null) {
                o.drop("needs match_key, date, home, away"); return@mapNotNull null
            }
            val koResolved = ko ?: gmt?.let { g ->
                val parts = g.split(":")
                val h = parts.getOrNull(0)?.toIntOrNull()
                val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
                if (h == null) null else runCatching {
                    java.time.LocalDate.parse(date).atTime(h, m).toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
                }.getOrNull()
            } ?: 0L
            val gmtResolved = gmt ?: if (koResolved > 0) {
                java.time.Instant.ofEpochMilli(koResolved).atZone(java.time.ZoneOffset.UTC).toLocalTime()
                    .let { "%02d:%02d".format(it.hour, it.minute) }
            } else ""
            if (!seen.add(key)) { o.drop("duplicate match_key, first kept"); return@mapNotNull null }
            val pairs = (o.objs("pairs") ?: emptyList()).mapNotNull pair@{ p ->
                val ch = p.str("channel") ?: run { p.drop("pair without channel"); return@pair null }
                val set = (p.strings("origin_set") ?: emptyList()).mapNotNull { origin(it) }.toSet()
                ChannelPair(ch, p.str("commentator"), p.str("platform"), origin(p.str("origin")), set, p.str("source_label"), p.strings("sources")?.size ?: 0)
            }
            BroadcastRow(
                matchKey = key, date = date, kickoffGmt = gmtResolved, kickoffUtcMs = koResolved, competitionAr = o.str("competition"), roundAr = o.str("round_ar"),
                home = home, away = away, homeEn = o.str("home_en"), awayEn = o.str("away_en"), // A row can carry an empty home_name_ar / away_name_ar while "home" / "away" hold the club name. Leaving the
                // Arabic name blank makes every reader fall back to "الفريق" / "الضيف" on a match it could name, so the
                // row's own "home" / "away" fills the gap. A present home_name_ar always wins.
                homeNameAr = o.str("home_name_ar")?.takeIf { it.isNotBlank() } ?: home,
                awayNameAr = o.str("away_name_ar")?.takeIf { it.isNotBlank() } ?: away,
                homeSlug = o.str("home_slug"), awaySlug = o.str("away_slug"),
                homeAliases = o.strings("home_aliases") ?: emptyList(), awayAliases = o.strings("away_aliases") ?: emptyList(),
                fotmobMatchId = o.str("fotmob_match_id"), fotmobHomeId = o.str("fotmob_home_id"), fotmobAwayId = o.str("fotmob_away_id"),
                filgoalId = o.str("filgoal_id"), ysMatchId = o.str("ys_match_id"), ysChampionshipId = o.str("ys_championship_id"),
                status = status ?: "", commentatorState = commentatorState(cs, pairs.any { it.commentator != null }), commentatorNote = o.str("commentator_note"),
                venueAr = o.str("venue_ar"), refereeAr = o.str("referee_ar"),
                // Only an https URL is a crest; anything else on the row is not a picture and is read as absent.
                homeCrest = o.str("home_crest")?.takeIf { it.startsWith("https://") },
                awayCrest = o.str("away_crest")?.takeIf { it.startsWith("https://") },
                statusAr = o.str("status_ar")?.takeIf { it.isNotBlank() },
                stateDefault = o.str("state_default")?.takeIf { it.isNotBlank() },
                legacyKeys = o.strings("legacy_keys") ?: emptyList(),
                pairs = pairs,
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
            val goals = (o.objs("scorers") ?: emptyList()).mapNotNull goal@{ g ->
                val name = g.str("player_name_ar"); val minute = g.int("minute")
                val side = when (g.str("side")) { "home" -> Side.HOME; "away" -> Side.AWAY; else -> Side.UNKNOWN }
                if (name == null || minute == null) { g.drop("goal without scorer name or minute"); return@goal null }
                val type = g.str("type")
                val state = when { type == "disallowed" -> GoalState.CANCELLED; g.bool("unverified") == true -> GoalState.UNCONFIRMED; else -> GoalState.CONFIRMED }
                Goal(name, side, minute, g.int("added"), type ?: "unknown", null, null, state)
            }
            ScorerMatch(
                matchKey = key, date = date, kickoffUtcMs = ko, competition = comp, homeNameAr = h, awayNameAr = a,
                homeSlug = o.str("home_slug"), awaySlug = o.str("away_slug"), filgoalId = o.str("filgoal_id"),
                ysMatchId = o.str("ys_match_id"),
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
        // The two files write match_key differently and share no key at all, so the identity is the join: the date and
        // the two club ids. The string key stays first, for a feed that ever goes back to one shape.
        val liveByIdentity = live.mapNotNull { l ->
            FixtureIdentity.ofLive(l.date, l.ysHomeTeamId, l.ysAwayTeamId)?.let { it to l }
        }.toMap()
        val tickBy = ticks?.takeIf { !it.paused }?.matches.orEmpty()
        val scBy = scorers.associateBy { it.matchKey }
        // The scorer file names a match by its own key, and the card names it by match_channels'. Both carry the
        // ysscores match id, so a card whose key misses takes the one scorer row with its id - never a row chosen by
        // name, and never when two rows claim the same id.
        val scByYs = scorers.filter { it.ysMatchId != null }.groupBy { it.ysMatchId!! }
        return rows.map { r ->
            val goals = (scBy[r.matchKey] ?: r.ysMatchId?.let { scByYs[it]?.singleOrNull() })?.goals ?: run {
                val inPlay = ticks?.takeIf { !it.paused }?.matches?.get(r.matchKey)?.status.let { it == "LIVE" || it == "HT" }
                if (!inPlay) emptyList() else (tickEvents[r.matchKey] ?: emptyList()).filter { it.type == "goal" && it.playerNameAr != null && it.minute != null }
                    .map { Goal(it.playerNameAr!!, it.side, it.minute!!, null, "unknown", null, null, it.state, it.stateAr, it.cancelledAtMs) }
            }
            MatchCard(
                matchKey = r.matchKey, kickoffUtcMs = r.kickoffUtcMs, competitionAr = r.competitionAr, roundAr = r.roundAr,
                homeNameAr = r.homeNameAr, awayNameAr = r.awayNameAr, homeSlug = r.homeSlug, awaySlug = r.awaySlug,
                homeFotmobId = r.fotmobHomeId, awayFotmobId = r.fotmobAwayId,
                homeYsId = center.teamIds[r.matchKey]?.home, awayYsId = center.teamIds[r.matchKey]?.away,
                homeCrest = r.homeCrest, awayCrest = r.awayCrest,
                statusAr = r.statusAr, stateDefault = r.stateDefault,
                legacyKeys = r.legacyKeys,
                fotmobMatchId = r.fotmobMatchId, ysMatchId = r.ysMatchId,
                live = fresherOf(
                    liveBy[r.matchKey] ?: liveByIdentity[FixtureIdentity.ofKey(r.matchKey, r.date)],
                    tickBy[r.matchKey], liveLaneFresh
                ), goals = withFaces(goals, center.goals[r.matchKey]), pairs = r.pairs,
                commentatorState = r.commentatorState.shownAt(r.kickoffUtcMs, nowMs), commentatorNote = r.commentatorNote, sourceStatus = r.status,
            )
        }.sortedWith(compareBy({ it.kickoffUtcMs }, { it.matchKey }))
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
     * The live row the card shows: the live lane's own clock when that read came from the worker and the row is not
     * itself stale, because the lane polls in seconds while the repo copy of match_live.json lags by minutes.
     *
     * Otherwise match_live's row is kept, with its clock marked stale whenever the lane has no fresh word for the match:
     * the score may be minutes old, and every screen already treats minuteStale as "behind" (details prints متأخر, the
     * home and the all-matches list withhold the printed minute) rather than passing an old clock off as the current one.
     * The score never comes from the lane: match_live.score is the single source, and the lane has no team identity of
     * its own, so taking its goal count is how a card ends up showing a number on the wrong side.
     */
    fun fresherOf(matchLive: LiveScore?, lane: LiveTickMatch?, liveLaneFresh: Boolean): LiveScore? {
        if (matchLive == null) return null
        val inPlay = matchLive.status == LiveStatus.LIVE
        if (lane == null || !liveLaneFresh || lane.stale) return if (inPlay) matchLive.copy(minuteStale = true) else matchLive
        if (lane.status != "LIVE" && lane.status != "HT") return matchLive
        return matchLive.copy(
            status = LiveStatus.LIVE,
            minute = lane.minuteText ?: lane.minute?.let { "$it'" } ?: matchLive.minute,
            minuteStale = false,
        )
    }

    /** Groups cards by local calendar day (yyyy-MM-dd) in [zone], days ascending. */
    fun days(cards: List<MatchCard>, zone: TimeZone): List<MatchDay> =
        cards.groupBy { IsoTime.format(it.kickoffUtcMs + zone.getOffset(it.kickoffUtcMs)).substring(0, 10) }
            .toSortedMap().map { (d, c) -> MatchDay(d, c) }
}
