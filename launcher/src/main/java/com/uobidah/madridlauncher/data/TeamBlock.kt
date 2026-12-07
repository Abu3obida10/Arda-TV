package com.uobidah.madridlauncher.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Every time the app shows is Cairo time, with Latin digits.
 */
object CairoTime {
    val zone: ZoneId = ZoneId.of("Africa/Cairo")
    private val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val dm = DateTimeFormatter.ofPattern("d/M", Locale.US)
    private val dmhm = DateTimeFormatter.ofPattern("d/M · HH:mm", Locale.US)

    fun time(iso: String?): String? = at(iso)?.format(hm)
    fun day(iso: String?): String? = at(iso)?.format(dm)
    fun dayTime(iso: String?): String? = at(iso)?.format(dmhm)

    private fun at(iso: String?): java.time.ZonedDateTime? {
        val raw = iso?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { Instant.parse(raw).atZone(zone) }.getOrNull()
    }
}

/**
 * One upcoming fixture, as `team_blocks/<id>.json` gives it.
 *
 * `date` is UTC. The screen shows it through [CairoTime].
 * `competition` here is the source's competition name; `stage` is often null.
 */
data class UpcomingMatch(
    val dateIso: String?,
    val competition: String?,
    val stage: String?,
    val home: String?,
    val away: String?,
    val isHome: Boolean?,
    val matchUrl: String?,
)

/**
 * One past result, as `form[]` gives it.
 *
 * Careful: the key here is `tournament`, not `competition` — the two blocks
 * in the feed do not use the same name for the same idea.
 */
data class FormMatch(
    val dateIso: String?,
    val result: String?,
    val score: String?,
    val home: String?,
    val away: String?,
    val tournament: String?,
    val matchUrl: String?,
)

/** Only three numbers exist in the block: position, points, played. */
data class TeamTable(val position: Int?, val points: Int?, val played: Int?)

data class Coach(val nameLatin: String?, val nameAr: String?)

data class SquadPlayer(
    val playerId: Long?,
    val nameLatin: String?,
    val nameAr: String?,
    val photo: String?,
    val shirtNumber: String?,
    val goals: Int? = null,
    val assists: Int? = null,
    val rating: Double? = null,
)

/**
 * `team_blocks/<id>.json`, parsed null-tolerantly: a key the feed does not
 * send stays null here, and the screen removes that block instead of drawing
 * a zero or a made-up name.
 */
