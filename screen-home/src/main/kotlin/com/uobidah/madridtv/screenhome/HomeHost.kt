package com.uobidah.madridtv.screenhome

import android.content.Context
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import com.uobidah.madridtv.contracts.AyahSource
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.MatchDay
import com.uobidah.madridtv.contracts.PrayerTimes
import com.uobidah.madridtv.contracts.TickerItem
import com.uobidah.madridtv.contracts.WeatherForecast
import java.util.TimeZone
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

// The data the home needs, declared here so the module depends on no repository code. The app supplies implementations.
// Every call that returns data is blocking and is made off the main thread by [HomeHost], each with its own timeout.

interface MatchFeed { fun matches(): DataResult<List<MatchDay>> }

interface PrayerFeed {
    fun today(): DataResult<PrayerTimes>
    /** Tomorrow's times, or null. Read on every refresh so the countdown can roll to Fajr after Isha. */
    fun tomorrow(): PrayerTimes?
}

interface WeatherFeed {
    fun forecast(): DataResult<WeatherForecast>
    /** The place the forecast is for, or null when unknown (the chip then shows no place). */
    fun placeName(): String?
}

interface HeadlineFeed { fun headlines(): List<TickerItem> }

interface DockSource { fun tiles(): List<DockTile> }

/**
 * The keys one club can be found under in the crest file. [ysId] is the ysscores team id, the only key that names one
 * club; [fotmobId] is the second. There is deliberately no name here: five entries of the crest file are called الأهلي,
 * and a lookup that falls back to a name is how the Saudi crest lands on his Egyptian card.
 */
data class CrestKeys(val slug: String?, val fotmobId: String?, val ysId: String?)

/** A crest as a drawable for a team key, or null when there is none. Called on the main thread: serve from a cache. */
interface CrestArt {
    fun crest(teamKey: String): Drawable?

    /**
     * The keys a card's club can be found under, best first: the ysscores id, then the FotMob id. One rule, used by the
     * lookup and by the pass that fetches what the cards need, so the two can never disagree about which key is asked.
     */
    fun keysFor(keys: CrestKeys): List<String> =
        listOfNotNull(keys.ysId?.let { YS_PREFIX + it }, keys.fotmobId?.let { FOTMOB_PREFIX + it })

    /**
     * A card's crest, joined on the published ids. No id, no crest - a card that looks unfinished is better than a card
     * wearing another club's badge.
     */
    fun crestForCard(keys: CrestKeys): Drawable? = keysFor(keys).firstNotNullOfOrNull { crest(it) }

    companion object { const val YS_PREFIX = "ys:"; const val FOTMOB_PREFIX = "fotmob:" }
}

class HomeFeeds(
    val matches: MatchFeed,
    val prayer: PrayerFeed,
    val weather: WeatherFeed,
    val dock: DockSource,
    val crests: CrestArt,
    val favourites: () -> List<Favourite>,
    val style: () -> HomeStyle = { DEFAULT_HOME_STYLE },
    val headlines: HeadlineFeed? = null,
    val ayah: AyahSource? = null
)

/** Per-feed timeout and refresh period. A dead endpoint costs its own band and nothing else. */
data class HomeHostConfig(
    val matchTimeoutMs: Long = 8_000, val prayerTimeoutMs: Long = 8_000, val weatherTimeoutMs: Long = 8_000, val headlineTimeoutMs: Long = 6_000,
    val matchEveryMs: Long = 60_000, val prayerEveryMs: Long = 3_600_000, val weatherEveryMs: Long = 1_800_000, val headlineEveryMs: Long = 300_000,
    val tickMs: Long = 1_000
)

/**
 * Owns the home view and keeps it fed. Built for the slow case:
 * - The first frame is bound at construction from an empty model, so bar, panels, dock and ticker are real chrome at once.
 * - Each feed loads on its own, with its own timeout, and rebinds on arrival. No bind waits on the slowest feed.
 * - A failed read keeps the last good copy (the builder labels it old). Nothing is invented.
 * Call [start] when the screen is shown and [stop] when it is hidden. Main thread only.
 */
