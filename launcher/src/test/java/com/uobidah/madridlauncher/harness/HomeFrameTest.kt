package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.data.AppEntry
import com.uobidah.madridlauncher.data.HomeCards
import com.uobidah.madridlauncher.data.MatchInfo
import com.uobidah.madridlauncher.data.WeatherNow
import com.uobidah.madridlauncher.ui.HomeScreen
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
 * The home screen's weather element, its card selection and one full frame.
 *
 * The weather is the class the competition label and the news empty state belong
 * to: an element that stops existing instead of saying it has nothing. These
 * tests fail on the tree that produced the 15:11 render, where the weather slot
 * was simply absent when the fetch had no reading.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class HomeFrameTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val apps = listOf(AppEntry("com.example.one", "شاهد"))

    private val all by lazy {
        com.uobidah.madridlauncher.data.CrestBook.set(File("/downloads/team_crests.json").readText())
        com.uobidah.madridlauncher.data.MatchJson.matchList(File("/downloads/match_center.json").readText())
    }

    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(RuntimeEnvironment.getApplication())
        com.uobidah.madridlauncher.ui.theme.Tokens.install(
            File("/downloads/madrid-launcher/design/tokens.json").readText(),
        )
    }

    private fun weatherFromCache(): WeatherNow? {
        val ctx = RuntimeEnvironment.getApplication()
        com.uobidah.madridlauncher.data.FeedCache.install(ctx)
        com.uobidah.madridlauncher.data.FeedCache.write(
            "weather",
            File("/tmp/weather-live.json").readText(),
            Instant.now().minusSeconds(3 * 3600L + 12 * 60L),
        )
        return com.uobidah.madridlauncher.data.WeatherRepository.cachedOrNull()
    }

    private fun frame(name: String, weather: WeatherNow?, stale: Long?, cards: List<MatchInfo>) {
        val news = run {
            com.uobidah.madridlauncher.data.FeedCache.install(RuntimeEnvironment.getApplication())
            com.uobidah.madridlauncher.data.FeedCache.write("news", File("/tmp/news-live.json").readText())
            com.uobidah.madridlauncher.data.NewsRepository.cachedItems().orEmpty()
        }
        com.uobidah.madridlauncher.ui.PreviewFocus.cardIndex = 1
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HomeScreen(apps = apps, allMatches = cards, feedMatches = cards, weather = weather, weatherStale = stale, news = news)
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, name)
        val file = RenderHarness.save(bitmap, name)
        val node = compose.onAllNodesWithTag("weather-panel", useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("$name: the weather element is not in the frame at all", node.isNotEmpty())
        val b = node.first().boundsInRoot
        println(
            "HARNESS $name weather=(${b.left},${b.top})-(${b.right},${b.bottom}) " +
                "size=${b.width}x${b.height} stale=$stale screenshot=${file.absolutePath}",
        )
        assertTrue("$name: the weather element collapsed: ${b.width}x${b.height}", b.width >= 400f && b.height >= 100f)
    }

    @Test
    fun weatherSlotSurvivesNoReadingAtAll() {
        frame("home-weather-empty", weather = null, stale = null, cards = HomeCards.select(all))
    }

    @Test
    fun weatherSlotCarriesTheLastReadingAndItsAge() {
        val w = weatherFromCache()
        assertTrue("the cached reading did not come back", w != null)
        frame("home-weather-stale", weather = w, stale = com.uobidah.madridlauncher.data.WeatherRepository.staleSeconds, cards = HomeCards.select(all))
    }

    @Test
    fun cardsCarryOnlyOpenFixtures() {
        // The ordering is the client's; what is followed is the centre's. This
        // checks the ordering never lets a result or a called-off fixture onto a
        // card, whatever order the feed arrives in.
        val picked = HomeCards.select(all)
        println("HARNESS picked=" + picked.map { it.home.name + " x " + it.away.name + " " + it.status })
        assertEquals("the frame should carry three cards", 3, picked.size)
        assertTrue("a finished fixture took a card", picked.none { it.status.trim().lowercase() == "finished" })
        assertTrue("a called-off fixture took a card", picked.none { it.isPostponed })
    }
}
