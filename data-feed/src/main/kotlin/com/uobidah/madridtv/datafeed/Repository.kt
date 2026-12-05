package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.LiveScore
import com.uobidah.madridtv.contracts.LiveTickEvent
import com.uobidah.madridtv.contracts.LiveTicks
import com.uobidah.madridtv.contracts.LeagueTable
import com.uobidah.madridtv.contracts.MatchStatsEntry

/** What a fetch gives back. The integrator adapts core-net to this one-method interface. */
sealed interface Fetched {
    data class Body(val text: String) : Fetched
    data class HttpStatus(val code: Int) : Fetched
    object Offline : Fetched
}
fun interface RawFetcher { fun get(url: String): Fetched }
fun interface Clock { fun nowMs(): Long }

/** The published files this module reads. Source code is never read from here. */
class FeedUrls(
    val base: String = "https://raw.githubusercontent.com/Abu3obida10/Madrid-Releases/main/",
    val workerBase: String = "https://madrid-live.mostafahassan1582000.workers.dev/",
    val koooraRss: String = KoooraFeed.URL,
) {
    fun of(file: String) = base + file
    fun worker(file: String) = workerBase + file
}

/**
 * Reads the published files and returns [DataResult]. Instance-owned last-good copy only.
 * A failed refresh returns Failure with the last good copy as fallback, never an empty success.
 */
class FeedRepository(private val fetcher: RawFetcher, private val clock: Clock, private val urls: FeedUrls = FeedUrls()) {
    private class Entry(val value: Any, val fetchedMs: Long, val sourceMs: Long?)
    private val cache = HashMap<String, Entry>()
    private val issues = HashMap<String, List<ParseIssue>>()
    private val used = HashMap<String, Int>()

    /** The one file both copies publish, and the event type a scorer's name belongs to. */
    private val TICKS = "live_ticks.json"
    private val GOAL = "goal"
    /** Scorer names filled from the second copy, by [memoKey]. A name does not change once published. */
    private val names = HashMap<String, String>()

    /** True when the last good read of live_ticks.json came from the worker, false when it came from the raw file, null before any read. */
    @Synchronized fun liveTicksFromWorker(): Boolean? = used["live_ticks.json"]?.let { it == 0 }

    /** Problems found in the last read of [file] (dropped rows, unreadable fields). Empty when clean. */
    @Synchronized fun lastIssues(file: String): List<ParseIssue> = issues[file] ?: emptyList()

    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> load(file: String, parse: (String) -> Parsed<T>, updated: (T) -> Long?): DataResult<T> =
        loadFrom(file, listOf(urls.of(file)), parse, updated)

    /** Tries each url in order; the next is tried when one fails to fetch or to parse. */
    @Suppress("UNCHECKED_CAST")
    private fun <T : Any> loadFrom(file: String, tryUrls: List<String>, parse: (String) -> Parsed<T>, updated: (T) -> Long?): DataResult<T> {
        fun fallback(): DataResult.Ok<T>? = synchronized(this) { cache[file] }?.let {
            DataResult.Ok(it.value as T, servedFromCache = true, sourceUpdatedMs = it.sourceMs, ageMs = (clock.nowMs() - it.fetchedMs).coerceAtLeast(0))
        }
        var failure: DataResult.Failure<T>? = null
        for ((i, u) in tryUrls.withIndex()) {
            val got = fetcher.get(u)
            val body = when (got) {
                is Fetched.Body -> got.text
                is Fetched.Offline -> { failure = failure ?: DataResult.Failure(FailureReason.OFFLINE, "$file: no network", fallback = fallback()); continue }
                is Fetched.HttpStatus -> {
                    val c = got.code
                    val reason = when { c == 404 || c == 410 -> FailureReason.NOT_FOUND; c == 429 -> FailureReason.RATE_LIMITED; else -> FailureReason.HTTP_ERROR }
                    failure = failure ?: DataResult.Failure(reason, "$file: HTTP $c", httpStatus = c, fallback = fallback()); continue
                }
            }
            val p = parse(body)
            val v = p.value
            if (v == null) {
                synchronized(this) { issues[file] = p.issues }
                failure = failure ?: DataResult.Failure(FailureReason.PARSE_ERROR, "$file: " + p.issues.take(3).joinToString("; ") { "${it.path} ${it.message}" }, fallback = fallback())
                continue
            }
            val src = updated(v)
            synchronized(this) { cache[file] = Entry(v, clock.nowMs(), src); issues[file] = p.issues; used[file] = i }
            return DataResult.Ok(v, false, src, 0)
        }
        return failure ?: DataResult.Failure(FailureReason.NO_DATA, "$file: no source", fallback = fallback())
    }

