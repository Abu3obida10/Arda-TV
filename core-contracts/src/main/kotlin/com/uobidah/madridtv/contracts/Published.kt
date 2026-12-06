package com.uobidah.madridtv.contracts

/** DTOs that mirror the published files one to one. Every property maps to a real field, see FieldMap. All immutable. */

enum class Origin { YS, TELEGRAM, OTHER }
enum class CommentatorState {
    ANNOUNCED,
    NOT_ANNOUNCED_YET,
    NO_BROADCAST_INFO,
    UNKNOWN;

    /**
     * The state as it may be shown at [nowMs]. The file's value is computed when the file is built, so it goes
     * stale the moment kickoff passes: "not announced yet" on a match that has started is a claim nobody can
     * still make, and it disappears rather than sitting there. The file itself is never rewritten.
     */
    fun shownAt(kickoffUtcMs: Long, nowMs: Long): CommentatorState =
        if (this == NOT_ANNOUNCED_YET && kickoffUtcMs > 0 && kickoffUtcMs <= nowMs) UNKNOWN else this
}
enum class LiveStatus { NOT_STARTED, LIVE, FINISHED, DELAYED, UNKNOWN }
enum class Side { HOME, AWAY, UNKNOWN }

/** match_channels.json matches[].pairs[]. Shown as published: never merged across origins. */
data class ChannelPair(
    val channel: String,
    val commentator: String?,
    val platform: String?,
    val origin: Origin?,
    val originSet: Set<Origin>,
    val sourceLabel: String?,
    /** Number of entries in the pair's sources list. */
    val sourceCount: Int
)

/** match_channels.json matches[]. */
data class BroadcastRow(
    val matchKey: String,
    val date: String,
    val kickoffGmt: String,
    val kickoffUtcMs: Long,
    val competitionAr: String?,
    val roundAr: String?,
    val home: String,
    val away: String,
    val homeEn: String?,
    val awayEn: String?,
    val homeNameAr: String?,
    val awayNameAr: String?,
    val homeSlug: String?,
    val awaySlug: String?,
    val homeAliases: List<String>,
    val awayAliases: List<String>,
    val fotmobMatchId: String?,
    val fotmobHomeId: String?,
    val fotmobAwayId: String?,
    val filgoalId: String?,
    val ysMatchId: String?,
    val ysChampionshipId: String?,
    val status: String,
    val commentatorState: CommentatorState,
    val commentatorNote: String?,
    val venueAr: String?,
    val refereeAr: String?,
    /**
     * The crest the publisher puts on this fixture itself, per side. It is the first thing the app draws: a club's own
     * badge, published on the row, needs no join and no guess. Null when the row does not carry one.
     */
    val homeCrest: String? = null,
    val awayCrest: String? = null,
    /**
     * The publisher's own Arabic sentence about the row's channel sourcing ("الموعد مؤكد من مصدرين", "لم يُعلن بعد") and
     * its default state for a fixture the live lane does not carry. Printed as published; never derived in the app.
     */
    val statusAr: String? = null,
    val stateDefault: String? = null,
    /**
     * The keys this fixture is also published under. The stats file names most matches by one of these, not by
     * match_key, so a reader that looks up the current key alone finds no stats at all.
     */
    val legacyKeys: List<String> = emptyList(),
    val pairs: List<ChannelPair>
) {
    /** Every name this side is known by (join input). Computed, not a field. */
    val homeNames: List<String> get() = (listOfNotNull(home, homeEn, homeNameAr) + homeAliases).distinct()
    val awayNames: List<String> get() = (listOfNotNull(away, awayEn, awayNameAr) + awayAliases).distinct()
}

/** match_live.json rows[]. Join key is matchKey, exact. */
data class LiveScore(
    val matchKey: String,
    val ysMatchId: String?,
    val date: String,
    val kickoffUtcMs: Long,
    val homeAr: String,
    val awayAr: String,
    val competitionAr: String?,
    val status: LiveStatus,
    /** Minute text as the source prints it (Arabic), null when not live. */
    val minute: String?,
    val scoreHome: Int?,
    val scoreAway: Int?,
    val stadiumAr: String?,
    val refereeAr: String?,
    val channelAr: String?,
    val commentatorAr: String?,
    /** Source agreement label, as published (two_source_agree and friends). */
    val state: String,
    val sourceUrl: String?,
    val readAtMs: Long,
    /** The source still prints a period the match has already left. The printed minute is withheld. */
    val minuteStale: Boolean = false,
    /** The status word as the source printed it ("postponed", "delayed"), kept beside the enum because the enum
     *  folds both into UNKNOWN and the card has to tell a postponed match from one waiting for its kickoff. */
    val statusRaw: String? = null,
    /**
     * The ysscores club ids the live row names, when it names them. This is the identity two published files can be
     * joined on: their match_key strings are written in different shapes and share no key at all, while (date, home,
     * away) is the same fact in both.
     */
    val ysHomeTeamId: String? = null,
    val ysAwayTeamId: String? = null
)

