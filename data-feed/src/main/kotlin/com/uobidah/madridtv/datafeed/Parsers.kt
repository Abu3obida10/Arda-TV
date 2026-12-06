package com.uobidah.madridtv.datafeed

/** Typed reader over one JSON object. A wrong type is reported and read as absent. Never converts. */
internal class Obj(private val o: JsonObj, val path: String, private val issues: MutableList<ParseIssue>) {
    fun has(k: String) = o[k].let { it != null && it !is JsonNull }
    private fun bad(k: String, want: String) { issues.add(ParseIssue("$path.$k", "expected $want")) }
    fun str(k: String): String? = when (val v = o[k]) { null, JsonNull -> null; is JsonStr -> v.value; else -> { bad(k, "string"); null } }
    fun int(k: String): Int? = when (val v = o[k]) {
        null, JsonNull -> null
        is JsonNum -> v.toIntOrNull() ?: run { bad(k, "integer"); null }
        else -> { bad(k, "integer"); null }
    }
    fun long(k: String): Long? = when (val v = o[k]) {
        null, JsonNull -> null
        is JsonNum -> if (v.isInteger) v.raw.toLongOrNull() else { bad(k, "integer"); null }
        else -> { bad(k, "integer"); null }
    }
    fun dbl(k: String): Double? = when (val v = o[k]) {
        null, JsonNull -> null
        is JsonNum -> v.toDoubleOrNull()
        else -> { bad(k, "number"); null }
    }
    fun bool(k: String): Boolean? = when (val v = o[k]) { null, JsonNull -> null; is JsonBool -> v.value; else -> { bad(k, "boolean"); null } }
    fun time(k: String): Long? {
        val s = str(k) ?: return null
        return IsoTime.parse(s) ?: run { issues.add(ParseIssue("$path.$k", "unreadable time")); null }
    }
    fun obj(k: String): Obj? = when (val v = o[k]) { null, JsonNull -> null; is JsonObj -> Obj(v, "$path.$k", issues); else -> { bad(k, "object"); null } }
    fun arr(k: String): List<JsonValue>? = when (val v = o[k]) { null, JsonNull -> null; is JsonArr -> v.items; else -> { bad(k, "array"); null } }
    fun objs(k: String): List<Obj>? = arr(k)?.mapIndexedNotNull { i, v ->
        if (v is JsonObj) Obj(v, "$path.$k[$i]", issues) else { issues.add(ParseIssue("$path.$k[$i]", "expected object")); null }
    }
    fun strings(k: String): List<String>? = arr(k)?.mapIndexedNotNull { i, v ->
        if (v is JsonStr) v.value else { issues.add(ParseIssue("$path.$k[$i]", "expected string")); null }
    }
    /**
     * The first of these keys that is present and readable, else null. A producer that renames a key in either
     * direction still reads: the h2h meetings moved from snake_case (date_utc, home_goals) to camelCase (dateUtc,
     * homeGoals) in the published file, and reading only one spelling emptied the block for every match.
     */
    fun strAny(vararg ks: String): String? { for (k in ks) str(k)?.let { return it }; return null }
    fun intAny(vararg ks: String): Int? { for (k in ks) int(k)?.let { return it }; return null }
    fun timeAny(vararg ks: String): Long? { for (k in ks) time(k)?.let { return it }; return null }

    fun entries(): Map<String, JsonValue> = o.fields
    fun drop(why: String) { issues.add(ParseIssue(path, "row dropped: $why")) }
}

object IsoTime {
    /** Epoch ms to the yyyy-MM-ddTHH:mm:ss.SSSZ text the files use. */
    fun format(ms: Long): String {
        val days = Math.floorDiv(ms, 86_400_000L); val rem = Math.floorMod(ms, 86_400_000L)
        val z = days + 719468; val era = Math.floorDiv(z, 146097L); val doe = z - era * 146097
        val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
        val doy = doe - (365 * yoe + yoe / 4 - yoe / 100); val mp = (5 * doy + 2) / 153
        val d = doy - (153 * mp + 2) / 5 + 1; val m = if (mp < 10) mp + 3 else mp - 9
        val y = yoe + era * 400 + (if (m <= 2) 1 else 0)
        return "%04d-%02d-%02dT%02d:%02d:%02d.%03dZ".format(y, m, d, rem / 3_600_000, rem / 60_000 % 60, rem / 1000 % 60, rem % 1000)
    }

