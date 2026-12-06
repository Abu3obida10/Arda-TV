package com.uobidah.madridtv

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import com.uobidah.madridtv.datafeed.Clock
import com.uobidah.madridtv.datafeed.FeedRepository
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.diag.Beat
import com.uobidah.madridtv.diag.CrashCatcher
import com.uobidah.madridtv.diag.StartupGuard
import com.uobidah.madridtv.feed.HttpFetcher
import com.uobidah.madridtv.hisn.HisnEntry
import com.uobidah.madridtv.quran.QuranEntry
import com.uobidah.madridtv.quran.QuranFailureView
import com.uobidah.madridtv.quran.QuranScreen
import com.uobidah.madridtv.hisn.HisnScreen
import android.graphics.drawable.Drawable
import java.time.ZoneId
import java.util.TimeZone

/**
 * The shell. One activity, one router, one container. Home is the real home over the published feed; every other
 * destination is a placeholder until its module lands, so nothing dead-ends.
 *
 * Every startup step is logged, the first bind is marked once home has actually bound, and a watchdog reacts to a
 * window that painted nothing.
 */
/**
 * A test hands its own switcher so the HDMI path can be driven without a TV input service on the harness. Null in the
 * app: the real switcher is built in onCreate.
 */
internal var switcherForTest: com.uobidah.madridtv.tvinput.InputSwitcher? = null

class MainActivity : Activity() {
    lateinit var router: Router
    /** The router's container. Held so a sub-page can be laid over the destination that opened it. */
    private lateinit var wrap: FrameLayout

    private val ui = Handler(Looper.getMainLooper())
    /** One repository for the whole app. The read timeout is 10 s: a slow answer is better than a needless retry. */
    private val repo by lazy { FeedRepository(HttpFetcher(readMs = 10_000), Clock { System.currentTimeMillis() }) }
    private val catalog by lazy { AppCatalog(this) }
    /** One favourites store for the whole app: the home, the all-matches screen and settings all read this one. */
    private val favouritesStore by lazy { FavouritesStore(this) }
    private val news by lazy { NewsHost(repo, store = FileNewsStore(java.io.File(filesDir, "news.json"))) }
    private val loader by lazy {
        HomeLoader(repo, zone = zone, dock = { catalog.dock() }, favStore = favouritesStore, headlines = { news.headlines() }, newsBand = { news.newsBand() }, onPrayerTimes = { days -> PrayerAlarms(this).plan(days, zone) }, ayah = com.uobidah.madridtv.screenhome.BundledAyahSource(this), onFault = { name, e, log -> Beat.fault(this, name, e, log) })
    }
    /**
     * The zone every day boundary and every clock in the app is drawn in: the header, the date block, the cards, the
     * home's day tabs, the all-matches screen and the details kickoff all share this one. It is the prayer path's
     * zone, not the device's, so a box left on UTC cannot read the matches two hours early while the prayer times
     * stay right. See [DisplayZone].
     */
    private val zone: ZoneId = DisplayZone.Zone
    /** One club-crest cache for the whole app. The screens read it on the main thread; only a worker thread fills it. */
    private val crestCache by lazy { CrestCache(resources, repo) }
    /** The settings screen's store. One instance: the alarm side follows this one, and a second copy would not be heard. */
    private val settingsStore by lazy { com.uobidah.madridtv.screensettings.Settings(com.uobidah.madridtv.screensettings.PrefsStore(this)) }
    /**
     * The match alerts: the switches the settings screen writes, the notifier module's decisions, and the notification.
     * It reads nothing itself: every evaluation is handed the cards the home has just read.
     */
    private val matchBanner by lazy { MatchBannerView(this) }
    private val matchAlerts by lazy { MatchAlerts(this, settingsStore, { favouritesStore.slugs().toSet() }, matchBanner) }
    private lateinit var allApps: AllAppsOverlay
    private var hisnView: HisnScreen? = null
    private var quranView: View? = null
    /** The TvView layer the HDMI chips tune into: it draws inside this window, so it is a layer of its own over the screens. */
    private lateinit var tvHost: FrameLayout
    private var tvTune: com.uobidah.madridtv.tvinput.TvViewApproach? = null
    /** One switcher for the whole app, so both chips and any later menu row press the same instance. */
    private lateinit var inputs: com.uobidah.madridtv.tvinput.InputSwitcher
    /** The HDMI ports that resolved on the last refresh: read by the bar, never queried by it. */
    private var livePorts: Set<Int> = emptySet()
    private var home: HomeHost? = null
    private var allMatches: com.uobidah.madridtv.screenallmatches.AllMatchesScreen? = null
    /** What the all-matches screen was last given, so a favourite toggle can rebind it without another read. */
    private var allMatchDays: com.uobidah.madridtv.contracts.DataResult<List<com.uobidah.madridtv.contracts.MatchDay>>? = null
    private var allMatchesLayout = com.uobidah.madridtv.screenallmatches.AmLayout.LIST
    /** The card the details screen was opened with: the press carries it, so the page never looks a match up twice. */
    private var openCard: com.uobidah.madridtv.contracts.MatchCard? = null
    /** The cards from the last home read, so a press on a home card can open the details with its card in hand. */
    private var lastCards: List<com.uobidah.madridtv.contracts.MatchCard> = emptyList()
    /**
     * The last read the home was bound with, whole: its model, its island and the cards a press resolves against. A return
     * to HOME rebinds this instead of the empty frame, so coming back from a sub-screen never shows الطقس غير متاح over
     * data we already have. Null only before the first read lands.
     */
    private var lastHome: HomeLoader.Loaded? = null
    /** True while a live read is in flight: two ticks must not race onto the same cards, where the older answer could win. */
    @Volatile private var liveReading = false
    /** The details result the page was drawn from, so a live tick redraws it with a fresher card and no second read. */
    private var detailsResult: com.uobidah.madridtv.contracts.DataResult<com.uobidah.madridtv.contracts.MatchDetails>? = null
    private var detailsAsOf: Long? = null
    /** True while a details live read is in flight, for the same reason as [liveReading]. */
    @Volatile private var detailsReading = false
    private var detailsScreen: com.uobidah.madridtv.screendetails.DetailsScreen? = null
    /** The settings sub-page drawn over the settings screen while it is open. */
    private var settingsPage: View? = null
    /** The IPTV module's screen and logic, held here because both the menu row and the channel browser need it. */
    private var iptv: com.uobidah.madridtv.iptvsubscription.IptvSubscription.Subscription? = null
    /** The channel browser, while it is the destination on screen. */
    private var channelsScreen: com.uobidah.madridtv.iptvsubscription.ChannelsScreen? = null
    private val detailsLoader by lazy { MatchDetailsLoader(repo) }
    /** The details page's pictures: the club crest and the scorers' faces, both from the one cache, both by published id. */
    private val detailsImages = object : com.uobidah.madridtv.screendetails.DetailsImages {
        override fun crest(
            side: com.uobidah.madridtv.contracts.Side,
            header: com.uobidah.madridtv.screendetails.HeaderUi
        ): Drawable? {
            // The badge the publisher put on this fixture comes first; the id join is the fallback for rows that carry
            // none, and a club with neither draws nothing rather than another club's crest.
            val away = side == com.uobidah.madridtv.contracts.Side.AWAY
            return crestCache.crestOfUrl(if (away) header.awayCrest else header.homeCrest)
                ?: if (away) crestCache.crestOf(com.uobidah.madridtv.screenhome.CrestKeys(header.awaySlug, header.awayFotmobId, header.awayYsId))
                else crestCache.crestOf(com.uobidah.madridtv.screenhome.CrestKeys(header.homeSlug, header.homeFotmobId, header.homeYsId))
        }

        override fun playerPhoto(playerId: String?, playerName: String, imageUrl: String): Drawable? = crestCache.photo(imageUrl)
    }
    /** The cards behind the favourites page's fixtures, so a tap opens the match it is showing. */
    private var favouriteCards: Map<String, com.uobidah.madridtv.contracts.MatchCard> = emptyMap()
    /** The favourites page's pictures: club crests from the one cache. The feed publishes no player photos. */
    private val favouritePhotos = object : com.uobidah.madridtv.screensettings.pages.Photos {
        override fun team(id: String): android.graphics.Bitmap? = crestCache.bitmap(id)
        override fun player(id: String): android.graphics.Bitmap? = null
    }
    private lateinit var menu: SideMenu
    /** The one player instance. It lives above the router's container so a corner tile outlives the screen that opened it. */
    private lateinit var player: LauncherPlayer