    fun matchLive(): DataResult<List<LiveScore>> {
        var ts: Long? = null
        return load("match_live.json", { t ->
            ts = FeedParsers.matchLiveUpdatedAt(t)
            val p = FeedParsers.matchLive(t)
            val m = p.value?.let { Mapping.liveScores(it) }
            Parsed(m?.value, p.issues + (m?.issues ?: emptyList()))
        }, updated = { ts })
    }

    fun liveTicks(): DataResult<LiveTicks> = loadTicks().let { r ->
        when (r) {
            is DataResult.Ok -> DataResult.Ok(r.value.first, r.servedFromCache, r.sourceUpdatedMs, r.ageMs)
            is DataResult.Failure -> DataResult.Failure(r.reason, r.detail, r.httpStatus, r.fallback?.let { DataResult.Ok(it.value.first, it.servedFromCache, it.sourceUpdatedMs, it.ageMs) })
        }
    }

    /** Goal and other timeline events of the same live_ticks.json read, keyed by match_key. */
    fun liveTickEvents(): DataResult<Map<String, List<LiveTickEvent>>> = loadTicks().let { r ->
        when (r) {
            is DataResult.Ok -> DataResult.Ok(r.value.second, r.servedFromCache, r.sourceUpdatedMs, r.ageMs)
            is DataResult.Failure -> DataResult.Failure(r.reason, r.detail, r.httpStatus, r.fallback?.let { DataResult.Ok(it.value.second, it.servedFromCache, it.sourceUpdatedMs, it.ageMs) })
        }
    }

    /** One read of live_ticks.json: the two mapped halves and the file's own generation time. */
    private data class TicksRead(val ticks: LiveTicks, val events: Map<String, List<LiveTickEvent>>, val sourceMs: Long?)

    private fun parseTicks(text: String): Parsed<TicksRead> {
        val p = FeedParsers.liveTicks(text)
        val feed = p.value ?: return Parsed(null, p.issues)
        val ticks = Mapping.liveTicks(feed); val events = Mapping.tickEvents(feed)
        return Parsed(TicksRead(ticks.value, events.value, feed.updatedAtUtcMs ?: feed.generatedUtcMs), p.issues + ticks.issues + events.issues)
    }

    /**
     * The worker answers in seconds and the raw file can lag minutes, so the worker is asked first. But the worker only
     * resolves a scorer's name for a match it re-read while the match was in play, so a goal it publishes nameless stays
     * nameless there forever; the raw file keeps the resolution. A goal the primary copy does not name is therefore filled
     * from the other copy by match key, minute and side, which are the same facts in both files. The name is remembered,
     * so the second copy is fetched once per unnamed goal and not on every refresh.
     */
    private fun loadTicks(): DataResult<Pair<LiveTicks, Map<String, List<LiveTickEvent>>>> {
        val r = loadFrom(TICKS, listOf(urls.worker(TICKS), urls.of(TICKS)), ::parseTicks, updated = { it.sourceMs })
        val read = when (r) {
            is DataResult.Ok -> r
            is DataResult.Failure -> r.fallback ?: return DataResult.Failure(r.reason, r.detail, r.httpStatus, null)
        }
        val missing = read.value.events.values.any { evs -> evs.any { it.type == GOAL && it.playerNameAr.isNullOrBlank() && memoKey(it) !in names } }
        val events = if (missing) fillNames(read.value.events) else read.value.events
        return DataResult.Ok(read.value.ticks to events, read.servedFromCache, read.sourceUpdatedMs, read.ageMs)
    }

    /** match key, minute and side: the three facts both copies of the file agree on for one goal. */
    private fun memoKey(e: LiveTickEvent) = e.matchKey + "|" + (e.minute ?: -1) + "|" + e.side.name

    /** The names the other copy carries for goals this one left unnamed. Remembered, so it is one extra fetch per goal. */
    @Synchronized
    private fun fillNames(events: Map<String, List<LiveTickEvent>>): Map<String, List<LiveTickEvent>> {
        val otherUrl = if (liveTicksFromWorker() == true) urls.of(TICKS) else urls.worker(TICKS)
        val body = (fetcher.get(otherUrl) as? Fetched.Body)?.text
        if (body != null) {
            for (evs in parseTicks(body).value?.events?.values ?: emptyList()) {
                for (o in evs) if (o.type == GOAL) o.playerNameAr?.takeIf { n -> n.isNotBlank() }?.let { n -> names[memoKey(o)] = n }
            }
        }
        return events.mapValues { (_, evs) ->
            evs.map { e ->
                if (e.type != GOAL || !e.playerNameAr.isNullOrBlank()) e
                else names[memoKey(e)]?.let { e.copy(playerNameAr = it) } ?: e
            }
        }
    }