    private val RX = Regex("^(\\d{4})-(\\d{2})-(\\d{2})T(\\d{2}):(\\d{2}):(\\d{2})(?:\\.(\\d{1,9}))?Z$")
    /** Epoch milliseconds, or null when the text is not a UTC ISO time. */
    fun parse(s: String): Long? {
        val m = RX.matchEntire(s) ?: return null
        val (y, mo, d, h, mi, se) = m.destructured.let { listOf(it.component1(), it.component2(), it.component3(), it.component4(), it.component5(), it.component6()).map(String::toInt) }
        if (mo !in 1..12 || d !in 1..31 || h > 23 || mi > 59 || se > 60) return null
        val ms = m.groupValues[7].padEnd(3, '0').take(3).ifEmpty { "0" }.toInt()
        // days from civil (Howard Hinnant)
        val yy = if (mo <= 2) y - 1 else y
        val era = (if (yy >= 0) yy else yy - 399) / 400
        val yoe = yy - era * 400
        val doy = (153 * (mo + (if (mo > 2) -3 else 9)) + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        val days = era.toLong() * 146097 + doe - 719468
        return ((days * 24 + h) * 60 + mi) * 60_000 + se * 1000L + ms
    }
}

private operator fun <T> List<T>.component6(): T = this[5]

object FeedParsers {
    private fun root(text: String, issues: MutableList<ParseIssue>): Obj? = try {
        (Json.parse(text) as? JsonObj)?.let { Obj(it, "$", issues) } ?: run { issues.add(ParseIssue("$", "top level is not an object")); null }
    } catch (e: JsonException) { issues.add(ParseIssue("$", "invalid JSON: ${e.message}")); null }

    private fun schemaOk(r: Obj, want: String, issues: MutableList<ParseIssue>): Boolean {
        val s = (r.entries()["schema"])
        val got = when (s) { is JsonNum -> s.raw; is JsonStr -> s.value; else -> null }
        if (got != want) { issues.add(ParseIssue("$.schema", "unsupported schema '${got ?: "absent"}', expected '$want'")); return false }
        return true
    }

    private fun <T> dedupe(rows: List<T>, key: (T) -> String, issues: MutableList<ParseIssue>, what: String): List<T> {
        val seen = HashSet<String>()
        return rows.filter { if (seen.add(key(it))) true else { issues.add(ParseIssue(what, "duplicate match_key ${key(it)} ignored (first kept)")); false } }
    }

    /**
     * A club id as match_live states it. Two shapes are published or announced for the same fact: a bare number
     * ("101745", what the file carries today) and the prefixed form ("ys:101745", what the writer will publish), and
     * the alias names home_id/away_id. Read as an id, never as a number, so neither shape is a guess.
     */
    private fun idOf(o: Obj, vararg names: String): String? {
        for (n in names) {
            // The number shape first: that is what the file carries today, and reading it as a string would report a
            // type issue on every row. The prefixed form is read when it arrives.
            val id = o.int(n)?.toString()?.removePrefix("ys:")?.trim() ?: continue
            if (id.isNotEmpty()) return id
        }
        return null
    }

    // ---- match_live.json ----
    fun matchLive(text: String): Parsed<List<LiveMatch>> {
        val issues = ArrayList<ParseIssue>()
        val r = root(text, issues) ?: return Parsed(null, issues)
        if (!schemaOk(r, "1", issues)) return Parsed(null, issues)
        val rows = r.objs("rows") ?: run { issues.add(ParseIssue("$.rows", "missing")); return Parsed(null, issues) }
        val out = rows.mapNotNull { o ->
            val key = o.str("match_key"); val home = o.str("home_ar"); val away = o.str("away_ar"); val raw = o.str("status")
            if (key == null || home == null || away == null || raw == null) { o.drop("missing match_key, home_ar, away_ar or status"); return@mapNotNull null }
            val status = when (raw) { "not_started" -> MatchStatus.NotStarted; "live" -> MatchStatus.Live; "finished" -> MatchStatus.Finished; "delayed" -> MatchStatus.Delayed; else -> MatchStatus.Unknown }
            LiveMatch(
                matchKey = key, ysMatchId = o.str("ys_match_id"), date = o.str("date"), kickoffUtcMs = o.time("kickoff_utc"),
                homeAr = home, awayAr = away, competitionAr = o.str("competition_ar"), roundAr = o.str("round_ar"),
                status = status, statusRaw = raw, minuteText = o.str("minute"),
                scoreHome = o.int("score_home"), scoreAway = o.int("score_away"),
                stadiumAr = o.str("stadium_ar"), refereeAr = o.str("referee_ar"),
                channelAr = o.str("channel_ar"), commentatorAr = o.str("commentator_ar"),
                channelDisputed = o.objs("channel_disputed")?.map { DisputedChannel(it.str("channel"), it.str("source"), it.str("role")) },
                opponentConflict = o.obj("opponent_conflict")?.let { OpponentConflict(it.str("value_used"), it.str("conflicting_value"), it.str("conflicting_source"), it.str("resolution")) },
                state = o.str("state"), kickoffState = o.str("kickoff_state"), statusNote = o.str("status_note"), note = o.str("note"),
                ysHomeTeamId = idOf(o, "ys_home_team_id", "home_id"), ysAwayTeamId = idOf(o, "ys_away_team_id", "away_id"), readAtUtcMs = o.time("read_at_utc"), sourceUrl = o.str("source_url"),
            )
        }
        return Parsed(dedupe(out, { it.matchKey }, issues, "$.rows"), issues)
    }

