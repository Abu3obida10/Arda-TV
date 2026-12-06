package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.LauncherMode
import com.uobidah.madridlauncher.data.Goal
import com.uobidah.madridlauncher.data.IslandState
import com.uobidah.madridlauncher.data.LiveTick
import com.uobidah.madridlauncher.data.MatchInfo
import com.uobidah.madridlauncher.data.Scorer
import com.uobidah.madridlauncher.data.TeamSide
import com.uobidah.madridlauncher.ui.HomeScreen
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import java.time.Instant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the island inside the real home screen so the wiring is proven at
 * runtime, not only at compile time. Each state leaves a 1920x1080 PNG.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class IslandHarnessTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val kickoff = Instant.parse("2026-12-06T15:15:00Z")

    private val athletic = MatchInfo(
        key = "2026-12-06|15:15|athletic-club|real-madrid",
        home = TeamSide("أتلتيك بلباو", null),
        away = TeamSide("ريال مدريد", null),
        competition = "الدوري الإسباني",
        channel = "بي إن سبورت 3",
        commentator = "حفيظ دراجي",
        kickoff = kickoff,
        scorersHome = emptyList(),
        scorersAway = emptyList(),
        status = "not_started",
    )

    private val finished = MatchInfo(
        key = "2026-12-02|18:00|real-sociedad|real-madrid",
        home = TeamSide("ريال سوسيداد", null),
        away = TeamSide("ريال مدريد", null),
        competition = "الدوري الإسباني",
        channel = "بي إن سبورت 1",
        commentator = "رؤوف خليف",
        kickoff = Instant.parse("2026-12-02T18:00:00Z"),
        scorersHome = emptyList(),
        scorersAway = listOf(
            Scorer("إدواردو كامافينجا", 51, null),
            Scorer("أنطونيو روديغر", 65, null),
            Scorer("أردا غولر", 71, null),
            Scorer("فينيسيوس جونيور", 76, null),
        ),
        status = "finished",
        scoreHome = 0,
        scoreAway = 4,
    )

    private val unusedFinished = athletic.copy(
        status = "finished",
        scoreHome = 0,
        scoreAway = 4,
        scorersAway = listOf(
            Scorer("إدواردو كامافينجا", 51, null),
            Scorer("أنطونيو روديغر", 65, null),
            Scorer("أردا غولر", 71, null),
            Scorer("فينيسيوس جونيور", 76, null),
        ),
    )

    private val tick = LiveTick(
        status = "FT", minute = null, minuteText = null, homeGoals = 0, awayGoals = 4,
        goals = emptyList(), generatedUtc = Instant.parse("2026-12-06T17:00:00Z"), stale = false,
    )

    @Test
    fun islandPre() = render("10-island-pre") {
        HomeScreen(apps = demoApps, mode = LauncherMode.REPLACEMENT_HOME, island = IslandState.Pre(athletic), feedMatches = listOf(finished, athletic))
    }

    @Test
    fun islandLive() = render("11-island-live") {
        HomeScreen(
            apps = demoApps,
            mode = LauncherMode.REPLACEMENT_HOME,
            island = IslandState.Live(
                athletic,
                LiveTick("LIVE", 76, "76", 0, 4, emptyList(), Instant.now(), false),
            ),
            feedMatches = listOf(finished, athletic),
        )
    }

    @Test
    fun islandSummary() = render("12-island-summary") {
        HomeScreen(apps = demoApps, mode = LauncherMode.REPLACEMENT_HOME, island = IslandState.Summary(finished, tick), feedMatches = listOf(finished, athletic))
    }

    private fun render(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { content() }
            }
        }
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView)
        RenderHarness.assertRendered(bitmap, name)
        val file = RenderHarness.save(bitmap, name)
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    private val demoApps = listOf(
        com.uobidah.madridlauncher.data.AppEntry("com.example.one", "شاهد"),
        com.uobidah.madridlauncher.data.AppEntry("com.example.two", "نتفليكس"),
    )
}
