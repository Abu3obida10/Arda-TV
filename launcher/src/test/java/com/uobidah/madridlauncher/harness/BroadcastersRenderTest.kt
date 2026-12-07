package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.data.Broadcaster
import com.uobidah.madridlauncher.data.BroadcasterSat
import com.uobidah.madridlauncher.data.ChannelsBook
import com.uobidah.madridlauncher.data.MatchInfo
import com.uobidah.madridlauncher.data.TeamSide
import com.uobidah.madridlauncher.ui.screens.BroadcastersPopup
import com.uobidah.madridlauncher.ui.screens.MatchDetailScreen
import java.io.File
import java.time.Instant
import org.junit.Rule
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** «القنوات الناقلة»: the tab in match details, and the popup it opens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class BroadcastersRenderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val match: MatchInfo by lazy {
        ChannelsBook.setForTest(File("/downloads/channels_frequencies.json").readText())
        MatchInfo(
            key = "render-broadcasters",
            home = TeamSide("ريال مدريد", null),
            away = TeamSide("برشلونة", null),
            competition = "الدوري الإسباني",
            channel = "بي إن سبورت 1",
            commentator = "علي محمد علي",
            kickoff = Instant.parse("2026-12-07T20:00:00Z"),
            scorersHome = emptyList(),
            scorersAway = emptyList(),
            status = "not_started",
            referee = "عمر العلي",
            stadium = "سانتياغو برنابيو",
            broadcasters = listOf(
                Broadcaster(
                    "بي إن سبورت 1",
                    listOf(
                        BroadcasterSat("Es'hail-2", "26.0E", 10810.0, "H", 27500, "2/3"),
                        BroadcasterSat("Eutelsat 8 West B", "8.0W", 11013.0, "H", 27500, "2/3"),
                    ),
                ),
                Broadcaster("منصة شاشا"),
            ),
            broadcastersFromFeed = true,
        )
    }

    @Test
    fun matchDetailCarriesTheTab() {
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MatchDetailScreen(match, Modifier.fillMaxSize().background(Color(0xFF080B12)))
            }
        }
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, "matchdetail-broadcasters-tab")
        val file = RenderHarness.save(bitmap, "matchdetail-broadcasters-tab")
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    @Test
    fun popupListsSatellites() {
        compose.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().background(Color(0xFF080B12))) {
                    BroadcastersPopup(match) {}
                }
            }
        }
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, "broadcasters-popup")
        val file = RenderHarness.save(bitmap, "broadcasters-popup")
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    @After
    fun clearStagedBook() {
        com.uobidah.madridlauncher.data.ChannelsBook.resetForTest()
    }
}