/**
 * A fixture's identity as both published files can state it: the date and the two ysscores club ids. Never a name and
 * never a match_key string - the two files write those differently, and a join on either is a guess.
 */
data class FixtureIdentity(val date: String, val homeId: String, val awayId: String) {
    companion object {
        /** The identity a match_key states, when it states one: `2026-11-29|01:30|ys:867280|ys:1427963`. */
        fun ofKey(matchKey: String?, date: String?): FixtureIdentity? {
            if (matchKey == null || date == null) return null
            val parts = matchKey.split('|')
            if (parts.size < 4) return null
            val home = parts[2].removePrefix("ys:").takeIf { parts[2].startsWith("ys:") && it.isNotEmpty() } ?: return null
            val away = parts[3].removePrefix("ys:").takeIf { parts[3].startsWith("ys:") && it.isNotEmpty() } ?: return null
            return FixtureIdentity(date, home, away)
        }

        /** The identity a live row states, when it names both clubs. */
        fun ofLive(date: String?, homeId: String?, awayId: String?): FixtureIdentity? {
            if (date == null || homeId == null || awayId == null) return null
            if (homeId.isEmpty() || awayId.isEmpty()) return null
            return FixtureIdentity(date, homeId, awayId)
        }
    }
}

/** ys_cards.json rows[].channels[]. */
data class YsChannel(val channel: String, val commentator: String?)

/** ys_cards.json rows[].studio. */
data class YsStudio(val presenter: String?, val analysts: List<String>, val src: String?)

/** ys_cards.json rows[]. */
data class YsCardRow(
    val id: String,
    val kickoffUtcMs: Long,
    val homeAr: String,
    val awayAr: String,
    val channels: List<YsChannel>,
    val fetchedAtMs: Long,
    val referee: String?,
    val stadium: String?,
    val championshipId: String?,
    val competition: String?,
    val round: String?,
    val studio: YsStudio?
)

/** ds_cards.json matches[]. */
data class DsCardRow(
    val date: String,
    val kickoffGmt: String,
    val kickoffUtcMs: Long,
    val competition: String,
    val home: String,
    val away: String,
    val channel: String,
    val commentator: String?,
    val postedAtMs: Long?
)

/** ds_tables.json matches[]. Old rule kept: only confidence == clear is usable by joins (see DsJoin). */
data class DsTableRow(
    val date: String,
    val kickoffGmt: String,
    val kickoffUtcMs: Long,
    val league: String,
    val homeAr: String,
    val awayAr: String,
    val home: String?,
    val away: String?,
    val channel: String?,
    val commentator: String?,
    val confidence: String,
    val note: String?,
    val source: String,
    val sourceMsg: String,
    val sourceUrl: String,
    val postedAtMs: Long
)

/** sat_feeds.json matches[].channels[].satellites[]. */
data class SatTransponder(
    val satellite: String,
    val position: String,
    val frequencyMhz: Int,
    val polarity: String,
    val symbolRate: Int,
    val narrowBeam: Boolean?
)

/** sat_feeds.json matches[].channels[]. */
data class SatChannel(
    val channel: String,
    val commentator: String?,
    val country: String?,
    val onlineOrNoSatelliteStated: Boolean?,
    val satellites: List<SatTransponder>
)

/** sat_feeds.json matches[]. matchKey is null when the publisher could not pair it to exactly one row. */
data class SatFeedMatch(
    val kickoffUtcMs: Long,
    val competition: String,
    val homeEn: String,
    val awayEn: String,
    val homeAr: String,
    val awayAr: String,
    val matchKey: String?,
    val homeSlug: String?,
    val awaySlug: String?,
    val channels: List<SatChannel>
)

