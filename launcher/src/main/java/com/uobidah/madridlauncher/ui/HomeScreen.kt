package com.uobidah.madridlauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.BuildConfig
import com.uobidah.madridlauncher.LauncherConfig
import com.uobidah.madridlauncher.LauncherMode
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.unit.Dp
import com.uobidah.madridlauncher.data.AppEntry
import com.uobidah.madridlauncher.data.InstalledApps
import com.uobidah.madridlauncher.data.IslandState
import com.uobidah.madridlauncher.data.MatchInfo
import com.uobidah.madridlauncher.data.MatchJson
import com.uobidah.madridlauncher.data.MatchRepository
import com.uobidah.madridlauncher.data.NewsRepository
import com.uobidah.madridlauncher.data.PrayerTimes
import com.uobidah.madridlauncher.data.RemoteImages
import com.uobidah.madridlauncher.data.WeatherNow
import com.uobidah.madridlauncher.data.WeatherRepository
import com.uobidah.madridlauncher.ui.sections.IslandOverlay
import com.uobidah.madridlauncher.ui.components.Sym
import com.uobidah.madridlauncher.ui.sections.AppsOverlay
import com.uobidah.madridlauncher.ui.sections.DrawerItemUi
import com.uobidah.madridlauncher.ui.sections.DrawerMenu
import com.uobidah.madridlauncher.ui.sections.FooterBar
import com.uobidah.madridlauncher.ui.sections.MatchCardUi
import com.uobidah.madridlauncher.ui.sections.MatchSlot
import com.uobidah.madridlauncher.ui.sections.NewsTicker
import com.uobidah.madridlauncher.ui.sections.PrayerStrip
import com.uobidah.madridlauncher.ui.sections.PrayerUi
import com.uobidah.madridlauncher.ui.sections.QuickActions
import com.uobidah.madridlauncher.ui.sections.QuickActionUi
import com.uobidah.madridlauncher.ui.sections.TopBar
import com.uobidah.madridlauncher.ui.sections.VerseBar
import com.uobidah.madridlauncher.ui.sections.WeatherDayUi
import com.uobidah.madridlauncher.ui.sections.WeatherPanel
import com.uobidah.madridlauncher.ui.theme.BackdropBase
import com.uobidah.madridlauncher.ui.theme.BackdropGlow
import com.uobidah.madridlauncher.ui.theme.NavyDeep
import com.uobidah.madridlauncher.ui.theme.NavyMid
import com.uobidah.madridlauncher.ui.theme.TeamAmber
import com.uobidah.madridlauncher.ui.theme.TeamAmberDark
import com.uobidah.madridlauncher.ui.theme.TeamBlue
import com.uobidah.madridlauncher.ui.theme.TeamBlueDark
import com.uobidah.madridlauncher.ui.theme.TeamRed
import com.uobidah.madridlauncher.ui.theme.TeamRedDark
import com.uobidah.madridlauncher.ui.theme.TextSecondary
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale
import kotlinx.coroutines.delay

/** Top-level states of the launcher shell, addressable so the harness can walk them. */
enum class Overlay { NONE, DRAWER, APPS }

