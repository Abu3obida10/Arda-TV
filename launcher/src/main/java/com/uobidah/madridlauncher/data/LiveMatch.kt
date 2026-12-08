package com.uobidah.madridlauncher.data

import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Kickoffs are read in Cairo, not in the device's zone: every fixture on this
 * screen is one he plans an evening around, and his evening is Cairo's. java.time
 * applies the zone's rules to each instant, so Egypt's daylight saving is right
 * on both sides of the change and across midnight. Do not "fix" this to the
 * device zone.
 */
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

data class TeamSide(
    val name: String,
    val crestUrl: String?,
    val fotmobId: Int? = null,
    val ysId: Int? = null,
    /** The centre's own team id. Two clubs can share a name; an id cannot. */
    val teamId: Int? = null,
    /**
     * The centre refused to name an id for this club on this fixture, and said so
     * in the row (home_team_id_refused / away_team_id_refused). The club is real,
     * its badge is not known: the card says so in words instead of drawing an
     * empty box that reads as a failed download.
     */
    val refused: Boolean = false,
)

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
    /**
     * Why a fixture was called off, as the centre publishes it, with the label
     * and link of the source that said so. A postponed row keeps its original
     * date on purpose and carries no kickoff: a time on a called-off match is a
     * promise nobody can keep.
     */
    val postponedReasonAr: String? = null,
    val postponedSourceLabel: String? = null,
    val postponedSourceUrl: String? = null,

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
    /**
     * Why the centre showed or hid this row: favourite, competition,
     * followed_club or competition_not_followed. The client reads it and does
     * not re-derive the filter - no club list and no name matching live here.
     */
    val followReason: String? = null,
    /** The fact behind that reason, as the centre states it. */
    val followEvidence: String? = null,
    /**
     * The centre's own state for the channel slot: not_published_yet,
     * no_broadcaster_named or lookup_failed. A dash cannot tell those apart.
     */
    val channelState: String? = null,
    /**
     * The centre's own row state, e.g. `appended_by_mirror`: a row built from a
     * tick alone, with no original row behind it. Such a row is not the same
     * thing as a confirmed one and must not be dressed as one.
     */
    val feedState: String? = null,
    /** The centre's own verdict on whether the score it carries is current. */
    val scoreIsCurrent: Boolean? = null,
    /**
     * The phase the live lane names in words, when it has one: ركلات ترجيح,
     * بعد الوقت الإضافي. It replaces the minute on screen.
     */
    val phaseAr: String? = null,
    /** The shootout, only ever as the live lane published it: two numbers or nothing. */
    val shootoutHome: Int? = null,
    val shootoutAway: Int? = null,
    /** The publisher's own flag that this live row has not been read for a long time. */
    val statusStale: Boolean = false,
    /**
     * The centre refused to invent a state for this row and said why. It is not
     * an error: the row is real and its state is genuinely not known yet.
     */
    val statusUnresolved: String? = null,
) {
    /**
     * True when the feed itself says this row is not confirmed: a mirror row, or
     * a score the centre marks as not current. The screen then says so instead
     * of hiding it, and never claims the match is live off it.
     */
    val scoreUnconfirmed: Boolean
        get() = feedState == "appended_by_mirror" || scoreIsCurrent == false

    /** The shootout as two numbers, or nothing. Never computed here. */
    val shootout: Pair<Int, Int>?
        get() = if (shootoutHome != null && shootoutAway != null) shootoutHome!! to shootoutAway!! else null

    /** A called-off fixture: it keeps its date, and it never shows a kickoff time. */
    val isPostponed: Boolean get() = status.trim().lowercase() == "postponed"


}

data class Goal(
    val seq: Int,
    val minute: Int?,
    val isHome: Boolean,
    /** The feed's event type: `goal`, and later the penalty and disallowed bands. */
    val type: String = "goal",
    val player: String?,
    val photo: String?,
    /** The feed's `assist_name`, when it names one. Often null, and null is not zero. */
    val assist: String? = null,
    val assistPhoto: String? = null,
)

/**
 * One fixture with the live lane's own facts folded in.
 *
 * The tick is fetched every twenty seconds and the centre every thirty minutes,
 * so on a match that is being played the centre's score and minute are the older
 * of the two by construction. When a tick exists for this fixture it supplies
 * the score, the minute, the state and the phase; everything that does not
 * change minute to minute - names, channel, commentator, stadium - stays the
 * centre's. A fixture with no tick keeps the centre's row untouched.
 */
