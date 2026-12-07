package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.data.LiveTick
import com.uobidah.madridlauncher.data.MatchInfo
import com.uobidah.madridlauncher.data.TeamSide
import com.uobidah.madridlauncher.data.withTick
import com.uobidah.madridlauncher.ui.toCardUiForTest
import com.uobidah.madridlauncher.ui.sections.MatchCarousel
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant

/**
 * The card as the panel draws it for a match being played, built from a centre
 * row that is behind and a live tick that is current.
 *
 * The centre row says 1-1 at 55′; the tick says 2-1 at 67′ and is fresh. The card
 * must show the tick's numbers, because that is what the twenty-second fetch
 * knows and the thirty-minute one does not.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class LiveCardDumpTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(org.robolectric.RuntimeEnvironment.getApplication())
    }

    private val key = "2026-12-07|18:00|ys:101895|ys:101656"

    private fun centreRow() = MatchInfo(
        key = key,
        home = TeamSide(name = "السد", crestUrl = null),
        away = TeamSide(name = "القوة الجوية", crestUrl = null),
        competition = "دوري أبطال آسيا للنخبة",
        channel = "بي إن سبورت 2",
        commentator = "عبدالله الغامدي",
        kickoff = Instant.parse("2026-12-07T15:00:00Z"),
        scorersHome = emptyList(),
        scorersAway = emptyList(),
        status = "live",
        scoreHome = 1,
        scoreAway = 1,
        minute = 55,
    )

    private fun tick() = LiveTick(
        key = key,
        status = "LIVE",
        minute = 67,
        minuteText = "67'",
        homeGoals = 2,
        awayGoals = 1,
        goals = emptyList(),
        cards = emptyList(),
        subs = emptyList(),
        generatedUtc = Instant.now(),
        stale = false,
        statusText = "2nd Half",
        confidenceScore = "confirmed",
    )

    @Test
    fun liveCardFromTick() {
        val now = Instant.now()
        val card = centreRow().withTick(tick()).toCardUiForTest(now, now.minusSeconds(20))
        println("CARD score=" + card.homeScore + "-" + card.awayScore + " state=" + card.stateLabel)
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(Modifier.fillMaxSize().background(com.uobidah.madridlauncher.ui.theme.NavyDeep)) {
                        MatchCarousel(listOf(card), Modifier.fillMaxSize())
                    }
                }
            }
        }
        repeat(30) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle()
            Thread.sleep(50)
        }
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        val file = RenderHarness.save(bitmap, "screen-live-card")
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }
}
