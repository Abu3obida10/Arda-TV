package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.uobidah.madridlauncher.ui.sections.WeatherDayUi
import com.uobidah.madridlauncher.ui.sections.WeatherPanel
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The five-day strip must run in the same direction as the prayer strip above
 * it: the first day of the outlook sits at the right edge and the strip reads
 * right to left. Measured, not eyeballed: the first label's left edge must be
 * to the right of the last label's.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class WeatherDayOrderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val days = listOf(
        WeatherDayUi("السبت", "30° / 20°"),
        WeatherDayUi("الأحد", "31° / 21°"),
        WeatherDayUi("الاثنين", "32° / 22°"),
        WeatherDayUi("الثلاثاء", "33° / 23°"),
        WeatherDayUi("الأربعاء", "34° / 24°"),
    )

    @Test
    fun theOutlookReadsRightToLeft() {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    WeatherPanel(
                        city = "بني مزار",
                        temperature = "21°",
                        humidity = "58%",
                        wind = "12 كم/س",
                        sunrise = "06:37",
                        sunset = "17:00",
                        days = days,
                        modifier = Modifier.size(758.dp, 183.dp).padding(8.dp),
                    )
                }
            }
        }
        compose.waitForIdle()
        val first = compose.onNodeWithText("السبت").fetchSemanticsNode().boundsInRoot
        val last = compose.onNodeWithText("الأربعاء").fetchSemanticsNode().boundsInRoot
        println("first day left=${first.left} last day left=${last.left}")
        assertTrue(
            "the first day must sit to the right of the last day (RTL), got first=${first.left} last=${last.left}",
            first.left > last.left,
        )
        assertEquals(true, first.left >= 0f)
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, "weather-day-order")
        val file = RenderHarness.save(bitmap, "weather-day-order")
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }
}
