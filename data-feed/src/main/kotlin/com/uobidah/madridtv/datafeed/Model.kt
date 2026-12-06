package com.uobidah.madridtv.datafeed

/**
 * Every optional value is null when the source does not give it. Nothing is defaulted to 0, "" or false.
 * Times are epoch milliseconds (UTC) so the module runs on any Android API level.
 */
enum class MatchStatus { NotStarted, Live, Finished, Delayed, Unknown }

data class DisputedChannel(val channel: String?, val source: String?, val role: String?)
data class OpponentConflict(val valueUsed: String?, val conflictingValue: String?, val conflictingSource: String?, val resolution: String?)

/** One row of match_live.json. */
data class LiveMatch(
    val matchKey: String,
    val ysMatchId: String?,
    val date: String?,
    val kickoffUtcMs: Long?,
    val homeAr: String,
    val awayAr: String,
    val competitionAr: String?,
    val roundAr: String?,
    val status: MatchStatus,
    val statusRaw: String,
    val minuteText: String?,
    val scoreHome: Int?,
    val scoreAway: Int?,
    val stadiumAr: String?,
    val refereeAr: String?,
    val channelAr: String?,
    val commentatorAr: String?,
    val channelDisputed: List<DisputedChannel>?,
    val opponentConflict: OpponentConflict?,
    val state: String?,
    val kickoffState: String?,
    val statusNote: String?,
    val note: String?,
    val ysHomeTeamId: Int?,
    val ysAwayTeamId: Int?,
    val readAtUtcMs: Long?,
    val sourceUrl: String?,
)

enum class RawSide { Home, Away, Unknown }

data class TickEvent(
    val seq: Int?,
    val type: String,
    val minute: Int?,
    val side: RawSide,
    val player: String?,
    val id: String?,
    val sources: List<String>,
    val firstSeenUtcMs: Long?,
    val state: String?,
    val stateAr: String?,
    val cancelledAtUtcMs: Long?,
    val note: String?,
    val playerName: String? = null,
    val assistName: String? = null,
) { val isCancelled: Boolean get() = cancelledAtUtcMs != null || state == "cancelled" }

/** One entry of live_ticks.json "matches", keyed by match_key. */
data class LiveTick(
    val matchKey: String,
    val statusRaw: String?,
    val statusText: String?,
    val statusSource: String?,
    val minute: Int?,
    val minuteText: String?,
    val minuteAtUtcMs: Long?,
    val homeGoals: Int?,
    val awayGoals: Int?,
    val confidenceScore: String?,
    val confidenceBaseline: String?,
    val coveredBy: Map<String, String>,
    val heldEvents: Int?,
    val lastEventSeq: Int?,
    val stale: Boolean?,
    val events: List<TickEvent>,
) {
    val isLive: Boolean get() = statusRaw == "LIVE"
    val isFinished: Boolean get() = statusRaw == "FT"
}

data class LiveTickFeed(val generatedUtcMs: Long?, val staleMs: Long?, val paused: Boolean?, val updatedAtUtcMs: Long?, val matches: List<LiveTick>)

/** A stat value exactly as the source prints it: an integer or text such as "34%" or an xG string. */
sealed class StatValue {
    data class Num(val value: Int) : StatValue()
    data class Text(val value: String) : StatValue()
    fun display(): String = when (this) { is Num -> value.toString(); is Text -> value }
}

data class StatSource(val source: String?, val url: String?, val readAtUtcMs: Long?, val home: StatValue?, val away: StatValue?)
data class RawStatRow(
    val key: String,
    val labelAr: String?,
    val core: Boolean?,
    val status: String?,
    val home: StatValue,
    val away: StatValue,
    val valueFrom: String?,
    val disagreement: Boolean?,
    val sources: List<StatSource>,
)

data class H2HMeeting(
    val dateUtcMs: Long?, val competition: String?, val home: String?, val away: String?,
    val homeGoals: Int?, val awayGoals: Int?, val score: String?, val statusNote: String?,
)
data class H2H(val count: Int?, val meetings: List<H2HMeeting>)