data class TeamBlock(
    val teamId: Long?,
    val nameLatin: String?,
    val country: String?,
    /** Table name from the feed (e.g. "Western", "LaLiga"). Not for display. */
    val league: String?,
    /** The name to show. Not always longer than [league]. */
    val leagueFull: String?,
    val upcoming: List<UpcomingMatch> = emptyList(),
    val nextMatch: UpcomingMatch? = null,
    val form: List<FormMatch> = emptyList(),
    val table: TeamTable? = null,
    val coach: Coach? = null,
    val players: List<SquadPlayer> = emptyList(),
    val stars: List<SquadPlayer> = emptyList(),
    val readAtUtc: String? = null,
) {
    /** The block carries no Arabic team name, so this is the Latin one the feed sends. */
    val displayName: String? get() = nameLatin?.takeIf { it.isNotBlank() }

    companion object {
        fun parse(raw: String): TeamBlock? = runCatching {
            val o = JSONObject(raw)
            val upcoming = o.optJSONArray("upcoming").mapObjects(::upcoming)
            TeamBlock(
                teamId = o.optLongOrNull("team_id"),
                nameLatin = o.optStringOrNull("name_latin"),
                country = o.optStringOrNull("country"),
                league = o.optStringOrNull("league"),
                leagueFull = o.optStringOrNull("league_full"),
                upcoming = upcoming,
                nextMatch = o.optJSONObject("next_match")?.let(::upcoming),
                form = o.optJSONArray("form").mapObjects(::form),
                table = o.optJSONObject("table")?.let {
                    TeamTable(
                        position = it.optIntOrNull("position"),
                        points = it.optIntOrNull("points"),
                        played = it.optIntOrNull("played"),
                    )
                },
                coach = o.optJSONObject("coach")?.let {
                    Coach(it.optStringOrNull("name_latin"), it.optStringOrNull("name_ar"))
                },
                players = o.optJSONArray("players").mapObjects(::squadPlayer),
                stars = o.optJSONArray("stars").mapObjects(::squadPlayer),
                readAtUtc = o.optStringOrNull("read_at_utc"),
            )
        }.getOrNull()

        private fun upcoming(o: JSONObject) = UpcomingMatch(
            dateIso = o.optStringOrNull("date"),
            competition = o.optStringOrNull("competition"),
            stage = o.optStringOrNull("stage"),
            home = o.optStringOrNull("home"),
            away = o.optStringOrNull("away"),
            isHome = o.optBooleanOrNull("is_home"),
            matchUrl = o.optStringOrNull("match_url"),
        )

        private fun form(o: JSONObject) = FormMatch(
            dateIso = o.optStringOrNull("date"),
            result = o.optStringOrNull("result"),
            score = o.optStringOrNull("score"),
            home = o.optStringOrNull("home"),
            away = o.optStringOrNull("away"),
            tournament = o.optStringOrNull("tournament"),
            matchUrl = o.optStringOrNull("match_url"),
        )

        private fun squadPlayer(o: JSONObject) = SquadPlayer(
            playerId = o.optLongOrNull("player_id"),
            nameLatin = o.optStringOrNull("name_latin"),
            nameAr = o.optStringOrNull("name_ar"),
            photo = o.optStringOrNull("photo"),
            shirtNumber = o.optStringOrNull("shirt_number"),
            goals = o.optIntOrNull("goals"),
            assists = o.optIntOrNull("assists"),
            rating = o.optDoubleOrNull("rating"),
        )
    }
}

/**
 * Player photos come from one place only: the `photo` field the team block
 * already sends for `players[]` and `stars[]`.
 *
 * Lineups do not carry a photo yet. Until the feed adds it, this map returns
 * null and the capsule draws the player's initial in a circle at the same
 * size — no URL is ever built out of a `player_id`.
 */
object PlayerPhotos {
    private val byId = HashMap<Long, String>()

    fun register(block: TeamBlock) {
        (block.players + block.stars).forEach { p ->
            val id = p.playerId ?: return@forEach
            val url = p.photo?.takeIf { it.isNotBlank() } ?: return@forEach
            byId[id] = url
        }
    }

    fun registerAll(blocks: List<TeamBlock>) = blocks.forEach(::register)

    /** Lineup files now carry `photo` too (95% of starters on fresh files). */
    fun registerLineup(lineup: Lineup) {
        listOfNotNull(lineup.home, lineup.away).forEach { team ->
            (team.starters + team.bench).forEach { p ->
                val id = p.playerId ?: return@forEach
                val url = p.photo?.takeIf { it.isNotBlank() } ?: return@forEach
                byId[id] = url
            }
        }
    }


    /** null means: no confirmed photo — the screen falls back to the initial. */
    fun photo(playerId: Long?): String? = playerId?.let { byId[it] }

    fun clear() = byId.clear()
}

/** Coverage numbers for the source line, read from `lineups_index.json`. */
data class LineupCoverage(
    val matches: Int?,
    val withFotmobId: Int?,
    val lineupStandard: Int?,
    val errors: Int?,
) {
    /** "200 من 406" — Latin digits, Arabic words. */
    fun sourceLine(): String? {
        val have = lineupStandard ?: return null
        val all = matches ?: return null
        return "$have من $all"
    }

    companion object {
        fun parse(raw: String): LineupCoverage? = runCatching {
            val counts = JSONObject(raw).optJSONObject("counts") ?: return null
            LineupCoverage(
                matches = counts.optIntOrNull("matches"),
                withFotmobId = counts.optIntOrNull("with_fotmob_id"),
                lineupStandard = counts.optIntOrNull("lineup_standard"),
                errors = counts.optIntOrNull("errors"),
            )
        }.getOrNull()
    }
}

