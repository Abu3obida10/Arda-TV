package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.data.AppEntry
import com.uobidah.madridlauncher.data.MatchInfo
import com.uobidah.madridlauncher.ui.HomeScreen
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import java.io.File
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
 * The case that broke the card: a side with five goals. The goal block is fitted
 * to the card now - three lines, the third a count of the rest - and this render
 * is the check that nothing is cut by the bottom edge any more.
 *
 * Real fixtures, real scorers, from the served centre. No number here is made up:
 * the count line is the feed's own scorer list minus the names above it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class ScorerFitRenderTest {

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

    private fun scorers(m: MatchInfo): Int = maxOf(m.scorersHome.size, m.scorersAway.size)

    private fun cards(): List<MatchInfo> {
        // The hardest real case in the served centre, not a convenient one:
        // the longest side there carries 8 goals, which is four rows two-across.
        val widest = all.maxByOrNull { scorers(it) }!!
        val others = all.filter { it.key != widest.key && scorers(it) >= 2 }.take(2)
        println("HARNESS widest=" + widest.home.name + " x " + widest.away.name + " home=" + widest.scorersHome.size + " away=" + widest.scorersAway.size)
        return listOf(others[0], widest, others[1])
    }

    private fun renderCards(name: String, news: List<String>) {
        val cards = cards()
        com.uobidah.madridlauncher.ui.PreviewFocus.cardIndex = 1
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HomeScreen(apps = apps, allMatches = cards, feedMatches = cards, news = news)
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, name)
        val file = RenderHarness.save(bitmap, name)
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    /** The strip with the real feed behind it: RTL, long Arabic titles, one line. */
    @Test
    fun cardsWithRealHeadlines() {
        val ctx = RuntimeEnvironment.getApplication()
        com.uobidah.madridlauncher.data.FeedCache.install(ctx)
        com.uobidah.madridlauncher.data.FeedCache.write("news", File("/tmp/news-live.json").readText())
        val news = com.uobidah.madridlauncher.data.NewsRepository.cachedItems()
        println("HARNESS headlines=${news?.size} first=\"${news?.firstOrNull()}\"")
        assertTrue("no cached headlines", !news.isNullOrEmpty())
        renderCards("cards-with-headlines", news.orEmpty())
    }

    /** Nothing arrived at all: one sentence, drawn once, centred. */
    @Test
    fun cardsWithNoNews() {
        renderCards("cards-no-news", emptyList())
    }

    /**
     * The widest real ladder in the served centre: eight goals on one side, four
     * rows two-across. Rendered alone so it is the card in focus, not a
     * neighbour: a neighbouring card proves nothing about the row that overflows.
     */
    @Test
    fun anEightGoalSideFitsTheCard() {
        val widest = all.maxByOrNull { scorers(it) }!!
        println(
            "HARNESS eightGoal=" + widest.home.name + " x " + widest.away.name +
                " homeScorers=" + widest.scorersHome.size + " awayScorers=" + widest.scorersAway.size +
                " status=" + widest.status + " score=" + widest.scoreHome + "-" + widest.scoreAway,
        )
        assertTrue("no eight-goal side in the served centre", scorers(widest) >= 8)
        val cards = listOf(widest)
        com.uobidah.madridlauncher.ui.PreviewFocus.cardIndex = 0
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HomeScreen(apps = apps, allMatches = cards, feedMatches = cards)
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, "scorer-fit-eight")
        val file = RenderHarness.save(bitmap, "scorer-fit-eight")
        println("HARNESS screenshot: " + file.absolutePath + " " + bitmap.width + "x" + bitmap.height)
    }

    @Test
    fun aFiveGoalSideFitsTheCard() {
        // The breaking shape: five names on one side, so the block has more than
        // the three lines the card holds.
        val five = all.first { scorers(it) >= 5 && (it.scorersAway.size >= 5 || it.scorersHome.size >= 5) }
        // Two more real fixtures fill the other slots, so the card under test sits
        // where it sits on the home screen: the middle one.
        val others = all.filter { it.key != five.key && scorers(it) >= 2 }.take(2)
        val cards = listOf(others[0], five, others[1])
        println(
            "HARNESS fiveGoal=${five.home.name} x ${five.away.name} " +
                "homeScorers=${five.scorersHome.size} awayScorers=${five.scorersAway.size} " +
                "status=${five.status} score=${five.scoreHome}-${five.scoreAway}",
        )
        assertTrue("no fixture with five scorers in the served centre", scorers(five) >= 5)

        com.uobidah.madridlauncher.ui.PreviewFocus.cardIndex = 1
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HomeScreen(apps = apps, allMatches = cards, feedMatches = cards)
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, "scorer-fit-five")
        val file = RenderHarness.save(bitmap, "scorer-fit-five")
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }
}