@Composable
fun HomeScreenRoute(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val apps = remember { InstalledApps.load(context) }
    val repo = remember {
        RemoteImages.install(context.applicationContext)
        // The offline floor: everything fetched is kept on disk, so a dead network
        // shows the last good payload with its age instead of an empty screen.
        com.uobidah.madridlauncher.data.FeedCache.install(context.applicationContext)
        MatchRepository(context.applicationContext)
    }
    // Flips when the box gets its network back, which is the trigger to refetch now
    // rather than on the next tick of a five-minute loop.
    val networkUp = rememberNetworkReturn()
    val scope = rememberCoroutineScope()
    val island by repo.island.collectAsState()
    var weather by remember { mutableStateOf<WeatherNow?>(null) }
    var news by remember { mutableStateOf<List<String>>(emptyList()) }
    var weatherStale by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(networkUp) {
        while (true) {
            // A failed refresh keeps the headlines already on screen.
            news = NewsRepository.fetch()?.takeIf { it.isNotEmpty() } ?: news
            // The feed is rebuilt every 15 minutes upstream, so read it on
            // open and then often enough to catch a rebuild without polling
            // hard on a 1 GB box.
            delay(5 * 60_000L)
        }
    }

    LaunchedEffect(Unit) { com.uobidah.madridlauncher.data.PlayerNames.loadOnce() }

    // The updater checks on launch and then on the app's own six-hour timer. It
    // never assumes the upstream cron is prompt: an unchanged manifest is "no
    // update", not an error.
    LaunchedEffect(Unit) {
        while (true) {
            runCatching { com.uobidah.madridlauncher.data.Updater.check(context) }
            com.uobidah.madridlauncher.data.Diagnostics.write(context)
            delay(6 * 60 * 60_000L)
        }
    }

    LaunchedEffect(networkUp) {
        while (true) {
            weather = WeatherRepository.fetch() ?: weather
            weatherStale = WeatherRepository.staleSeconds
            delay(15 * 60_000L)
        }
    }
    val matches by repo.matches.collectAsState()
    val allMatches by repo.all.collectAsState()
    val slots by repo.slots.collectAsState()
    val health by repo.health.collectAsState()

    DisposableEffect(Unit) {
        repo.start(scope)
        onDispose { repo.stop() }
    }

    HomeScreen(
        apps = apps,
        onLaunchApp = { InstalledApps.launch(context, it) },
        modifier = modifier,
        island = island,
        feedMatches = matches,
        allMatches = allMatches,
        weather = weather,
        weatherStale = weatherStale,
        slots = slots,
        connectionLabel = when {
            health.lastSuccessAt == null -> "لم تُربط الشبكة"
            health.consecutiveFailures > 0 -> "الشبكة متقطعة"
            else -> "متصل · تحديث حي"
        },
        lastUpdatedLabel = health.lastSuccessAt?.let { "آخر تحديث للمباريات " + MatchJson.kickoffLabelOf(it) } ?: "",
        news = news,
    )
}

/** A followed club with nothing in the feed: its card stays, named, in an explicit empty state. */
private fun emptyClubCard(club: String) = MatchCardUi(
    competition = "",
    stateLabel = "لا توجد مباراة",
    emptyState = true,
    homeName = club,
    awayName = "",
    homeColor = TeamBlue,
    awayColor = TeamRed,
    score = "",
    broadcaster = "",
    commentator = "",
)

/** Card shape for one match row, from match_center. */
internal fun MatchInfo.toCardUiForTest(now: java.time.Instant, feedAt: java.time.Instant?): MatchCardUi =
    toCardUi(now, feedAt)

