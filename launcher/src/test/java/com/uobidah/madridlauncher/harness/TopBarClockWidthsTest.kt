package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.ui.sections.TopBar
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import java.io.File
import java.time.LocalDateTime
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
 * The gap between the clock and the menu button must not depend on how many
 * digits the time has. A narrower time (9:05:04) is a narrower box, and if the
 * row aligned the clock's edge to a fixed position instead of spacing it from
 * the button, the gap would open up exactly then.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class TopBarClockWidthsTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(RuntimeEnvironment.getApplication())
        com.uobidah.madridlauncher.ui.theme.Tokens.install(
            File("/downloads/madrid-launcher/design/tokens.json").readText(),
        )
    }

    private fun gap(label: String, time: LocalDateTime): Float {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    TopBar(
                        now = time,
                        prayerName = "المغرب",
                        prayerTime = "17:00",
                        remaining = "بعد 01:32",
                        progress = 0.4f,
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        shadowOf(Looper.getMainLooper()).idle()
        val menu = compose.onNodeWithTag("topbar-menu").fetchSemanticsNode().boundsInRoot
        val clock = compose.onNodeWithTag("topbar-clock").fetchSemanticsNode().boundsInRoot
        // RTL: the menu sits to the right of the clock, so the gap is the menu's
        // left edge minus the clock's right edge.
        val gap = menu.left - clock.right
        println("HARNESS $label menu=${menu.left}-${menu.right} clock=${clock.left}-${clock.right} gap=$gap")
        return gap
    }

    @Test
    fun twoDigitHourKeepsTheGap() {
        val g = gap("15:28:09", LocalDateTime.of(2026, 12, 7, 15, 28, 9))
        assertTrue("gap between clock and menu drifted: $g", g in 17f..19f)
    }

    @Test
    fun oneDigitHourKeepsTheGap() {
        val g = gap("09:05:04", LocalDateTime.of(2026, 12, 7, 9, 5, 4))
        assertTrue("gap between clock and menu drifted at a narrow time: $g", g in 17f..19f)
    }
}
