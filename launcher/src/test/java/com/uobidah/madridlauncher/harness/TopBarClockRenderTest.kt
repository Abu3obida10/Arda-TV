package com.uobidah.madridlauncher.harness

import android.graphics.Bitmap
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.data.AppEntry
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
 * The clock sits with the hamburger, on the inside of it in RTL, sharing the
 * bar's baseline. This measures the two boxes in root pixels and leaves a
 * native-size crop of the bar so the gap can be seen rather than trusted.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class TopBarClockRenderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val apps = listOf(AppEntry("com.example.one", "شاهد"))

    private val matches by lazy {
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

    @Test
    fun theClockStandsWithTheMenuButton() {
        com.uobidah.madridlauncher.ui.PreviewFocus.cardIndex = 1
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HomeScreen(apps = apps, allMatches = matches.take(3), feedMatches = matches.take(3))
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        shadowOf(Looper.getMainLooper()).idle()

        val menu = compose.onAllNodesWithTag("topbar-menu", useUnmergedTree = true)
            .fetchSemanticsNodes().first().boundsInRoot
        val clock = compose.onAllNodesWithTag("topbar-clock", useUnmergedTree = true)
            .fetchSemanticsNodes().first().boundsInRoot
        val gap = menu.left - clock.right
        println(
            "HARNESS menu left=${menu.left} right=${menu.right} top=${menu.top} bottom=${menu.bottom} " +
                "clock left=${clock.left} right=${clock.right} top=${clock.top} bottom=${clock.bottom} gap=$gap",
        )
        assertTrue("the clock is not to the inside (left in RTL) of the menu button: gap=$gap", gap >= 0f)
        assertTrue("the clock is too far from the menu button to read as one group: gap=$gap", gap <= 40f)
        // Same baseline: the clock's block is taller than the 44px button, so the
        // button's centre must fall inside the clock's vertical span.
        val buttonCentre = (menu.top + menu.bottom) / 2f
        assertTrue(
            "the clock and the button do not share a baseline: button centre $buttonCentre, " +
                "clock ${clock.top}..${clock.bottom}",
            buttonCentre >= clock.top && buttonCentre <= clock.bottom,
        )

        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, "topbar-clock")
        val full = RenderHarness.save(bitmap, "topbar-clock-full")
        // A native-pixel crop of the bar: the hamburger, the clock and the gap
        // between them, nothing rescaled.
        val cropLeft = (clock.left - 120).toInt().coerceAtLeast(0)
        val cropTop = 0
        val cropW = (1920 - cropLeft).coerceAtMost(760)
        val crop = Bitmap.createBitmap(bitmap, cropLeft, cropTop, cropW, 120)
        val cropFile = RenderHarness.save(crop, "topbar-clock-crop")
        println("HARNESS screenshots: ${full.absolutePath} ${cropFile.absolutePath} crop=${cropW}x120 at x=$cropLeft")
    }
}
