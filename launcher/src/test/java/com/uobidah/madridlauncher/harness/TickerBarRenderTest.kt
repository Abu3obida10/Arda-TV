package com.uobidah.madridlauncher.harness

import android.graphics.Bitmap
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.data.AppEntry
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
 * The strip at TV size: a native-pixel crop of the bar, two adjacent headlines
 * and the drawn divider between them. The numbers are printed so the text size
 * can be checked against the bar height rather than taken on trust.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class TickerBarRenderTest {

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
    fun twoHeadlinesAndTheDrawnDividerBetweenThem() {
        val ctx = RuntimeEnvironment.getApplication()
        com.uobidah.madridlauncher.data.FeedCache.install(ctx)
        com.uobidah.madridlauncher.data.FeedCache.write("news", File("/tmp/news-live.json").readText())
        val news = com.uobidah.madridlauncher.data.NewsRepository.cachedItems().orEmpty()
        assertTrue("no cached headlines to draw", news.isNotEmpty())

        compose.mainClock.autoAdvance = false
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HomeScreen(apps = apps, allMatches = matches.take(3), feedMatches = matches.take(3), news = news)
                }
            }
        }
        compose.mainClock.advanceTimeBy(1_200)
        shadowOf(Looper.getMainLooper()).idle()

        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, "ticker-bar")

        // The bar owns the bottom of the page; crop it at native pixels.
        val barH = TickerMetrics.BAR_HEIGHT_DP
        val top = (1080 - barH - 14).coerceAtLeast(0)
        val crop = Bitmap.createBitmap(bitmap, 0, top, 1920, barH + 14)
        val file = RenderHarness.save(crop, "ticker-bar-crop")
        val full = RenderHarness.save(bitmap, "ticker-bar-full")

        // Count the drawn dividers in the crop: a column of the divider colour at
        // least 20 rows tall is a rule, not a punctuation mark.
        // A divider is a narrow column of light ink standing taller than the
        // text's own x-height, so count columns with a long vertical run of
        // pixels clearly brighter than the bar behind them.
        val pixels = IntArray(crop.width * crop.height)
        crop.getPixels(pixels, 0, crop.width, 0, 0, crop.width, crop.height)
        var dividers = 0
        var inDivider = false
        for (x in 0 until crop.width) {
            var columnRun = 0
            var bestRun = 0
            for (y in 0 until crop.height) {
                val p = pixels[y * crop.width + x]
                val brightness = maxOf((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)
                if (brightness >= 120) { columnRun++; bestRun = maxOf(bestRun, columnRun) } else columnRun = 0
            }
            if (bestRun >= 26) {
                if (!inDivider) dividers++
                inDivider = true
            } else {
                inDivider = false
            }
        }
        println(
            "HARNESS tickerText=${TickerMetrics.TEXT_SP}px barHeight=${barH}px " +
                "divider=${TickerMetrics.DIVIDER_WIDTH_DP}x${TickerMetrics.DIVIDER_HEIGHT_DP}px " +
                "gap=${TickerMetrics.DIVIDER_GAP_DP}px chipText=${TickerMetrics.CHIP_TEXT_SP}px " +
                "dividersInCrop=$dividers items=${news.size} crop=${crop.width}x${crop.height} at y=$top",
        )
        println("HARNESS screenshots: ${file.absolutePath} ${full.absolutePath}")
        assertTrue("no drawn divider found in the strip: $dividers", dividers >= 2)
    }
}
