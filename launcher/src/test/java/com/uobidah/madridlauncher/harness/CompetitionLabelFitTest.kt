package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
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
 * Every competition label has to sit wholly inside its card, on the focused card
 * and on the two beside it. The label is the first thing in the card body, so a
 * body taller than the card pushes it out of the clip and he sees the lower half
 * of the glyphs at the top edge.
 *
 * This measures the two boxes rather than trusting the eye: the label's bounds
 * against the card's bounds, in root pixels, for all three cards.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class CompetitionLabelFitTest {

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

    private fun scorers(m: MatchInfo): Int = maxOf(m.scorersHome.size, m.scorersAway.size)

    @Test
    fun everyCompetitionLabelSitsInsideItsCard() {
        // The three cards he looks at: one five-goal side in the middle (the
        // tallest body), two ordinary fixtures either side.
        val five = all.first { scorers(it) >= 5 }
        val others = all.filter { it.key != five.key && scorers(it) in 1..3 }.take(2)
        val cards = listOf(others[0], five, others[1])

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

        val cardNodes = compose.onAllNodesWithTag("match-card-0", useUnmergedTree = true)
        val labels = compose.onAllNodesWithTag("match-competition", useUnmergedTree = true)
        assertTrue("no card found", cardNodes.fetchSemanticsNodes().isNotEmpty())
        assertTrue("expected three labels, found ${labels.fetchSemanticsNodes().size}", labels.fetchSemanticsNodes().size >= 3)

        for (i in 0 until 3) {
            val card = compose.onAllNodesWithTag("match-card-$i", useUnmergedTree = true)
                .fetchSemanticsNodes().first().boundsInRoot
            val label = labels.fetchSemanticsNodes()[i].boundsInRoot
            println(
                "HARNESS card$i competition=\"${cards[i].competition}\" " +
                    "cardTop=${card.top} cardBottom=${card.bottom} " +
                    "labelTop=${label.top} labelBottom=${label.bottom} " +
                    "topGap=${label.top - card.top} bottomGap=${card.bottom - label.bottom}",
            )
            assertTrue(
                "card $i: the competition label starts above the card's top edge " +
                    "(label top ${label.top}, card top ${card.top})",
                label.top >= card.top + 2f,
            )
            assertTrue(
                "card $i: the competition label ends below the card's bottom edge " +
                    "(label bottom ${label.bottom}, card bottom ${card.bottom})",
                label.bottom <= card.bottom - 2f,
            )
        }
    }
}
