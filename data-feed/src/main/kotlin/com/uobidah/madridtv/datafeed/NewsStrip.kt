package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.TickerItem

/** Only text routes feed the strip. Video feeds are refused at the door. */
enum class NewsKind { TEXT, VIDEO }

/** A row as kept between runs. [lastSeenMs] is the last successful read of its source that still carried it. */
data class StoredNewsRow(val sourceId: String, val text: String, val source: String?, val publishedAtMs: Long?, val firstSeenMs: Long, val lastSeenMs: Long, val link: String? = null, val urgentTag: Boolean = false)
data class SourceStamp(val sourceId: String, val lastOkMs: Long?, val lastFailMs: Long?)

/** LIVE: last read worked. FAILED: last read failed, rows (if any) are old. NEVER: declared as not covered, or never read. */
enum class SourceState { LIVE, FAILED, NEVER }
data class SourceReport(val sourceId: String, val state: SourceState, val reason: String?, val lastOkMs: Long?, val lastFailMs: Long?, val rejectedItems: Int = 0, val droppedForText: Int = 0)
data class NewsSnapshot(val rows: List<StoredNewsRow>, val sources: List<SourceStamp>)

/** Sources that are not covered today, with a plain reason. Pass as NewsStrip(declaredNever = ...), and remove an entry when its source is wired and verified. */
object NewsCoverage {
    val DECLARED_NEVER: Map<String, String> = mapOf(
        "filgoal" to "RSS returns 403, service no longer available",
        "youtube" to "not used: video feeds stay out of the strip",
        "x" to "not covered: X has no public feed that can be polled",
    )
}

/** The host supplies the storage (a file). The module owns no disk access. */
interface NewsStore {
    fun load(): NewsSnapshot
    fun save(snapshot: NewsSnapshot)
}
class MemoryNewsStore(private var snap: NewsSnapshot = NewsSnapshot(emptyList(), emptyList())) : NewsStore {
    override fun load() = snap
    override fun save(snapshot: NewsSnapshot) { snap = snapshot }
}

/** The source id the host uses for the Telegram channels' posts. Every other source id is an article feed. */
const val TELEGRAM_ID = "telegram"

sealed interface StripView {
    /** Nothing to show: the band must not be drawn at all. */
    object Hidden : StripView

    /**
     * @param links the article link of each row in [rows], same order; null for a source that gives none.
     * @param alsoFrom for each row, the other sources that posted the same story ([Dedup]); for the sources page, not for the strip row.
     * @param stale true when the strip has not been refreshed within [refreshIntervalMs]: the band must say so.
     * @param lastRefreshAgeMs time since the last successful read of any source, null if none was ever read in this store.
     * @param newestRowAgeMs age of the newest row by its publish time (first-seen time when the feed gave none).
     */
    data class Show(val rows: List<TickerItem>, val links: List<String?>, val alsoFrom: List<List<String>>, val stale: Boolean, val lastRefreshAgeMs: Long?, val newestRowAgeMs: Long, val refreshIntervalMs: Long) : StripView
}

/**
 * State of the bottom news strip. Instance-owned, no shared state.
 * Last good rows stay [retentionMs] (48 h) after they were last seen; with zero rows the view is [StripView.Hidden].
 */
