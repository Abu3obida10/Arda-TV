package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.LineupPlayer
import com.uobidah.madridtv.contracts.LineupRow
import com.uobidah.madridtv.contracts.TeamLineup

/** ys_lineups.json as read. [rows] keep the file's order. Join to a match on [LineupRow.id] = match_live ys_match_id, never on names. */
data class LineupFeed(val generatedAtUtcMs: Long?, val windowFromUtcMs: Long?, val windowToUtcMs: Long?, val rows: List<LineupRow>) {
    fun byYsId(id: String): LineupRow? = rows.firstOrNull { it.id == id }
}

/**
 * ys_lineups.json, rows[]. Rules, all from the published file of 2026-12-04 19:39Z:
 * - The file has no "schema" field, so none is checked. The top level must be an object with a rows array.
 * - A side is a TeamLineup only when the file says lineup_status "confirmed" AND the side has at least one starter. A not_yet row, an empty side, or any
 *   other status gives null for that side: no lineup, never an empty lineup. A status other than confirmed or not_yet is reported as a ParseIssue and
 *   read as no lineup, because the contract cannot say "predicted" and a predicted lineup must not look confirmed.
 * - formation and coach are carried as published, blank is absent. number is read from a numeric string or a JSON integer; anything else is absent
 *   and reported. pos and reason are never in this file: null. bench and absent are not in this file: empty lists, which here means "not carried", not
 *   "none". A starters count other than 11 is kept as published and reported.
 * - name is the Arabic name; when the file has none, name_latin is used and reported (see player()). Not expressible in the contract, so not carried: image, team_logo, per-side lineup_type and source, fotmob_lineup_type,
 *   lineup_status_ar, checks.
 */
object LineupParser {
    fun parse(text: String): Parsed<LineupFeed> {
        val issues = ArrayList<ParseIssue>()
        val r = try {
            (Json.parse(text) as? JsonObj)?.let { Obj(it, "$", issues) } ?: run { issues.add(ParseIssue("$", "top level is not an object")); return Parsed(null, issues) }
        } catch (e: JsonException) { issues.add(ParseIssue("$", "invalid JSON: ${e.message}")); return Parsed(null, issues) }
        val rows = r.objs("rows") ?: run { issues.add(ParseIssue("$.rows", "missing")); return Parsed(null, issues) }
        val seen = HashSet<String>()
        val out = rows.mapNotNull { o ->
            val id = o.str("id"); val ko = o.time("kickoff_utc"); val home = o.str("home_name"); val away = o.str("away_name")
            if (id == null || ko == null || home == null || away == null) { o.drop("missing id, kickoff_utc, home_name or away_name"); return@mapNotNull null }
            if (!seen.add(id)) { issues.add(ParseIssue(o.path, "duplicate id $id ignored (first kept)")); return@mapNotNull null }
            val status = o.str("lineup_status")
            val usable = status == "confirmed"
            if (!usable && status != "not_yet") issues.add(ParseIssue("${o.path}.lineup_status", "unknown status '${status ?: "absent"}', read as no lineup"))
            LineupRow(id, ko, home, away, if (usable) side(o.obj("home"), "${o.path}.home", issues) else null, if (usable) side(o.obj("away"), "${o.path}.away", issues) else null)
        }
        return Parsed(LineupFeed(r.time("generated_at"), r.time("window_from"), r.time("window_to"), out), issues)
    }

    private fun side(o: Obj?, path: String, issues: MutableList<ParseIssue>): TeamLineup? {
        o ?: return null
        val starters = (o.objs("starters") ?: emptyList()).mapNotNull { player(it, issues) }
        if (starters.isEmpty()) return null
        if (starters.size != 11) issues.add(ParseIssue("$path.starters", "${starters.size} starters, kept as published"))
        return TeamLineup(o.str("formation")?.trim()?.ifEmpty { null }, o.str("coach")?.trim()?.ifEmpty { null }, starters, emptyList(), emptyList())
    }

    private fun player(p: Obj, issues: MutableList<ParseIssue>): LineupPlayer? {
        val arabic = p.str("name")?.trim()?.ifEmpty { null }
        // DECISION, not in the contract: name is not null there. A fotmob-sourced side carries only name_latin (real row 5868151, 22 of 22 starters).
        // Dropping them would hide a real lineup, so the published Latin name is used, and every such player is reported as an issue.
        val name = arabic ?: p.str("name_latin")?.trim()?.ifEmpty { null }?.also { issues.add(ParseIssue(p.path, "no Arabic name, name_latin used")) }
            ?: run { p.drop("player without name or name_latin"); return null }
        val raw = p.entries()["number"]
        val number = when (raw) {
            null, JsonNull -> null
            is JsonStr -> raw.value.trim().takeIf { it.matches(Regex("\\d{1,2}")) }?.toInt() ?: run { issues.add(ParseIssue("${p.path}.number", "not a shirt number, read as absent")); null }
            is JsonNum -> raw.toIntOrNull() ?: run { issues.add(ParseIssue("${p.path}.number", "not an integer, read as absent")); null }
            else -> { issues.add(ParseIssue("${p.path}.number", "unexpected type, read as absent")); null }
        }
        return LineupPlayer(name, p.str("slug")?.ifEmpty { null }, number, null, null)
    }
}
