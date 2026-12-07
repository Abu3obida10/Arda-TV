package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.data.MatchInfo
import com.uobidah.madridlauncher.data.TeamSide
import com.uobidah.madridlauncher.ui.screens.DrawerScreen
import com.uobidah.madridlauncher.ui.screens.SettingsScreen
import com.uobidah.madridlauncher.ui.screens.SourcesScreen
import com.uobidah.madridlauncher.ui.screens.DiagnosticsScreen
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * One PNG per screen, at the TV's own 1920x1080, drawn by the real composables
 * with the app's real theme and fonts.
 *
 * This is a Robolectric render, not a device: the layout, the Arabic shaping and
 * the colours are the app's own, but the panel's own scaling and the remote's
 * focus behaviour are not exercised here.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class ScreensDumpTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(
            org.robolectric.RuntimeEnvironment.getApplication(),
        )
    }

    private fun settle() {
        repeat(40) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle()
            Thread.sleep(50)
        }
    }

    private fun dump(name: String) {
        settle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        val file = RenderHarness.save(bitmap, name)
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    private fun match(refusedAway: Boolean = false) = MatchInfo(
        key = "2026-12-09|20:00|ys:9825|ys:8633",
        home = TeamSide(name = "أرسنال", crestUrl = null),
        away = TeamSide(name = "ريال مدريد", crestUrl = null, refused = refusedAway),
        competition = "دوري أبطال أوروبا",
        channel = "بي إن سبورت 1",
        commentator = "عصام الشوالي",
        kickoff = null,
        scorersHome = emptyList(),
        scorersAway = emptyList(),
        stadium = "ملعب إيميراتيس",
    )

    private fun screen(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    content()
                }
            }
        }
        dump(name)
    }

    @Test
    fun matchesListEmpty() = screen("screen-matches-empty") {
        DrawerScreen(title = "كل المباريات", matches = emptyList(), detail = null, onOpenMatch = {}, onBack = {})
    }

    @Test
    fun matchDetail() = screen("screen-match-detail") {
        DrawerScreen(title = "كل المباريات", matches = listOf(match()), detail = match(), onOpenMatch = {}, onBack = {})
    }

    @Test
    fun matchDetailRefusedClub() = screen("screen-match-detail-refused") {
        DrawerScreen(title = "كل المباريات", matches = listOf(match(true)), detail = match(true), onOpenMatch = {}, onBack = {})
    }

    @Test
    fun settings() = screen("screen-settings") {
        SettingsScreen(Modifier2)
    }

    @Test
    fun sources() = screen("screen-sources") {
        SourcesScreen(onBack = {})
    }

    @Test
    fun diagnostics() = screen("screen-diagnostics") {
        DiagnosticsScreen(Modifier2)
    }
}

private val Modifier2 = androidx.compose.ui.Modifier.fillMaxSize()