class NewsStrip(
    private val clock: Clock,
    private val store: NewsStore,
    val refreshIntervalMs: Long,
    val retentionMs: Long = 48L * 3_600_000L,
    val maxRows: Int = 40,
    /** Sources that are known not to be covered, with the reason. They are reported as NEVER and refuse rows. Example: "x" with the reason it has no feed. */
    private val declaredNever: Map<String, String> = emptyMap(),
    /**
     * Source ids this strip accepts. A row from any other id is REFUSED, counted, and shown in [report] as FAILED with a reason: a host that names the Telegram
     * source anything but [TELEGRAM_ID] would otherwise get its posts treated as articles (no filter, no articles-first) and it would look as if it worked.
     */
    val knownSources: Set<String> = setOf(TELEGRAM_ID, KoooraFeed.SOURCE_ID, Youm7Feed.SOURCE_ID, MasrawyFeed.SOURCE_ID),
) {
    private val refusedUnknown = LinkedHashMap<String, Int>()

    /** True when the source may be ingested. A declared-never source is silently ignored (it is reported as NEVER); an unknown one is refused and counted. */
    private fun accepts(sourceId: String, rows: Int): Boolean {
        if (sourceId in declaredNever) return false
        if (sourceId !in knownSources) { refusedUnknown[sourceId] = (refusedUnknown[sourceId] ?: 0) + rows; return false }
        return true
    }

    /** Rows refused because their source id is not in [knownSources], per id. Must be empty on a correctly wired host. */
    @Synchronized fun refusedUnknownSources(): Map<String, Int> = LinkedHashMap(refusedUnknown)

    private var rows: MutableList<StoredNewsRow>
    private val stamps = LinkedHashMap<String, SourceStamp>()
    private var rejectedVideo = 0
    private val rejectedByKind = HashMap<String, Int>()
    private val droppedText = HashMap<String, Int>()

    init {
        require(refreshIntervalMs > 0 && retentionMs > 0 && maxRows > 0)
        val s = runCatching { store.load() }.getOrDefault(NewsSnapshot(emptyList(), emptyList()))
        rows = s.rows.toMutableList()
        s.sources.forEach { stamps[it.sourceId] = it }
    }

    /** Items refused because they came from a video feed. */
    @Synchronized fun rejectedVideoItems(): Int = rejectedVideo

    private fun key(r: StoredNewsRow) = "${r.sourceId}\u0000${r.source}\u0000${r.publishedAtMs}\u0000${r.text}"

    /** A successful read of one source. Video items are dropped and the call changes nothing. */
    @Synchronized fun ingest(sourceId: String, kind: NewsKind, items: List<TickerItem>, rejectedByKind: Int = 0) {
        if (kind == NewsKind.VIDEO) { rejectedVideo += items.size; return }
        if (!accepts(sourceId, items.size)) return // declared not covered or unknown id: nothing from it is ever shown
        this.rejectedByKind[sourceId] = rejectedByKind
        val now = clock.nowMs()
        val byKey = LinkedHashMap<String, StoredNewsRow>().also { m -> rows.forEach { m[key(it)] = it } }
        for (i in items) {
            if (i.text.isBlank()) continue
            val fresh = StoredNewsRow(sourceId, i.text, i.source, i.publishedAtMs, now, now)
            val k = key(fresh)
            byKey[k] = byKey[k]?.copy(lastSeenMs = now) ?: fresh
        }
        rows = byKey.values.toMutableList()
        stamps[sourceId] = SourceStamp(sourceId, now, stamps[sourceId]?.lastFailMs)
        purgeAndSave()
    }

    /** A successful read of text items that carry the link of each post. */
    @Synchronized fun ingestLinked(sourceId: String, items: List<LinkedItem>, rejectedByKind: Int = 0) {
        if (!accepts(sourceId, items.size)) return
        this.rejectedByKind[sourceId] = rejectedByKind
        val now = clock.nowMs()
        val byKey = LinkedHashMap<String, StoredNewsRow>().also { m -> rows.forEach { m[key(it)] = it } }
        for (li in items) {
            val i = li.item
            if (i.text.isBlank()) continue
            val fresh = StoredNewsRow(sourceId, i.text, i.source, i.publishedAtMs, now, now, li.link)
            val k = key(fresh)
            byKey[k] = byKey[k]?.copy(lastSeenMs = now, link = li.link ?: byKey[k]?.link) ?: fresh
        }
        rows = byKey.values.toMutableList()
        stamps[sourceId] = SourceStamp(sourceId, now, stamps[sourceId]?.lastFailMs)
        purgeAndSave()
    }

    /** Like [ingestTicker], for [FeedRepository.tickerLinked]: the telegram rows then carry their t.me link. */
    fun ingestTickerLinked(sourceId: String, r: DataResult<List<LinkedItem>>, rejectedByKind: Int = 0) = when (r) {
        is DataResult.Ok -> if (r.servedFromCache) recordFailure(sourceId) else ingestLinked(sourceId, r.value, rejectedByKind)
        is DataResult.Failure -> recordFailure(sourceId)
    }

    /** A successful read of a headline source. Rows carry their article link. */
    @Synchronized fun ingestHeadlines(sourceId: String, items: List<Headline>, rejected: Int = 0) {
        if (!accepts(sourceId, items.size)) return
        this.rejectedByKind[sourceId] = rejected
        val now = clock.nowMs()
        val byKey = LinkedHashMap<String, StoredNewsRow>().also { m -> rows.forEach { m[key(it)] = it } }
        for (h in items) {
            if (h.title.isBlank()) continue
            val fresh = StoredNewsRow(sourceId, h.title, when (sourceId) { KoooraFeed.SOURCE_ID -> KoooraFeed.DISPLAY_NAME_AR; Youm7Feed.SOURCE_ID -> Youm7Feed.DISPLAY_NAME_AR; MasrawyFeed.SOURCE_ID -> MasrawyFeed.DISPLAY_NAME_AR; else -> null }, h.publishedAtMs, now, now, h.link, h.category.contains("\u0639\u0627\u062C\u0644"))
            val k = key(fresh)
            byKey[k] = byKey[k]?.copy(lastSeenMs = now, link = h.link, urgentTag = fresh.urgentTag) ?: fresh
        }
        rows = byKey.values.toMutableList()
        stamps[sourceId] = SourceStamp(sourceId, now, stamps[sourceId]?.lastFailMs)
        purgeAndSave()
    }

    /** Feeds a repository Kooora read straight in, the way [ingestTicker] does for the ticker. */
    fun ingestHeadlineRead(sourceId: String, r: DataResult<List<Headline>>, rejected: Int = 0) = when (r) {
        is DataResult.Ok -> if (r.servedFromCache) recordFailure(sourceId) else ingestHeadlines(sourceId, r.value, rejected)
        is DataResult.Failure -> recordFailure(sourceId)
    }

    /** A failed read. Rows stay; only the source's failure time moves. */
    @Synchronized fun recordFailure(sourceId: String) {
        if (!accepts(sourceId, 0)) return
        stamps[sourceId] = SourceStamp(sourceId, stamps[sourceId]?.lastOkMs, clock.nowMs())
        purgeAndSave()
    }

    /** Feeds a repository ticker read straight in: Ok is an ingest, Failure a failure (its fallback is not re-ingested). */
    /** [rejectedByKind] is FeedRepository.lastTickerRejected() for this read. */
    fun ingestTicker(sourceId: String, r: DataResult<List<TickerItem>>, rejectedByKind: Int = 0) = when (r) {
        is DataResult.Ok -> if (r.servedFromCache) recordFailure(sourceId) else ingest(sourceId, NewsKind.TEXT, r.value, rejectedByKind)
        is DataResult.Failure -> recordFailure(sourceId)
    }

    private fun purgeAndSave() {
        val now = agingNow()
        rows.removeAll { now - it.lastSeenMs > retentionMs || (it.publishedAtMs != null && now - it.publishedAtMs > retentionMs) }
        runCatching { store.save(NewsSnapshot(rows.toList(), stamps.values.toList())) }
    }

    private fun sortKey(r: StoredNewsRow) = r.publishedAtMs ?: r.firstSeenMs

    /**
     * Time that ages the rows. Rows are aged against the last successful read, never past it: when every source fails, the last good rows stay and the band
     * says how old the last read is ([StripView.Show.lastRefreshAgeMs]), instead of going empty after [retentionMs] of wall time.
     */
    private fun agingNow(): Long { val now = clock.nowMs(); val ok = stamps.values.mapNotNull { it.lastOkMs }.maxOrNull(); return if (ok == null) now else minOf(now, ok) }

    private var dropLog: List<StripDrop> = emptyList()

    /** Telegram rows kept out of the last [view] or [marquee] call, with the reason. Check these for real news wrongly dropped. */
    @Synchronized fun lastDrops(): List<StripDrop> = dropLog

    /**
     * Articles first (every source except [TELEGRAM_ID]), newest first. Telegram rows follow, newest first, and only the ones [StripFilter] allows.
     * Telegram fills the strip only because the articles are fewer than the cap: the caller stops at its cap, so with enough articles no Telegram row shows.
     * Owner decision 2026-12-04 22:29: not tuned to a ratio.
     */
    private fun selected(live: List<StoredNewsRow>): List<Dedup.Merged> {
        val merged = Dedup.merge(live)
        mergeLog = merged.flatMap { it.notes }
        val (tg, art) = merged.partition { it.row.sourceId == TELEGRAM_ID }
        val drops = ArrayList<StripDrop>()
        val tdrops = ArrayList<TitleDrop>()
        // One rule for the band (Titles): no headline, no row. A video-tagged line, a credit or role line, or a line with no sentence is never published.
        fun titled(m: Dedup.Merged): Boolean = when (val r = Titles.of(m.row.sourceId, m.row.text, m.row.source)) {
            is TitleResult.Title -> true
            is TitleResult.Dropped -> { tdrops.add(TitleDrop(m.row.sourceId, m.row.text, r.reason)); false }
        }
        val ok = tg.filter { m -> StripFilter.reasonToDrop(m.row.text).also { r -> if (r != null) drops.add(StripDrop(TELEGRAM_ID, m.row.text, r)) } == null }
        dropLog = drops
        val out = art.filter(::titled).sortedByDescending { sortKey(it.row) } + ok.filter(::titled).sortedByDescending { sortKey(it.row) }
        titleDropLog = tdrops
        return out
    }

    private var titleDropLog: List<TitleDrop> = emptyList()

    /** Rows kept out of the last [view] or [marquee] call because they have no headline, with the reason (video-tagged, credit or role line, no sentence). Telegram rows the filter dropped first are in [lastDrops]. */
    @Synchronized fun lastTitleDrops(): List<TitleDrop> = titleDropLog

    /** Rows left out of the last [view] or [marquee] call, per source: this call's [lastTitleDrops] plus Telegram rows [StripFilter] dropped as a fragment (no sentence). Quote this when asked why the strip is shorter. */
    @Synchronized fun titleDropCounts(): Map<String, TitleDropCounts> {
        val all = titleDropLog + dropLog.filter { it.reason == DropReason.FRAGMENT }.map { TitleDrop(it.sourceId, it.text, TitleDropReason.NO_HEADLINE) }
        return all.groupBy { it.sourceId }.mapValues { Titles.counts(it.value) }
    }

    private var mergeLog: List<Dedup.MergeNote> = emptyList()

    /** Every row folded into another by the last [view] call, with both headlines, the kind of match and (fuzzy) the score. Nothing is hidden: check the FUZZY ones. */
    @Synchronized fun lastMerges(): List<Dedup.MergeNote> = mergeLog

    @Synchronized fun view(): StripView {
        val now = clock.nowMs(); val age = agingNow()
        val live = rows.filter { age - it.lastSeenMs <= retentionMs && (it.publishedAtMs == null || age - it.publishedAtMs <= retentionMs) }
        if (live.isEmpty()) return StripView.Hidden
        val merged = selected(live).take(maxRows)
        if (merged.isEmpty()) return StripView.Hidden
        val sorted = merged.map { it.row }
        val lastOk = stamps.values.mapNotNull { it.lastOkMs }.maxOrNull()
        val refreshAge = lastOk?.let { (now - it).coerceAtLeast(0) }
        return StripView.Show(
            rows = sorted.map { r -> TickerItem(r.text, r.source, r.publishedAtMs, title = (Titles.of(r.sourceId, r.text, r.source) as TitleResult.Title).headline.text) },
            links = sorted.map { it.link },
            alsoFrom = merged.map { it.alsoFrom },
            stale = refreshAge == null || refreshAge > refreshIntervalMs,
            lastRefreshAgeMs = refreshAge,
            newestRowAgeMs = (now - sortKey(sorted.first())).coerceAtLeast(0),
            refreshIntervalMs = refreshIntervalMs,
        )
    }

    /**
     * The single moving line. Each row is one cleaned headline ([StripText]), cut to [maxWidthPx] with the host's [measure].
     * Rows with no letter left are dropped and counted. At most [maxRows] rows are drawn, newest first, so one pass stays short.
     * No source is printed on a line: [MarqueeLine.source] and [MarqueeLine.alsoFrom] are for the sources page.
     * [gapPx] is the space between two lines, counted in [MarqueeView.Lines.totalWidthPx].
     */
    @Synchronized fun marquee(maxWidthPx: Float, measure: TextMeasure, maxRows: Int = 30, gapPx: Float = 0f): MarqueeView {
        require(maxRows > 0 && maxWidthPx > 0f)
        val show = view() as? StripView.Show ?: return MarqueeView.Hidden
        val now = clock.nowMs()
        val lines = ArrayList<MarqueeLine>()
        val rowsOf = ArrayList<StoredNewsRow>()
        val dropped = HashMap<String, Int>()
        var droppedTotal = 0; var capped = 0
        val age = agingNow()
        val live = selected(this.rows.filter { age - it.lastSeenMs <= retentionMs && (it.publishedAtMs == null || age - it.publishedAtMs <= retentionMs) })
            .take(maxRows + 400) // bound the work; the cap below is the contract
        // Rows with no headline were left out by selected(); droppedForText keeps its meaning (no letter or digit left), counted per source.
        for (d in titleDropLog) if (d.reason == TitleDropReason.NO_HEADLINE) { droppedTotal++; dropped[d.sourceId] = (dropped[d.sourceId] ?: 0) + 1 }
        for (m in live) {
            val r = m.row
            val h = (Titles.of(r.sourceId, r.text, r.source) as? TitleResult.Title)?.headline
            if (h == null) continue // cannot happen: selected() keeps titled rows only
            if (lines.size >= maxRows) { capped++; continue }
            val fresh = r.publishedAtMs != null && now - r.publishedAtMs in 0..StripText.URGENT_MS
            val urgent = fresh && (h.urgentWord || r.urgentTag)
            var text = h.text
            if (measure.widthPx(text) > maxWidthPx) text = StripText.headlineSentence(text)
            val f = StripText.fit(text, maxWidthPx, measure)
            lines.add(MarqueeLine(f.text, urgent, r.link, r.publishedAtMs, r.source, m.alsoFrom, f.overflow)); rowsOf.add(r)
        }
        droppedText.clear(); droppedText.putAll(dropped)
        if (lines.isEmpty()) return MarqueeView.Hidden
        val total = lines.sumOf { (measure.widthPx(it.text) + gapPx).toDouble() }.toFloat()
        return MarqueeView.Lines(lines, total, droppedTotal, capped, show.stale, show.lastRefreshAgeMs, show.newestRowAgeMs)
    }

    /** Per-source freshness for reporting. A source never read has no entry. */
    @Synchronized fun sources(): List<SourceStamp> = stamps.values.toList()

    /** One line per source for the diagnostics page: read sources first, then declared-never ones with their reason. */
    @Synchronized fun report(): List<SourceReport> =
        stamps.values.filter { it.sourceId !in declaredNever }.map {
            val ok = it.lastOkMs; val fail = it.lastFailMs
            SourceReport(it.sourceId, if (ok != null && (fail == null || ok >= fail)) SourceState.LIVE else if (fail != null) SourceState.FAILED else SourceState.NEVER, null, ok, fail, rejectedByKind[it.sourceId] ?: 0, droppedText[it.sourceId] ?: 0)
        } + refusedUnknown.map { (id, n) -> SourceReport(id, SourceState.FAILED, "unknown source id, $n rows refused: the host must use one of ${knownSources.sorted()}", null, null) } +
        declaredNever.map { (id, why) -> SourceReport(id, SourceState.NEVER, why, null, null) }
}

