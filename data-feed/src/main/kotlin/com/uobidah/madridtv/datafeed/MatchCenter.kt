package com.uobidah.madridtv.datafeed

/**
 * match_center.json, read for the two things no other published file carries: the per-match team ids and the scorers'
 * faces.
 *
 * The crest file names a club by its ysscores team id, and that id is published nowhere else: match_live carries no team
 * ids at all and match_channels carries slugs. Five entries of the crest file are called الأهلي, so a name is never a
 * key, and a club with no id here draws no crest at all.
 */

/** One match's two team ids, in the ysscores id space the crest file is keyed on. */
data class TeamIds(val home: String?, val away: String?)

/**
 * One goal as match_center prints it: which side it counts for, the scorer, the minute, the kind and the face.
 * [type] is the file's own word (goal, penalty_goal, own_goal); [photo] is null when the file has no face for him.
 */
data class CenterGoal(val home: Boolean, val player: String, val minute: Int, val type: String?, val photo: String?)

/** What the app takes from match_center.json: the ids a crest is joined on, and the scorers' faces. */
data class MatchCenter(val teamIds: Map<String, TeamIds> = emptyMap(), val goals: Map<String, List<CenterGoal>> = emptyMap())

object MatchCenterParser {
    /**
     * match_center.json schema 4: matches[] rows carrying match_key, home_team_id/away_team_id and a scorers object of
     * home[] and away[]. A row without a key is dropped and reported; an absent id or face stays null rather than being
     * filled from anything else on the row.
     */
    fun parse(text: String): Parsed<MatchCenter> {
        val issues = ArrayList<ParseIssue>()
        val root = try { (Json.parse(text) as? JsonObj)?.let { Obj(it, "$", issues) } } catch (e: JsonException) { issues.add(ParseIssue("$", "invalid JSON: " + (e.message ?: ""))); null }
            ?: return Parsed(null, issues)
        if ((root.entries()["schema"] as? JsonNum)?.raw != "4") { issues.add(ParseIssue("$.schema", "unsupported schema, expected 4")); return Parsed(null, issues) }
        val rows = root.objs("matches") ?: run { issues.add(ParseIssue("$.matches", "missing")); return Parsed(null, issues) }
        val ids = LinkedHashMap<String, TeamIds>()
        val goals = LinkedHashMap<String, List<CenterGoal>>()
        for (o in rows) {
            val key = o.str("match_key")
            if (key == null) { o.drop("row without match_key"); continue }
            ids[key] = TeamIds(o.int("home_team_id")?.toString(), o.int("away_team_id")?.toString())
            val scorers = o.obj("scorers") ?: continue
            val list = ArrayList<CenterGoal>()
            for (side in listOf(true to "home", false to "away")) {
                for (g in scorers.objs(side.second) ?: emptyList()) {
                    val player = g.str("player")
                    val minute = g.int("minute")
                    if (player == null || minute == null) { g.drop("goal without a scorer or a minute"); continue }
                    list.add(CenterGoal(side.first, player, minute, g.str("type"), g.str("photo")?.takeIf { it.startsWith("https://") }))
                }
            }
            if (list.isNotEmpty()) goals[key] = list
        }
        return Parsed(MatchCenter(ids, goals), issues)
    }
}