    fun matchLiveUpdatedAt(text: String): Long? = (runCatching { Json.parse(text) }.getOrNull() as? JsonObj)?.let { Obj(it, "$", ArrayList()).time("updated_at") }

    // ---- live_ticks.json ----
    fun liveTicks(text: String): Parsed<LiveTickFeed> {
        val issues = ArrayList<ParseIssue>()
        val r = root(text, issues) ?: return Parsed(null, issues)
        if (!schemaOk(r, "1", issues)) return Parsed(null, issues)
        val ms = r.obj("matches") ?: run { issues.add(ParseIssue("$.matches", "missing")); return Parsed(null, issues) }
        val ticks = ms.entries().mapNotNull { (key, v) ->
            val o = (v as? JsonObj)?.let { Obj(it, "$.matches[$key]", issues) } ?: run { issues.add(ParseIssue("$.matches[$key]", "row dropped: not an object")); return@mapNotNull null }
            LiveTick(
                matchKey = key, statusRaw = o.str("status"), statusText = o.str("status_text"), statusSource = o.str("status_source"),
                minute = o.int("minute"), minuteText = o.str("minute_text"), minuteAtUtcMs = o.time("minute_at"),
                homeGoals = o.int("home_goals"), awayGoals = o.int("away_goals"),
                confidenceScore = o.obj("confidence")?.str("score"), confidenceBaseline = o.obj("confidence")?.str("baseline"),
                coveredBy = o.obj("covered_by")?.let { c -> c.entries().mapNotNull { (k, x) -> (x as? JsonStr)?.let { k to it.value } }.toMap() } ?: emptyMap(),
                heldEvents = o.int("held_events"), lastEventSeq = o.int("last_event_seq"), stale = o.bool("stale"),
                events = (o.objs("events") ?: emptyList()).mapNotNull event@{ e ->
                    val type = e.str("type") ?: run { e.drop("event without type"); return@event null }
                    TickEvent(
                        seq = e.int("seq"), type = type, minute = e.int("minute"),
                        side = when (e.str("team")) { "home" -> RawSide.Home; "away" -> RawSide.Away; else -> RawSide.Unknown },
                        player = e.str("player"), id = e.str("id"), sources = e.strings("sources") ?: emptyList(),
                        firstSeenUtcMs = e.time("first_seen_utc"), state = e.str("state"), stateAr = e.str("state_ar"),
                        cancelledAtUtcMs = e.time("cancelled_at"), note = e.str("note"),
                    )
                },
            )
        }
        return Parsed(LiveTickFeed(r.time("generated_utc"), r.long("stale_ms"), r.bool("paused"), r.time("updated_at"), ticks), issues)
    }

    // ---- match_stats.json ----
    private fun statValue(v: JsonValue?): StatValue? = when (v) {
        is JsonNum -> v.toIntOrNull()?.let { StatValue.Num(it) } ?: StatValue.Text(v.raw)
        is JsonStr -> StatValue.Text(v.value)
        else -> null
    }
    private fun Obj.stat(k: String): StatValue? = if (has(k)) statValue(entries()[k]) else null