    /** match_table.json, the league tables the standings screen draws. */
    fun tables(): DataResult<List<LeagueTable>> {
        var ts: Long? = null
        return load("match_table.json", { t -> TableParser.parse(t).let { p -> ts = p.value?.updatedMs; Parsed(p.value?.tables, p.issues) } }, updated = { ts })
    }

    fun matchStats(): DataResult<Map<String, MatchStatsEntry>> {
        var ts: Long? = null
        return load<Map<String, MatchStatsEntry>>("match_stats.json",
            { t -> FeedParsers.matchStats(t).let { p -> ts = p.value?.updatedAtUtcMs; Parsed(p.value?.let { Mapping.statsEntries(it) }, p.issues) } },
            updated = { ts })
    }

    /** ys_lineups.json. Join a row to a match on LineupRow.id = ys_match_id. A side is null until the file has a confirmed lineup for it. */
    fun lineups(): DataResult<LineupFeed> {
        var ts: Long? = null
        // The collector publishes this file on the worker first; the raw file is the second copy. Trying both means a
        // lineup that has landed on one of them reaches the page instead of waiting for the other.
        return loadFrom(
            "ys_lineups.json",
            listOf(urls.of("ys_lineups.json"), urls.worker("ys_lineups.json")),
            { t -> LineupParser.parse(t).also { ts = it.value?.generatedAtUtcMs } },
            updated = { ts }
        )
    }

    /** The published match alerts: goals, cards, substitutions, lineups and the match's own moments, as the collector writes them. */
    fun alerts(): DataResult<AlertFeed> {
        var ts: Long? = null
        return load("match_alerts.json", { t -> AlertParser.parse(t).also { ts = it.value?.updatedAtUtcMs } }, updated = { ts })
    }

    fun favorites(): DataResult<FavoritesFeed> {
        var ts: Long? = null
        return load("favorites_fixtures.json", { t -> FeedParsers.favorites(t).also { ts = it.value?.generatedAtUtcMs } }, updated = { ts })
    }

    fun cycleStamp(): DataResult<CycleStamp> {
        var ts: Long? = null
        return load("cycle_stamp.json", { t -> FeedParsers.cycleStamp(t).also { ts = it.value?.cycleAtUtcMs } }, updated = { ts })
    }

    private var tickerRejected = 0
    private var tickerTitleDrops: List<TitleDrop> = emptyList()
    private var tickerUntitled: List<TitleDrop> = emptyList()

    /** Telegram posts of the last ticker read left out whole because they carry the video tag. */
    @Synchronized fun lastTickerTitleDrops(): List<TitleDrop> = tickerTitleDrops

    /** Telegram posts of the last ticker read kept with a null title (credit or role line, no sentence). The strip does not draw them. */
    @Synchronized fun lastTickerUntitled(): List<TitleDrop> = tickerUntitled

    /** Counts for the last ticker read: video-tagged (left out) plus untitled (kept, title null), per reason. */
    @Synchronized fun lastTickerTitleDropCounts(): TitleDropCounts = Titles.counts(tickerTitleDrops + tickerUntitled)

    /** Items of the last ticker read that were dropped for their kind (prayer, hadith, captions). */
    @Synchronized fun lastTickerRejected(): Int = tickerRejected

    /** True when the last good ticker read came from the worker (fresh), false from the repo copy (about 30 min old), null before any read. */
    @Synchronized fun tickerFromWorker(): Boolean? = used["live_news.json"]?.let { it == 0 }

    /** Headlines for the bottom strip with the link of each post, newest first. Worker first, the published repo copy as fallback only. */
    fun tickerLinked(): DataResult<List<LinkedItem>> {
        var ts: Long? = null
        return loadFrom<List<LinkedItem>>("live_news.json", listOf(urls.worker("live_news.json"), urls.of("live_news.json")), { t -> NewsParser.parse(t).let { p -> ts = p.value?.updatedMs; Parsed(p.value?.also { tickerRejected = it.rejectedByKind; tickerTitleDrops = it.titleDrops; tickerUntitled = it.untitled }?.linked, p.issues) } }, updated = { ts })
    }

    /** Headlines for the bottom strip, newest first. Same read as [tickerLinked] without the links. */
    fun tickerItems(): DataResult<List<com.uobidah.madridtv.contracts.TickerItem>> = tickerLinked().let { r ->
        when (r) {
            is DataResult.Ok -> DataResult.Ok(r.value.map { it.item }, r.servedFromCache, r.sourceUpdatedMs, r.ageMs)
            is DataResult.Failure -> DataResult.Failure(r.reason, r.detail, r.httpStatus, r.fallback?.let { f -> DataResult.Ok(f.value.map { it.item }, f.servedFromCache, f.sourceUpdatedMs, f.ageMs) })
        }
    }

