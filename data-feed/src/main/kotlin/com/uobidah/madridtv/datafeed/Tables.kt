package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.LeagueTable
import com.uobidah.madridtv.contracts.LeagueTableRow

/**
 * match_table.json: the league tables the collector publishes. A table is kept whole or dropped: a half table would put
 * clubs in the wrong order, and the source flags the ones it could not read (state is "ok" only when it read every name
 * and the wins, losses and draws add up), so [LeagueTable.complete] carries that flag to the screen.
 *
 * The rows are read in the order the file prints them; the rank in the row is kept as published and never recomputed.
 */
object TableParser {

    class Read(val tables: List<LeagueTable>, val updatedMs: Long?)

    fun parse(text: String): Parsed<Read> {
        val issues = ArrayList<ParseIssue>()
        val root = try {
            (Json.parse(text) as? JsonObj)?.let { Obj(it, "$", issues) }
        } catch (e: JsonException) {
            issues.add(ParseIssue("$", "invalid JSON: ${e.message}")); null
        } ?: return Parsed(null, issues)
        val tables = root.objs("tables") ?: run { issues.add(ParseIssue("$.tables", "missing")); return Parsed(null, issues) }
        val out = tables.mapNotNull { t ->
            val id = t.str("league_id")
            val name = t.str("league_name_latin")
            if (id == null || name == null) { t.drop("needs league_id and league_name_latin"); return@mapNotNull null }
            val complete = t.str("state") == "ok"
            val rows = (t.objs("rows") ?: emptyList()).mapNotNull { r ->
                val rank = r.int("rank"); val nameAr = r.str("name_ar")
                if (rank == null || nameAr.isNullOrBlank()) { r.drop("row without rank or Arabic name"); return@mapNotNull null }
                LeagueTableRow(
                    rank = rank,
                    teamId = r.str("ys_team_id"),
                    nameAr = nameAr,
                    crestUrl = r.str("crest")?.takeIf { it.startsWith("https://") },
                    points = r.int("points") ?: 0,
                    won = r.int("won") ?: 0,
                    drawn = r.int("drawn") ?: 0,
                    lost = r.int("lost") ?: 0,
                    goalsFor = r.int("goals_for") ?: 0,
                    goalsAgainst = r.int("goals_against") ?: 0
                )
            }
            if (rows.isEmpty()) { t.drop("no readable rows"); return@mapNotNull null }
            LeagueTable(id = id, nameLatin = name, complete = complete, rows = rows)
        }
        return Parsed(Read(out, root.time("updated_at") ?: root.time("generated_utc")), issues)
    }
}