/** frequencies.json rows[]. freq and sr are strings in the file; freqMhz/symbolRate are null when not numeric. */
data class FrequencyRow(
    val sat: String,
    val name: String,
    val freqMhz: Int?,
    val pol: String,
    val symbolRate: Int?
)

/** Confirmation state of a goal, as published in live_ticks.json events[].state. */
enum class GoalState { CONFIRMED, UNCONFIRMED, CANCELLED }

/** match_scorers.json rows[].scorers[]. State fields come from live_ticks.json, confirmed by default. */
data class Goal(
    val playerNameAr: String,
    val side: Side,
    val minute: Int,
    val added: Int?,
    val type: String,
    val playerIdFilgoal: String?,
    val teamIdFilgoal: String?,
    val state: GoalState = GoalState.CONFIRMED,
    /** The published Arabic label of the state (state_ar), when the feed sends one. */
    val stateAr: String? = null,
    val cancelledAtMs: Long? = null,
    /** goals[].scorer_image URL as published, null when the feed gives none. Absent is unknown, never a placeholder name. */
    val scorerImage: String? = null,
    /** goals[].assist_ar, assist_id and assist_image. All null when the goal has no assist (the keys are absent in the feed). */
    val assistAr: String? = null,
    val assistId: String? = null,
    val assistImage: String? = null
)

/**
 * live_ticks.json matches[<match_key>]: the in-play row for one match, as the live lane publishes it.
 *
 * In-play only, and deliberately scoreless: match_live.score is the single source for a score on every screen, and the
 * lane supplies the clock and the events. A goal count here would be a second answer to the same question, which is how
 * a card and the ticker end up disagreeing, so a caller that wants goals counts the goal events instead.
 * [minute] is null until the lane publishes a clock on the match object.
 */
data class LiveTickMatch(
    val matchKey: String,
    /** NS | LIVE | HT | FT, as the lane writes it. */
    val status: String,
    /** Live but no source data for 180 s: the card says متأخر, and the clock is withheld rather than shown as current. */
    val stale: Boolean,
    /** Lone goals inside the 4 s hold: counted by the lane, deliberately not yet in the score or the events. */
    val heldEvents: Int,
    /** The clock in minutes as the lane publishes it, null when the source gives none or the match is not in play. */
    val minute: Int?,
    /** 365's own display of the clock (61' or HT), null on the same rows minute is null on. */
    val minuteText: String?,
    /** When the lane read that clock. One poll old, so a fresh score and a fresh clock arrive together. */
    val minuteAt: Long?,
    /** The source's raw period text (1st Half, 2nd Half, Extra Time), null when it gives none. */
    val statusText: String? = null
)

/** live_ticks.json as a whole: the rows plus the two file-level facts that decide whether they may be used. */
data class LiveTicks(
    /** Between fixture windows: the rows are last pass's leftovers and nothing may be taken from them. */
    val paused: Boolean,
    val matches: Map<String, LiveTickMatch>
)

/** live_ticks.json matches[].events[]: one timeline event with its confirmation state. */
data class LiveTickEvent(
    val matchKey: String,
    val type: String,
    val minute: Int?,
    val side: Side,
    val playerNameAr: String?,
    val state: GoalState,
    val stateAr: String?,
    val cancelledAtMs: Long?
)

/** match_scorers.json rows[]. Empty goals means none known, never guessed. */
data class ScorerMatch(
    val matchKey: String,
    val date: String,
    val kickoffUtcMs: Long,
    val competition: String,
    val homeNameAr: String,
    val awayNameAr: String,
    val homeSlug: String?,
    val awaySlug: String?,
    val filgoalId: String?,
    /** The ysscores match id. It is the one id this file and match_channels both carry, so goals are joined on it. */
    val ysMatchId: String? = null,
    val scoreHome: Int?,
    val scoreAway: Int?,
    val matchStatusAr: String?,
    val scorersState: String?,
    val goals: List<Goal>
)

/** ys_lineups.json rows[].home|away.starters|bench|absent[]. */
data class LineupPlayer(
    val name: String,
    val slug: String?,
    val number: Int?,
    val pos: String?,
    val reason: String?
)

data class TeamLineup(
    val formation: String?,
    val coach: String?,
    val starters: List<LineupPlayer>,
    val bench: List<LineupPlayer>,
    val absent: List<LineupPlayer>
)

