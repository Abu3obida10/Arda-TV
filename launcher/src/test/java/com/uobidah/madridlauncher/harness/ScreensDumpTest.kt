package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.data.AppEntry
import com.uobidah.madridlauncher.iptv.IptvScreen
import com.uobidah.madridlauncher.ui.HomeScreen
import com.uobidah.madridlauncher.ui.screens.MatchDetailScreen
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import java.io.File
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Plain dumps of what the app draws today, one file per screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class ScreensDumpTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val real by lazy {
        com.uobidah.madridlauncher.data.CrestBook.set(File("/downloads/team_crests.json").readText())
        com.uobidah.madridlauncher.data.StatsBook.rawOverride = File("/downloads/match_stats.json").readText()
        com.uobidah.madridlauncher.data.MatchJson.matchList(File("/downloads/match_center.json").readText())
    }
    private val apps = listOf(AppEntry("com.example.one", "شاهد"), AppEntry("com.example.two", "نتفليكس"))

    /**
     * The app installs the design tokens from assets in MainActivity, so a dump
     * that skips this draws the compiled fallbacks instead of the colours the
     * TV will actually show.
     */
    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(
            org.robolectric.RuntimeEnvironment.getApplication(),
        )
    }

    private fun dump(name: String) {
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        val file = RenderHarness.save(bitmap, name)
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    @Test
    fun home() {
        compose.setContent {
            MadridLauncherTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { HomeScreen(apps = apps, allMatches = real) } }
        }
        dump("dump-home")
    }

    @Test
    fun allMatches() {
        compose.setContent {
            MadridLauncherTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { HomeScreen(apps = apps, allMatches = real, initialScreen = "كل المباريات") } }
        }
        dump("dump-allmatches")
    }

    @Test
    fun matchDetail() {
        compose.setContent {
            MadridLauncherTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { MatchDetailScreen(real.first { it.channel != null }) } }
        }
        dump("dump-matchdetail")
    }

    @Test
    fun iptv() {
        compose.setContent {
            MadridLauncherTheme { CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { IptvScreen(onBack = {}) } }
        }
        dump("dump-iptv")
    }
}