/** JSON form of a snapshot, for the host's file store. A damaged file reads as empty, never as partial rows. */
object NewsSnapshotCodec {
    private fun q(s: String): String {
        val sb = StringBuilder("\"")
        for (c in s) when {
            c == '"' -> sb.append("\\\""); c == '\\' -> sb.append("\\\\")
            c == '\n' -> sb.append("\\n"); c == '\r' -> sb.append("\\r"); c == '\t' -> sb.append("\\t")
            c < ' ' -> sb.append("\\u%04x".format(c.code))
            else -> sb.append(c)
        }
        return sb.append('"').toString()
    }
    private fun n(v: Long?) = v?.toString() ?: "null"
    private fun s(v: String?) = v?.let { q(it) } ?: "null"

    fun encode(snap: NewsSnapshot): String = buildString {
        append("{\"schema\":1,\"rows\":[")
        snap.rows.forEachIndexed { i, r ->
            if (i > 0) append(',')
            append("{\"source_id\":${q(r.sourceId)},\"text\":${q(r.text)},\"source\":${s(r.source)},\"published_at_ms\":${n(r.publishedAtMs)},\"first_seen_ms\":${r.firstSeenMs},\"last_seen_ms\":${r.lastSeenMs},\"link\":${s(r.link)},\"urgent_tag\":${r.urgentTag}}")
        }
        append("],\"sources\":[")
        snap.sources.forEachIndexed { i, x ->
            if (i > 0) append(',')
            append("{\"source_id\":${q(x.sourceId)},\"last_ok_ms\":${n(x.lastOkMs)},\"last_fail_ms\":${n(x.lastFailMs)}}")
        }
        append("]}")
    }

    fun decode(text: String): NewsSnapshot {
        val empty = NewsSnapshot(emptyList(), emptyList())
        val issues = ArrayList<ParseIssue>()
        val root = try { (Json.parse(text) as? JsonObj)?.let { Obj(it, "$", issues) } } catch (e: JsonException) { null } ?: return empty
        if ((root.entries()["schema"] as? JsonNum)?.raw != "1") return empty
        val rows = root.objs("rows")?.map { o ->
            StoredNewsRow(o.str("source_id") ?: return empty, o.str("text") ?: return empty, o.str("source"), o.long("published_at_ms"), o.long("first_seen_ms") ?: return empty, o.long("last_seen_ms") ?: return empty, o.str("link"), o.bool("urgent_tag") ?: false)
        } ?: return empty
        val srcs = root.objs("sources")?.map { o -> SourceStamp(o.str("source_id") ?: return empty, o.long("last_ok_ms"), o.long("last_fail_ms")) } ?: return empty
        return if (issues.isEmpty()) NewsSnapshot(rows, srcs) else empty
    }
}
