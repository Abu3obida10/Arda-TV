package com.uobidah.madridtv

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.MatchDay
import com.uobidah.madridtv.contracts.TickerItem
import com.uobidah.madridtv.datafeed.FavoritesFeed
import com.uobidah.madridtv.datafeed.FeedRepository
import com.uobidah.madridtv.dataprayerweather.PinnedPoint
import com.uobidah.madridtv.dataprayerweather.PrayerWeatherRepository
import com.uobidah.madridtv.feed.HttpTextFetcher
import com.uobidah.madridtv.screenhome.DockTile
import com.uobidah.madridtv.screenhome.FavFixture
import com.uobidah.madridtv.island.IslandController
import com.uobidah.madridtv.island.IslandState
import com.uobidah.madridtv.screenhome.Favourite
import com.uobidah.madridtv.screenhome.HomeInput
import com.uobidah.madridtv.screenhome.HomeModel
import com.uobidah.madridtv.screenhome.HomeModelBuilder
import java.time.Instant
import java.time.ZoneId

/**
 * Turns one read of the published files into the home model and the island state. Runs off the main thread; it holds
 * no state of its own, so a failed read is simply a model whose cards are absent, never a blank screen.
 *
 * Prayer, weather, the verse and the ticker are not wired yet: they arrive as an empty result, and the home draws
 * those bands as absent instead of inventing a time, a temperature or a verse.
 */