class HomeHost(
    context: Context,
    private val feeds: HomeFeeds,
    private val cfg: HomeHostConfig = HomeHostConfig(),
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val tzOffsetMinutes: () -> Int = { TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60_000 },
    private val io: ExecutorService = Executors.newCachedThreadPool()
) {
    val view = HomeScreenView(context)
    private val main = Handler(Looper.getMainLooper())
    private var started = false
    private var generation = 0

    private var matches: DataResult<List<MatchDay>> = DataResult.Failure(FailureReason.OFFLINE, "waiting for the first read")
    private var prayer: DataResult<PrayerTimes> = DataResult.Failure(FailureReason.OFFLINE, "waiting for the first read")
    private var prayerNext: PrayerTimes? = null
    private var weather: DataResult<WeatherForecast> = DataResult.Failure(FailureReason.OFFLINE, "waiting for the first read")
    private var place: String? = null
    private var headlines: List<TickerItem> = emptyList()
    private var lastShown: HomeModel? = null

    init { rebuild(force = true) }

    fun start() {
        if (started) return
        started = true
        generation++
        loop(cfg.matchEveryMs) { loadMatches() }
        loop(cfg.prayerEveryMs) { loadPrayer() }
        loop(cfg.weatherEveryMs) { loadWeather() }
        if (feeds.headlines != null) loop(cfg.headlineEveryMs) { loadHeadlines() }
        main.postDelayed(ticker, cfg.tickMs)
    }

    fun stop() {
        started = false
        generation++
        main.removeCallbacksAndMessages(null)
    }

    /** The host calls this when a crest arrives late, so the cards redraw with it. */
    fun crestsChanged() = rebuild(force = true)

    private val ticker = object : Runnable {
        override fun run() {
            if (!started) return
            rebuild(force = false)
            main.postDelayed(this, cfg.tickMs)
        }
    }

    private fun loop(everyMs: Long, job: () -> Unit) {
        val gen = generation
        val r = object : Runnable {
            override fun run() {
                if (!started || gen != generation) return
                job()
                main.postDelayed(this, everyMs)
            }
        }
        main.post(r)
    }

    private fun <T> load(timeoutMs: Long, call: () -> T, done: (T?) -> Unit) {
        val gen = generation
        val f = io.submit(Callable<T> { call() })
        io.execute {
            val v: T? = try { f.get(timeoutMs, TimeUnit.MILLISECONDS) } catch (e: TimeoutException) { f.cancel(true); null } catch (e: Exception) { null }
            main.post { if (started && gen == generation) done(v) }
        }
    }

    private fun <T> keep(prev: DataResult<T>, next: DataResult<T>?, why: String): DataResult<T> {
        val old = (prev as? DataResult.Ok) ?: (prev as? DataResult.Failure)?.fallback
        return when (next) {
            is DataResult.Ok -> next
            is DataResult.Failure -> DataResult.Failure(next.reason, next.detail, next.httpStatus, next.fallback ?: old)
            null -> DataResult.Failure(FailureReason.OFFLINE, why, null, old)
        }
    }

    private fun loadMatches() = load(cfg.matchTimeoutMs, { feeds.matches.matches() }) { matches = keep(matches, it, "timeout"); rebuild(true) }

    private fun loadPrayer() = load(cfg.prayerTimeoutMs, { feeds.prayer.today() to feeds.prayer.tomorrow() }) {
        prayer = keep(prayer, it?.first, "timeout")
        if (it != null) prayerNext = it.second
        rebuild(true)
    }

    private fun loadWeather() = load(cfg.weatherTimeoutMs, { feeds.weather.forecast() to feeds.weather.placeName() }) {
        weather = keep(weather, it?.first, "timeout")
        if (it != null) place = it.second
        rebuild(true)
    }

    private fun loadHeadlines() = load(cfg.headlineTimeoutMs, { feeds.headlines?.headlines().orEmpty() }) { if (it != null) headlines = it; rebuild(true) }

    private fun rebuild(force: Boolean) {
        val now = clock()
        val input = HomeInput(
            nowMs = now, tzOffsetMinutes = tzOffsetMinutes(), favourites = feeds.favourites(), matches = matches, prayer = prayer,
            prayerNextDay = prayerNext, weather = weather, ayah = feeds.ayah?.ayahFor(now), headlines = headlines,
            dock = feeds.dock.tiles(), placeName = place
        )
        val m = HomeModelBuilder.build(input)
        val prev = lastShown
        lastShown = m
        if (!force && prev != null && structure(prev) == structure(m)) {
            view.tickCountdown(m)
        } else {
            view.bind(m, HomeSkins.of(feeds.style())) { keys -> feeds.crests.crestForCard(keys) }
        }
    }

    /** What decides the view's layout: everything but the second-by-second countdown. */
    private fun structure(m: HomeModel): HomeModel {
        val p = m.prayer
        return if (p is PrayerModel.Ready) m.copy(prayer = p.copy(countdown = null, remaining = null), status = m.status.copy(clockText = "")) else m.copy(status = m.status.copy(clockText = ""))
    }
}