    /** The adhkar reminder card: driven by [clockTick], state in its own prefs, opens the Hisn screen on press. */
    private val adhkar: com.uobidah.madridtv.adhkarui.AdhkarController by lazy {
        com.uobidah.madridtv.adhkarui.AdhkarController(
            com.uobidah.madridtv.adhkarui.AdhkarBannerView(this), com.uobidah.madridtv.adhkarui.AdhkarPrefs(this),
            { AdhkarSettingsBridge.read(settingsStore) }, { zone }, { PrayerAlarmStore(this).times() }, { go(Dest.HISN) }
        )
    }

    /** One bottom slot for both bars: a match alert takes it, the adhkar bar waits and comes back. */
    private val slot by lazy { AlertSlot(matchAlerts, adhkar) }

    /**
     * The bar's clock, once a second. The minute-long refresh redraws the home; this only moves the time, so the seconds
     * run on the TV instead of standing still between refreshes.
     */
    private val clockTick = object : Runnable {
        override fun run() {
            loader.tick(System.currentTimeMillis())?.let { m -> home?.tick(m) }
            // Both bars show on the home only, one at a time: a match alert takes the slot, the adhkar bar waits and returns.
            slot.tick(System.currentTimeMillis(), router.current == Dest.HOME)
            ui.postDelayed(this, CLOCK_MS)
        }
    }

    private val refresh = object : Runnable {
        override fun run() {
            val here = router.current
            val onHome = here == Dest.HOME
            val onDetails = here == Dest.MATCH_DETAILS
            // The answer decides the cadence: a live match on the screen is what earns a three second read, and a screen
            // that draws no live score is not read at all.
            val live = when {
                onHome -> loader.anyLive()
                onDetails -> openCard?.live?.status == com.uobidah.madridtv.contracts.LiveStatus.LIVE
                else -> false
            }
            val read = LivePoll.read(onHome = onHome, onDetails = onDetails, liveNow = live)
            when (read) {
                // A live match is on the home, so the live file is the only one that can have moved: one read, not the
                // ten a full pass makes. The sky, the strip and the favourites keep the minute.
                LivePoll.Read.HOME_LIVE -> loadLive()
                LivePoll.Read.HOME -> {
                    // The strip has its own cadence inside ingestIfDue; this call is the only thing that drives it.
                    news.ingestIfDue(onLanded = { ui.post { loadHome() } })
                    loadHome()
                }
                LivePoll.Read.DETAILS -> loadDetailsLive()
                LivePoll.Read.NONE -> Unit
            }
            // Off a live-score screen this is the local timer, with no request behind it, which keeps the loop alive
            // without polling a screen that shows no score - and without every navigation path having to restart it.
            ui.postDelayed(this, LivePoll.delayMs(read))
        }
    }