data class TableRow(val competition: String?, val position: Int?, val points: Int?, val played: Int?, val wins: Int?, val draws: Int?, val losses: Int?, val goalDifference: Int?, val goalsFor: Int?, val goalsAgainst: Int?)
data class PlayerLeader(val player: String?, val playerId: Int?, val count: Int?, val competition: String?)
data class RawFormEntry(val result: String?, val score: String?, val dateUtcMs: Long?, val home: String?, val away: String?)
data class Rated(val value: Double?, val rank: Int?, val competition: String?)
data class TeamInfo(
    val teamId: String?, val name: String?, val nameLatin: String?,
    val table: TableRow?, val topScorer: PlayerLeader?, val assistsLeader: PlayerLeader?,
    val formLast5: List<RawFormEntry>?, val teamRating: Rated?, val goalsPerMatch: Double?, val goalsConcededPerMatch: Double?,
)

data class MatchStats(
    val matchKey: String,
    val kickoffUtcMs: Long?,
    val homeNameAr: String?,
    val awayNameAr: String?,
    val fotmobMatchId: String?,
    val state: String?,
    val coverageWindow: String?,
    val carriedFromPreviousPublish: Boolean?,
    val stats: List<RawStatRow>,
    val h2h: H2H?,
    val home: TeamInfo?,
    val away: TeamInfo?,
) { fun stat(key: String): RawStatRow? = stats.firstOrNull { it.key == key } }

data class MatchStatsFeed(val updatedAtUtcMs: Long?, val matches: List<MatchStats>, val unkeyedFixtures: List<String>)

data class FavoritePair(val channel: String?, val commentator: String?, val platform: String?)
data class FavoriteFixture(
    /** Canonical key, date|HH:mm|home-slug|away-slug, as the schedule owner writes it. */
    val matchKey: String,
    /** Slugs exactly as published. The schedule owner writes "unknown" when it has none; that is passed through, never replaced. */
    val homeSlug: String,
    val awaySlug: String,
    val legacyMatchKeyAr: String?,
    val slugSource: String?,
    val date: String?,
    val kickoffUtcMs: Long?,
    val competition: String?,
    val home: String,
    val away: String,
    val team: String?,
    val pairs: List<FavoritePair>,
    val commentatorState: String?,
    val kickoffAgreement: String?,
    val kickoffNote: String?,
    val fotmobMatchId: Long?,
    val filgoalId: String?,
    val kickoffSources: Map<String, String> = emptyMap(),
    val kickoffSourceCount: Int? = null,
    val kickoffOutlier: KickoffOutlier? = null,
)
/** A source that names a different kickoff than the agreeing ones. [reRead] is false when nobody has re-read it since. */
data class KickoffOutlier(val source: String?, val kickoffUtcMs: Long?, val lastSeen: String?, val reRead: Boolean?)
data class FavoritesFeed(val generatedAtUtcMs: Long?, val teams: List<String>, val teamNamesAr: Map<String, String>, val matches: List<FavoriteFixture>)

data class LaneStamp(val lane: String, val lastRunAtUtcMs: Long?, val cadenceMin: Double?)
data class CycleStamp(val cycleAtUtcMs: Long?, val lanes: List<LaneStamp>)

/** A problem found while parsing. Rows with a problem in a required field are dropped, never repaired. */
data class ParseIssue(val path: String, val message: String)

data class Parsed<T>(val value: T?, val issues: List<ParseIssue>) {
    val ok: Boolean get() = value != null
}

/** match_satellite.json. [channelDisplay] is what a card writes. Null means the feed gave none: show no channel, never [channelRaw]. */
data class SatChannelEntry(val channelRaw: String, val channelDisplay: String?, val sources: List<String>, val note: String?)
data class SatelliteMatch(val matchKey: String, val state: String?, val stateAr: String?, val confirmed: List<SatChannelEntry>, val unconfirmed: List<SatChannelEntry>)
data class SourceFreshness(val source: String, val fetchedAtUtcMs: Long?, val ageMin: Int?, val rows: Int?)
/** [freshness] and [staleSources] are null when the publisher did not send them (an old file), which is not the same as empty. */
data class SatelliteFeed(val generatedAtUtcMs: Long?, val freshness: List<SourceFreshness>?, val staleSources: List<String>?, val matches: List<SatelliteMatch>)
