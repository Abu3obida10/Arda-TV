package com.uobidah.madridlauncher.data

import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

val CairoZone: ZoneId = ZoneId.of("Africa/Cairo")
/** Latin digits everywhere: the Arabic UI keeps Arabic letters, never Arabic-Indic numerals. */
val LatinDigitsLocale: Locale = Locale.forLanguageTag("ar-EG-u-nu-latn")
private val KickoffFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", LatinDigitsLocale)

data class Scorer(
    val name: String,
    val minute: Int?,
    val photo: String?,
    val penalty: Boolean = false,
    val ownGoal: Boolean = false,
)

data class TeamSide(val name: String, val crestUrl: String?, val fotmobId: Int? = null, val ysId: Int? = null)

/** One satellite a broadcaster is carried on, exactly as the match row lists it. */
data class BroadcasterSat(
    val satellite: String,
    val position: String,
    val mhz: Double,
    val polarity: String,
    val symbolRate: Int = 0,
    val fec: String = "",
)

/** A channel carrying a match. Satellites are empty when the row names only the channel. */
data class Broadcaster(val name: String, val satellites: List<BroadcasterSat> = emptyList())

data class MatchInfo(
    val key: String,
    val home: TeamSide,
    val away: TeamSide,
    val competition: String?,
    val channel: String?,
    val commentator: String?,
    /**
     * Kickoff, when the feed states one. A postponed fixture, or a fixture
     * whose time is honestly unknown, carries null: the row still reaches the
     * screen and draws an unknown time, because a dropped row is
     * indistinguishable from a fixture that never existed.
     */
    val kickoff: Instant?,
    val scorersHome: List<Scorer>,
    val scorersAway: List<Scorer>,
    val status: String = "",
    val scoreHome: Int? = null,
    val scoreAway: Int? = null,
    val minute: Int? = null,
    val stadium: String? = null,
    val referee: String? = null,
    /** Round as the feed names it, e.g. "الجولة 13"; null when unpublished. */
    val round: String? = null,
    /** A second broadcaster the feed names for the same match, on another satellite. */
    val channelAlt: String? = null,
    /** Further broadcasters the feed lists for the same match. */
    val channelOthers: List<String> = emptyList(),
    /** Every broadcaster the row names, in feed order. */
    val broadcasters: List<Broadcaster> = emptyList(),
    /** True when the row carried its own channels[] array with satellites and frequencies. */
    val broadcastersFromFeed: Boolean = false,
    /**
     * A fact the publisher puts where a channel would be when it has no
     * channel: «مش معروف البث على أي قناة». It is about the broadcast, so it
     * reads where the channel reads.
     */
    val note: String? = null,
    /**
     * Whether this fixture is one he follows, as the feed states it. Null when
     * the feed says nothing, which is not the same as "no": a list that has no
     * flags at all must not silently empty itself.
     */
    val followed: Boolean? = null,
)

data class Goal(
    val seq: Int,
    val minute: Int?,
    val isHome: Boolean,
    val player: String?,
    val photo: String?,
)

data class LiveTick(
    val status: String?,
    val minute: Int?,
    val minuteText: String?,
    val homeGoals: Int?,
    val awayGoals: Int?,
    val goals: List<Goal>,
    val generatedUtc: Instant?,
    val stale: Boolean,
) {
    val isLive: Boolean get() = status == "LIVE"
    val isHalfTime: Boolean get() = status == "HT"
    val isFullTime: Boolean get() = status == "FT"
}

/** What the island is showing right now. */
sealed interface IslandState {
    data class Pre(val info: MatchInfo) : IslandState
    data class Live(val info: MatchInfo, val tick: LiveTick) : IslandState
    data class GoalMoment(val info: MatchInfo, val tick: LiveTick, val goal: Goal) : IslandState
    data class HalfTime(val info: MatchInfo, val tick: LiveTick) : IslandState
    data class FullTime(val info: MatchInfo, val tick: LiveTick) : IslandState
    data class Summary(val info: MatchInfo, val tick: LiveTick) : IslandState