internal fun MatchInfo.toCardUi(now: java.time.Instant, feedAt: java.time.Instant?): MatchCardUi {
    // match_center uses live / not_started / scheduled / finished and, on older
    // rows, confidence words (confirmed, single-source, no-source, conflict).
    // All of them map onto the three visual states; a live match is never drawn
    // as "لم تبدأ" and a finished one never carries a minute.
    val s = status.lowercase()
    // A row the centre itself marks as unconfirmed (built from a tick alone, or
    // a score it says is not current) is never dressed as a confirmed one: no
    // «مباشر», no score as fact. It says what it is.
    val unconfirmed = scoreUnconfirmed
    // A live row the publisher has flagged as not read for a long time is not
    // live on screen: no «مباشر» and no ticking minute on a match that ended.
    val staleLive = statusStale && s == "live"
    val isLive = s == "live" && !unconfirmed && !staleLive
    val isFinished = s == "finished"
    val isPostponed = s == "postponed"
    val started = (isLive || isFinished) && !unconfirmed
    // The clock is the feed's own minute, nothing derived from kickoff.
    val shown = if (isLive) {
        com.uobidah.madridlauncher.data.LiveClock.shown(status, minute, phaseAr, feedAt, now)
    } else null
    // The shootout only when the feed published two numbers.
    val shootoutText = shootout?.let { com.uobidah.madridlauncher.data.ltr("${it.first} - ${it.second}") }
    val label = when {
        // No state published, and the centre says so: the card waits with words.
        statusUnresolved != null || s.isBlank() -> "بانتظار البيانات"
        // finished wins over the minute, whatever minute the row still carries
        isFinished -> listOfNotNull(
            "النهاية",
            shootoutText?.let { "ترجيح " + it },
        ).joinToString(" · ")
        unconfirmed -> "الحالة غير مؤكدة"
        staleLive -> feedAt?.let {
            "آخر تحديث " + it.atZone(com.uobidah.madridlauncher.data.CairoZone)
                .format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
        } ?: "آخر قراءة قديمة"
        isLive -> listOfNotNull(
            shown?.label ?: (minute?.let { "مباشر · " + com.uobidah.madridlauncher.data.ltr("$it", "\u2032") } ?: "مباشر"),
            shootoutText?.let { "ترجيح " + it },
        ).joinToString(" · ")
        // A postponed fixture is not a fixture still to come: its announced
        // time has been voided, so it never reads «لم تبدأ».
        isPostponed -> "مؤجلة"
        else -> "لم تبدأ"
    }
    return MatchCardUi(
        competition = competition ?: "",
        stateLabel = label,
        homeName = home.name,
        awayName = away.name,
        homeRefused = home.refused,
        awayRefused = away.refused,
        homeColor = TeamBlue,
        awayColor = TeamRed,
        // A match that has not started shows its kickoff where the score goes.
        score = if (started && scoreHome != null && scoreAway != null) {
            "$scoreHome - $scoreAway"
        } else {
            MatchJson.kickoffLabel(this)
        },
        // Every card carries its date and time; a started match draws the two
        // score digits separately so each side can be one or two digits wide.
        // One statement about the time, not two: when there is no kickoff the
        // score slot already says «الوقت مش معروف», so this line stays empty.
        whenLabel = if (kickoff == null) "" else MatchJson.matchWhenLabel(this),
        channelState = channelState,
        postponed = isPostponed,
        homeScore = if (started) scoreHome?.toString() else null,
        awayScore = if (started) scoreAway?.toString() else null,
        // One spelling everywhere: the Arabic name when player_names_ar has one,
        // the feed's own otherwise.
        // Scorers belong to a match that has been played: a postponed or
        // not-started fixture carries none, whatever the row still holds.
        homeScorers = (if (started) scorersHome else emptyList()).map { s ->
            val n = com.uobidah.madridlauncher.data.PlayerNames.ar(s.name)
            s.minute?.let { "$n " + com.uobidah.madridlauncher.data.ltr("$it", "\u2032") } ?: n
        },
        awayScorers = (if (started) scorersAway else emptyList()).map { s ->
            val n = com.uobidah.madridlauncher.data.PlayerNames.ar(s.name)
            s.minute?.let { "$n " + com.uobidah.madridlauncher.data.ltr("$it", "\u2032") } ?: n
        },
        // Blank, not a dash: the card prints its own "not announced yet" line.
        // A fact about the broadcast where the channel would be: the publisher
        // puts «مش معروف البث على أي قناة» in note_ar, and it reads as the
        // channel's own line, not as a warning.
        broadcaster = channel?.takeIf { it.isNotBlank() } ?: note.orEmpty(),
        // Only what the channel book actually says: the position when the feed
        // places this channel on one, nothing when it does not. The old default
        // printed 26E on every card, which was a claim the data never made.
        satellite = run {
            val sats = com.uobidah.madridlauncher.data.ChannelsBook.satellitesFor(channel) ?: return@run ""
            val pos = com.uobidah.madridlauncher.data.ChannelsBook.preferred(sats)?.position.orEmpty()
            if (pos.isBlank()) "" else pos.replace(".0E", "E")
        },
        commentator = commentator.orEmpty(),
        isLive = isLive,
        seconds = null,
        stale = shown?.stale == true,
        homeCrest = home.crestUrl,
        awayCrest = away.crestUrl,
        key = key,
    )
}

