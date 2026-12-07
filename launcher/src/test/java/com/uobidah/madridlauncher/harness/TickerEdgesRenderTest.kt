package com.uobidah.madridlauncher.harness

import android.graphics.Bitmap
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.uobidah.madridlauncher.data.AppEntry
import com.uobidah.madridlauncher.data.TickerClock
import com.uobidah.madridlauncher.ui.HomeScreen
import com.uobidah.madridlauncher.ui.sections.TickerMetrics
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
 * Two moments of the strip, a dwell apart, cropped at native pixels. The claim
 * under test is that at the strip's leading edge (the right edge in RTL) an item
 * stands at its first letter rather than part way through itself.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class TickerEdgesRenderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val apps = listOf(AppEntry("com.example.one", "شاهد"))

    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(RuntimeEnvironment.getApplication())
        com.uobidah.madridlauncher.ui.theme.Tokens.install(
            File("/downloads/madrid-launcher/design/tokens.json").readText(),
        )
    }

    @Test
    fun twoMomentsOfTheStrip() {
        val ctx = RuntimeEnvironment.getApplication()
        com.uobidah.madridlauncher.data.FeedCache.install(ctx)
        com.uobidah.madridlauncher.data.FeedCache.write("news", File("/tmp/news-live.json").readText())
        val news = com.uobidah.madridlauncher.data.NewsRepository.cachedItems().orEmpty()
        assertTrue("no cached headlines to draw", news.isNotEmpty())

        var clock = 5_000_000L
        TickerClock.nowMs = { clock }

        // The bar itself, not the whole screen: the screen decides whether the
        // strip is still from a coroutine the harness clock does not drive, and a
        // harness that cannot move the strip proves nothing about the strip.
        val items = com.uobidah.madridlauncher.data.TickerLine.segmentAt(0L, news)
        println("HARNESS items=" + items.size + " first=" + items.firstOrNull()?.take(40) + " second=" + items.getOrNull(1)?.take(40))
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier
                            .width(1920.dp).height(com.uobidah.madridlauncher.ui.sections.TickerMetrics.BAR_HEIGHT_DP.dp)
                            .background(androidx.compose.ui.graphics.Color(0xFF0A0F1C)),
                    ) {
                        com.uobidah.madridlauncher.ui.sections.NewsTicker(
                            headlines = items.joinToString("   \u00B7   "),
                            modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                            still = false,
                            items = items,
                        )
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        shadowOf(Looper.getMainLooper()).idle()

        fun shot(name: String) {
            val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
            val barH = TickerMetrics.BAR_HEIGHT_DP
            val crop = Bitmap.createBitmap(bitmap, 0, 0, 1920, barH)
            RenderHarness.save(crop, name)
            println("HARNESS moment=$name clock=$clock")
        }

        shot("ticker-moment-a")
        clock += TickerClock.DWELL_SECONDS * 1000L
        compose.mainClock.advanceTimeBy(1_200)
        shadowOf(Looper.getMainLooper()).idle()
        shot("ticker-moment-b")
    }
}