    /** Stable key so the UI re-shows the island only when the moment changes. */
    val key: String
        get() = when (this) {
            is Pre -> "pre:${info.key}"
            is Live -> "live:${tick.homeGoals}-${tick.awayGoals}:${tick.minute}"
            is GoalMoment -> "goal:${goal.seq}"
            is HalfTime -> "ht:${tick.homeGoals}-${tick.awayGoals}"
            is FullTime -> "ft:${tick.homeGoals}-${tick.awayGoals}"
            is Summary -> "summary:${tick.homeGoals}-${tick.awayGoals}"
        }
}

object MatchJson {

    /** FotMob's public team-logo path, built from the id match_center already carries. */
    fun crestUrl(fotmobId: Int?): String? =
        fotmobId?.takeIf { it > 0 }?.let { "https://images.fotmob.com/image_resources/logo/teamlogo/$it.png" }

    private fun intOrNull(o: JSONObject, name: String): Int? =
        if (o.isNull(name)) null else o.optInt(name)

    /** Every match row in match_center, in file order. */
    fun matchList(raw: String): List<MatchInfo> {
        val root = JSONObject(raw)
        val rows = root.optJSONArray("matches") ?: return emptyList()
        val out = ArrayList<MatchInfo>(rows.length())
        for (i in 0 until rows.length()) {
            val m = rows.optJSONObject(i) ?: continue
            runCatching { rowToInfo(m) }.getOrNull()?.let { out += it }
        }
        return out
    }

    fun matchCenter(raw: String, key: String): MatchInfo? =
        matchList(raw).firstOrNull { it.key == key }


    // Role words that are never a broadcaster name, and the shapes a broadcaster
    // name takes. The centre's ysscores parse has swapped these two fields on
    // individual rows before, so neither value is taken at face value.
    private val ROLE_WORDS = setOf("المعلق", "القناة", "المعلقون", "الناقل", "channel", "commentator")
    private val CHANNEL_HINTS = listOf("سبورت", "beIN", "MBC", "SSC", "أون ", "ON Sport", "دبي", "أبوظبي", "الرياضية")

    private fun cleanChannel(v: String?): String? {
        val t = v?.trim().orEmpty()
        if (t.isBlank() || t == "null" || t in ROLE_WORDS) return null
        return t
    }

    private fun cleanCommentator(v: String?, channel: String?): String? {
        val t = v?.trim().orEmpty()
        if (t.isBlank() || t == "null" || t in ROLE_WORDS) return null
        // A commentator whose name is the channel name is the swapped field, not a person.
        if (t == channel?.trim()) return null
        if (CHANNEL_HINTS.any { t.contains(it, ignoreCase = true) }) return null
        return t
    }

    /**
     * Two shapes reach this reader: a channels[] array, one entry per broadcaster
     * with its satellites, frequency, polarity, symbol rate and FEC; and the older
     * flat channel_primary/channel_alt/channel_others names with no frequency at
     * all. The first is used as it stands; the second yields names only, so the
     * screen never prints a number the row did not carry.
     */
    private fun parseBroadcasters(m: JSONObject): Pair<List<Broadcaster>, Boolean> {
        val arr = m.optJSONArray("channels")
        if (arr != null && arr.length() > 0) {
            val out = ArrayList<Broadcaster>(arr.length())
            for (i in 0 until arr.length()) {
                val c = arr.optJSONObject(i) ?: continue
                val name = cleanChannel(
                    c.optString("channel_ar").ifBlank { c.optString("name_ar") }
                        .ifBlank { c.optString("channel") }.ifBlank { c.optString("name") },
                ) ?: continue
                val sats = ArrayList<BroadcasterSat>()
                val sa = c.optJSONArray("satellites")
                if (sa != null) {
                    for (j in 0 until sa.length()) {
                        val o = sa.optJSONObject(j) ?: continue
                        val mhz = o.optDouble("frequency_mhz", o.optDouble("frequency", 0.0))
                        val pos = o.optString("position").trim()
                        if (mhz <= 0.0 && pos.isEmpty()) continue
                        sats += BroadcasterSat(
                            satellite = o.optString("satellite").trim(),
                            position = pos,
                            mhz = mhz,
                            polarity = o.optString("polarity").trim(),
                            symbolRate = o.optInt("symbol_rate_ksps", o.optInt("symbol_rate", 0)),
                            fec = o.optString("fec").trim(),
                        )
                    }
                }
                out += Broadcaster(name, sats)
            }
            if (out.isNotEmpty()) return out to true
        }
        val flat = LinkedHashSet<String>()
        cleanChannel(m.optString("channel_ar"))?.let { flat += it }
        cleanChannel(m.optString("channel_alt"))?.let { flat += it }
        val others = m.optJSONArray("channel_others")
        if (others != null) {
            for (i in 0 until others.length()) cleanChannel(others.optString(i))?.let { flat += it }
        }
        return flat.map { Broadcaster(it) } to false
    }

