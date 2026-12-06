package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.MatchAlert

/** match_alerts.json as read: the published alert list and the window the collector keeps it for. */
data class AlertFeed(val updatedAtUtcMs: Long?, val windowHours: Int?, val alerts: List<MatchAlert>)

/**
 * match_alerts.json. Rules, from the published file of 2026-12-05 14:03Z:
 * - The top level must be an object with an `alerts` array. `updated_at` and `window_hours` are carried as published.
 * - An alert without an id, a kind, a match_key or a timestamp is dropped and reported: it cannot be de-duplicated or
 *   placed in time, so showing it would either repeat it forever or place it at the wrong minute.
 * - The same id twice keeps the first and reports the second, so a collector that merges two sources cannot make the
 *   app post the same goal twice.
 * - `minute` is read from a JSON integer or a numeric string; anything else is absent and reported.
 * - `team` and `player` are the feed's Arabic strings and are kept as published. `formation` is read for a lineup alert
 *   only: its home and away strings, when they are strings.
 */
object AlertParser {
    fun parse(text: String): Parsed<AlertFeed> {
        val issues = ArrayList<ParseIssue>()
        val top = try {
            (Json.parse(text) as? JsonObj)?.let { Obj(it, "$", issues) }
                ?: run { issues.add(ParseIssue("$", "top level is not an object")); return Parsed(null, issues) }
        } catch (e: JsonException) {
            issues.add(ParseIssue("$", "invalid JSON: ${e.message}"))
            return Parsed(null, issues)
        }
        val rows = top.objs("alerts") ?: run { issues.add(ParseIssue("$.alerts", "missing")); return Parsed(null, issues) }
        val seen = HashSet<String>()
        val out = rows.mapNotNull { o ->
            val id = o.str("id")
            val kind = o.str("kind")
            val matchKey = o.str("match_key")
            // The collector stamps an alert with first_seen_utc; older files carry ts_utc. Either places it in time, and
            // requiring the wrong one would have dropped every alert the day the file changed.
            val ts = o.time("first_seen_utc") ?: o.time("ts_utc")
            if (id == null || kind == null || matchKey == null || ts == null) {
                o.drop("missing id, kind, match_key or a timestamp")
                return@mapNotNull null
            }
            if (!seen.add(id)) {
                issues.add(ParseIssue(o.path, "duplicate id $id ignored (first kept)"))
                return@mapNotNull null
            }
            val formation = o.obj("formation")
            MatchAlert(
                id = id,
                kind = kind,
                matchKey = matchKey,
                tsUtcMs = ts,
                minute = o.int("minute"),
                teamAr = o.str("team")?.takeIf { it.isNotBlank() },
                playerAr = o.str("player")?.takeIf { it.isNotBlank() },
                competitionAr = o.str("competition_ar")?.takeIf { it.isNotBlank() },
                formationHome = formation?.str("home")?.takeIf { it.isNotBlank() },
                formationAway = formation?.str("away")?.takeIf { it.isNotBlank() },
                kickoffUtcMs = o.time("kickoff_utc"),
                homeNameAr = o.str("home_name_ar")?.takeIf { it.isNotBlank() },
                awayNameAr = o.str("away_name_ar")?.takeIf { it.isNotBlank() }
            )
        }
        return Parsed(AlertFeed(top.time("updated_at"), top.int("window_hours"), out), issues)
    }
}
