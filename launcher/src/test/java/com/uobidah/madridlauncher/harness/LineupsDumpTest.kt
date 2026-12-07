package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.feature.lineups.LineupsRepository
import com.uobidah.madridlauncher.feature.lineups.LineupsSection
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** التشكيلات: a fixture with a published XI, and one the feed says has none. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class LineupsDumpTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(RuntimeEnvironment.getApplication())
    }

    private fun settle() {
        repeat(35) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle()
            Thread.sleep(50)
        }
    }

    private fun dump(name: String) {
        settle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        val file = RenderHarness.save(bitmap, name)
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    private fun fixtures() = LineupsRepository.parse(
        RuntimeEnvironment.getApplication().assets.open("expected_lineups.json")
            .use { it.reader(Charsets.UTF_8).readText() },
    )

    private fun screen(all: List<com.uobidah.madridlauncher.feature.lineups.LineupFixture>) {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(Modifier.fillMaxSize().background(com.uobidah.madridlauncher.ui.theme.NavyDeep)) {
                        LineupsSection(onExit = {}, load = { all })
                    }
                }
            }
        }
    }

    @Test
    fun pitch() {
        val all = fixtures()
        val counts0 = all.groupingBy { it.homeNameAr + " × " + it.awayNameAr }.eachCount()
        val f = all.first { it.hasLineup && it.home?.hasPositions == true && counts0[it.homeNameAr + " × " + it.awayNameAr] == 1 }
        println("LINEUPS fixtures=" + all.size + " withLineup=" + all.count { it.hasLineup } +
            " pick=" + f.homeNameAr + " x " + f.awayNameAr +
            " formations=" + f.home?.formation + "/" + f.away?.formation +
            " starters=" + (f.home?.starters?.size ?: 0) + "/" + (f.away?.starters?.size ?: 0) +
            " state=" + f.state)
        screen(all)
        settle()
        compose.onNodeWithText(f.homeNameAr + " × " + f.awayNameAr).performClick()
        dump("screen-lineups")
    }

    @Test
    fun noLineup() {
        val all = fixtures()
        val counts = all.groupingBy { it.homeNameAr + " × " + it.awayNameAr }.eachCount()
        val f = all.first { !it.hasLineup && counts[it.homeNameAr + " × " + it.awayNameAr] == 1 }
        println("LINEUPS none=" + f.homeNameAr + " x " + f.awayNameAr + " reason=" + f.reasonAr)
        screen(all)
        settle()
        compose.onNodeWithText(f.homeNameAr + " × " + f.awayNameAr).performClick()
        dump("screen-lineups-none")
    }
}
