package com.uobidah.madridlauncher.harness

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.uobidah.madridlauncher.ui.sections.TopBar
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The date line's Hijri half must be the Hijri date of the day being shown, not
 * of the machine's clock.
 *
 * Reference: java.time's Hijrah-umalqura (Umm al-Qura), the calendar the TV
 * shows. It puts 2026-12-07 at 27 Jumada II 1448 and 2025-12-17 at 26 Jumada II
 * 1447. A tabular calculator puts 2026-12-07 a day earlier (26 Jumada II), the
 * same one-day spread the prayer test records; the year is not in dispute.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class DateLineTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun hijriLine(now: LocalDateTime): String {
        compose.setContent {
            MadridLauncherTheme {
                TopBar(now = now, prayerName = "", prayerTime = "", remaining = "", progress = 0f)
            }
        }
        compose.waitForIdle()
        val nodes = compose.onAllNodesWithText("هـ", substring = true).fetchSemanticsNodes()
        assertEquals(1, nodes.size)
        return nodes[0].config[SemanticsProperties.Text].joinToString("") { it.text }
    }

    @Test
    fun theHijriYearFollowsTheShownDate() {
        val line = hijriLine(LocalDateTime.of(2026, 12, 7, 2, 43))
        println("date line 2026-12-07: $line")
        assertEquals(true, line.contains("1448"))
        assertEquals(true, line.contains("27"))
        assertEquals(false, line.contains("1447"))
    }

    @Test
    fun anEarlierYearGivesTheEarlierHijriYear() {
        val line = hijriLine(LocalDateTime.of(2025, 12, 17, 2, 43))
        println("date line 2025-12-17: $line")
        assertEquals(true, line.contains("1447"))
        assertEquals(false, line.contains("1448"))
    }
}