fun MatchInfo.withTick(t: LiveTick?): MatchInfo {
    if (t == null || t.key == null || t.key != key) return this
    return copy(
        // A finished tick outranks a centre row that still says live.
        status = when {
            t.isFullTime -> "finished"
            t.isLive -> "live"
            else -> status
        },
        scoreHome = t.homeGoals ?: scoreHome,
        scoreAway = t.awayGoals ?: scoreAway,
        minute = t.minute ?: minute,
        phaseAr = t.phaseAr,
        shootoutHome = t.shootoutHome,
        shootoutAway = t.shootoutAway,
        statusStale = t.statusStale,
    )
}

/** A booking as the feed posts it: the 1e6 seq band, its own type and minute. */
data class CardEvent(
    val seq: Int,
    val minute: Int?,
    val isHome: Boolean,
    val red: Boolean,
    /** Null while the name has not landed: the card draws no name, never a dash. */
    val player: String?,
    val photo: String?,
)

/** A substitution as the feed posts it: who came on, who went off. */
data class SubEvent(
    val seq: Int,
    val minute: Int?,
    val isHome: Boolean,
    val inName: String?,
    val inPhoto: String?,
    val outName: String?,
    val outPhoto: String?,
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
    /** Bookings and substitutions the feed carries; empty when it carries none. */
    val cards: List<CardEvent> = emptyList(),
    val subs: List<SubEvent> = emptyList(),
    /** The phase in the feed's own words: Penalties, After ET, Suspended, 1st Half. */
    val statusText: String? = null,
    /**
     * The shootout, exactly as the feed published it. Both null when it did not
     * publish one, and null is not 0-0: an unpublished shootout draws no line.
     */
    val shootoutHome: Int? = null,
    val shootoutAway: Int? = null,
    /** The feed's own confidence in the score: confirmed, single, disputed, none. */
    val confidenceScore: String? = null,
    /**
     * اللي الفيد بيقوله عن تغطية الصف: `full` أو `score_only`.
     * الكروت والتبديلات مبتتعرضش غير على `full`، و`score_only` معناها
     * «التفاصيل مش متاحة» مش «مفيش كروت».
     */
    val coverage: String? = null,
    /**
     * The publisher's own flag that this live row has not been read for a long
     * time: the match is over and the row still says live. Absent on older rows,
     * which is why it defaults to false.
     */
    val statusStale: Boolean = false,
    /** The fixture this tick belongs to, so it can only ever touch its own card. */
    val key: String? = null,
) {
    /**
     * A stale row is not live, whatever its status says. This is the one place
     * that decides, so nothing downstream can show «مباشر» on a finished match.
     */
    val isLive: Boolean get() = status == "LIVE" && !statusStale
    // الفيد بيكتب status "HT" وstatus_text "Halftime" (كلمة واحدة). أي مطابقة
    // على "Half Time" بمسافة عمرها ما هتشتغل.
    val isHalfTime: Boolean
        get() = status?.trim()?.equals("HT", ignoreCase = true) == true ||
            statusText?.trim()?.equals("Halftime", ignoreCase = true) == true
    val isFullTime: Boolean get() = status == "FT"

    /** التفاصيل (كروت/تبديلات) متاحة فعلًا؟ `full` بس، مش وجود الأحداث. */
    val hasFullCoverage: Boolean get() = coverage?.trim()?.equals("full", ignoreCase = true) == true

    /** The shootout as two numbers, or nothing at all. Never computed here. */
    val shootout: Pair<Int, Int>?
        get() = if (shootoutHome != null && shootoutAway != null) shootoutHome!! to shootoutAway!! else null

    /** True when the feed itself does not call this score confirmed. */
    val scoreUnconfirmed: Boolean
        get() = confidenceScore != null && confidenceScore != "confirmed"

    /**
     * The phase in Arabic, when the feed names one that replaces the minute.
     * A first or second half returns null: there the minute is the right thing.
     */
    val phaseAr: String?
        get() = when (statusText?.trim()) {
            "Penalties" -> "ركلات ترجيح"
            "After Penalties" -> "بعد ركلات الترجيح"
            "After ET" -> "بعد الوقت الإضافي"
            "Suspended" -> "موقوفة"
            "Delayed" -> "متأخرة"
            "Postponed" -> "مؤجلة"
            "Ended", "Just Ended" -> "النهاية"
            else -> null
        }
}

/** What the island is showing right now. */
sealed interface IslandState {
    data class Pre(val info: MatchInfo) : IslandState
    data class Live(val info: MatchInfo, val tick: LiveTick) : IslandState
    data class GoalMoment(val info: MatchInfo, val tick: LiveTick, val goal: Goal) : IslandState
    data class HalfTime(val info: MatchInfo, val tick: LiveTick) : IslandState
    data class FullTime(val info: MatchInfo, val tick: LiveTick) : IslandState
    data class Summary(val info: MatchInfo, val tick: LiveTick) : IslandState

    /** The calm state: minute, both crests, the score. */
    data class Collapsed(val info: MatchInfo, val tick: LiveTick) : IslandState

