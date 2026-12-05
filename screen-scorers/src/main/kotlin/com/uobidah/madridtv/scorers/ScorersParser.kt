package com.uobidah.madridtv.scorers

import org.json.JSONArray
import org.json.JSONObject

/**
 * Reads league_scorers.json. Strict about what it keeps: a row needs a name and an integer value, otherwise it is
 * dropped rather than filled in. A malformed body throws, so the caller keeps its saved copy instead of showing a
 * half-read file.
 */
object ScorersParser {

    /** The statuses the screen may list. Anything else (season_unverified, skipped, a status added later) stays hidden. */
    val LISTED_STATUSES: Set<String> = setOf("ok", "partial", "no_source")

    /** Rows kept per list: the cap the published bundle carries. */
    const val MAX_ROWS = 15

    fun parse(body: String): List<ScCompetition> {
        val root = JSONObject(body)
        val array = root.getJSONArray("competitions")
        val out = ArrayList<ScCompetition>(array.length())
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val nameAr = o.textOrNull("competition_ar") ?: continue
            out += ScCompetition(
                nameAr = nameAr,
                nameEn = o.textOrNull("competition_en"),
                leagueId = o.idOrNull("fotmob_league_id"),
                seasonLabel = o.textOrNull("season_label"),
                status = o.textOrNull("status") ?: "",
                source = o.textOrNull("source"),
                updated = o.textOrNull("updated"),
                scorers = players(o.optJSONArray("scorers")),
                assists = players(o.optJSONArray("assists"))
            )
        }
        return out
    }

    private fun players(array: JSONArray?): List<ScPlayer> {
        if (array == null) return emptyList()
        val list = ArrayList<ScPlayer>(array.length())
        for (i in 0 until array.length()) {
            val p = array.optJSONObject(i) ?: continue
            val name = p.textOrNull("player_en") ?: continue
            if (!p.has("value") || p.isNull("value")) continue
            val value = p.optInt("value", Int.MIN_VALUE)
            if (value == Int.MIN_VALUE) continue
            list += ScPlayer(
                rank = p.optInt("rank", i + 1),
                name = name,
                teamAr = p.textOrNull("team_ar"),
                teamEn = p.textOrNull("team_en"),
                teamId = p.idOrNull("fotmob_team_id"),
                playerId = p.idOrNull("fotmob_player_id"),
                value = value,
                matches = p.countOrNull("matches"),
                penalties = p.countOrNull("penalties")?.takeIf { it <= value }
            )
        }
        return list.sortedBy { it.rank }.take(MAX_ROWS)
    }

    private fun JSONObject.textOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key).trim().ifEmpty { null }

    /** A published id as text. Kept as text so a large id is never rounded through a double. */
    private fun JSONObject.idOrNull(key: String): String? =
        if (!has(key) || isNull(key)) null else optLong(key).takeIf { it > 0L }?.toString()

    /** A published count, or null. Null is not zero: the screen must be able to tell "no source" from "none". */
    private fun JSONObject.countOrNull(key: String): Int? =
        if (!has(key) || isNull(key)) null else optInt(key, -1).takeIf { it >= 0 }
}

/** Which competitions the screen shows, in the file's order. Hidden ones never reach the UI. */
object ScorersPresenter {
    fun entries(all: List<ScCompetition>): List<ScEntry> =
        all.filter { it.status in ScorersParser.LISTED_STATUSES }.map { ScEntry(it) }
}
