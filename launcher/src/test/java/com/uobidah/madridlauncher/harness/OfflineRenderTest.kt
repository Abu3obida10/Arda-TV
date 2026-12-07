package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.data.AppEntry
import com.uobidah.madridlauncher.data.FeedCache
import com.uobidah.madridlauncher.data.NewsRepository
import com.uobidah.madridlauncher.data.WeatherRepository
import com.uobidah.madridlauncher.ui.HomeScreen
import com.uobidah.madridlauncher.ui.screens.DrawerScreen
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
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
 * The offline condition, rendered.
 *
 * The unit-test box turns out to have a live network, so a plain fetch here
 * succeeds and proves nothing about the offline state. These tests call the
 * repository's own fallback - the exact function the catch block calls when a
 * fetch fails - so what renders is the disk copy and its age, not a stub of the
 * screen. The payloads are the live ones read at 14:39 Cairo (weather) and
 * 12:39Z (news); the weather cache stamp is the one staged value, set three
 * hours back so the stale marker has an age to print.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class OfflineRenderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val apps = listOf(AppEntry("com.example.one", "شاهد"), AppEntry("com.example.two", "نتفليكس"))

    private val matches by lazy {
        com.uobidah.madridlauncher.data.CrestBook.set(File("/downloads/team_crests.json").readText())
        com.uobidah.madridlauncher.data.MatchJson.matchList(File("/downloads/match_center.json").readText())
    }

    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(RuntimeEnvironment.getApplication())
    }

    private fun dumpNow(name: String) {
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, name)
        val file = RenderHarness.save(bitmap, name)
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    @Test
    fun homeOnAColdStartWithTheNetworkGone() = runBlocking {
        FeedCache.install(RuntimeEnvironment.getApplication())
        val weatherText = File("/tmp/weather-live.json").readText()
        val newsText = File("/tmp/news-live.json").readText()
        // The weather copy is stamped three hours back: a TV that lost its link
        // an hour ago is the state he described, and the marker needs an age.
        FeedCache.write("weather", weatherText, Instant.now().minusSeconds(3 * 3600L + 12 * 60L))
        // The news copy keeps the stamp it earned: these are the bytes the live
        // route served at 12:39Z, so its age is real, not staged.
        FeedCache.write("news", newsText)

        // The fallback the catch block calls, called here for the same reason.
        val weather = WeatherRepository.cachedOrNull()
        val weatherAge = WeatherRepository.staleSeconds
        val news = NewsRepository.cachedItems()
        val newsAge = NewsRepository.staleSeconds
        println(
            "HARNESS weather=${weather?.tempC}C days=${weather?.days?.size} staleSeconds=$weatherAge " +
                "news=${news?.size} newsStaleSeconds=$newsAge first=\"${news?.firstOrNull()}\"",
        )
        assertNotNull("weather fell back to nothing instead of the disk copy", weather)
        assertTrue("weather did not report its age", weatherAge != null && weatherAge > 0)
        assertNotNull("news fell back to nothing instead of the disk copy", news)
        assertTrue("news came back empty", !news.isNullOrEmpty())

        // The strip travels for as long as there are headlines, so the screen
        // never reaches Compose idle. Drive the clock by hand instead of waiting.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HomeScreen(
                        apps = apps,
                        allMatches = matches,
                        feedMatches = matches,
                        weather = weather,
                        weatherStale = weatherAge,
                        news = news.orEmpty(),
                        connectionLabel = "الشبكة متقطعة",
                    )
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, "offline-home")
        val file = RenderHarness.save(bitmap, "offline-home")
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    /** The same dead network, on the list the day strip opens. */
    @Test
    fun matchListWithTheNetworkGone() {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    DrawerScreen(
                        title = "كل المباريات",
                        matches = matches,
                        detail = null,
                        onOpenMatch = {},
                        onBack = {},
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        dumpNow("offline-allmatches")
    }
}