    private fun rowToInfo(m: JSONObject): MatchInfo {
        val scorers = m.optJSONObject("scorers")
        val (broadcasters, fromFeed) = parseBroadcasters(m)
        return MatchInfo(
            key = m.getString("match_key"),
            home = TeamSide(
                name = m.optString("home_ar"),
                crestUrl = CrestBook.url(intOrNull(m, "home_team_id")) ?: crestUrl(intOrNull(m, "home_fotmob_id")),
                fotmobId = intOrNull(m, "home_fotmob_id"),
                ysId = intOrNull(m, "home_team_id"),
            ),
            away = TeamSide(
                name = m.optString("away_ar"),
                crestUrl = CrestBook.url(intOrNull(m, "away_team_id")) ?: crestUrl(intOrNull(m, "away_fotmob_id")),
                fotmobId = intOrNull(m, "away_fotmob_id"),
                ysId = intOrNull(m, "away_team_id"),
            ),
            competition = m.optString("competition_ar").takeIf { it.isNotBlank() },
            channel = cleanChannel(m.optString("channel_ar")),
            commentator = cleanCommentator(m.optString("commentator_ar"), m.optString("channel_ar")),
            stadium = m.optString("stadium_ar").takeIf { it.isNotBlank() && it != "null" },
            referee = m.optString("referee_ar").takeIf { it.isNotBlank() && it != "null" },
            round = m.optString("round_ar").takeIf { it.isNotBlank() && it != "null" },
            channelAlt = cleanChannel(m.optString("channel_alt")),
            broadcasters = broadcasters,
            broadcastersFromFeed = fromFeed,
            channelOthers = buildList {
                val arr = m.optJSONArray("channel_others") ?: return@buildList
                for (i in 0 until arr.length()) {
                    cleanChannel(arr.optString(i))?.let { if (it !in this) add(it) }
                }
            },
            kickoff = m.optString("kickoff_utc").takeIf { it.isNotBlank() && it != "null" }
                ?.let { runCatching { Instant.parse(it) }.getOrNull() },
            scorersHome = parseScorers(scorers?.optJSONArray("home")),
            scorersAway = parseScorers(scorers?.optJSONArray("away")),
            status = m.optString("status"),
            scoreHome = intOrNull(m, "score_home"),
            scoreAway = intOrNull(m, "score_away"),
            minute = intOrNull(m, "minute"),
            note = m.optString("note_ar").takeIf { it.isNotBlank() && it != "null" },
            followed = if (m.has("followed")) m.optBoolean("followed", true) else null,
        )
    }

    private fun parseScorers(arr: org.json.JSONArray?): List<Scorer> {
        if (arr == null) return emptyList()
        val out = ArrayList<Scorer>(arr.length())
        for (i in 0 until arr.length()) {
            val s = arr.optJSONObject(i) ?: continue
            val name = s.optString("player").takeIf { it.isNotBlank() } ?: continue
            val type = s.optString("type")
            out += Scorer(
                name = name,
                minute = intOrNull(s, "minute"),
                photo = s.optString("photo").takeIf { it.startsWith("http") },
                penalty = type == "penalty_goal",
                ownGoal = type == "own_goal",
            )
        }
        return out
    }