class HomeLoader(
    private val repo: FeedRepository,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val point: PinnedPoint = PinnedPoint.SAQULA,
    private val sky: PrayerWeatherRepository = PrayerWeatherRepository(HttpTextFetcher(), point),
    /** The installed apps for the bottom row. Read on the loader's own thread, never on the first frame's path. */
    private val dock: () -> List<DockTile> = { emptyList() },
    /** The app's one favourites store. Seeded in the pass that already has the published list in hand, never at startup. */
    private val favStore: FavouritesStore? = null,
    /** The news strip's rows for the ticker band. The strip owns the reading; this only asks what it is holding. */
    private val headlines: () -> List<TickerItem> = { emptyList() },
    /**
     * The prayer times this load read, handed to the alarm side. It is given the map, not a single day, because an alarm
     * set only for today leaves nothing ringing after the last prayer of the day.
     */
    private val onPrayerTimes: ((Map<java.time.LocalDate, com.uobidah.madridtv.contracts.PrayerTimes>) -> Unit)? = null,
    /** The same rows with the strip's own staleness, so the band can say how old it is. */
    private val newsBand: () -> com.uobidah.madridtv.screenhome.NewsBand = { com.uobidah.madridtv.screenhome.NewsBand() },
    /**
     * The verse of the day. The bundled set, indexed by the day of the year: no endpoint, nothing to fail at 3am. Null
     * until the loader is given one, and then the verse band shows his own line instead of a blank band.
     */
    private val ayah: com.uobidah.madridtv.contracts.AyahSource? = null,
    /**
     * Where a read that threw is reported. The load never fails a screen, but a failure that leaves the alarm side
     * with nothing is not allowed to be silent either: it goes to the app's own health path, so a prayer that does
     * not come can be traced to the read that never landed.
     */
    private val onFault: ((String, Throwable?, String) -> Unit)? = null
) {
    /**
     * [cards] is the same read the model was built from, kept whole so a press on a home card can open the details
     * screen with the card in hand instead of looking the match up a second time.
     */
    class Loaded(val model: HomeModel, val island: IslandState?, val cards: List<MatchCard> = emptyList())

    /**
     * The input the last model was built from. The clock needs a model every second, and rebuilding it from this costs
     * a few strings instead of a read; a read that never finished leaves this at the previous one, so the clock still
     * moves over a home that is showing its absent bands.
     */
    @Volatile private var lastInput: HomeInput? = null

    /** The last times that were read, kept so a failed read draws them as old instead of drawing nothing. */
    @Volatile private var lastPrayer: DataResult<com.uobidah.madridtv.contracts.PrayerTimes>? = null

    /** The same for the cards, the favourites file and the club list: a read that fails keeps what was read before it. */
    @Volatile private var lastCards: DataResult<List<MatchCard>>? = null
    @Volatile private var lastFeed: DataResult<FavoritesFeed>? = null
    @Volatile private var lastFavourites: List<Favourite> = emptyList()

    /** The model at [nowMs] from the last read, for the clock and the countdown. Null before the first frame. */
    fun tick(nowMs: Long): HomeModel? = lastInput?.let { HomeModelBuilder.build(it.copy(nowMs = nowMs)) }

    /** The cards of the last read, so the live lane can merge one file onto them instead of reading all of them again. */
    @Volatile private var heldCards: List<MatchCard> = emptyList()

    /** The island of the last read. A live tick does not rebuild it: the island is the next match's countdown, not a score. */
    @Volatile private var heldIsland: IslandState? = null

    /**
     * True when the last read put a match in its live window on the home. This is what makes a fast poll allowed at all:
     * the cadence follows the answer, never the clock.
     */
    fun anyLive(): Boolean = heldCards.any { it.live?.status == LiveStatus.LIVE }

    /**
     * The live lane: one read of the live file, merged onto the cards already on screen, so a live minute costs one request
     * instead of the ten a full pass reads. Null when there is nothing to merge onto or the read did not land: the screen
     * then keeps exactly what it holds, which is the truth, rather than being blanked by a read that failed.
     */
    fun loadLive(nowMs: Long = System.currentTimeMillis()): Loaded? {
        val input = lastInput ?: return null
        if (heldCards.isEmpty()) return null
        val read = repo.matchLive()
        val fresh = when (read) {
            is DataResult.Ok -> read.value
            is DataResult.Failure -> read.fallback?.value ?: return null
        }
        val byKey = fresh.associateBy { it.matchKey }
        // The live file writes match_key in a different shape from this one and shares no key with it, so the identity
        // is the join: the date the card is filed under and the two club ids. The string key stays first.
        val byIdentity = fresh.mapNotNull { l ->
            com.uobidah.madridtv.contracts.FixtureIdentity.ofLive(l.date, l.ysHomeTeamId, l.ysAwayTeamId)?.let { it to l }
        }.toMap()
        val merged = heldCards.map { c ->
            val live = byKey[c.matchKey] ?: byIdentity[
                com.uobidah.madridtv.contracts.FixtureIdentity.ofKey(c.matchKey, c.matchKey.substringBefore('|'))
            ]
            live?.let { c.copy(live = it) } ?: c
        }
        val next = input.copy(nowMs = nowMs, matches = MatchDays.of(DataResult.Ok(merged), zone))
        heldCards = merged
        lastInput = next
        return Loaded(HomeModelBuilder.build(next), heldIsland, merged)
    }

    /**
     * The frame the app draws before any network answer: the real home with no cards, no times and no weather, each
     * band showing its own absent state. A first frame that is real content is what the startup guard waits for, so
     * the guard never has to cover a blank window while the feed is still in flight.
     */
    fun empty(nowMs: Long = System.currentTimeMillis()): Loaded {
        val noMatches: DataResult<List<MatchDay>> = DataResult.Failure(FailureReason.NO_DATA, "not read yet")
        val noPrayer: DataResult<com.uobidah.madridtv.contracts.PrayerTimes> = DataResult.Failure(FailureReason.NO_DATA, "not read yet")
        val noWeather: DataResult<com.uobidah.madridtv.contracts.WeatherForecast> = DataResult.Failure(FailureReason.NO_DATA, "not read yet")
        val input = HomeInput(
            nowMs = nowMs,
            tzOffsetMinutes = zone.rules.getOffset(Instant.ofEpochMilli(nowMs)).totalSeconds / 60,
            favourites = emptyList(),
            matches = noMatches,
            prayer = noPrayer,
            weather = noWeather,
            ayah = null,
            headlines = emptyList(),
            radio = null,
            dock = emptyList(),
            placeName = PLACE
        )
        lastInput = input
        return Loaded(HomeModelBuilder.build(input), null)
    }

    fun load(nowMs: Long = System.currentTimeMillis()): Loaded {
        // The two halves are independent, so they run together: the launcher's first real frame is worth the thread.
        var cards: DataResult<List<MatchCard>>? = null
        var favourites: List<Favourite>? = null
        var prayer: DataResult<com.uobidah.madridtv.contracts.PrayerTimes>? = null
        var weather: DataResult<com.uobidah.madridtv.contracts.WeatherForecast>? = null
        var favFeed: DataResult<FavoritesFeed>? = null
        val matchesThread = Thread({
            // The same treatment as the prayer reads: a throw is a read that failed, not a thread that dies. This thread
            // carries two reads and the store seeding, so an unguarded throw here lost the cards and the favourites
            // together and said nothing about either. Each one keeps what it last had, and each failure is reported.
            val readCards = runCatching { repo.matchCards() }
                .onFailure { e -> onFault?.invoke("home-matches", e, "the match read threw") }
                .getOrNull()
            val lastC = lastCards
            cards = when {
                readCards is DataResult.Ok -> readCards.also { lastCards = it }
                readCards is DataResult.Failure ->
                    if (lastC is DataResult.Ok) DataResult.Failure(readCards.reason, readCards.detail, readCards.httpStatus, lastC) else readCards
                lastC is DataResult.Ok -> DataResult.Failure(FailureReason.OFFLINE, "the match read did not finish", null, lastC)
                else -> DataResult.Failure(FailureReason.OFFLINE, "the match read did not finish")
            }
            val readFeed = runCatching { repo.favorites() }
                .onFailure { e -> onFault?.invoke("home-favourites", e, "the favourites read threw") }
                .getOrNull()
            if (readFeed != null) lastFeed = readFeed
            val feed = readFeed ?: lastFeed
            favFeed = feed
            val readFavourites = runCatching { favourites(feed ?: DataResult.Failure(FailureReason.OFFLINE, "the favourites read did not finish")) }
                .onFailure { e -> onFault?.invoke("home-favourites-seed", e, "seeding the favourites store threw") }
                .getOrNull()
            favourites = readFavourites ?: lastFavourites
        }, "home-matches")
        val skyThread = Thread({
            val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
            // A read that throws is a read that failed, not a thread that dies. This line used to be unguarded while
            // tomorrow's was wrapped, so one exception here killed the thread before the handover and before the
            // weather read: the alarm side got nothing, and nothing said so.
            val readToday = runCatching { sky.prayerTimes(today) }
                .onFailure { e -> onFault?.invoke("home-prayer-today", e, "today's read threw for " + today) }
                .getOrNull()
            // A failed read keeps the last times that were read, attached as their fallback, so the band draws them
            // marked old instead of an empty strip. Nothing is invented when there is no earlier read to keep.
            val last = lastPrayer
            val effective: DataResult<com.uobidah.madridtv.contracts.PrayerTimes> = when {
                readToday is DataResult.Ok -> readToday.also { lastPrayer = it }
                readToday is DataResult.Failure ->
                    if (last is DataResult.Ok) DataResult.Failure(readToday.reason, readToday.detail, readToday.httpStatus, last) else readToday
                last is DataResult.Ok -> DataResult.Failure(FailureReason.OFFLINE, "today's read did not finish", null, last)
                else -> DataResult.Failure(FailureReason.OFFLINE, "today's read did not finish")
            }
            prayer = effective
            // Tomorrow is read as well: the alarm side plans from both days, so a phone that is not opened again still
            // has Fajr set. A failure here is not a failure of today's times, so it never replaces them.
            // Both days are unwrapped the same way: a read that failed has no times of its own, and no time is invented
            // for the alarm side. The next refresh is a minute away, so a failed tomorrow is retried rather than filled.
            val readTomorrow = runCatching { sky.prayerTimes(today.plusDays(1)) }
                .onFailure { e -> onFault?.invoke("home-prayer-tomorrow", e, "tomorrow's read threw for " + today.plusDays(1)) }
                .getOrNull()
            val days = LinkedHashMap<java.time.LocalDate, com.uobidah.madridtv.contracts.PrayerTimes>()
            effective.known()?.let { days[today] = it }
            readTomorrow?.known()?.let { days[today.plusDays(1)] = it }
            // A plan that never landed is the failure he would notice as a prayer that did not come, so it is reported
            // rather than swallowed here.
            if (days.isNotEmpty()) runCatching { onPrayerTimes?.invoke(days) }
                .onFailure { e -> onFault?.invoke("home-prayer-handover", e, "the alarm side threw planning " + days.keys) }
            // The weather is the last read on this thread and it was the only one of the three left bare: a seam or a
            // parser that threw here took the thread with it, and a throw that leaves a thread uncaught is the process
            // dying on Android. It is a read that failed, reported the same way the two above it are.
            weather = runCatching { sky.weather() }
                .onFailure { e -> onFault?.invoke("home-weather", e, "the weather read threw") }
                .getOrNull()
        }, "home-sky")
        matchesThread.start(); skyThread.start()
        matchesThread.join(20_000); skyThread.join(20_000)
        val readCards = cards ?: DataResult.Failure(FailureReason.OFFLINE, "read did not finish")
        val readFavourites = favourites ?: emptyList()
        val input = HomeInput(
            nowMs = nowMs,
            tzOffsetMinutes = zone.rules.getOffset(Instant.ofEpochMilli(nowMs)).totalSeconds / 60,
            favourites = readFavourites,
            matches = MatchDays.of(readCards, zone),
            prayer = prayer ?: DataResult.Failure(FailureReason.OFFLINE, "read did not finish"),
            weather = weather ?: DataResult.Failure(FailureReason.OFFLINE, "read did not finish"),
            ayah = part("home-ayah", null) { ayah?.ayahFor(nowMs) },
            headlines = part("home-headlines", emptyList<TickerItem>()) { headlines() },
            newsBand = part("home-news-band", com.uobidah.madridtv.screenhome.NewsBand()) { newsBand() },
            radio = null,
            favouriteFixtures = part("home-fixtures", emptyList<FavFixture>()) { fixtures(favFeed ?: DataResult.Failure(FailureReason.OFFLINE, "read did not finish")) },
            dock = part("home-dock", emptyList<DockTile>()) { dock() },
            placeName = PLACE
        )
        val controller = IslandController({ nowMs }, zone)
        controller.favourites = readFavourites.map { it.slug }.toSet()
        controller.matches = readCards
        // The cards kept for a press, not for drawing: the model above already carries the read's own failure, so this
        // list is only what a press can resolve against. A failure with a last good copy is still on screen, so its cards
        // are here; a failure with no copy draws no card at all, so there is nothing to press and nothing to keep.
        val cardsForPress: List<MatchCard> = when (readCards) {
            is DataResult.Ok -> readCards.value
            is DataResult.Failure -> readCards.fallback?.value ?: emptyList()
        }
        val island = controller.state()
        lastInput = input
        heldCards = cardsForPress
        heldIsland = island
        return Loaded(HomeModelBuilder.build(input), island, cardsForPress)
    }

    /** The times this result stands for: its own value, or the last known copy it carries. */
    private fun <T> DataResult<T>.known(): T? = when (this) {
        is DataResult.Ok -> value
        is DataResult.Failure -> fallback?.value
    }

    /**
     * One host-supplied part of the model, or its absent value. These are read after the two reads have joined, on
     * whatever thread called the load - the app's own refresh thread - and each one reaches out of the loader: the
     * launcher's app list, the news strip, the verse, the favourites file. A throw in one of them was a throw out of the
     * loader on that thread, and a throw that leaves a thread uncaught is the process dying on Android. One band that
     * does not arrive is a band, and it is reported like the reads are.
     */
    private fun <T> part(name: String, absent: T, read: () -> T): T =
        runCatching { read() }
            .onFailure { e -> onFault?.invoke(name, e, "the " + name.removePrefix("home-") + " part of the model threw") }
            .getOrDefault(absent)

    private companion object {
        /** The village the times and the weather are for. */
        const val PLACE = "\u0633\u0627\u0642\u0648\u0644\u0629"
    }

    /** The favourites file's own fixtures, so a card can be built by name when the broadcast file has no row. */
    private fun fixtures(r: DataResult<FavoritesFeed>): List<FavFixture> {
        val feed = when (r) {
            is DataResult.Ok -> r.value
            is DataResult.Failure -> r.fallback?.value
        } ?: return emptyList()
        return feed.matches.map { FavFixture(it.matchKey, it.home, it.away, it.kickoffUtcMs, it.competition) }
    }

    /** The clubs the published favourites file names, with the Arabic name it carries for each. */
    private fun favourites(r: DataResult<FavoritesFeed>): List<Favourite> {
        val feed = when (r) {
            is DataResult.Ok -> r.value
            is DataResult.Failure -> r.fallback?.value
        } ?: return emptyList()
        val store = favStore ?: return feed.teams.map { slug -> Favourite(slug, feed.teamNamesAr[slug] ?: slug) }
        // The published list seeds the store in this pass, which already holds the read. His own toggles are the answer
        // once it is seeded; the published file keeps supplying the Arabic names, because the store holds slugs only.
        store.seed(feed.teams)
        return store.slugs().map { slug -> Favourite(slug, feed.teamNamesAr[slug] ?: slug) }
    }
}