@Composable
fun HomeScreen(
    apps: List<AppEntry>,
    onLaunchApp: (AppEntry) -> Unit = {},
    modifier: Modifier = Modifier,
    mode: LauncherMode = LauncherConfig.mode,
    initialOverlay: Overlay = Overlay.NONE,
    island: IslandState? = null,
    feedMatches: List<MatchInfo> = emptyList(),
    allMatches: List<MatchInfo> = emptyList(),
    slots: List<com.uobidah.madridlauncher.data.FollowedSlot>? = null,
    initialScreen: String? = null,
    initialDetail: MatchInfo? = null,
    initialDayOffset: Long = 0L,
    connectionLabel: String = "لم تُربط الشبكة",
    lastUpdatedLabel: String = "",
    weather: WeatherNow? = null,
    weatherStale: Long? = null,
    news: List<String> = emptyList(),
    /** When the tick that carried the live minute was generated; null when unknown. */
    feedAt: java.time.Instant? = null,
) {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    var overlay by remember { mutableStateOf(initialOverlay) }
    var screen by remember { mutableStateOf(initialScreen) }
    var detail by remember { mutableStateOf(initialDetail) }

    // Prayer times are computed on the device; method and coordinates were
    // verified against the owner's current launcher (see PrayerTimes).
    val prayerDay = remember(now.toLocalDate()) { PrayerTimes.forDate(now.toLocalDate()) }
    val prayerNext = remember(now) { PrayerTimes.next(now) }

    // One headline at a time, rotating through the newest few.
    val verses = remember {
        listOf(
            "﴿ أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ ﴾",
            "﴿ فَإِنَّ مَعَ الْعُسْرِ يُسْرًا ﴾",
            "﴿ وَمَن يَتَوَكَّلْ عَلَى اللَّهِ فَهُوَ حَسْبُهُ ﴾",
            "﴿ إِنَّ اللَّهَ مَعَ الصَّابِرِينَ ﴾",
        )
    }
    var verseIndex by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); verseIndex = (verseIndex + 1) % verses.size } }
    // The ticker is one line that travels, not a headline that swaps: every
    // headline in the window rides the same line, in order, with a separator
    // between them. The travel itself is the marquee's clock, not a timer here.
    // The ticker's empty line has to mean one thing: the feed genuinely has
    // nothing in the window. A failed fetch says it failed and when it last
    // worked, from the same record the diagnostics screen reads.
    val newsFeed = remember(now) {
        com.uobidah.madridlauncher.data.Diagnostics.snapshot()
            .firstOrNull { it.name == com.uobidah.madridlauncher.data.Diagnostics.NEWS }
    }
    // One segment at a time, chosen by the clock against the list in hand. This is
    // the only place the strip's words change, so it costs one recomposition every
    // twenty-two seconds rather than one per frame.
    var tickerLine by remember { mutableStateOf("") }
    // True while the strip carries a sentence rather than a list: a sentence is
    // drawn once, centred, and never tiled across the width.
    var tickerStill by remember { mutableStateOf(true) }
    // The items of the segment on the strip, so the bar can put a drawn divider
    // between one headline and the next instead of a bullet in the string.
    var tickerItems by remember { mutableStateOf<List<String>>(emptyList()) }
    LaunchedEffect(news, newsFeed) {
        while (true) {
            tickerStill = news.isEmpty()
            tickerItems = if (news.isEmpty()) emptyList() else com.uobidah.madridlauncher.data.TickerLine.segmentAt(
                com.uobidah.madridlauncher.data.TickerClock.nowMs() - com.uobidah.madridlauncher.data.TickerClock.anchorMs,
                news,
            )
            tickerLine = when {
            news.isNotEmpty() -> com.uobidah.madridlauncher.data.TickerLine.lineAt(
                com.uobidah.madridlauncher.data.TickerClock.nowMs() - com.uobidah.madridlauncher.data.TickerClock.anchorMs,
                news,
            )
            newsFeed?.lastError != null -> "الأخبار ما وصلتش، آخر مرة وصلت " +
                (com.uobidah.madridlauncher.data.Diagnostics.clock(newsFeed.lastSuccessAt))
            newsFeed?.lastSuccessAt != null -> "مفيش أخبار جديدة في آخر 24 ساعة"
            else -> "الأخبار ما وصلتش لسه"
            }
            kotlinx.coroutines.delay(com.uobidah.madridlauncher.data.TickerLine.SEGMENT_MS)
        }
    }
    val prayerList = remember(prayerDay, prayerNext.name) {
        listOf(
            PrayerUi("الفجر", hhmm(prayerDay.fajr), prayerNext.name == "الفجر"),
            PrayerUi("الظهر", hhmm(prayerDay.dhuhr), prayerNext.name == "الظهر"),
            PrayerUi("العصر", hhmm(prayerDay.asr), prayerNext.name == "العصر"),
            PrayerUi("المغرب", hhmm(prayerDay.maghrib), prayerNext.name == "المغرب"),
            PrayerUi("العشاء", hhmm(prayerDay.isha), prayerNext.name == "العشاء"),
        )
    }

    // One second, not fifteen. He asked to see the seconds twice, and a clock
    // that steps every quarter minute cannot show them.
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1_000)
        }
    }

    DesignSurface(modifier = modifier) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind {
                // Backdrop sampled from the approved design: a flat base
                // (7,12,23) with a soft top-right glow peaking at (17,35,62).
                drawRect(BackdropBase)
                drawRect(
                    brush = Brush.radialGradient(
                        colorStops = arrayOf(
                            0.00f to BackdropGlow,
                            0.35f to BackdropGlow.copy(alpha = 0.60f),
                            1.00f to Color.Transparent,
                        ),
                        center = Offset(size.width * 0.8125f, 0f),
                        radius = size.width * 0.42f,
                    ),
                )
            },
    ) {
        val ctx = LocalContext.current
        val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 700
        val cards = when {
            slots != null -> slots.map { sl -> sl.match?.toCardUi(now.toInstant(java.time.ZoneOffset.UTC), feedAt) ?: emptyClubCard(sl.clubName) }
            // No feed: the three followed clubs keep their cards, each in its
            // own explicit empty state. Never an invented name or score.
            feedMatches.isEmpty() -> followedClubsEmpty
            // His clubs first, then the rest of his competitions: the rule lives
            // in HomeCards so it can be tested rather than read off the feed order.
            else -> com.uobidah.madridlauncher.data.HomeCards.select(feedMatches)
                .map { it.toCardUi(now.toInstant(java.time.ZoneOffset.UTC), feedAt) }
        }
        // A card tap opens the same detail screen the drawer list opens, so the
        // remote has one destination per match, not two.
        val openCard: (MatchCardUi) -> Unit = { c ->
            if (c.key.isNotEmpty()) {
                allMatches.firstOrNull { it.key == c.key }?.let { m -> screen = "كل المباريات"; detail = m }
            }
        }
        val onQuick: (QuickActionUi) -> Unit = { action ->
            when (action.label) {
                "كل التطبيقات", "إضافة" -> overlay = Overlay.APPS
                // الإعدادات is the app's own settings page now; the system
                // settings it used to open are one row inside it.
                "الإعدادات" -> screen = "الإعدادات"
                // Every tile that names one of this app's own screens opens it.
                // المصحف sat on the home row with no route at all: the tile fell
                // through to Actions.quick, which has no branch for it, so it
                // only said «غير متاح على هذا الجهاز» and opened nothing.
                else -> if (action.label in com.uobidah.madridlauncher.ui.screens.ScreenTitles) {
                    detail = null
                    screen = action.label
                } else {
                    Actions.quick(ctx, action.label)
                }
            }
        }
        val onChip: (String) -> Unit = { chip ->
            when (chip) {
                "إعدادات" -> screen = "الإعدادات"
                "بحث" -> Actions.quick(ctx, "المتصفح")
                else -> Actions.toast(ctx, "لا يوجد دخل $chip على هذا الجهاز")
            }
        }
        val toggleDrawer = { overlay = if (overlay == Overlay.DRAWER) Overlay.NONE else Overlay.DRAWER }
        // The countdown is only honest if the device clock is. A next prayer
        // that is already past, or more than a day away, means the clock is
        // wrong, and the strip says so instead of drawing a bar over a lie.
        val clockNote: String? = run {
            // The next prayer is computed from the device clock. If its target
            // is not within the next day of that same clock, the clock cannot
            // be trusted to drive a countdown, and the strip says so.
            val ahead = java.time.Duration.between(now, prayerNext.at).toMinutes()
            when {
                ahead < 0 -> "ساعة الجهاز مش مظبوطة، الوقت فات"
                ahead > 24 * 60 -> "ساعة الجهاز مش مظبوطة"
                else -> null
            }
        }
        val prayerPanel: @Composable (Modifier) -> Unit = { m ->
            PrayerStrip(
                prayers = prayerList,
                nextLabel = prayerNext.name,
                remaining = hhmm(prayerNext.remaining),
                progress = prayerNext.progress,
                modifier = m,
                clockNote = clockNote,
            )
        }
        val weatherPanel: @Composable (Modifier) -> Unit = { m ->
            // The element always occupies its place. A reading that failed keeps the
            // last known values and says how old it is; a screen that has never had
            // one draws the same card with a quiet line. It never leaves composition
            // and never collapses the row around it, which is the class this belongs
            // to: a thing that stops existing instead of saying it has nothing.
            val w = weather
            if (w != null) {
                WeatherPanel(
                    staleSeconds = weatherStale,
                    city = "ساقولة - بني مزار",
                    temperature = "${w.tempC}\u00B0",
                    humidity = "${w.humidity}",
                    wind = "${w.windKmh}",
                    sunrise = w.sunrise,
                    sunset = w.sunset,
                    days = w.days.map { WeatherDayUi(it.first, "${it.second}\u00B0 / ${it.third}\u00B0") },
                    modifier = m.testTag("weather-panel"),
                )
            } else {
                WeatherPanel(
                    staleSeconds = null,
                    city = "ساقولة - بني مزار",
                    temperature = "",
                    humidity = "",
                    wind = "",
                    sunrise = null,
                    sunset = null,
                    days = emptyList(),
                    modifier = m.testTag("weather-panel"),
                    empty = true,
                )
            }
        }
        if (compact) {
            // Phone: one scrolling column, every block full width, nothing fixed to a TV height.
            Column(
                Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                TopBar(
                    now = now, prayerName = prayerNext.name,
                    prayerTime = hhmm(prayerNext.at.toLocalTime()),
                    remaining = hhmm(prayerNext.remaining), progress = prayerNext.progress,
                    compact = true, onMenuClick = { toggleDrawer() }, onChip = onChip,
                )
                Spacer(Modifier.height(10.dp))
                MatchSlot(mode = mode, matches = cards, compact = true, modifier = Modifier.fillMaxWidth(), onOpen = openCard)
                Spacer(Modifier.height(12.dp))
                prayerPanel(Modifier.fillMaxWidth().height(132.dp))
                Spacer(Modifier.height(12.dp))
                weatherPanel(Modifier.fillMaxWidth().height(150.dp))
                Spacer(Modifier.height(12.dp))
                QuickActions(actions = quickActions, onAction = onQuick, columns = 3, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                NewsTicker(headlines = tickerLine, modifier = Modifier.fillMaxWidth().height(com.uobidah.madridlauncher.ui.sections.TickerMetrics.BAR_HEIGHT_DP.dp), still = tickerStill, items = tickerItems)
            }
        } else {
            // TV layout is positioned from the measured tokens, not from weights:
            // every band has the height and gap the approved render has, so a
            // screenshot can be diffed against it row by row.
            val pageMargin = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.page.margin", 42f)
            val headerTop = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.header.top_y", 4f)
            val headerInset = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.header.header_inset_x", 14f)
            val headerH = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.header.block_bottom_y", 112f) - headerTop
            val cardH = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.cards.height", 410f)
            val rowTopGap = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.weather_prayer_row.top_y", 558f) - (headerTop + headerH + cardH)
            val rowH = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.weather_prayer_row.height", 183f)
            val weatherW = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.weather_prayer_row.weather_width", 758f)
            val prayerW = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.weather_prayer_row.prayer_width", 1058f)
            val rowGap = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.weather_prayer_row.gap", 18f)
            val appsTopGap = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.app_row.top_gap", 7f)
            val tickerTopGap = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.ticker.top_gap", 34f)
            val tickerH = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.ticker.height", 134f)
            Column(
                Modifier.fillMaxSize()
                    .padding(start = pageMargin, end = pageMargin, top = headerTop),
            ) {
                Box(Modifier.fillMaxWidth().height(headerH).padding(horizontal = headerInset)) {
                    TopBar(
                        now = now, prayerName = prayerNext.name,
                        prayerTime = hhmm(prayerNext.at.toLocalTime()),
                        remaining = hhmm(prayerNext.remaining), progress = prayerNext.progress,
                        verse = verses[verseIndex], onMenuClick = { toggleDrawer() }, onChip = onChip,
                    )
                }
                MatchSlot(mode = mode, matches = cards, modifier = Modifier.fillMaxWidth().height(cardH), onOpen = openCard)
                Spacer(Modifier.height(rowTopGap))
                Row(Modifier.fillMaxWidth().height(rowH), horizontalArrangement = Arrangement.spacedBy(rowGap)) {
                    // RTL row: the first child sits on the right, so prayer goes
                    // first (reference x818..1874) and weather second (x44..800).
                    // Widths are proportional, not fixed: 1058 and 758 of 1834
                    // in the approved 16:9 render, and the same ratio on any
                    // other aspect so the row always fits the canvas exactly.
                    val rowTotal = prayerW + weatherW
                    prayerPanel(Modifier.weight(prayerW / rowTotal).fillMaxHeight())
                    weatherPanel(Modifier.weight(weatherW / rowTotal).fillMaxHeight())
                }
                Spacer(Modifier.height(appsTopGap))
                QuickActions(actions = quickActions, onAction = onQuick, modifier = Modifier.fillMaxWidth())
                // The verse keeps its own full-width strip above the ticker, and
                // both sit at the bottom of the page where the render puts them:
                // verse 951..990, ticker 1021..1060.
                Spacer(Modifier.weight(1f))
                VerseBar(verse = verses[verseIndex], modifier = Modifier.fillMaxWidth().height(39.dp))
                Spacer(Modifier.height(31.dp))
                NewsTicker(headlines = tickerLine, modifier = Modifier.fillMaxWidth().height(com.uobidah.madridlauncher.ui.sections.TickerMetrics.BAR_HEIGHT_DP.dp), still = tickerStill, items = tickerItems)
                Spacer(Modifier.height(20.dp))
            }
        }

        when (overlay) {
            Overlay.DRAWER -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f))
                        .clickable { overlay = Overlay.NONE },
                )
                DrawerMenu(
                    title = "القائمة",
                    items = drawerItems,
                    modifier = Modifier.align(Alignment.CenterStart).width(430.dp),
                    onItemClick = { item ->
                        overlay = Overlay.NONE
                        if (item.label in com.uobidah.madridlauncher.ui.screens.ScreenTitles) {
                            // A screen opened from the drawer starts at its own
                            // top: a match detail left over from the last visit
                            // must not be what the new screen shows.
                            detail = null
                            screen = item.label
                        } else {
                            Actions.menu(ctx, item.label)
                        }
                    },
                )
            }

            Overlay.APPS -> AppsOverlay(
                apps = apps,
                onLaunch = { app ->
                    overlay = Overlay.NONE
                    onLaunchApp(app)
                },
                modifier = Modifier.fillMaxSize(),
            )

            Overlay.NONE -> Unit
        }

        if (screen != null) {
            androidx.activity.compose.BackHandler { if (detail != null) detail = null else screen = null }
            // An opened screen is the whole screen: the home layout underneath it -
            // the strip in particular - must not be readable through it. He saw an
            // ابتهال title and the strip's source chip on one line because both
            // surfaces were on screen at once. This layer is the guarantee, whatever
            // the child screen draws.
            Box(Modifier.fillMaxSize().background(BackdropBase)) {
                com.uobidah.madridlauncher.ui.screens.DrawerScreen(
                    title = screen!!,
                    matches = allMatches,
                    detail = detail,
                    initialDayOffset = initialDayOffset,
                    onOpenMatch = { detail = it },
                    onBack = { if (detail != null) detail = null else screen = null },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        // The island sits above everything, centred on the design's x=960.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            IslandOverlay(state = island, modifier = Modifier.padding(top = 10.dp))
        }
    }
    }
}