    fun liveTick(raw: String, key: String): LiveTick? {
        val root = JSONObject(raw)
        val matches = root.optJSONObject("matches") ?: return null
        val m = matches.optJSONObject(key) ?: return null
        val events = m.optJSONArray("events")
        val goals = ArrayList<Goal>()
        if (events != null) {
            for (i in 0 until events.length()) {
                val e = events.optJSONObject(i) ?: continue
                if (e.optString("type") != "goal") continue
                goals += Goal(
                    seq = e.optInt("seq"),
                    minute = intOrNull(e, "minute"),
                    isHome = e.optString("team") == "home",
                    player = e.optString("player_name").takeIf { it.isNotBlank() && it != "null" },
                    photo = e.optString("player_photo").takeIf { it.startsWith("http") },
                )
            }
        }
        return LiveTick(
            status = m.optString("status").takeIf { it.isNotBlank() && it != "null" },
            minute = intOrNull(m, "minute"),
            minuteText = m.optString("minute_text").takeIf { it.isNotBlank() && it != "null" },
            homeGoals = intOrNull(m, "home_goals"),
            awayGoals = intOrNull(m, "away_goals"),
            goals = goals,
            generatedUtc = root.optString("generated_utc").takeIf { it.length > 10 }?.let {
                runCatching { Instant.parse(it) }.getOrNull()
            },
            stale = m.optBoolean("stale", false),
        )
    }

    /** Any instant as Cairo wall clock, Latin digits. */
    fun kickoffLabelOf(instant: Instant): String = instant.atZone(CairoZone).format(KickoffFormat)

    /** What the app says instead of a time it does not have. Never 00:00, never a dash. */
    const val UNKNOWN_TIME = "الوقت مش معروف"

    /** Kickoff as the island writes it: Cairo wall clock, Latin digits. */
    fun kickoffLabel(info: MatchInfo): String =
        info.kickoff?.atZone(CairoZone)?.format(KickoffFormat) ?: UNKNOWN_TIME

    private val ArabicWeekdays = arrayOf(
        "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد",
    )
    private val ArabicMonths = arrayOf(
        "يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
        "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر",
    )

    /**
     * The card's date-and-time line: "الأربعاء 2 ديسمبر · 22:00", Cairo wall
     * clock, Latin digits. Every match card carries it, whatever its state.
     */
    fun matchWhenLabel(info: MatchInfo): String {
        val z = (info.kickoff ?: return UNKNOWN_TIME).atZone(CairoZone)
        val weekday = ArabicWeekdays[z.dayOfWeek.value - 1]
        val month = ArabicMonths[z.monthValue - 1]
        return "$weekday ${z.dayOfMonth} $month \u00B7 ${z.format(KickoffFormat)}"
    }

    /**
     * Resolve the moment to show. Returns null when the island should stay away.
     * A not-started match never shows a score: it shows the kickoff time.
     */
    fun resolve(info: MatchInfo?, tick: LiveTick?, now: Instant, showPreFromMinutes: Long = 20): IslandState? {
        if (info == null) return null
        val minutesToKickoff = java.time.Duration.between(now, info.kickoff ?: return null).toMinutes()
        if (tick == null || tick.status == null) {
            return if (minutesToKickoff in 0..showPreFromMinutes) IslandState.Pre(info) else null
        }
        return when {
            tick.isLive -> IslandState.Live(info, tick)
            tick.isHalfTime -> IslandState.HalfTime(info, tick)
            tick.isFullTime -> {
                val hasScorers = tick.goals.isNotEmpty() ||
                    info.scorersHome.isNotEmpty() || info.scorersAway.isNotEmpty()
                if (hasScorers) IslandState.Summary(info, tick) else IslandState.FullTime(info, tick)
            }
            else -> if (minutesToKickoff in 0..showPreFromMinutes) IslandState.Pre(info) else null
        }
    }
}
