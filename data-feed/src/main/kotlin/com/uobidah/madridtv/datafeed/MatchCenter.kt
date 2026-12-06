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

/**
 * The header a match_center row carries when match_live has no row for the fixture: the state the source last saw, the
 * score it printed, and the venue and referee when it names them. Each field is the file's own value or null.
 */
data class CenterHeader(
    val status: String?,
    val state: String?,
    val scoreHome: Int?,
    val scoreAway: Int?,
    val stadiumAr: String?,
    val refereeAr: String?
)

/** What the app takes from match_center.json: the ids a crest is joined on, the scorers' faces, and each match's header. */
data class MatchCenter(
    val teamIds: Map<String, TeamIds> = emptyMap(),
    val goals: Map<String, List<CenterGoal>> = emptyMap(),
    val headers: Map<String, CenterHeader> = emptyMap()
)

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
        val headers = LinkedHashMap<String, CenterHeader>()
        for (o in rows) {
            val key = o.str("match_key")
            if (key == null) { o.drop("row without match_key"); continue }
            ids[key] = TeamIds(o.int("home_team_id")?.toString(), o.int("away_team_id")?.toString())
            // The header is read whether or not the row has ids: a fixture the live file does not carry still knows
            // what the source last said about it. A row that says nothing at all is not stored.
            val header = CenterHeader(o.str("status"), o.str("state"), o.int("score_home"), o.int("score_away"), o.str("stadium_ar"), o.str("referee_ar"))
            if (header.status != null || header.state != null || header.scoreHome != null || header.scoreAway != null || header.stadiumAr != null || header.refereeAr != null) headers[key] = header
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
        return Parsed(MatchCenter(ids, goals, headers), issues)
    }
}
