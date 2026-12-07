package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.data.AppEntry
import com.uobidah.madridlauncher.data.MatchInfo
import com.uobidah.madridlauncher.iptv.IptvScreen
import com.uobidah.madridlauncher.ui.HomeScreen
import com.uobidah.madridlauncher.ui.screens.MatchDetailScreen
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import java.io.File
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Plain dumps of what the app draws today, one file per screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class ScreensDumpTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val real by lazy {
        com.uobidah.madridlauncher.data.CrestBook.set(File("/downloads/team_crests.json").readText())
        com.uobidah.madridlauncher.data.StatsBook.rawOverride = File("/downloads/match_stats.json").readText()
        com.uobidah.madridlauncher.data.MatchJson.matchList(File("/downloads/match_center.json").readText())
    }
    private val apps = listOf(AppEntry("com.example.one", "شاهد"), AppEntry("com.example.two", "نتفليكس"))

    /**
     * The app installs the design tokens from assets in MainActivity, so a dump
     * that skips this draws the compiled fallbacks instead of the colours the
     * TV will actually show.
     */
    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(
            org.robolectric.RuntimeEnvironment.getApplication(),
        )
    }

    private fun dumpNow(name: String) {
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        val file = RenderHarness.save(bitmap, name)
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    private fun dump(name: String) {
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        val file = RenderHarness.save(bitmap, name)
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    @Test
    fun home() {
        compose.setContent {
            MadridLauncherTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { HomeScreen(apps = apps, allMatches = real) } }
        }
        dump("dump-home")
    }

    @Test
    fun allMatches() {
        compose.setContent {
            MadridLauncherTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { HomeScreen(apps = apps, allMatches = real, initialScreen = "كل المباريات") } }
        }
        dump("dump-allmatches")
    }

    /**
     * The same card with the values the feed actually sends when it does not
     * know: غير معروف for the channel and the commentator, and no transponder.
     * Nothing on the line may print either the word or a dash.
     */
    /**
     * One card with a score that is not a draw: home 2, away 1. Which digit
     * sits under the right-hand team is the whole question, so the dump is the
     * evidence rather than the code reading.
     */
    /**
     * One live card and one finished card side by side: the two states have to
     * be separable at TV distance, and the channel and commentator have to be
     * two different colours from each other and from the body text.
     */
    @Test
    fun cardLiveVsFinished() {
        // One fixture per card, one team per fixture: the three cards show the
        // three teams the home screen carries, not the same club three times.
        // A card's scorers are the fixture's own scorers, cut to the minute the
        // card stages, so the list and the score cannot drift apart.
        val ahly = fixtureOf("الأهلي").let { m ->
            m.copy(status = "finished", minute = null)
        }
        val united = fixtureOf("مانشستر يونايتد").let { m ->
            val minute = 67
            val home = m.scorersHome.filter { (it.minute ?: 0) <= minute }
            val away = m.scorersAway.filter { (it.minute ?: 0) <= minute }
            m.copy(
                status = "live", minute = minute,
                scorersHome = home, scorersAway = away,
                scoreHome = home.size, scoreAway = away.size,
            )
        }
        val madrid = fixtureOf("ريال مدريد", started = false).copy(
            status = "postponed", minute = null, scoreHome = null, scoreAway = null,
        )
        val cards = listOf(ahly, united, madrid)
        cards.forEach { assertScorers(it) }
        compose.setContent {
            MadridLauncherTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { HomeScreen(apps = apps, allMatches = cards, feedMatches = cards) } }
        }
        dump("dump-card-states")
    }

    private fun fixtureOf(team: String, started: Boolean = true): MatchInfo {
        val pool = real.filter { it.home.name == team || it.away.name == team }
        return pool.first { m ->
            val played = m.status == "finished" || m.status == "live"
            if (started) played && m.channel != null else m.status == "not_started" && m.channel != null
        }
    }

    /**
     * A card may only show as many scorers as its score has goals, and a card
     * with no score shows none. The old harness staged a score beside the feed's
     * scorers, which is what put four names under a one-goal score.
     */
    private fun assertScorers(m: MatchInfo) {
        val label = "${m.home.name} × ${m.away.name}"
        if (m.status == "postponed" || m.status == "not_started") {
            check(m.scorersHome.isEmpty() && m.scorersAway.isEmpty()) {
                "$label: a card with no score carries no scorers"
            }
            check(m.scoreHome == null && m.scoreAway == null) { "$label: a card with no score has no score" }
            return
        }
        check(m.scoreHome == m.scorersHome.size) {
            "$label: score says ${m.scoreHome} home goals but the card would list ${m.scorersHome.size} scorers"
        }
        check(m.scoreAway == m.scorersAway.size) {
            "$label: score says ${m.scoreAway} away goals but the card would list ${m.scorersAway.size} scorers"
        }
    }

    /**
     * The radio, with a staged station list. Robolectric has no network, so the
     * list is set the same way the app sets it from the feed, and nothing here
     * proves a stream plays: only that the screen has stations, names and a
     * now-playing line instead of a browser intent.
     */
    @Test
    fun radioScreen() {
        com.uobidah.madridlauncher.data.RadioStations.setForTest(
            listOf(
                com.uobidah.madridlauncher.data.RadioStations.Station(1, "إبراهيم الأخضر", "https://backup.qurango.net/radio/ibrahim_alakdar"),
                com.uobidah.madridlauncher.data.RadioStations.Station(2, "أبو بكر الشاطري", "https://backup.qurango.net/radio/shaik_abu_bakr_al_shatri"),
                com.uobidah.madridlauncher.data.RadioStations.Station(3, "أحمد العجمي", "https://backup.qurango.net/radio/ahmad_alajmy"),
                com.uobidah.madridlauncher.data.RadioStations.Station(4, "ماهر المعيقلي", "https://backup.qurango.net/radio/maher_almuaiqly"),
                com.uobidah.madridlauncher.data.RadioStations.Station(5, "عبد الرحمن السديس", "https://backup.qurango.net/radio/abdulrahman_alsudaes"),
            ),
        )
        compose.setContent {
            MadridLauncherTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { com.uobidah.madridlauncher.radio.RadioScreen(onClose = {}) } }
        }
        dump("dump-radio")
    }

    @Test
    fun cardScoreOrder() {
        val scored = real.mapIndexed { i, m ->
            // The staged score drops the feed's scorers: a render whose numbers
            // came from the harness must not sit next to feed numbers.
            if (i == 0) m.copy(status = "finished", scoreHome = 2, scoreAway = 1, scorersHome = emptyList(), scorersAway = emptyList()) else m
        }
        compose.setContent {
            MadridLauncherTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { HomeScreen(apps = apps, allMatches = scored, feedMatches = scored) } }
        }
        dump("dump-score-order")
    }

    @Test
    fun allMatchesUnknownChannel() {
        val broken = real.mapIndexed { i, m ->
            if (i == 0) m.copy(channel = "غير معروف", commentator = "غير معروف") else m
        }
        compose.setContent {
            MadridLauncherTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { HomeScreen(apps = apps, allMatches = broken, initialScreen = "كل المباريات") } }
        }
        dump("dump-allmatches-unknown")
    }

    @Test
    fun matchDetail() {
        compose.setContent {
            MadridLauncherTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { MatchDetailScreen(real.first { it.channel != null }) } }
        }
        dump("dump-matchdetail")
    }

    /**
     * The diagnostics screen refreshes itself every two seconds, so it is never
     * "idle" in the harness sense. The clock is held and advanced by hand so the
     * dump shows the screen instead of waiting forever for it to settle.
     */
    @Test
    fun diagnostics() {
        com.uobidah.madridlauncher.data.Diagnostics.success(
            com.uobidah.madridlauncher.data.Diagnostics.MATCH_CENTER, version = "arda-centre/1 · 128 B", bytes = 128,
        )
        com.uobidah.madridlauncher.data.Diagnostics.success(
            com.uobidah.madridlauncher.data.Diagnostics.CHANNELS, version = "68244 B", bytes = 68244,
        )
        com.uobidah.madridlauncher.data.Diagnostics.failure(
            com.uobidah.madridlauncher.data.Diagnostics.NEWS, "HTTP 502",
        )
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MadridLauncherTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { HomeScreen(apps = apps, allMatches = real, initialScreen = "التشخيص") } }
        }
        compose.mainClock.advanceTimeBy(120)
        dumpNow("dump-diagnostics")
    }

    @Test
    fun updateScreen() {
        compose.setContent {
            MadridLauncherTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { HomeScreen(apps = apps, allMatches = real, initialScreen = "تحديث البرنامج") } }
        }
        dump("dump-update")
    }

    /**
     * The update-available state, with the install button drawn. It has never
     * been on a screen before: the plain dump has no release to show.
     */
    @Test
    fun updateAvailable() {
        com.uobidah.madridlauncher.data.Updater.setStateForTest(
            com.uobidah.madridlauncher.data.Updater.State(
                checkedAt = System.currentTimeMillis(),
                available = com.uobidah.madridlauncher.data.Updater.Release(
                    versionCode = 999,
                    versionName = "0.1.99",
                    apkUrl = "https://raw.githubusercontent.com/Abu3obida10/Arda-Launcher-Updates/main/arda-v0.1.99.apk",
                    sha256 = "0".repeat(64),
                    notes = "إصلاح الأرقام في صفحة المباراة",
                ),
            ),
        )
        compose.setContent {
            MadridLauncherTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { HomeScreen(apps = apps, allMatches = real, initialScreen = "تحديث البرنامج") } }
        }
        dump("dump-update-available")
    }

    @After
    fun clearStagedUpdater() {
        com.uobidah.madridlauncher.data.Updater.setStateForTest(com.uobidah.madridlauncher.data.Updater.State())
    }

    @Test
    fun iptv() {
        compose.setContent {
            MadridLauncherTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { IptvScreen(onBack = {}) } }
        }
        dump("dump-iptv")
    }
}
