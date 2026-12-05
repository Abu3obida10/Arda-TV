package com.uobidah.madridtv

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.TickerItem
import com.uobidah.madridtv.datafeed.Clock
import com.uobidah.madridtv.datafeed.FeedRepository
import com.uobidah.madridtv.datafeed.KoooraFeed
import com.uobidah.madridtv.datafeed.MasrawyFeed
import com.uobidah.madridtv.datafeed.MemoryNewsStore
import com.uobidah.madridtv.datafeed.NewsSnapshot
import com.uobidah.madridtv.datafeed.NewsSnapshotCodec
import com.uobidah.madridtv.datafeed.NewsStore
import com.uobidah.madridtv.datafeed.NewsCoverage
import com.uobidah.madridtv.datafeed.NewsStrip
import com.uobidah.madridtv.datafeed.StripView
import com.uobidah.madridtv.datafeed.Youm7Feed

/**
 * The news strip's one owner: one strip, one store, one ingest pass at a time.
 *
 * The home asks [headlines] for what to draw and calls [ingestIfDue] from its own refresh; the reading itself happens
 * on this class's own thread, so a slow feed never delays a frame. Four sources go in: the three publisher feeds
 * (Kooora, Youm7, Masrawy) and the owner's linked ticker. A source that fails is recorded as a failure and the strip
 * keeps what it already had; nothing is invented to fill a quiet row.
 */
class NewsHost(
    private val repo: FeedRepository,
    private val clock: Clock = Clock { System.currentTimeMillis() },
    private val store: NewsStore = MemoryNewsStore()
) {
    private val strip = NewsStrip(
        clock = clock,
        store = store,
        refreshIntervalMs = INGEST_MS,
        declaredNever = NewsCoverage.DECLARED_NEVER
    )
    private val running = java.util.concurrent.atomic.AtomicBoolean(false)

    @Volatile private var lastIngestMs = 0L

    /** What the home draws, straight from the one strip. Empty until a pass has landed. */
    fun headlines(): List<TickerItem> = (strip.view() as? StripView.Show)?.rows ?: emptyList()

    /**
     * Reads the four sources when a pass is due, on a worker thread. Safe to call from a frame: it returns at once when
     * a pass is not due or one is already running. [onLanded] runs on that worker when the pass leaves rows in the strip,
     * so the home can redraw the ticker without waiting for its own refresh tick.
     */
    fun ingestIfDue(now: Long = clock.nowMs(), onLanded: (() -> Unit)? = null) {
        if (now - lastIngestMs < INGEST_MS) return
        if (!running.compareAndSet(false, true)) return
        lastIngestMs = now
        Thread({
            try {
                android.util.Log.i("ArdaNews", ingestPass())
                // The pass landed with rows: let the caller redraw now instead of waiting for its own next refresh.
                if (headlines().isNotEmpty()) onLanded?.invoke()
            } catch (t: Throwable) {
                android.util.Log.w("ArdaNews", "ingest failed: " + t.javaClass.simpleName)
            } finally {
                running.set(false)
            }
        }, "news-ingest").apply { isDaemon = true }.start()
    }

    /**
     * The band's rows with the strip's own staleness: [StripView.Show.stale] and [StripView.Show.lastRefreshAgeMs] are the
     * strip's verdict, not a second opinion computed here. The home draws the age from this, so a band of old headlines
     * says it is old instead of looking live.
     */
    fun newsBand(): com.uobidah.madridtv.screenhome.NewsBand {
        val show = strip.view() as? StripView.Show ?: return com.uobidah.madridtv.screenhome.NewsBand()
        return com.uobidah.madridtv.screenhome.NewsBand(show.rows, show.stale, show.lastRefreshAgeMs)
    }

    /** The source ids the strip has read, so a caller can say which of the four are actually feeding it. */
    fun sourceIds(): List<String> = strip.sources().map { it.sourceId }

    /**
     * One read of all four sources on the calling thread, returning the line the log carries: rows read per source and
     * rows the strip holds per source. [ingestIfDue] runs this on a worker; the test calls it directly.
     */
    fun ingestPass(): String {
        val kooora = repo.koooraHeadlines()
        strip.ingestHeadlineRead(KoooraFeed.SOURCE_ID, kooora, repo.lastKoooraRejected())
        val youm7 = repo.youm7Headlines()
        strip.ingestHeadlineRead(Youm7Feed.SOURCE_ID, youm7, repo.lastYoum7Rejected())
        val masrawy = repo.masrawyHeadlines()
        strip.ingestHeadlineRead(MasrawyFeed.SOURCE_ID, masrawy, repo.lastMasrawyRejected())
        val linked = repo.tickerLinked()
        strip.ingestTickerLinked(TICKER_SOURCE, linked, repo.lastTickerRejected())
        val rows = headlines()
        val drawn = rows.groupingBy { it.source ?: "?" }.eachCount()
            .entries.joinToString(", ") { it.key + "=" + it.value }
        return "ingest read: kooora=" + readCount(kooora) + " youm7=" + readCount(youm7) +
            " masrawy=" + readCount(masrawy) + " linked=" + readCount(linked) +
            "; strip holds " + rows.size + " rows per source (" + drawn + "), " +
            strip.lastMerges().size + " merges"
    }

    private companion object {
        /** What one source read produced, for the log: a row count, a cache hit, or the fact that it failed. */
        fun <T> readCount(r: DataResult<List<T>>): String = when (r) {
            is DataResult.Ok -> if (r.servedFromCache) "cached(" + r.value.size + ")" else r.value.size.toString()
            is DataResult.Failure -> "failed(" + r.reason + ")"
        }

        /** Ten minutes: the publishers do not move faster than that, and the TV should not ask them to. */
        const val INGEST_MS = 10 * 60_000L

        /**
         * The id the linked ticker's rows are stored under. It must be one of the four ids the strip knows
         * (telegram, kooora, youm7, masrawy): the strip refuses an id it does not know and reports it as a failed
         * source, so a wrong id here would empty the owner's own ticker and say so only on the sources page.
         */
        const val TICKER_SOURCE = "telegram"
    }
}

/**
 * The strip's rows kept in a file in the app's own directory, so a restart does not empty the ticker and a feed that is
 * down for an hour still has yesterday's headlines behind it. A file that cannot be read is an empty snapshot, not a
 * crash: the strip then fills on the next pass.
 */
class FileNewsStore(private val file: java.io.File) : NewsStore {
    override fun load(): NewsSnapshot = runCatching {
        NewsSnapshotCodec.decode(file.readText(Charsets.UTF_8))
    }.getOrDefault(NewsSnapshot(emptyList(), emptyList()))

    override fun save(snapshot: NewsSnapshot) {
        runCatching { file.writeText(NewsSnapshotCodec.encode(snapshot), Charsets.UTF_8) }
    }
}