    private fun teamInfo(o: Obj?): TeamInfo? = o?.let {
        TeamInfo(
            teamId = it.str("team_id"), name = it.str("name"), nameLatin = it.str("name_latin"),
            table = it.obj("table")?.let { t -> TableRow(t.str("competition"), t.int("position"), t.int("points"), t.int("played"), t.int("wins"), t.int("draws"), t.int("losses"), t.int("goal_difference"), t.int("goals_for"), t.int("goals_against")) },
            topScorer = it.obj("top_scorer")?.let { t -> PlayerLeader(t.str("player"), t.int("player_id"), t.int("goals"), t.str("competition")) },
            assistsLeader = it.obj("assists_leader")?.let { t -> PlayerLeader(t.str("player"), t.int("player_id"), t.int("assists"), t.str("competition")) },
            formLast5 = it.obj("form")?.objs("last5")?.map { f -> RawFormEntry(f.str("result"), f.str("score"), f.time("date_utc"), f.str("home"), f.str("away")) },
            teamRating = it.obj("team_rating")?.let { t -> Rated(t.dbl("value"), t.int("rank"), t.str("competition")) },
            goalsPerMatch = it.obj("goals_per_match")?.dbl("value"),
            goalsConcededPerMatch = it.obj("goals_conceded_per_match")?.dbl("value"),
        )
    }

    fun matchStats(text: String): Parsed<MatchStatsFeed> {
        val issues = ArrayList<ParseIssue>()
        val r = root(text, issues) ?: return Parsed(null, issues)
        if (!schemaOk(r, "1", issues)) return Parsed(null, issues)
        val rows = r.objs("matches") ?: run { issues.add(ParseIssue("$.matches", "missing")); return Parsed(null, issues) }
        val out = rows.mapNotNull { o ->
            val key = o.str("match_key") ?: run { o.drop("missing match_key"); return@mapNotNull null }
            val stats = (o.objs("stats") ?: emptyList()).mapNotNull stat@{ s ->
                val k = s.str("key"); val h = s.stat("home"); val a = s.stat("away")
                if (k == null || h == null || a == null) { s.drop("stat without key, home or away"); return@stat null }
                RawStatRow(
                    key = k, labelAr = s.str("label_ar"), core = s.bool("core"), status = s.str("status"), home = h, away = a,
                    valueFrom = s.str("value_from"), disagreement = s.bool("disagreement"),
                    sources = (s.objs("sources") ?: emptyList()).map { x -> StatSource(x.str("source"), x.str("url"), x.time("read_at_utc"), x.stat("home"), x.stat("away")) },
                )
            }
            val h2h = o.obj("h2h")?.let { h ->
                // CamelCase first, snake_case as the fallback: the published file carries dateUtc, homeGoals,
                // awayGoals, statusNote; an older cached copy carries date_utc, home_goals, away_goals, status_note.
                H2H(h.intAny("count"), (h.objs("meetings") ?: emptyList()).map { m ->
                    H2HMeeting(m.timeAny("dateUtc", "date_utc"), m.strAny("competition"), m.strAny("home"), m.strAny("away"), m.intAny("homeGoals", "home_goals"), m.intAny("awayGoals", "away_goals"), m.strAny("score"), m.strAny("statusNote", "status_note"))
                })
            }
            val ti = o.obj("teamInfo")
            MatchStats(
                matchKey = key, kickoffUtcMs = o.time("kickoff_utc"), homeNameAr = o.str("home_name_ar"), awayNameAr = o.str("away_name_ar"),
                fotmobMatchId = o.str("fotmob_match_id"), state = o.str("state"), coverageWindow = o.str("coverage_window"),
                carriedFromPreviousPublish = o.bool("carried_from_previous_publish"), stats = stats, h2h = h2h,
                home = teamInfo(ti?.obj("home")), away = teamInfo(ti?.obj("away")),
            )
        }
        return Parsed(MatchStatsFeed(r.time("updated_at"), dedupe(out, { it.matchKey }, issues, "$.matches"), r.strings("unkeyed_fixtures") ?: emptyList()), issues)
    }