    private var koooraRejected = 0

    /** Items of the last Kooora read that were dropped (no title, no https link, repeated link). */
    @Synchronized fun lastKoooraRejected(): Int = koooraRejected

    /** Kooora headlines (title and link only), newest first. Poll every [KoooraFeed.POLL_MS]. */
    fun koooraHeadlines(): DataResult<List<Headline>> {
        var ts: Long? = null
        return loadFrom<List<Headline>>("kooora.rss", listOf(urls.koooraRss), { t -> KoooraParser.parse(t).let { p -> Parsed(p.value?.also { koooraRejected = it.rejected; ts = it.headlines.firstNotNullOfOrNull { h -> h.publishedAtMs } }?.headlines, p.issues) } }, updated = { ts })
    }

    private var youm7Rejected = 0

    /** Items of the last Youm7 read that were dropped (no title, no https link, repeated link). */
    @Synchronized fun lastYoum7Rejected(): Int = youm7Rejected

    /** Youm7 sports headlines (title and link only), newest first. Poll every [Youm7Feed.POLL_MS]. The host's fetch timeout must be above 5 s. */
    fun youm7Headlines(): DataResult<List<Headline>> {
        var ts: Long? = null
        return loadFrom<List<Headline>>("youm7.rss", listOf(Youm7Feed.URL), { t -> Youm7Parser.parse(t).let { p -> Parsed(p.value?.also { youm7Rejected = it.rejected; ts = it.headlines.firstNotNullOfOrNull { h -> h.publishedAtMs } }?.headlines, p.issues) } }, updated = { ts })
    }

    private var masrawyRejected = 0

    /** Items of the last Masrawy read that were dropped (no title, no https link, repeated link). */
    @Synchronized fun lastMasrawyRejected(): Int = masrawyRejected

    /** Masrawy sports headlines (title and link only), newest first. Poll every [MasrawyFeed.POLL_MS]. */
    fun masrawyHeadlines(): DataResult<List<Headline>> {
        var ts: Long? = null
        return loadFrom<List<Headline>>("masrawy.rss", listOf(MasrawyFeed.URL), { t -> MasrawyParser.parse(t).let { p -> Parsed(p.value?.also { masrawyRejected = it.rejected; ts = it.headlines.firstNotNullOfOrNull { h -> h.publishedAtMs } }?.headlines, p.issues) } }, updated = { ts })
    }

    /** Crest lookup built from team_crests.json. The host passes the Ok value on as its CrestSource. */
    fun crests(): DataResult<CrestIndex> {
        var ts: Long? = null
        return load<CrestIndex>("team_crests.json", { t -> CrestParser.parse(t) }, updated = { ts })
    }

    /** match_center.json, for the two things the other files do not carry: the per-match team ids a crest is joined on, and the scorers' faces. */
    fun matchCenter(): DataResult<MatchCenter> =
        load("match_center.json", { MatchCenterParser.parse(it) }, updated = { null })

    fun broadcastRows(): DataResult<List<com.uobidah.madridtv.contracts.BroadcastRow>> {
        var ts: Long? = null
        return load<List<com.uobidah.madridtv.contracts.BroadcastRow>>("match_channels.json", { t -> BroadcastParser.parse(t).let { p -> ts = p.value?.second; Parsed(p.value?.first, p.issues) } }, updated = { ts })
    }

    fun scorers(): DataResult<List<com.uobidah.madridtv.contracts.ScorerMatch>> {
        var ts: Long? = null
        return load<List<com.uobidah.madridtv.contracts.ScorerMatch>>("match_scorers.json", { t -> ScorersParser.parse(t).let { p -> ts = p.value?.second; Parsed(p.value?.first, p.issues) } }, updated = { ts })
    }

    private var gaps: List<String> = emptyList()
    private var scorerMismatches: List<ScorerAudit> = emptyList()

    /** Matches whose listed goals disagree with the final score in the last [matchCards] call. Surplus goals are shown UNCONFIRMED, missing goals are not invented. */
    @Synchronized fun lastScorerMismatches(): List<ScorerAudit> = scorerMismatches

