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
import com.uobidah.madridlauncher.feature.tables.ScorersSection
import com.uobidah.madridlauncher.feature.tables.StandingsSection
import com.uobidah.madridlauncher.feature.tables.TablesRepository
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

/** ترتيب البطولات and الهدافون, drawn from the feed's own two files. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class TablesDumpTest {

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

    private fun screen(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(Modifier.fillMaxSize().background(com.uobidah.madridlauncher.ui.theme.NavyDeep)) { content() }
                }
            }
        }
    }

    private fun standingsRaw(): String =
        RuntimeEnvironment.getApplication().assets.open("competition_standings.json")
            .use { it.reader(Charsets.UTF_8).readText() }

    private fun scorersRaw(): String =
        RuntimeEnvironment.getApplication().assets.open("competition_scorers.json")
            .use { it.reader(Charsets.UTF_8).readText() }

    @Test
    fun standingsTable() {
        val all = TablesRepository.parseStandings(standingsRaw())
        // A league table, not a cup group: the widest one the feed carries.
        val pick = all.flatMap { c -> c.tables.map { c to it } }
            .filter { it.second.kind == "league" }
            .maxByOrNull { it.second.rows.size }!!
        println("STANDINGS competitions=" + all.size + " pick=" + pick.first.nameAr +
            " rows=" + pick.second.rows.size)
        screen {
            StandingsSection(
                onExit = {},
                load = { listOf(pick.first) },
            )
        }
        settle()
        compose.onNodeWithText(pick.first.nameAr).performClick()
        dump("screen-standings")
    }

    @Test
    fun scorersList() {
        val all = TablesRepository.parseScorers(scorersRaw())
        val pick = all.maxByOrNull { it.scorers.size }!!
        println("SCORERS competitions=" + all.size + " pick=" + pick.nameAr +
            " rows=" + pick.scorers.size + " assists=" + pick.assists.size)
        screen {
            ScorersSection(
                onExit = {},
                load = { listOf(pick) },
            )
        }
        settle()
        compose.onNodeWithText(pick.nameAr).performClick()
        dump("screen-scorers")
    }
}