    // ---- favorites_fixtures.json ----
    fun favorites(text: String): Parsed<FavoritesFeed> {
        val issues = ArrayList<ParseIssue>()
        val r = root(text, issues) ?: return Parsed(null, issues)
        if (!schemaOk(r, "favorites-fixtures/1", issues)) return Parsed(null, issues)
        val rows = r.objs("matches") ?: run { issues.add(ParseIssue("$.matches", "missing")); return Parsed(null, issues) }
        val generatedAt = r.str("generated_at") ?: "absent"
        val out = rows.mapNotNull { o ->
            val key = o.str("match_key"); val home = o.str("home"); val away = o.str("away")
            if (key == null || home == null || away == null) { o.drop("missing match_key, home or away"); return@mapNotNull null }
            val hs = o.str("home_slug"); val aslug = o.str("away_slug")
            if (hs.isNullOrBlank() || aslug.isNullOrBlank()) {
                // The file claims favorites-fixtures/1, which carries slugs on every row. A row without them is a schema violation.
                issues.add(ParseIssue(o.path, "schema violation: favorites-fixtures/1 row $key has no home_slug or away_slug (file generated_at $generatedAt)"))
                return@mapNotNull null
            }
            FavoriteFixture(
                matchKey = key, homeSlug = hs, awaySlug = aslug, legacyMatchKeyAr = o.str("legacy_match_key_ar"), slugSource = o.str("slug_source"),
                date = o.str("date"), kickoffUtcMs = o.time("kickoff_utc"), competition = o.str("competition"),
                home = home, away = away, team = o.str("team"),
                pairs = (o.objs("pairs") ?: emptyList()).map { FavoritePair(it.str("channel"), it.str("commentator"), it.str("platform")) },
                commentatorState = o.str("commentator_state"), kickoffAgreement = o.str("kickoff_agreement"), kickoffNote = o.str("kickoff_note"),
                fotmobMatchId = o.long("fotmob_match_id"), filgoalId = o.str("filgoal_id"),
                kickoffSources = o.obj("kickoff_sources")?.entries()?.mapNotNull { (k, v) -> (v as? JsonStr)?.let { k to it.value } }?.toMap() ?: emptyMap(),
                kickoffSourceCount = o.int("kickoff_source_count"),
                kickoffOutlier = o.obj("kickoff_outlier")?.let { ol ->
                    KickoffOutlier(ol.str("source"), ol.time("kickoff_utc"), ol.str("last_seen"),
                        ol.entries().entries.firstOrNull { it.key.startsWith("re_read_") }?.value?.let { (it as? JsonBool)?.value })
                },
            )
        }
        if (issues.any { it.message.startsWith("schema violation") }) return Parsed(null, issues)
        val names = r.obj("team_names_ar")?.entries()?.mapNotNull { (k, v) -> (v as? JsonStr)?.let { k to it.value } }?.toMap() ?: emptyMap()
        return Parsed(FavoritesFeed(r.time("generated_at"), r.strings("teams") ?: emptyList(), names, dedupe(out, { it.matchKey }, issues, "$.matches")), issues)
    }

    // ---- cycle_stamp.json ----
    fun cycleStamp(text: String): Parsed<CycleStamp> {
        val issues = ArrayList<ParseIssue>()
        val r = root(text, issues) ?: return Parsed(null, issues)
        val lanes = r.obj("lanes")?.entries()?.mapNotNull { (k, v) ->
            (v as? JsonObj)?.let { Obj(it, "$.lanes.$k", issues) }?.let { LaneStamp(k, it.time("last_run_at"), it.dbl("cadence_min")) }
        } ?: emptyList()
        return Parsed(CycleStamp(r.time("cycle_at"), lanes), issues)
    }

    // ---- match_satellite.json ----
    fun satellite(text: String): Parsed<SatelliteFeed> {
        val issues = ArrayList<ParseIssue>()
        val r = root(text, issues) ?: return Parsed(null, issues)
        if (!schemaOk(r, "match-satellite/1", issues)) return Parsed(null, issues)
        val rows = r.objs("matches") ?: run { issues.add(ParseIssue("$.matches", "missing")); return Parsed(null, issues) }
        fun entries(o: Obj, k: String) = (o.objs(k) ?: emptyList()).mapNotNull { e ->
            val ch = e.str("channel")
            if (ch == null) { e.drop("no channel"); return@mapNotNull null }
            // channel_display is the card's own spelling. Present but empty is read as empty, never replaced by the raw channel.
            SatChannelEntry(channelRaw = ch, channelDisplay = e.str("channel_display"), sources = e.strings("sources") ?: emptyList(), note = e.str("note"))
        }
        val out = rows.mapNotNull { o ->
            val key = o.str("match_key") ?: run { o.drop("no match_key"); return@mapNotNull null }
            SatelliteMatch(key, o.str("state"), o.str("state_ar"), entries(o, "confirmed"), entries(o, "unconfirmed"))
        }
        val fresh = r.obj("source_freshness")?.entries()?.mapNotNull { (k, v) ->
            (v as? JsonObj)?.let { Obj(it, "$.source_freshness.$k", issues) }?.let { SourceFreshness(k, it.time("fetched_at_utc"), it.int("age_min"), it.int("rows")) }
        }
        return Parsed(SatelliteFeed(r.time("generated_at_utc"), fresh, r.strings("stale_sources"), dedupe(out, { it.matchKey }, issues, "$.matches")), issues)
    }
}