/**
 * One player as `lineups/<match>.json` gives him.
 *
 * `photo` arrived in the feed on 2026-12-06 for the fresher files (95% of
 * starters). Files written before that carry no photo at all, so [photo] is
 * null and the capsule draws the initial instead — same 63px capsule, same
 * 50px face.
 */
data class LineupPlayer(
    val playerId: Long?,
    val nameLatin: String?,
    val nameAr: String?,
    val photo: String?,
    val shirtNumber: String?,
    val position: String?,
    /** Pitch coordinates, 0..1, only on starters. */
    val x: Double?,
    val y: Double?,
)

data class LineupTeam(
    val teamId: Long?,
    val teamNameLatin: String?,
    val formation: String?,
    val coach: Coach?,
    val starters: List<LineupPlayer> = emptyList(),
    val bench: List<LineupPlayer> = emptyList(),
)

data class Lineup(
    val matchKey: String?,
    val fotmobMatchId: String?,
    val venue: String?,
    val referee: String?,
    val home: LineupTeam?,
    val away: LineupTeam?,
) {
    /** Lineup state for the header: confirmed when both sides have 11. */
    val state: LineupState
        get() = when {
            (home?.starters?.size ?: 0) >= 11 && (away?.starters?.size ?: 0) >= 11 -> LineupState.CONFIRMED
            home != null || away != null -> LineupState.EXPECTED
            else -> LineupState.NONE
        }

    companion object {
        fun parse(raw: String): Lineup? = runCatching {
            val o = JSONObject(raw)
            Lineup(
                matchKey = o.optStringOrNull("match_key"),
                fotmobMatchId = o.optStringOrNull("fotmob_match_id"),
                venue = o.optStringOrNull("venue"),
                referee = o.optStringOrNull("referee"),
                home = o.optJSONObject("home")?.let(::team),
                away = o.optJSONObject("away")?.let(::team),
            )
        }.getOrNull()

        private fun team(o: JSONObject) = LineupTeam(
            teamId = o.optLongOrNull("team_id"),
            teamNameLatin = o.optStringOrNull("team_name_latin"),
            formation = o.optStringOrNull("formation"),
            coach = o.optJSONObject("coach")?.let {
                Coach(it.optStringOrNull("name_latin"), it.optStringOrNull("name_ar"))
            },
            starters = o.optJSONArray("starters").mapObjects(::player),
            bench = o.optJSONArray("bench").mapObjects(::player),
        )

        private fun player(o: JSONObject) = LineupPlayer(
            playerId = o.optLongOrNull("player_id"),
            nameLatin = o.optStringOrNull("name_latin"),
            nameAr = o.optStringOrNull("name_ar"),
            photo = o.optStringOrNull("photo"),
            shirtNumber = o.optStringOrNull("shirt_number"),
            position = o.optStringOrNull("position"),
            x = o.optDoubleOrNull("x"),
            y = o.optDoubleOrNull("y"),
        )
    }
}

enum class LineupState { CONFIRMED, EXPECTED, NONE }

private fun JSONObject.optStringOrNull(key: String): String? =
    if (!has(key) || isNull(key)) null else optString(key).takeIf { it.isNotBlank() && it != "null" }

private fun JSONObject.optIntOrNull(key: String): Int? =
    if (!has(key) || isNull(key)) null else optInt(key)

private fun JSONObject.optLongOrNull(key: String): Long? =
    if (!has(key) || isNull(key)) null else optLong(key)

private fun JSONObject.optDoubleOrNull(key: String): Double? =
    if (!has(key) || isNull(key)) null else optDouble(key)

private fun JSONObject.optBooleanOrNull(key: String): Boolean? =
    if (!has(key) || isNull(key)) null else optBoolean(key)

private fun <T> JSONArray?.mapObjects(map: (JSONObject) -> T): List<T> {
    if (this == null) return emptyList()
    val out = ArrayList<T>(length())
    for (i in 0 until length()) {
        val o = optJSONObject(i) ?: continue
        out += map(o)
    }
    return out
}
