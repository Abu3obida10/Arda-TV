package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.data.AppEntry
import com.uobidah.madridlauncher.data.FollowedSlot
import com.uobidah.madridlauncher.ui.HomeScreen
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The frame he is waiting for, from the served centre itself rather than a
 * synthetic one: his three clubs with their next fixtures, and the widest goal
 * ladder in the data rendered on its own so it is the card in focus.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class TonightHomeRenderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val apps = listOf(AppEntry("com.example.one", "شاهد"), AppEntry("com.example.two", "نتفليكس"))

    private val all by lazy {
        com.uobidah.madridlauncher.data.CrestBook.set(File("/downloads/team_crests.json").readText())
        com.uobidah.madridlauncher.data.StatsBook.rawOverride = File("/downloads/match_stats.json").readText()
        com.uobidah.madridlauncher.data.PlayerNames.rawOverride = File("/downloads/player_names_ar.json").readText()
        val stage = org.json.JSONObject(File("/downloads/crest_stage.json").readText())
        val map = HashMap<String, android.graphics.Bitmap>()
        val keys = stage.keys()
        while (keys.hasNext()) {
            val u = keys.next()
            android.graphics.BitmapFactory.decodeFile(stage.getString(u))?.let { map[u] = it }
        }
        com.uobidah.madridlauncher.data.RemoteImages.override = { u -> map[u] }
        com.uobidah.madridlauncher.data.MatchJson.matchList(File("/downloads/match_center.json").readText())
    }

    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(RuntimeEnvironment.getApplication())
        com.uobidah.madridlauncher.ui.theme.Tokens.install(
            File("/downloads/madrid-launcher/design/tokens.json").readText(),
        )
    }

    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { content() }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, name)
        val file = RenderHarness.save(bitmap, name)
        println("HARNESS screenshot: " + file.absolutePath + " " + bitmap.width + "x" + bitmap.height)
    }

    @Test
    fun tonightHomeFromTheServedCentre() {
        val cards = com.uobidah.madridlauncher.data.HomeCards.select(all)
        println("HARNESS tonight=" + cards.joinToString(" | ") {
            it.home.name + " x " + it.away.name + " @" + it.kickoff + " " + it.status + " " + it.competition
        })
        shot("home-tonight") {
            HomeScreen(apps = apps, allMatches = all, feedMatches = all, news = emptyList())
        }
    }

    /** His three clubs, from the served centre's own rows, one card each. */
    @Test
    fun hisThreeClubsTonight() {
        val ids = listOf(101745 to "الأهلي", 10260 to "مانشستر يونايتد", 8633 to "ريال مدريد")
        val slots = ids.map { (id, name) ->
            val next = all.filter { (it.home.teamId == id || it.away.teamId == id) && !it.isPostponed && it.kickoff != null }
                .filter { it.kickoff!!.isAfter(java.time.Instant.parse("2026-12-07T13:00:00Z")) }
                .minByOrNull { it.kickoff!! }
            println("HARNESS club=" + name + " next=" + next?.home?.name + " x " + next?.away?.name + " @" + next?.kickoff + " " + next?.competition)
            FollowedSlot(clubId = id, clubName = name, match = next)
        }
        val ctx = RuntimeEnvironment.getApplication()
        com.uobidah.madridlauncher.data.FeedCache.install(ctx)
        com.uobidah.madridlauncher.data.FeedCache.write(
            "weather", File("/tmp/weather-live.json").readText(),
            java.time.Instant.now().minusSeconds(3 * 3600L + 12 * 60L),
        )
        com.uobidah.madridlauncher.data.FeedCache.write("news", File("/tmp/news-live.json").readText())
        val weather = com.uobidah.madridlauncher.data.WeatherRepository.cachedOrNull()
        val news = com.uobidah.madridlauncher.data.NewsRepository.cachedItems().orEmpty()
        println("HARNESS weather=" + weather + " news=" + news.size)
        shot("home-tonight-clubs") {
            HomeScreen(
                apps = apps, slots = slots, allMatches = all, feedMatches = all,
                weather = weather, weatherStale = com.uobidah.madridlauncher.data.WeatherRepository.staleSeconds,
                news = news,
            )
        }
    }

    @Test
    fun theWidestLadderAlone() {
        val widest = all.maxByOrNull { maxOf(it.scorersHome.size, it.scorersAway.size) }!!
        println("HARNESS widestCard=" + widest.home.name + " x " + widest.away.name +
            " home=" + widest.scorersHome.size + " away=" + widest.scorersAway.size)
        val slots = listOf(FollowedSlot(clubId = widest.away.teamId ?: 0, clubName = widest.away.name, match = widest))
        shot("card-eight-alone") {
            HomeScreen(apps = apps, slots = slots, allMatches = listOf(widest), feedMatches = listOf(widest), news = emptyList())
        }
    }
}