    /**
     * The launcher owns the whole screen: no status bar, no navigation bar, drawn behind the cutout. On his TV there
     * are no system bars at all; on a phone they were taking a quarter of the screen.
     */
    private fun immersive() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        applyImmersive()
    }

    @Suppress("DEPRECATION")
    private fun applyImmersive() {
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_FULLSCREEN
                or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            )
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersive()
    }

    private fun closeMenuThen(action: () -> Unit) {
        menu.close()
        action()
    }

    /** Starts an installed app's launcher activity. A tile whose app was removed is simply left in place until the next read. */
    private fun launch(tile: com.uobidah.madridtv.screenhome.DockTile) {
        val pkg = tile.pkg ?: return
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setClassName(pkg, tile.cls ?: "")
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(intent)
        } catch (e: Exception) {
            // The package is gone or has no launcher activity any more: nothing to open, and the row refreshes on the next read.
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // A tuned input is drawn inside our window, so BACK has to dismiss it before it goes anywhere else.
        if (slot.back()) return
        val tune = tvTune
        if (tune != null && tune.showing) { tune.dismiss(); tvHost.visibility = View.GONE; return }
        // A corner tile is the thing on screen over the home, so BACK closes it before anything else moves. It sits after
        // the tuned-input overlay because that overlay is the interactive one; the tile holds no focus at all.
        if (this::player.isInitialized && player.isTileShowing) { player.close(); return }
        if (allApps.isOpen) { allApps.close(); return }
        if (menu.isOpen) { menu.close(); return }
        // A settings sub-page is on top of its screen, so BACK closes the page before it leaves the destination.
        if (settingsPage != null) { closeSettingsPage(); return }
        if (router.current == Dest.HISN && hisnView != null) { if (!router.back()) go(Dest.HOME); return }
        // The Quran screen closes its own reader first; once the surah list is on top, BACK leaves the destination.
        if (router.current == Dest.QURAN && quranView != null) { if (!router.back()) go(Dest.HOME); return }
        // The screen goes up one level at a time (its filter, then its day tab, then out). At its first level it calls
        // onExit, which is the one place that leaves the destination.
        val am = allMatches
        if (router.current == Dest.ALL_MATCHES && am != null) { am.handleBack(); return }
        val ds = detailsScreen
        if (router.current == Dest.MATCH_DETAILS && ds != null) { ds.handleBack(); return }
        // At HOME, BACK leaves the app. Anywhere else it goes home and never finishes the activity: the sub-screen paths
        // above end with go(Dest.HOME), so falling through to super.onBackPressed() from a sub-screen is what dropped him
        // out to the TV's own launcher.
        if (router.current == Dest.HOME) { @Suppress("DEPRECATION") super.onBackPressed(); return }
        if (!router.back()) go(Dest.HOME)
    }

    /**
     * The one way a click reaches a destination. The router throws when a destination has no registered screen, which is
     * what makes a missing registration visible in a test; at a click handler that same throw is an uncaught exception
     * on the main thread and the launcher dies, which is the "it closes by itself" complaint. So a refusal here is
     * logged and does nothing, and the throw stays in the router where a test can see it.
     */
    /**
     * A settings destination row. Only a destination the app can back with a page is in the screen's openable set, so
     * this is never asked for one it cannot fill; the log line is there for the day that changes.
     */
    private fun openSettingsPage(dest: com.uobidah.madridtv.screensettings.Destination) {
        when (dest) {
            com.uobidah.madridtv.screensettings.Destination.DEVICE_DIAGNOSTICS -> openDiagnostics()
            com.uobidah.madridtv.screensettings.Destination.FAVOURITE_TEAMS -> openFavourites()
            // The prayer alerts page: the module's own panel, hosted here because only the app can hold the alarm clock
            // it writes through. It is a settings sub-page, so BACK returns to the settings list before it leaves.
            com.uobidah.madridtv.screensettings.Destination.PRAYER_SOUNDS -> showSettingsPage(PrayerSettingsEntry.create(this))
            else -> android.util.Log.w("ArdaSettings", "no page for " + dest + ": it is not in openable")
        }
    }

    /**
     * The diagnostics page: the device, the network, the five feeds the picture is built from, and the failures this
     * session recorded. The five reads happen off the main thread, and the page is rebuilt by its own refresh.
     */
    private fun openDiagnostics() {
        Thread({
            val facts = DiagnosticsFacts.read(this, repo)
            ui.post {
                if (isFinishing || isDestroyed) return@post
                showSettingsPage(
                    com.uobidah.madridtv.screensettings.pages.DeviceDiagnosticsPage(
                        this,
                        facts.device,
                        facts.feeds,
                        facts.network,
                        facts.faults,
                        System.currentTimeMillis(),
                        { openDiagnostics() },
                        { closeSettingsPage() },
                    )
                )
            }
        }, "diagnostics-read").apply { isDaemon = true }.start()
    }

    /**
     * The favourites page: each followed club with its last, current and next match, built off the main thread. A tap on
     * a fixture opens the match it shows. The add-a-team row is not drawn, because the app has no picker behind it.
     */
    private fun openFavourites() {
        Thread({
            val facts = FavouriteTeamsFacts.read(repo, favouritesStore.slugs())
            // The crests of the fixtures on show, fetched before the page draws, so the kits are real where we have them.
            crestCache.warm(facts.cards.values.toList())
            ui.post {
                if (isFinishing || isDestroyed) return@post
                favouriteCards = facts.cards
                showSettingsPage(
                    com.uobidah.madridtv.screensettings.pages.FavouriteTeamsPage(
                        this,
                        facts.teams,
                        favouritePhotos,
                        { id -> openDetails(favouriteCards[id]) },
                        null,
                        { closeSettingsPage() },
                    )
                )
            }
        }, "favourites-read").apply { isDaemon = true }.start()
    }

    /** Lays a settings sub-page over its screen. One at a time: opening a second closes the first. */
    private fun showSettingsPage(page: View) {
        closeSettingsPage()
        settingsPage = page
        wrap.addView(page, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        page.bringToFront()
    }

    private fun closeSettingsPage() {
        val p = settingsPage ?: return
        settingsPage = null
        wrap.removeView(p)
    }

    /**
     * The one way into the details screen: a card, never a bare key. A press whose card is not in the last read does
     * nothing, rather than opening a page with no match behind it.
     */
    private fun openDetails(card: com.uobidah.madridtv.contracts.MatchCard?) {
        if (card == null) return
        openCard = card
        go(Dest.MATCH_DETAILS)
    }

    /** Opens the player full screen, on [url] when a control carries one and on the player's own list otherwise. */
    private fun openPlayer(url: String?) {
        go(Dest.PLAYER)
        player.open(url)
    }

    /** The one IPTV subscription object, made on first use: the menu row and the channel list both need it. */
    private fun iptvSubscription(): com.uobidah.madridtv.iptvsubscription.IptvSubscription.Subscription {
        iptv?.let { return it }
        val created = com.uobidah.madridtv.iptvsubscription.IptvSubscription.create(
            com.uobidah.madridtv.iptv.ArdaIptvHost(this), this
        )
        iptv = created
        return created
    }

    /**
     * The channel that carries [card], played from his own subscription. The card's own channel name is folded the way
     * the playlist search folds it, so "بي ان سبورت 2" finds "بي إن سبورت 2 HD". A name his playlist does not carry is
     * not a dead end: the channel list opens on that name and says so.
     */
    private fun openChannelForMatch(card: com.uobidah.madridtv.contracts.MatchCard) {
        val names = card.pairs.mapNotNull { it.channel.trim().takeIf { c -> c.isNotEmpty() } }.distinct()
        if (names.isEmpty()) {
            android.widget.Toast.makeText(this, NO_CHANNEL_FOR_MATCH, android.widget.Toast.LENGTH_LONG).show()
            return
        }
        val sub = iptvSubscription()
        val sources = sub.controller.sources()
        if (sources.isEmpty()) {
            android.widget.Toast.makeText(this, NO_SUBSCRIPTION, android.widget.Toast.LENGTH_LONG).show()
            go(Dest.IPTV)
            return
        }
        val source = sources.first()
        go(Dest.CHANNELS)
        channelsScreen?.loading()
        sub.controller.channelsOf(source.id) { r ->
            ui.post {
                if (isFinishing || isDestroyed) return@post
                if (router.current != Dest.CHANNELS) return@post
                val screen = channelsScreen ?: return@post
                when (r) {
                    is com.uobidah.madridtv.contracts.DataResult.Ok -> {
                        val hit = screen.bindForMatch(r.value, source.label, names)
                        if (hit != null) openPlayer(hit.streamUrl)
                    }
                    is com.uobidah.madridtv.contracts.DataResult.Failure ->
                        screen.bindFailed(com.uobidah.madridtv.iptvsubscription.Text.reason(r.reason))
                }
            }
        }
    }

    /**
     * The channel browser for one saved source, or for the first one when [sourceId] is null. [query] is the channel a
     * match page printed, so the list opens on the channels that carry that match instead of on the whole playlist.
     *
     * With no saved source there is nothing to list, so the press lands on the screen that adds one, behind a line that
     * says why: an empty list would read as "the app has no channels", which is not what happened.
     */
    private fun openChannels(sourceId: String?, query: String) {
        val sub = iptvSubscription()
        val sources = sub.controller.sources()
        if (sources.isEmpty()) {
            android.widget.Toast.makeText(this, NO_SUBSCRIPTION, android.widget.Toast.LENGTH_LONG).show()
            go(Dest.IPTV)
            return
        }
        val id = sourceId ?: sources.first().id
        val label = sources.firstOrNull { it.id == id }?.label ?: ""
        go(Dest.CHANNELS)
        sub.controller.channelsOf(id) { r ->
            ui.post {
                if (isFinishing || isDestroyed) return@post
                if (router.current != Dest.CHANNELS) return@post
                val screen = channelsScreen ?: return@post
                when (r) {
                    is com.uobidah.madridtv.contracts.DataResult.Ok -> screen.bind(r.value, label, query)
                    is com.uobidah.madridtv.contracts.DataResult.Failure ->
                        screen.bindFailed(com.uobidah.madridtv.iptvsubscription.Text.reason(r.reason))
                }
            }
        }
    }

    private fun go(d: Dest) {
        if (!router.isRegistered(d)) {
            android.util.Log.w("ArdaRouter", "refused: " + d + " has no registered screen")
            // A silent no-op is still a control that does nothing; if this ever fires in front of him he should know it
            // is the app and not his remote.
            android.widget.Toast.makeText(this, NOT_READY, android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        router.open(d)
    }

    /**
     * Resolves which HDMI ports have something behind them, once per start and once per resume, so an input plugged in
     * later is still picked up. This is the only place the switcher is asked; the bar reads the result as a set.
     */
    private fun refreshInputs() {
        // Both chips are always drawn. canSwitch is false on a TV with no tv_input service and on one whose ports do not
        // resolve, and gating the chip on it made HDMI 1 and HDMI 2 vanish exactly where he needs to see why they fail.
        // A press that cannot switch says so in Arabic (see HdmiPress), so the chip always has something to do.
        livePorts = setOf(1, 2)
        home?.setLivePorts(livePorts)
    }

    override fun onResume() {
        super.onResume()
        if (::inputs.isInitialized) refreshInputs()
        // A reminder only fires while the launcher is on screen: say once on return that one was missed.
        adhkar.onLaunch(System.currentTimeMillis())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Installed before the first view exists, so a failure during startup is shown on the screen it happened on
        // instead of closing the app: the owner has no adb and no logcat, and a black window tells him nothing.
        CrashCatcher.install(this)
        try {
            boot(savedInstanceState)
        } catch (t: Throwable) {
            CrashCatcher.show(this, t)
        }
    }

    /**
     * Everything this screen builds at startup. Split out of [onCreate] so a throw anywhere in it can be drawn rather
     * than taken as the end of the app; the order and the content of the steps are unchanged.
     */
    private fun boot(@Suppress("UNUSED_PARAMETER") savedInstanceState: Bundle?) {
        ThemeInstall.install()
        immersive()
        StartupGuard.step(this, "onCreate start")
        // The adhan switch is the one source of truth for the alarm side, applied before the first plan so a switch left
        // off is honoured on the next start rather than ringing until someone touches it again.
        runCatching { PrayerAlarms(this).followSettings(settingsStore) }
        wrap = FrameLayout(this)
        // The stage is fitted without clipping, so whatever is left over is painted in the home's own gradient
        // instead of black: the screen reads as one surface, not a picture in a letterbox.
        val skin = com.uobidah.madridtv.screenhome.HomeSkins.of(com.uobidah.madridtv.screenhome.DEFAULT_HOME_STYLE)
        wrap.background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(skin.bgTop, skin.bgBottom)
        )
        // The HDMI pair: one switcher, one TvView host. The chain is the written order - ACTION_VIEW first, then
        // TvView.tune, then the saved inputs app - and it is never reordered on a hunch.
        tvHost = FrameLayout(this)
        tvHost.visibility = View.GONE
        val inputPrefs = com.uobidah.madridtv.tvinput.SharedInputPrefs(this)
        val tune = com.uobidah.madridtv.tvinput.TvViewApproach(this, { tvHost })
        tvTune = tune
        inputs = switcherForTest ?: com.uobidah.madridtv.tvinput.InputSwitcher(
            inventory = { com.uobidah.madridtv.tvinput.AndroidInventory.read(this) },
            approaches = listOf(
                com.uobidah.madridtv.tvinput.ViewPassthroughApproach(this),
                tune,
                com.uobidah.madridtv.tvinput.InputsAppApproach(this, inputPrefs),
            ),
            prefs = inputPrefs,
        )
        refreshInputs()
        router = Router(this, wrap)
        allApps = AllAppsOverlay(this)
        wrap.addView(allApps, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        menu = SideMenu(this, object : SideMenu.Host {
            override fun openHisn() { closeMenuThen { go(Dest.HISN) } }
            override fun openAllMatches() { closeMenuThen { go(Dest.ALL_MATCHES) } }
            override fun openQuran() { closeMenuThen { go(Dest.QURAN) } }
            override fun openPlayer() { closeMenuThen { openPlayer(null) } }
            override fun openChannels() { closeMenuThen { openChannels(null, "") } }
            override fun openIptv() { closeMenuThen { go(Dest.IPTV) } }
        })
        player = LauncherPlayer(this, wrap) { if (!router.back()) go(Dest.HOME) }
        // The player draws itself over the container, so its destination is the backdrop it sits on.
        router.register(Dest.PLAYER) { _ -> FrameLayout(this) }
        router.register(Dest.HISN) { r ->
            HisnEntry.create(this).also { v ->
                // BACK on the first screen leaves Hisn; the phone chip is left unset, so it is hidden, not dead.
                v.onExit = { if (!r.back()) go(Dest.HOME) }
                hisnView = v
            }
        }
        router.register(Dest.QURAN) { r ->
            // create() never throws: when the data cannot be read it returns the failure view instead of the screen, so a
            // press on the menu row always puts something on the television and never takes the app down.
            val v = QuranEntry.create(this)
            val leave = { if (!r.back()) go(Dest.HOME) }
            when (v) {
                // BACK on the surah list leaves the screen, and the player is released with it.
                is QuranScreen -> { v.onExit = { QuranEntry.release(v); leave() }; quranView = v }
                is QuranFailureView -> { v.onExit = leave; quranView = v }
            }
            v
        }
        router.register(Dest.RADIO) { r ->
            com.uobidah.madridtv.radio.RadioEntry.create(this).also { v ->
                // BACK on the radio leaves the screen; the sound keeps playing, which is what the service is for.
                v.onExit = { if (!r.back()) go(Dest.HOME) }
            }
        }
        // The subscription screen: where a playlist or an Xtream login is added and checked. It is the only way a
        // channel list can exist, because the app ships none and the published feed carries no stream address.
        router.register(Dest.IPTV) { r ->
            val sub = iptvSubscription()
            sub.screen.onClose = { sub.stop(); if (!r.back()) go(Dest.HOME) }
            // A saved source is a way in, not a dead end: its row opens the channels it holds.
            sub.screen.onOpenSource = { id -> openChannels(id, "") }
            sub.start()
            iptv = sub
            sub.screen
        }
        // His channels: searched by name, paged, and a press plays one in the player that already draws over the app.
        router.register(Dest.CHANNELS) { r ->
            val screen = com.uobidah.madridtv.iptvsubscription.ChannelsScreen.create(this)
            screen.onClose = { if (!r.back()) go(Dest.HOME) }
            // The player is a layer over the whole launcher, so a press does not have to leave this screen first.
            screen.onPlay = { channel -> openPlayer(channel.streamUrl) }
            screen.loading()
            channelsScreen = screen
            screen
        }
        // SETTINGS draws only the destination rows the app can back with a page: the diagnostics page exists now, so its
        // row is drawn; the favourites page needs its own adapter and is left out until it has one.
        router.register(Dest.SETTINGS) { r ->
            com.uobidah.madridtv.screensettings.SettingsView(
                this,
                settingsStore,
                { dest -> openSettingsPage(dest) },
                { closeSettingsPage(); if (!r.back()) go(Dest.HOME) },
                openable = SETTINGS_PAGES_THE_APP_BACKS,
            )
        }
        // MATCH_DETAILS: the card the user pressed is carried in. The header is drawn at once, then the stats block and
        // the previous meetings arrive from the one stats file, off the main thread.
        router.register(Dest.MATCH_DETAILS) { r ->
            val card = openCard
            if (card == null) {
                // A key with no card opens nothing. Both press paths resolve the card before they navigate, so this is
                // unreachable; it is here so a future caller cannot land on a page with nothing behind it.
                android.util.Log.w("ArdaDetails", "opened with no card")
                return@register FrameLayout(this)
            }
            val screen = com.uobidah.madridtv.screendetails.DetailsScreen(this, detailsImages, TimeZone.getTimeZone(zone))
            screen.onExit = { if (!r.back()) go(Dest.HOME) }
            screen.open(card)
            detailsScreen = screen
            // Cleared with the page: a stale result from the last match would be drawn under this one's header.
            detailsResult = null
            detailsAsOf = null
            // The page is drawn from the card at once, in the state its own data puts it in, so the first frame is the
            // match rather than a skeleton. The stats file is a 2.9 MB read; the page must not wait on it to say what it
            // already knows. The read below replaces this with the same page plus the stats when it lands.
            val cardOnly = detailsLoader.cardOnly(card)
            detailsResult = cardOnly.details
            screen.show(cardOnly.details)
            Thread({
                // A read that throws must still end the page's loading state. Without this the thread dies before the
                // post below, and the page keeps the model it was opened with: a match that never finishes arriving,
                // which from the sofa is indistinguishable from a broken app.
                val loaded = try {
                    detailsLoader.load(card)
                } catch (t: Throwable) {
                    detailsLoader.failed(t)
                }
                ui.post {
                    if (isFinishing || isDestroyed) return@post
                    // Kept so the live lane redraws this page from the result it already has, with a fresher card only.
                    detailsResult = loaded.details
                    detailsAsOf = loaded.statsAsOfMs
                    screen.show(loaded.details, loaded.statsAsOfMs)
                    screen.focusFirst()
                }
                // The two crests are a second pass: the numbers are worth more than the pictures, so they come first.
                if (crestCache.warm(listOf(card)) > 0) ui.post {
                    if (isFinishing || isDestroyed || detailsScreen !== screen) return@post
                    screen.show(loaded.details, loaded.statsAsOfMs)
                    screen.focusFirst()
                }
                // The scorers' faces are a third pass, for the same reason. A goal with no face in the feed, or a face that
                // has not landed, draws no circle at all rather than a head-shaped placeholder.
                val faces = card.goals.mapNotNull { it.scorerImage }
                if (faces.isNotEmpty() && crestCache.warmPhotos(faces) > 0) ui.post {
                    if (isFinishing || isDestroyed || detailsScreen !== screen) return@post
                    screen.show(loaded.details, loaded.statsAsOfMs)
                }
            }, "match-details-read").apply { isDaemon = true }.start()
            // The page is laid out in dp and scrolls its own height, so it is fitted to the window's width and left to
            // run past the bottom. Shrinking it to fit the height put it in a column with the screen empty either side.
            com.uobidah.madridtv.designkit.PageFit(this).apply { setContent(screen, scrolls = true) }
        }
        // ALL_MATCHES: the whole schedule, a day per tab. It reads the same published files as the home, off the main
        // thread, and binds once; the crests are a second pass, so the schedule is on screen before its crests land.
        router.register(Dest.ALL_MATCHES) { r ->
            val screen = com.uobidah.madridtv.screenallmatches.AllMatchesScreen(
                this,
                zone = zone,
                clock = { System.currentTimeMillis() },
                crests = crestCache,
            )
            screen.listener = object : com.uobidah.madridtv.screenallmatches.AllMatchesScreen.Listener {
                override fun onOpenMatch(matchKey: String, card: com.uobidah.madridtv.contracts.MatchCard) {
                    openDetails(card)
                }

                override fun onToggleFavourite(slug: String) {
                    favouritesStore.toggle(slug)
                    // The heart is the store's answer, so the screen is rebound with what the store now holds. The bind
                    // keeps the tab and the direction it is already on.
                    allMatchDays?.let { screen.bind(it, favouritesStore.slugs(), allMatchesLayout) }
                }

                override fun onLayoutChosen(layout: com.uobidah.madridtv.screenallmatches.AmLayout) {
                    allMatchesLayout = layout
                }

                override fun onExit() { if (!r.back()) go(Dest.HOME) }
            }
            allMatches = screen
            Thread({
                val days = MatchDays.of(repo.matchCards(), zone)
                val read = when (days) {
                    is com.uobidah.madridtv.contracts.DataResult.Ok -> days.value
                    is com.uobidah.madridtv.contracts.DataResult.Failure -> days.fallback?.value
                } ?: emptyList()
                ui.post {
                    if (isFinishing || isDestroyed) return@post
                    allMatchDays = days
                    screen.bind(days, favouritesStore.slugs(), allMatchesLayout)
                }
                if (crestCache.warm(read.flatMap { it.cards }) > 0) ui.post {
                    if (isFinishing || isDestroyed || allMatches !== screen) return@post
                    allMatchDays?.let { screen.bind(it, favouritesStore.slugs(), allMatchesLayout) }
                }
            }, "all-matches-read").apply { isDaemon = true }.start()
            // The list is hosted the way the details page is: on the kit's 720-unit surface, so its geometry follows the
            // window's aspect instead of the window's density, and it scrolls inside that surface. A page that scrolls
            // keeps the fit's scale, and the fit measures it to a window-tall viewport, so its own ScrollView has a real
            // range and a D-pad press that moves focus below the fold moves the list with it.
            com.uobidah.madridtv.designkit.PageFit(this).apply { setContent(screen, scrolls = true) }
        }
        router.register(Dest.HOME) { _ ->
            HomeHost(this, object : HomeHost.Host {
                override fun openMatch(matchKey: String?) { openDetails(lastCards.firstOrNull { it.matchKey == matchKey }) }
                // A held place on the home has no match to open, so its press comes here: the same picker the settings
                // screen reaches, so the column is a way to add the club rather than a tile that presses and does nothing.
                override fun openFavourites() { this@MainActivity.openFavourites() }
                override fun openSettings() { go(Dest.SETTINGS) }
                override fun openHisn() { go(Dest.HISN) }
                // The IPTV screen is not on this head, so there is no destination to open and nothing draws a control
                // that calls this. It stays on the interface for the lane that wires the subscription module, and it
                // stays empty rather than opening a placeholder.
                override fun openIptv() { }
                // The blur goes on the home, never on the container: the menu lives in the container, so blurring it
                // would blur the menu itself.
                override fun openMenu() { menu.open(home ?: wrap) }
                override fun openRadio() { closeMenuThen { go(Dest.RADIO) } }
                override fun openHdmi(port: Int) {
                    // The layer is shown before the attempt so TvView.tune has a parent to draw into, and hidden again
                    // when no attempt left a picture behind: a black rectangle over the home is worse than no chip.
                    tvHost.visibility = View.VISIBLE
                    tvHost.bringToFront()
                    inputs.switchTo(port) { report ->
                        if (tvTune?.showing != true) tvHost.visibility = View.GONE
                        HdmiPress.failureLine(report)?.let {
                            android.widget.Toast.makeText(this@MainActivity, it, android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                }
                override fun canSwitchInput(port: Int) = inputs.canSwitch(port)
                override fun openApp(tile: com.uobidah.madridtv.screenhome.DockTile) { launch(tile) }
                override fun openAllApps() {
                    allApps.open(catalog.apps(), com.uobidah.madridtv.screenhome.HomeText.ALL_APPS) { tile ->
                        allApps.close()
                        launch(tile)
                    }
                }
            }, crestCache).also { h ->
                home = h
                h.setLivePorts(livePorts)
                // A return to HOME rebinds the model we already hold, with its staleness age, and the refresh replaces it
                // when it lands. Binding nothing here is what left him looking at the no-data home after BACK.
                h.bind(lastHome ?: loader.empty())
            }
        }
        setContentView(wrap)
        wrap.addView(menu, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        wrap.addView(tvHost, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        // One bottom column holds both bars. Only one shows at a time (see AlertSlot); a GONE child takes no room.
        val alerts = android.widget.LinearLayout(this).apply { orientation = android.widget.LinearLayout.VERTICAL }
        val d = resources.displayMetrics.density
        alerts.addView(matchBanner, android.widget.LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = (10 * d).toInt() })
        alerts.addView(adhkar.view, android.widget.LinearLayout.LayoutParams(-1, -2))
        wrap.addView(alerts, FrameLayout.LayoutParams(-1, -2).apply {
            gravity = android.view.Gravity.BOTTOM
            marginStart = (30 * d).toInt(); marginEnd = (30 * d).toInt(); bottomMargin = (12 * d).toInt()
        })
        StartupGuard.step(this, "router created")
        go(Dest.HOME)
        // The first frame is the real home with nothing in it yet: content, not a blank window, so the guard is satisfied
        // before any network answer can arrive.
        home?.bind(loader.empty())
        StartupGuard.firstBind = true
        StartupGuard.step(this, "first bind (empty)")
        StartupGuard.step(this, "setContentView")
        Beat.boot(this)
        StartupGuard.watch(this, wrap)
        // Android 13 and up post nothing without this permission, not even the prayer alarm, so it is asked once here.
        askToNotify()
        loadHome()
        // The strip fills on its own cadence, behind the first frame: a headline is never worth a late first paint.
        // When the pass lands it asks for one redraw, so the headlines are on screen seconds after launch.
        news.ingestIfDue(onLanded = { ui.post { loadHome() } })
        ui.post(clockTick)
        // One line at startup with what the window really is, so his screen is read from a log instead of from a phone
        // video of a TV. The home's scale comes from these numbers.
        wrap.post {
            val dm = resources.displayMetrics
            val line = "window " + wrap.width + "x" + wrap.height + " px, density " + dm.density + " @" +
                dm.densityDpi + "dpi, fontScale " + resources.configuration.fontScale + ", aspect " +
                String.format(java.util.Locale.US, "%.3f", wrap.width.toFloat() / wrap.height.coerceAtLeast(1))
            // Into the fault log as well as logcat: he cannot read logcat, but the share-log button sends this file, and
            // that is how his real window size, density, font scale and aspect reach us without asking him anything.
            android.util.Log.i("ArdaWindow", line)
            com.uobidah.madridtv.diag.StartupGuard.step(this, line)
        }
    }

    override fun onDestroy() {
        if (this::player.isInitialized) player.release()
        super.onDestroy()
    }

    override fun onStop() {
        ui.removeCallbacks(refresh)
        ui.removeCallbacks(clockTick)
        super.onStop()
    }

    override fun onStart() {
        super.onStart()
        ui.removeCallbacks(refresh)
        ui.removeCallbacks(clockTick)
        // The loop decides for itself whether the screen on show is one that is read; here it only has to be alive again
        // after a stop, so a return from the background resumes without every path knowing about it.
        ui.postDelayed(refresh, REFRESH_MS)
        ui.post(clockTick)
    }

    /**
     * One read of the live file, merged onto the cards already on screen. The fast lane: a goal should reach his screen in
     * seconds, and the whole pass - the sky, the strip, the favourites - would cost ten requests to do it.
     */
    private fun loadLive() {
        val host = home ?: return
        if (liveReading) return
        liveReading = true
        Thread({
            val loaded = try {
                loader.loadLive()
            } catch (t: Throwable) {
                Beat.fault(this, "home-live", t, "the live read threw")
                StartupGuard.step(this, "live read failed: ${t.javaClass.simpleName}")
                null
            }
            ui.post {
                liveReading = false
                if (isFinishing || isDestroyed) return@post
                // A read that did not land leaves the screen exactly as it is: no card is cleared and no score invented.
                if (loaded != null) {
                    lastCards = loaded.cards
                    lastHome = loaded
                    host.refreshLive(loaded)
                    matchAlerts.evaluate(loaded.cards, watching = watchingNow())
                }
            }
        }, "home-live").apply { isDaemon = true }.start()
    }

    /**
     * The live lane on the details page: one read of the live file, merged onto the card the page was opened with and
     * redrawn from the result the page already holds. A read that does not land leaves the score where it is.
     */
    private fun loadDetailsLive() {
        val screen = detailsScreen ?: return
        val card = openCard ?: return
        val result = detailsResult ?: return
        if (detailsReading) return
        detailsReading = true
        Thread({
            val fresh = try {
                detailsLoader.liveCard(card)
            } catch (t: Throwable) {
                StartupGuard.step(this, "details live read failed: ${t.javaClass.simpleName}")
                null
            }
            ui.post {
                detailsReading = false
                if (isFinishing || isDestroyed || detailsScreen !== screen) return@post
                // He may have left the page while this read was in flight: the answer is then dropped, not drawn behind
                // his back onto a page he is no longer looking at.
                if (router.current != Dest.MATCH_DETAILS) return@post
                if (fresh != null) {
                    openCard = fresh
                    screen.refreshCard(fresh, result, detailsAsOf)
                }
            }
        }, "details-live").apply { isDaemon = true }.start()
    }

    /** One read of the published files, off the main thread, then one bind on it. */
    private fun loadHome() {
        val host = home ?: return
        Thread({
            val loaded = try {
                loader.load()
            } catch (t: Throwable) {
                // One catch for the whole pass. A throw here is a caller-side failure, not a dead thread - it covers the
                // strip, the dock, the fixtures and the island as well as the reads - so it is reported to the health
                // path here, where the caller is. The home then keeps the model it already has.
                Beat.fault(this, "home-load", t, "the home read threw")
                StartupGuard.step(this, "home read failed: ${t.javaClass.simpleName}")
                null
            }
            // The published alerts, on the same pass: goals, cards, substitutions, lineups and the match's own moments.
            val alerts = try {
                when (val r = repo.alerts()) {
                    is com.uobidah.madridtv.contracts.DataResult.Ok -> r.value.alerts
                    is com.uobidah.madridtv.contracts.DataResult.Failure -> r.fallback?.value?.alerts ?: emptyList()
                }
            } catch (t: Throwable) {
                // An unreadable alert file is not worth losing the home read over: the cards still land, the alerts do not.
                emptyList()
            }
            ui.post {
                if (isFinishing || isDestroyed) return@post
                // A read that threw leaves the previous model on screen rather than replacing it with an empty one. With
                // no previous model - the first load of a cold start - the home draws its own absent state, which is
                // real content with every band saying it is absent; nothing is invented to fill the gap.
                val show = loaded ?: lastHome ?: loader.empty()
                lastCards = show.cards
                lastHome = show
                host.refreshLive(show)
                // The alerts ride on the read that already landed: no second network pass, and the same cards the home draws.
                // The published file speaks first: it is what closes the derived start and the derived result, so a
                // whistle that arrives in the file never arrives a second time from the cards.
                matchAlerts.evaluateAlerts(alerts, show.cards, watching = watchingNow())
                matchAlerts.evaluate(show.cards, watching = watchingNow())
                StartupGuard.firstBind = true
                StartupGuard.step(this, "home bound")
            }
            // The crests are a second pass, like every other screen's: the names, the score and the channel are worth more
            // than the badges, and a crest that lands late rebinds the read already on screen instead of holding the first
            // frame behind a download. Without this pass the home had no crest on any card, because nothing ever fetched one.
            if (loaded != null && crestCache.warm(loaded.cards) > 0) ui.post {
                if (isFinishing || isDestroyed || home !== host) return@post
                host.refreshLive(lastHome ?: loaded)
            }
        }, "home-read").apply { isDaemon = true }.start()
    }

    /**
     * True while a stream of his own is on screen, which is the one case the "while watching" switch silences: the radio
     * screen and the HDMI/TV layer are the two the launcher draws itself.
     */
    private fun watchingNow(): Boolean {
        val radio = ::router.isInitialized && router.current == Dest.RADIO
        val tv = ::tvHost.isInitialized && tvHost.visibility == View.VISIBLE
        return radio || tv
    }

    /** Asks for the notification permission Android 13 and up requires. Declaring it in the manifest grants nothing. */
    private fun askToNotify() {
        if (Build.VERSION.SDK_INT < 33) return
        if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) return
        // A launcher that is refused keeps working: nothing is posted and nothing crashes.
        runCatching { requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), NOTIFY_REQUEST) }
    }

    private companion object {
        /** The notification permission's request code. Nothing reads the answer: a refusal simply posts nothing. */
        const val NOTIFY_REQUEST = 71
        /** Shown when a destination has no screen yet. The router throws; a press must not. */
        const val NOT_READY = "\u0627\u0644\u0634\u0627\u0634\u0629 \u062f\u064a \u0644\u0633\u0647 \u0645\u0634 \u062c\u0627\u0647\u0632\u0629"
        /** Said when the channel screen is asked for with no source saved: the next press is the one that adds it. */
        const val NO_SUBSCRIPTION = "أضف اشتراك IPTV أولًا لتشغيل القنوات"
        /** A match whose published row names no channel at all: nothing to look up, and the screen says so. */
        const val NO_CHANNEL_FOR_MATCH = "البيانات مفيش فيها قناة للماتش ده"
        /** The published files change on the collector's cadence, so a minute is enough and cheap. */
        const val REFRESH_MS = 60_000L
        /** The bar clock's tick: one second, so the seconds he watches are the real ones. */
        const val CLOCK_MS = 1_000L
    }
}

/**
 * The settings destinations this app can back with a page it actually builds. A destination left out gets no row, so a
 * row is never a promise the app cannot keep; openSettingsPage() is the other half, and a destination in this set with no
 * branch there is what SettingsPageRowsAreBackedTest guards.
 */
internal val SETTINGS_PAGES_THE_APP_BACKS: Set<com.uobidah.madridtv.screensettings.Destination> = setOf(
    com.uobidah.madridtv.screensettings.Destination.DEVICE_DIAGNOSTICS,
    com.uobidah.madridtv.screensettings.Destination.FAVOURITE_TEAMS,
    com.uobidah.madridtv.screensettings.Destination.PRAYER_SOUNDS,
)
