package com.uobidah.madridtv.screendetails

import android.util.Log
import org.json.JSONObject

/**
 * match_table.json, read for one fixture: the league table the two clubs play in.
 *
 * The file publishes one entry per league and says of itself which entries may be drawn: only `state == "ok"` may,
 * and `incomplete_names`, `error` and `no_rows` must not be drawn until the source is fixed. That instruction is
 * honoured here rather than worked around - a table the publisher cannot vouch for is not a table.
 *
 * The join is the ys team id the card already carries, never a name: five clubs in this file are called الأهلي, so a
 * name identifies no club. A fixture whose ids are in no drawable table gets no block at all, which is the honest
 * answer - a different league's table under his match would be worse than no table.
 *
 * A table is this fixture's table only when it holds BOTH ids. One id is not enough, and that is not caution, it is
 * what the file does: الأهلي's id sits in the Egyptian Premier League, in two group tables and in the Confederation Cup
 * list at once, so a single id would put a group table under a league match and a league table under a cup tie. When
 * only one side's id is known, the table is drawn only if that id is in exactly one drawable table, and a tie between
 * two tables means the file cannot say which league this fixture is in, so nothing is drawn.
 *
 * Nothing is computed that the file does not publish: there is no `played` column because the feed does not carry one,
 * and no goal difference because the file does not publish it either. A gap he can see is a question he can ask; a
 * number invented here is a fact he would repeat to someone.
 */
data class LeagueTableUi(
    /** The publisher's own Latin name for the league. Used for logging and identity, never drawn on an Arabic page. */
    val leagueLatin: String?,
    val rows: List<LeagueRowUi>,
    val homeYsId: String?,
    val awayYsId: String?
) {
    /** How many rows are one of the two clubs in this match: two in a normal table, fewer when one id is absent. */
    val highlighted: Int get() = rows.count { it.isMatchSide }
}

/** One club's row. Every value is optional because the file publishes a field only when the source has it. */
data class LeagueRowUi(
    val rank: Int?,
    val name: String,
    val crest: String?,
    val points: Int?,
    val won: Int?,
    val drawn: Int?,
    val lost: Int?,
    val goalsFor: Int?,
    val goalsAgainst: Int?,
    val isMatchSide: Boolean
)

object LeagueTableReader {
    private const val TAG = "ArdaLeagueTable"
    private const val SCHEMA = 1

    fun find(root: JSONObject?, homeYsId: String?, awayYsId: String?): LeagueTableUi? {
        if (root == null) return null
        if (homeYsId.isNullOrBlank() && awayYsId.isNullOrBlank()) return null
        if (root.has("schema") && root.optInt("schema", -1) != SCHEMA) {
            try { Log.w(TAG, "match_table schema ${root.opt("schema")} is not $SCHEMA; drawing no table") } catch (_: Throwable) { }
            return null
        }
        val tables = root.optJSONArray("tables") ?: return null
        val wanted = setOfNotNull(homeYsId?.takeIf { it.isNotBlank() }, awayYsId?.takeIf { it.isNotBlank() })
        if (wanted.isEmpty()) return null
        // Both ids known means the table has to hold both. One id known means it has to be unambiguous.
        val required = wanted.size
        var best: JSONObject? = null
        var bestScore = 0
        var bestCount = 0
        for (i in 0 until tables.length()) {
            val t = tables.optJSONObject(i) ?: continue
            if (t.optString("state") != "ok") continue
            val rows = t.optJSONArray("rows") ?: continue
            var score = 0
            for (id in wanted) {
                var found = false
                for (j in 0 until rows.length()) {
                    if (rows.optJSONObject(j)?.optString("ys_team_id").orEmpty() == id) { found = true; break }
                }
                if (found) score++
            }
            if (score > bestScore) { best = t; bestScore = score; bestCount = 1 }
            else if (score == bestScore && score > 0) bestCount++
        }
        val table = best ?: return null
        if (bestScore < required) {
            try { Log.i(TAG, "no drawable table holds both sides ($homeYsId, $awayYsId); drawing nothing") } catch (_: Throwable) { }
            return null
        }
        if (bestCount > 1) {
            try { Log.i(TAG, "two drawable tables hold this fixture; the file cannot say which league; drawing nothing") } catch (_: Throwable) { }
            return null
        }
        val out = ArrayList<LeagueRowUi>()
        val rows = table.optJSONArray("rows") ?: return null
        for (i in 0 until rows.length()) {
            val r = rows.optJSONObject(i) ?: continue
            val name = r.optString("name_ar").trim()
            if (name.isEmpty()) continue
            val id = r.optString("ys_team_id").orEmpty()
            out += LeagueRowUi(
                rank = int(r, "rank"),
                name = name,
                crest = r.optString("crest").takeIf { it.isNotBlank() },
                points = int(r, "points"),
                won = int(r, "won"),
                drawn = int(r, "drawn"),
                lost = int(r, "lost"),
                goalsFor = int(r, "goals_for"),
                goalsAgainst = int(r, "goals_against"),
                isMatchSide = id.isNotEmpty() && (id == homeYsId || id == awayYsId)
            )
        }
        if (out.isEmpty()) return null
        return LeagueTableUi(
            leagueLatin = table.optString("league_name_latin").takeIf { it.isNotBlank() },
            rows = out.sortedWith(compareBy(nullsLast()) { it.rank }),
            homeYsId = homeYsId, awayYsId = awayYsId
        )
    }

    /** A number the file publishes, or null. A missing key and a null value mean the same thing: not published. */
    private fun int(o: JSONObject, key: String): Int? =
        if (o.has(key) && !o.isNull(key)) o.optInt(key) else null
}