// ---------------------------------------------------------------------------
// Placeholder content. Nothing below is wired to a data source yet; each list
// is exactly what the wiring phase will replace.
// ---------------------------------------------------------------------------

/** The three followed clubs with nothing in the feed. */
private val followedClubsEmpty = listOf(
    emptyClubCard("الأهلي"),
    emptyClubCard("مانشستر يونايتد"),
    emptyClubCard("ريال مدريد"),
)




private val quickActions = listOf(
    QuickActionUi("كل التطبيقات", Sym.Apps, TextSecondary),
    QuickActionUi("الإعدادات", Sym.Settings, com.uobidah.madridlauncher.ui.theme.Brand.Settings),
    QuickActionUi("موسيقى", Sym.Headphones, com.uobidah.madridlauncher.ui.theme.Brand.Music),
    QuickActionUi("الملفات", Sym.Folder, com.uobidah.madridlauncher.ui.theme.Brand.Settings),
    QuickActionUi("المتصفح", Sym.Public, com.uobidah.madridlauncher.ui.theme.Brand.Browser),
    QuickActionUi("شاهد", Sym.LiveTv, com.uobidah.madridlauncher.ui.theme.Brand.Shahid),
    QuickActionUi("نتفليكس", Sym.PlayArrow, com.uobidah.madridlauncher.ui.theme.Brand.Netflix),
    QuickActionUi("يوتيوب", Sym.PlayArrow, com.uobidah.madridlauncher.ui.theme.Brand.Netflix),
    // The approved render puts إضافة last, at the far left of the row.
    QuickActionUi("إضافة", Sym.Add, TextSecondary),
)

