package com.uobidah.madridlauncher.harness

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.assertIsDisplayed
import com.uobidah.madridlauncher.data.MatchInfo
import com.uobidah.madridlauncher.data.TeamSide
import com.uobidah.madridlauncher.ui.screens.DrawerScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The remote's route and its back press, exercised instead of reasoned about.
 *
 * These three cases are the ones he hit on the TV: a stale match detail standing
 * in for المصحف, the back button having nowhere to go, and a detail that belongs
 * to the matches screen only. Each one renders the real DrawerScreen, presses the
 * real رجوع control, and asserts what the caller was told.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w1920dp-h1080dp")
class NavigationInputTest {

    @get:Rule
    val compose = createComposeRule()

    private fun match(key: String = "2026-12-09|20:00|ys:9825|ys:8633") = MatchInfo(
        key = key,
        home = TeamSide(name = "أرسنال", crestUrl = null),
        away = TeamSide(name = "ريال مدريد", crestUrl = null),
        competition = "دوري أبطال أوروبا",
        channel = "بي إن سبورت 1",
        commentator = "عصام الشوالي",
        kickoff = null,
        scorersHome = emptyList(),
        scorersAway = emptyList(),
    )

    @Test
    fun theMushafScreenIsNotReplacedByAStaleMatchDetail() {
        var back = 0
        compose.setContent {
            DrawerScreen(
                title = "المصحف",
                matches = emptyList(),
                // What the home cards leave behind when he opens a match and then
                // walks to the drawer: the detail was never cleared.
                detail = match(),
                onOpenMatch = {},
                onBack = { back++ },
            )
        }
        // The detail header must not be on this screen at all.
        compose.onNodeWithText("تفاصيل المباراة").assertDoesNotExist()
        compose.onNodeWithText("معلومات المباراة").assertDoesNotExist()
        println("HARNESS mushaf: no stale detail on the mushaf screen")
    }

    @Test
    fun backFromAScreenCallsTheCaller() {
        var back = 0
        compose.setContent {
            DrawerScreen(
                title = "كل المباريات",
                matches = emptyList(),
                detail = null,
                onOpenMatch = {},
                onBack = { back++ },
            )
        }
        compose.onNodeWithText("رجوع").assertIsDisplayed().performClick()
        assertTrue("back from a screen never reached the caller", back == 1)
        println("HARNESS back: presses=$back")
    }

    @Test
    fun theMatchesScreenStillOpensTheDetail() {
        compose.setContent {
            DrawerScreen(
                title = "كل المباريات",
                matches = listOf(match()),
                detail = match(),
                onOpenMatch = {},
                onBack = {},
            )
        }
        compose.onNodeWithText("تفاصيل المباراة").assertIsDisplayed()
        println("HARNESS detail: header drawn inside كل المباريات")
    }

    @Test
    fun backFromADetailCallsTheCaller() {
        var back = 0
        compose.setContent {
            DrawerScreen(
                title = "كل المباريات",
                matches = listOf(match()),
                detail = match(),
                onOpenMatch = {},
                onBack = { back++ },
            )
        }
        compose.onNodeWithText("رجوع").assertIsDisplayed().performClick()
        assertTrue("back from the detail never reached the caller", back == 1)
        println("HARNESS detailBack: presses=$back")
    }
}
