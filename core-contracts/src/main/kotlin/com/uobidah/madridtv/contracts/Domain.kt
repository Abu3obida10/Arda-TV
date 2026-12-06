package com.uobidah.madridtv.contracts

/** Composed DTOs the app screens consume. Each field is derived from published fields, see FieldMap for the mapping. */

/** One match card: broadcast row joined with live score and goals by exact keys. */
data class MatchCard(
    val matchKey: String,
    val kickoffUtcMs: Long,
    val competitionAr: String?,
    val roundAr: String?,
    val homeNameAr: String?,
    val awayNameAr: String?,
    val homeSlug: String?,
    val awaySlug: String?,
    val homeFotmobId: String?,
    val awayFotmobId: String?,
    val live: LiveScore?,
    val goals: List<Goal>,
    val pairs: List<ChannelPair>,
    val commentatorState: CommentatorState,
    val commentatorNote: String?,
    /**
     * The publisher's own agreement flag for this row: "confirmed", "single-source", "conflict" or "no-source".
     * A value only one source carries is still shown, but the card must not present it as certain.
     */
    val sourceStatus: String = "",
    /**
     * The ysscores team id, as match_center.json publishes it per match. It is the one key team_crests.json names a
     * single club by - five of its entries are called الأهلي - so a crest is joined on this and nothing else. Null when
     * the published ids do not carry it: the card then draws no crest rather than another club's.
     */
    val homeYsId: String? = null,
    val awayYsId: String? = null,
    /**
     * The crest URL the publisher published on this fixture's own row. Drawn first, because it is this match's own
     * badge; the id join is the fallback for the rows that carry none. Null when the row has none.
     */
    val homeCrest: String? = null,
    val awayCrest: String? = null,
    /**
     * What the publisher says about this match's channel. On the match, not on a channel row: a match with no channel
     * and a match whose channel is announced are different facts, and [ChannelState.NONE] is the first of them.
     */
    val channelState: ChannelState = ChannelState.NONE,
    /**
     * What the publisher says about this row itself, printed as published: the Arabic line about how well the kickoff is
     * sourced, and the default state for a fixture the live lane has no row for. Both null when the row carries none.
     */
    val statusAr: String? = null,
    val stateDefault: String? = null,
    /**
     * The FotMob match id, exactly as published. match_stats still names most matches by a key this row does not carry,
     * and this id is the one value both files share, so it is the last bridge to a stats row.
     */
    val legacyKeys: List<String> = emptyList(),
    val fotmobMatchId: String? = null,
    /** The ysscores match id. match_scorers carries it too, so the goals are joined on it and never on a name. */
    val ysMatchId: String? = null
)

/** All cards of one local calendar day. date is yyyy-MM-dd in the caller's time zone. */
data class MatchDay(val date: String, val cards: List<MatchCard>)

data class BroadcastInfo(
    val matchKey: String,
    val pairs: List<ChannelPair>,
    val commentatorState: CommentatorState,
    val commentatorNote: String?,
    val satChannels: List<SatChannel>
)

data class MatchDetails(
    val matchKey: String,
    val kickoffUtcMs: Long,
    val venueAr: String?,
    val refereeAr: String?,
    val scoreHome: Int?,
    val scoreAway: Int?,
    val goals: List<Goal>,
    val home: TeamLineup?,
    val away: TeamLineup?,
    val studio: YsStudio?,
    /** The published match_stats.json rows for this fixture, in the file's own order. Empty when absent. */
    val stats: List<StatRow> = emptyList(),
    /** The curated English name of each side, when we know it: the crest fallback takes its Latin initial. */
    val homeNameEn: String? = null,
    val awayNameEn: String? = null,
    /** Previous meetings between the two sides, most recent first. Empty when the source has none. */
    val h2h: List<H2hMeeting> = emptyList(),
    /** What the source publishes about each team itself. Null when it has no team page for this fixture. */
    val teamInfo: TeamInfoPair? = null,
    /**
     * match_stats.json's own state for this fixture. NOT_STARTED means the collector had not seen this match start, so
     * the numbers in [stats] belong to the snapshot it took before kickoff and not to a match that has since finished.
     * UNKNOWN when the file prints no state: the page then draws what it has, because the state proves nothing either way.
     */
    val statsState: StatsState = StatsState.UNKNOWN
)

/** Live events produced by diffing two polls of match_live. */
sealed interface LiveEvent {
    val matchKey: String
    data class StatusChanged(override val matchKey: String, val from: LiveStatus, val to: LiveStatus) : LiveEvent
    data class ScoreChanged(override val matchKey: String, val fromHome: Int?, val fromAway: Int?, val toHome: Int?, val toAway: Int?) : LiveEvent
    data class MinuteChanged(override val matchKey: String, val from: String?, val to: String?) : LiveEvent
}

/** Aladhan timings. Times are local clock strings HH:mm as the API prints them. */
data class PrayerTimes(
    val fajr: String,
    val sunrise: String,
    val dhuhr: String,
    val asr: String,
    val maghrib: String,
    val isha: String,
    /** IANA zone from the response meta, e.g. Africa/Cairo. */
    val timezone: String?,
    /** Gregorian date as printed by the API (dd Mon yyyy). */
    val dateReadable: String?,
    val hijriDate: String?
)

/** A single radio stream. url may be cleartext http: the caller decides whether the player allows it. */
data class RadioStation(val id: String?, val name: String, val url: String, val country: String?, val codec: String?, val source: RadioSource)
enum class RadioSource { MP3QURAN_RADIOS, RADIO_BROWSER }

data class Moshaf(val name: String, val server: String, val surahs: List<Int>)
data class Reciter(val id: Int, val name: String, val moshafs: List<Moshaf>)

enum class IptvKind { LIVE, MOVIE, SERIES }

/** One entry of an M3U playlist. Xtream Codes entries map to the same shape. */
data class IptvChannel(
    val name: String,
    val streamUrl: String,
    val tvgId: String?,
    val logoUrl: String?,
    val group: String?,
    val kind: IptvKind
)

data class WeatherNow(val tempC: Double?, val code: Int?, val windKmh: Double?, val humidityPct: Int?, val timeLocal: String?)
data class WeatherDay(val date: String, val code: Int, val maxC: Double, val minC: Double, val rainPct: Int?)
data class WeatherHour(val timeLocal: String, val tempC: Double, val code: Int?, val rainPct: Int?)
data class WeatherForecast(val timezone: String?, val now: WeatherNow, val days: List<WeatherDay>, val hours: List<WeatherHour>)

/** update.json of a GitHub release plus the apk asset url of the same release. */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val sha256: String,
    val changelog: List<String>,
    val apkUrl: String,
    val tag: String,
    val prerelease: Boolean
)

/** A parsed release asset list entry (GitHub releases API). */
data class ReleaseEntry(val tag: String, val draft: Boolean, val prerelease: Boolean, val apkUrl: String?, val metaUrl: String?)