private val drawerItems = listOf(
    DrawerItemUi("إذاعة القرآن", Sym.Radio, com.uobidah.madridlauncher.ui.theme.Brand.Shahid, selected = true),
    DrawerItemUi("IPTV", Sym.LiveTv, com.uobidah.madridlauncher.ui.theme.Brand.Iptv),
    DrawerItemUi("حصن المسلم", Sym.Mosque, com.uobidah.madridlauncher.ui.theme.Brand.HisnAlMuslim),
    DrawerItemUi("تلاوات المشايخ", Sym.Headphones, com.uobidah.madridlauncher.ui.theme.Brand.Recitations),
    DrawerItemUi("المصحف", Sym.MenuBook, com.uobidah.madridlauncher.ui.theme.Brand.Shahid),
    // «الأذكار» is gone on his instruction: azkar audio belongs in the adhkar
    // notifications, and the standalone door was the one he asked to delete.
    // «الابتهالات» takes its place: 58 tracks were already shipped in assets with
    // no door to reach them, which is why he said it was never built.
    DrawerItemUi("الابتهالات", Sym.Headphones, com.uobidah.madridlauncher.ui.theme.Brand.Recitations),
    DrawerItemUi("كل المباريات", Sym.PlayArrow, com.uobidah.madridlauncher.ui.theme.Brand.AllMatches),
    DrawerItemUi("تنظيف الذاكرة", Sym.Bolt, com.uobidah.madridlauncher.ui.theme.Brand.CleanMemory),
    DrawerItemUi("تحديث البرنامج", Sym.Bolt, com.uobidah.madridlauncher.ui.theme.Brand.Browser),
    // التشخيص and المصادر live at the end of الإعدادات now, on his instruction:
    // they are reference pages, not places to visit.
)

/** 24-hour H:MM, Latin digits only. */
private fun hhmm(t: LocalTime): String =
    String.format(Locale.US, "%02d:%02d", t.hour, t.minute)

/**
 * True while the box has a network, and it flips the moment the network comes back.
 *
 * He asked for the data to update «أول بأول»: no button, no restart. The fetch loops
 * take this as a key, so a returning network re-runs them immediately instead of
 * waiting out the five- or fifteen-minute tick.
 */
@androidx.compose.runtime.Composable
private fun rememberNetworkReturn(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    var up by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        val cm = context.getSystemService(android.content.Context.CONNECTIVITY_SERVICE)
            as? android.net.ConnectivityManager
        val callback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) { up = true }
            override fun onLost(network: android.net.Network) { up = false }
        }
        runCatching { cm?.registerDefaultNetworkCallback(callback) }
        onDispose { runCatching { cm?.unregisterNetworkCallback(callback) } }
    }
    return up
}
