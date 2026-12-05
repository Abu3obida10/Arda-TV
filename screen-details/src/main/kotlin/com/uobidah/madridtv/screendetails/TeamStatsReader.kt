package com.uobidah.madridtv.screendetails

import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Reads team_stats.json into [TeamStatsMatch] for one fixture.
 *
 * The file is keyed by ys_match_id and every entry repeats its match_key, so the join is tried on the card's exact
 * match_key first and on the ys_match_id second: a card carries the ys id only when a live row has one, and the
 * match_key is always there. Absent is absent: a side with no entry comes back null and nothing is drawn for it.
 * A schema other than 1, or a matches object that is not an object, is not read half-way - the result is null.
 */
object TeamStatsReader {
    private const val TAG = "ArdaTeamStats"
    private const val SCHEMA = 1

    fun find(root: JSONObject?, matchKey: String?, ysMatchId: String?): TeamStatsMatch? {
        if (root == null) return null
        val matches = root.optJSONObject("matches") ?: return null
        if (root.has("schema") && root.optInt("schema", -1) != SCHEMA) {
            try { Log.w(TAG, "team_stats schema ${root.opt("schema")} is not $SCHEMA; drawing no team block") } catch (_: Throwable) { }
            return null
        }
        var hit: JSONObject? = null
        if (!matchKey.isNullOrBlank()) {
            val keys = matches.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val o = matches.optJSONObject(k) ?: continue
                if (o.optString("match_key") == matchKey) { hit = o; break }
            }
        }
        if (hit == null && !ysMatchId.isNullOrBlank()) hit = matches.optJSONObject(ysMatchId)
        val row = hit ?: return null
        val home = side(row.optJSONObject("home"))
        val away = side(row.optJSONObject("away"))
        if (home == null && away == null) return null
        return TeamStatsMatch(row.optString("match_key").takeIf { it.isNotBlank() }, home, away)
    }

    private fun side(o: JSONObject?): TeamSeason? {
        if (o == null) return null
        val s = TeamSeason(
            ysTeamId = text(o, "ys_team_id"),
            competitionAr = text(o, "stats_competition_ar"),
            position = int(o, "position"),
            played = int(o, "played"),
            won = int(o, "won"),
            drawn = int(o, "drawn"),
            lost = int(o, "lost"),
            goalsFor = int(o, "goals_for"),
            goalsAgainst = int(o, "goals_against"),
            goalDiff = int(o, "goal_diff"),
            points = int(o, "points"),
            cleanSheets = int(o, "clean_sheets"),
            yellowCards = int(o, "yellow_cards"),
            redCards = int(o, "red_cards"),
            penalties = int(o, "penalties"),
            penaltiesMissed = int(o, "penalties_missed"),
            disallowedGoals = int(o, "disallowed_goals"),
            ownGoals = int(o, "own_goals"),
            woodwork = int(o, "woodwork"),
            possession = num(o.opt("avg_possession")),
            shots = num(o.opt("shots_per_match")),
            shotsOnTarget = num(o.opt("shots_on_target_per_match")),
            form = form(o.optJSONArray("form_last5")),
            scorers = players(o.optJSONArray("top_scorers")),
            assists = players(o.optJSONArray("top_assists")),
            coach = o.optJSONObject("coach")?.let { text(it, "name_ar") },
            squad = squad(o.optJSONObject("squad"))
        )
        return if (s.isEmpty) null else s
    }

    private fun form(arr: JSONArray?): List<FormLine> {
        if (arr == null) return emptyList()
        val out = ArrayList<FormLine>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val hg = int(o, "score_home")
            val ag = int(o, "score_away")
            val score = if (hg != null && ag != null) "$hg-$ag" else null
            out += FormLine(text(o, "result"), score, text(o, "home_ar"), text(o, "away_ar"), text(o, "ys_match_id"))
        }
        return out
    }

    private fun players(arr: JSONArray?): List<PlayerLine> {
        if (arr == null) return emptyList()
        val out = ArrayList<PlayerLine>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = text(o, "player_ar") ?: continue
            out += PlayerLine(int(o, "rank"), name, int(o, "value"), text(o, "ys_player_id"), text(o, "photo"), int(o, "penalties"))
        }
        return out
    }

    private fun squad(o: JSONObject?): Squad? {
        if (o == null) return null
        val s = Squad(
            size = num(o.opt("squad_size"))?.roundToInt(),
            foreign = num(o.opt("foreign_players"))?.roundToInt(),
            avgAge = num(o.opt("avg_age")),
            marketValue = text(o, "market_value")
        )
        return if (s.isEmpty) null else s
    }

    private fun text(o: JSONObject, key: String): String? =
        o.optString(key).takeIf { it.isNotBlank() && it != "null" }?.let { latin(it) }

    private fun int(o: JSONObject, key: String): Int? = num(o.opt(key))?.roundToInt()

    /** A number, or a number printed as text ("52", "52.46", "52.46%", "1,234"); anything else is absent. */
    private fun num(v: Any?): Double? = when (v) {
        null, JSONObject.NULL -> null
        is Number -> v.toDouble()
        is String -> latin(v).trim().removeSuffix("%").replace(",", "").trim().toDoubleOrNull()
        else -> null
    }

    /**
     * The app draws Latin digits throughout, and in the kit's font an Arabic-Indic digit can read as another number
     * (the five is a ring that reads as a zero). A string that arrives in Arabic-Indic or Persian form is converted
     * here, so no digit of that form is ever drawn.
     */
    private fun latin(s: String): String {
        var plain = true
        for (c in s) if (c in '\u0660'..'\u0669' || c in '\u06F0'..'\u06F9') { plain = false; break }
        if (plain) return s
        val b = StringBuilder(s.length)
        for (c in s) b.append(
            when (c) {
                in '\u0660'..'\u0669' -> '0' + (c - '\u0660')
                in '\u06F0'..'\u06F9' -> '0' + (c - '\u06F0')
                else -> c
            }
        )
        return b.toString()
    }
}
