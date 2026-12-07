package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.uobidah.madridlauncher.ui.screens.DayStrip
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The day strip on its own, at the TV's size.
 *
 * Rendered alone rather than inside the home screen because the home screen now
 * carries the moving ticker, which never idles and so hangs a Compose render rule.
 * Three states: the day he is on, a day at the back edge of the fortnight where the
 * label has to be a date, and a day at the forward edge.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class DayStripRenderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun theStripInThreeStates() {
        val today = LocalDate.of(2026, 12, 7)
        val offset = mutableStateOf(0L)
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    val date = today.plusDays(offset.value)
                    Column(
                        Modifier.fillMaxSize().background(Color(0xFF05080F)).padding(horizontal = 42.dp, vertical = 40.dp),
                    ) {
                        DayStrip(
                            date = date,
                            today = today,
                            canBack = offset.value > -7L,
                            canForward = offset.value < 7L,
                            onStep = { offset.value = (offset.value + it).coerceIn(-7L, 7L) },
                            onToday = { offset.value = 0L },
                        )
                    }
                }
            }
        }
        shoot("daystrip-today")
        offset.value = -7L
        shoot("daystrip-edge-back")
        offset.value = 7L
        shoot("daystrip-edge-forward")
    }

    private fun shoot(name: String) {
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, name)
        val file = RenderHarness.save(bitmap, name)
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }
}