/** ys_lineups.json rows[]. home or away is null when the source had no lineup yet. */
data class LineupRow(
    val id: String,
    val kickoffUtcMs: Long,
    val homeName: String,
    val awayName: String,
    val home: TeamLineup?,
    val away: TeamLineup?
)

/** leagues.json leagues[] (FotMob league ids). */
data class League(val id: Int, val name: String)

/** ys_names.json teams: FotMob English name to YSscores Arabic name. */
data class YsNameTable(val teams: Map<String, String>)

/** match_stats.json matches[].stats[]. Values arrive as numbers or as printed strings (xG), so both are kept raw. */
data class StatRow(
    val key: String,
    val labelAr: String?,
    val home: Double?,
    val away: Double?,
    /** The value exactly as the feed printed it (for example "14 (70%)"), null when absent. Show this when home/away cannot hold it. */
    val homeText: String? = null,
    val awayText: String? = null,
    /** How many sources agree, as the collector prints it. UNKNOWN when the row carries none. */
    val status: StatStatus = StatStatus.UNKNOWN
)

/** match_stats.json stats[].status: verified (two sources agree), single-source, conflict (sources disagree). */
enum class StatStatus {
    VERIFIED, SINGLE_SOURCE, CONFLICT, UNKNOWN;

    companion object {
        fun parse(raw: String?): StatStatus = when (raw?.trim()?.lowercase()) {
            "verified" -> VERIFIED
            "single-source" -> SINGLE_SOURCE
            "conflict" -> CONFLICT
            else -> UNKNOWN
        }
    }
}

/** match_stats.json matches[].h2h.meetings[]: one previous meeting, as the source prints it. */
data class H2hMeeting(
    val dateUtc: String,
    val competition: String?,
    val home: String?,
    val away: String?,
    val homeGoals: Int?,
    val awayGoals: Int?
)

/** What match_stats.json carries for one fixture: its stats rows and its previous meetings. */
data class MatchStatsEntry(
    /** The collector's state for this fixture. UNKNOWN when the file prints none or a value we do not know. */
    val state: StatsState = StatsState.UNKNOWN,
    val stats: List<StatRow> = emptyList(),
    val h2h: List<H2hMeeting> = emptyList(),
    val teamInfo: TeamInfoPair? = null,
    /**
     * The FotMob match id this row was published with. The stats file names most matches by a key no other file uses
     * any more, and this id is the one exact value both it and match_channels carry.
     */
    val fotmobMatchId: String? = null
)

/** One side of match_stats.json matches[].teamInfo: what the source publishes about the team itself. */
data class TeamSideInfo(
    val name: String?,
    val nameLatin: String?,
    val topScorer: PlayerStat?,
    val assistsLeader: PlayerStat?,
    val table: TeamTable?,
    val form: List<FormEntry>,
    val rating: TeamRating?,
    val goalsPerMatch: Double?,
    val goalsConcededPerMatch: Double?
)

/** A player line: the name as published plus, when it differs, the Latin full name. */
data class PlayerStat(val player: String?, val playerLatin: String?, val value: Int?)

/** The team's primary-league table row, with the competition it belongs to. */
data class TeamTable(
    val competition: String?,
    val competitionLatin: String?,
    val position: Int?,
    val points: Int?,
    val played: Int?,
    val goalDifference: Int?
)

data class FormEntry(val result: String?, val score: String?)

/** FotMob's average of player ratings with its rank. Not a power ranking: the source does not say the pool size. */
data class TeamRating(val value: Double?, val rank: Int?, val competition: String?)

data class TeamInfoPair(val home: TeamSideInfo?, val away: TeamSideInfo?)

/** match_stats.json matches[].state, exactly the values the collector prints. */
enum class StatsState {
    LIVE, FINISHED, NOT_STARTED, YS_ONLY, NO_FOTMOB_ID, FOTMOB_UNREADABLE, UNKNOWN;

    companion object {
        fun parse(raw: String?): StatsState = when (raw?.trim()?.lowercase()) {
            "live" -> LIVE
            "finished" -> FINISHED
            "not_started" -> NOT_STARTED
            "ys_only" -> YS_ONLY
            "no_fotmob_id" -> NO_FOTMOB_ID
            "fotmob_unreadable" -> FOTMOB_UNREADABLE
            else -> UNKNOWN
        }
    }
}