    /** State of each favourite fixture, from favorites_fixtures.json. The host reads kickoffSettled before it prints a time. */
    fun favoriteStates(): DataResult<Map<String, FavoriteState>> = when (val r = favorites()) {
        is DataResult.Ok -> DataResult.Ok(r.value.matches.associate { it.matchKey to FavoriteState.of(it) }, r.servedFromCache, r.sourceUpdatedMs, r.ageMs)
        is DataResult.Failure -> DataResult.Failure(r.reason, r.detail, r.httpStatus, r.fallback?.let { f -> DataResult.Ok(f.value.matches.associate { it.matchKey to FavoriteState.of(it) }, f.servedFromCache, f.sourceUpdatedMs, f.ageMs) })
    }

    /** Lane health from cycle_stamp.json against the clock. */
    fun laneHealth(): DataResult<List<LaneHealth>> {
        val now = clock.nowMs()
        return when (val r = cycleStamp()) {
            is DataResult.Ok -> DataResult.Ok(FeedHealth.lanes(r.value, now), r.servedFromCache, r.sourceUpdatedMs, r.ageMs)
            is DataResult.Failure -> DataResult.Failure(r.reason, r.detail, r.httpStatus, r.fallback?.let { f -> DataResult.Ok(FeedHealth.lanes(f.value, now), f.servedFromCache, f.sourceUpdatedMs, f.ageMs) })
        }
    }

    /** Live path health from the worker's live_ticks stale_ms. */
    fun liveHealth(): DataResult<LiveHealth> {
        var feedRef: LiveTickFeed? = null
        return loadFrom("live_ticks.json", listOf(urls.worker("live_ticks.json"), urls.of("live_ticks.json")),
            { t -> FeedParsers.liveTicks(t).also { feedRef = it.value } }, updated = { it.updatedAtUtcMs ?: it.generatedUtcMs }).let { r ->
            when (r) {
                is DataResult.Ok -> DataResult.Ok(FeedHealth.live(r.value), r.servedFromCache, r.sourceUpdatedMs, r.ageMs)
                is DataResult.Failure -> DataResult.Failure(r.reason, r.detail, r.httpStatus, r.fallback?.let { f -> DataResult.Ok(FeedHealth.live(f.value), f.servedFromCache, f.sourceUpdatedMs, f.ageMs) })
            }
        }
    }

    /** match_satellite.json, published in the Madrid-Releases repo. Read freshness and stale_sources from the result. */
    fun satellite(): DataResult<SatelliteFeed> {
        var ts: Long? = null
        return load("match_satellite.json", { t -> FeedParsers.satellite(t).also { ts = it.value?.generatedAtUtcMs } }, updated = { ts })
    }

    /** Feeds that failed in the last [matchCards] call and were left out of the join (live score, goals). Empty when all were read. */
    @Synchronized fun lastCardGaps(): List<String> = gaps

    /**
     * Every match card, joined by exact match_key. The broadcast file decides which matches exist.
     * If it cannot be read, this is a Failure whose fallback is built from the last good copies.
     * If only the live, scorers or ticks read fails, the card shows that part as absent and the gap is listed in [lastCardGaps].
     */
    fun matchCards(): DataResult<List<com.uobidah.madridtv.contracts.MatchCard>> {
        val now = clock.nowMs()
        val b = broadcastRows(); val l = matchLive(); val s = scorers(); val t = liveTicks(); val e = liveTickEvents(); val c = matchCenter()
        fun <X> pick(r: DataResult<X>): X? = when (r) { is DataResult.Ok -> r.value; is DataResult.Failure -> r.fallback?.value }
        val g = ArrayList<String>()
        if (l !is DataResult.Ok) g.add("match_live"); if (s !is DataResult.Ok) g.add("match_scorers"); if (t !is DataResult.Ok) g.add("live_ticks"); if (c !is DataResult.Ok) g.add("match_center")
        val audits = (pick(s) ?: emptyList()).mapNotNull { ScorerAudit.of(it) }.filter { !it.consistent }
        synchronized(this) { gaps = g; scorerMismatches = audits }
        val rows = pick(b)
        val build = { br: List<com.uobidah.madridtv.contracts.BroadcastRow> -> CardJoin.cards(br, pick(l) ?: emptyList(), (pick(s) ?: emptyList()).map { ScorerAudit.applied(it) }, pick(t), pick(e) ?: emptyMap(), now, liveTicksFromWorker() == true, pick(c) ?: MatchCenter()) }
        return when (b) {
            is DataResult.Ok -> DataResult.Ok(build(b.value), b.servedFromCache, b.sourceUpdatedMs, b.ageMs)
            is DataResult.Failure -> DataResult.Failure(b.reason, b.detail, b.httpStatus, rows?.let { DataResult.Ok(build(it), true, b.fallback?.sourceUpdatedMs, b.fallback?.ageMs ?: 0L) })
        }
    }
}