    /**
     * A substitution, when the feed carries one. `home` says whose bench it is.
     * The feed served today carries goals only, so this state is built and
     * reachable but no source produces it yet: it never invents a player.
     */
    data class Substitution(
        val info: MatchInfo,
        val home: Boolean,
        val minute: Int?,
        val outName: String?,
        val outPhoto: String?,
        val inName: String?,
        val inPhoto: String?,
    ) : IslandState

    /** A booking. Same source caveat as [Substitution]: no card events served yet. */
    data class Caution(
        val info: MatchInfo,
        val home: Boolean,
        val minute: Int?,
        val player: String?,
        val photo: String?,
        val red: Boolean = false,
    ) : IslandState

    /**
     * Prayer time. It outranks every match event: the two never share the
     * strip, and a goal that lands during the prayer is dropped.
     */
    data class Prayer(val title: String, val subtitle: String? = null) : IslandState

    /** Stable key so the UI re-shows the island only when the moment changes. */
    val key: String
        get() = when (this) {
            is Pre -> "pre:${info.key}"
            is Live -> "live:${tick.homeGoals}-${tick.awayGoals}:${tick.minute}"
            is GoalMoment -> "goal:${goal.seq}"
            is HalfTime -> "ht:${tick.homeGoals}-${tick.awayGoals}"
            is FullTime -> "ft:${tick.homeGoals}-${tick.awayGoals}"
            is Summary -> "summary:${tick.homeGoals}-${tick.awayGoals}"
            is Collapsed -> "collapsed:${tick.homeGoals}-${tick.awayGoals}:${tick.minute}"
            is Substitution -> "sub:${info.key}:${minute}:${outName}:${inName}"
            is Caution -> "card:${info.key}:${minute}:${player}"
            is Prayer -> "prayer:$title"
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
        FollowFilter.read(root)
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

    /** The marker is a sentence when the centre refused an id, absent otherwise. */
    private fun refusedMarker(m: JSONObject, key: String): Boolean {
        val v = m.optString(key).trim()
        return v.isNotEmpty() && v != "null" && v != "false"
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
                teamId = intOrNull(m, "home_team_id"),
                refused = refusedMarker(m, "home_team_id_refused"),
            ),
            away = TeamSide(
                name = m.optString("away_ar"),
                crestUrl = CrestBook.url(intOrNull(m, "away_team_id")) ?: crestUrl(intOrNull(m, "away_fotmob_id")),
                fotmobId = intOrNull(m, "away_fotmob_id"),
                ysId = intOrNull(m, "away_team_id"),
                teamId = intOrNull(m, "away_team_id"),
                refused = refusedMarker(m, "away_team_id_refused"),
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
            // kickoff_utc أولًا، وبعده date. الصف المؤجل مفتاحه بقى
            // postponed|ys:..|ys:.. (من غير تاريخ)، فلو الصف شايل date بس
            // وkickoff_utc ناقص كان بيتسقط من يومه.
            kickoff = m.optString("kickoff_utc").takeIf { it.isNotBlank() && it != "null" }
                ?.let { runCatching { Instant.parse(it) }.getOrNull() }
                ?: m.optString("date").takeIf { it.isNotBlank() && it != "null" }
                    ?.let { d ->
                        runCatching {
                            java.time.LocalDate.parse(d.take(10))
                                .atStartOfDay(java.time.ZoneId.of("Africa/Cairo"))
                                .toInstant()
                        }.getOrNull()
                    },
            scorersHome = parseScorers(scorers?.optJSONArray("home")),
            scorersAway = parseScorers(scorers?.optJSONArray("away")),
            status = m.optString("status"),
            postponedReasonAr = m.optString("postponed_reason_ar").takeIf { it.isNotBlank() && it != "null" },
            postponedSourceLabel = m.optString("postponed_source_label").takeIf { it.isNotBlank() && it != "null" },
            postponedSourceUrl = m.optString("postponed_source_url").takeIf { it.isNotBlank() && it != "null" },
            scoreHome = intOrNull(m, "score_home"),
            scoreAway = intOrNull(m, "score_away"),
            minute = intOrNull(m, "minute"),
            // The publisher writes note_ar and, when it has none, an English
            // note. A row with only the second still has something to say.
            note = m.optString("note_ar").takeIf { it.isNotBlank() && it != "null" }
                ?: m.optString("note").takeIf { it.isNotBlank() && it != "null" },
            followed = if (m.has("followed")) m.optBoolean("followed", true) else null,
            channelState = m.optString("channel_state").takeIf { it.isNotBlank() && it != "null" },
            feedState = m.optString("state").takeIf { it.isNotBlank() && it != "null" },
            statusUnresolved = m.optString("status_unresolved").takeIf { it.isNotBlank() && it != "null" },
            scoreIsCurrent = if (m.has("score_is_current")) m.optBoolean("score_is_current", true) else null,
            followReason = m.optString("follow_reason").takeIf { it.isNotBlank() && it != "null" },
            followEvidence = m.optString("follow_evidence").takeIf { it.isNotBlank() && it != "null" },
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

    fun liveTick(raw: String, key: String): LiveTick? = tickOf(JSONObject(raw), key)

    /**
     * Every match the file carries, keyed by its match key, from one parse.
     * The owner follows three clubs, so a screen that reads one tick per club
     * must not parse a 1.7 MB file three times to get them.
     */
    fun liveTicks(raw: String): Map<String, LiveTick> {
        val root = JSONObject(raw)
        val matches = root.optJSONObject("matches") ?: return emptyMap()
        val out = HashMap<String, LiveTick>(matches.length() * 2)
        for (k in matches.keys()) {
            runCatching { tickOf(root, k) }.getOrNull()?.let { out[k] = it }
        }
        return out
    }

    private fun tickOf(root: JSONObject, key: String): LiveTick? {
        val matches = root.optJSONObject("matches") ?: return null
        val m = matches.optJSONObject(key) ?: return null
        val events = m.optJSONArray("events")
        val goals = ArrayList<Goal>()
        val cards = ArrayList<CardEvent>()
        val subs = ArrayList<SubEvent>()
        if (events != null) {
            for (i in 0 until events.length()) {
                val e = events.optJSONObject(i) ?: continue
                val type = e.optString("type")
                // The feed posts cards and substitutions in their own seq bands.
                // They are read as what they are, never folded into the goals.
                when (type) {
                    "yellow_card", "red_card" -> cards += CardEvent(
                        seq = e.optInt("seq"),
                        minute = intOrNull(e, "minute"),
                        isHome = e.optString("team") == "home",
                        red = type == "red_card",
                        player = e.optString("player_name").takeIf { it.isNotBlank() && it != "null" }
                            ?: e.optString("player").takeIf { it.isNotBlank() && it != "null" },
                        photo = e.optString("player_photo").takeIf { it.startsWith("http") },
                    )
                    "substitution" -> subs += SubEvent(
                        seq = e.optInt("seq"),
                        minute = intOrNull(e, "minute"),
                        isHome = e.optString("team") == "home",
                        inName = e.optString("player").takeIf { it.isNotBlank() && it != "null" },
                        inPhoto = e.optString("player_photo").takeIf { it.startsWith("http") },
                        outName = e.optString("player_out").takeIf { it.isNotBlank() && it != "null" },
                        outPhoto = e.optString("player_out_photo").takeIf { it.startsWith("http") },
                    )
                    "goal" -> goals += Goal(
                    seq = e.optInt("seq"),
                    type = e.optString("type").ifBlank { "goal" },
                    minute = intOrNull(e, "minute"),
                    isHome = e.optString("team") == "home",
                    player = e.optString("player_name").takeIf { it.isNotBlank() && it != "null" },
                    photo = e.optString("player_photo").takeIf { it.startsWith("http") },
                    // The feed names the assister when it has one; a null here is
                    // "the feed did not say", never "nobody assisted".
                    assist = e.optString("assist_name").takeIf { it.isNotBlank() && it != "null" },
                    assistPhoto = e.optString("assist_photo").takeIf { it.startsWith("http") },
                )
                }
            }
        }
        return LiveTick(
            key = key,
            status = m.optString("status").takeIf { it.isNotBlank() && it != "null" },
            minute = intOrNull(m, "minute"),
            minuteText = m.optString("minute_text").takeIf { it.isNotBlank() && it != "null" },
            // The phase the feed names in words: Penalties, After ET, Suspended.
            // It is drawn where the minute would go, because at that point the
            // minute is not what the match is about.
            statusText = m.optString("status_text").takeIf { it.isNotBlank() && it != "null" },
            // The shootout, and only as the feed states it: two numbers or
            // nothing. It is never derived here - no subtraction, no folding of
            // a goals field, no reading score_365_folded (which folds the kicks
            // into the score and says so in its own note).
            shootoutHome = m.optJSONObject("shootout")?.let { intOrNull(it, "home") },
            shootoutAway = m.optJSONObject("shootout")?.let { intOrNull(it, "away") },
            confidenceScore = m.optJSONObject("confidence")
                ?.optString("score")?.takeIf { it.isNotBlank() && it != "null" },
            coverage = m.optString("coverage").takeIf { it.isNotBlank() && it != "null" },
            statusStale = m.optBoolean("status_stale", false),
            homeGoals = intOrNull(m, "home_goals"),
            awayGoals = intOrNull(m, "away_goals"),
            goals = goals,
            cards = cards,
            subs = subs,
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
        if (info.isPostponed) return "مؤجلة"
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
