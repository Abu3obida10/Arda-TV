package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.data.AppEntry
import com.uobidah.madridlauncher.ui.HomeScreen
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The all-matches screen on the TV surface, from the served match_center. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class AllMatchesRenderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val real by lazy {
        com.uobidah.madridlauncher.data.CrestBook.set(File("/downloads/team_crests.json").readText())
        com.uobidah.madridlauncher.data.StatsBook.rawOverride = File("/downloads/match_stats.json").readText()
        com.uobidah.madridlauncher.data.MatchJson.matchList(File("/downloads/match_center.json").readText())
    }

    private val apps = listOf(AppEntry("com.example.one", "شاهد"), AppEntry("com.example.two", "نتفليكس"))

    /**
     * The three states that are easiest to get wrong: the day he is on, a day out
     * at the back edge where the label must be a date rather than a word, and a
     * day out at the forward edge where the centre has nothing.
     */
    @Test
    fun dayStripStates() {
        val offset = androidx.compose.runtime.mutableStateOf(0L)
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HomeScreen(
                        apps = apps,
                        allMatches = real,
                        initialScreen = "كل المباريات",
                        initialDayOffset = offset.value,
                    )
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
        // The home screen behind the drawer carries the moving ticker, which never
        // idles, so this settles by bounded looper work instead of waiting for quiet.
        repeat(12) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(40)
        }
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, name)
        val file = RenderHarness.save(bitmap, name)
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    @Test
    fun allMatchesByDay() {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HomeScreen(apps = apps, allMatches = real, initialScreen = "كل المباريات")
                }
            }
        }
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, "allmatches-tv")
        val file = RenderHarness.save(bitmap, "allmatches-tv")
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }
}
