package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.LauncherMode
import com.uobidah.madridlauncher.data.AppEntry
import com.uobidah.madridlauncher.ui.HomeScreen
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The same home screen at the TV's own size: 1920x1080 dp at mdpi is
 * 1920x1080 px, so the design surface maps 1:1 and the render can be laid next
 * to the approved 1920x1080 reference without any rescaling.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class TvHomeTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val real: List<com.uobidah.madridlauncher.data.MatchInfo> by lazy {
        com.uobidah.madridlauncher.data.CrestBook.set(java.io.File("/downloads/team_crests.json").readText())
        com.uobidah.madridlauncher.data.StatsBook.rawOverride = java.io.File("/downloads/match_stats.json").readText()
        com.uobidah.madridlauncher.data.PlayerNames.rawOverride = java.io.File("/downloads/player_names_ar.json").readText()

        // Crests: the box has no network in a render, so the real files are
        // staged from disk and served through the override hook.
        val stage = org.json.JSONObject(java.io.File("/downloads/crest_stage.json").readText())
        val map = HashMap<String, android.graphics.Bitmap>()
        val keys = stage.keys()
        while (keys.hasNext()) {
            val u = keys.next()
            android.graphics.BitmapFactory.decodeFile(stage.getString(u))?.let { map[u] = it }
        }
        com.uobidah.madridlauncher.data.RemoteImages.override = { u -> map[u] }
        com.uobidah.madridlauncher.data.MatchJson.matchList(java.io.File("/downloads/match_center.json").readText())
    }

    @Test
    fun tvHomeFeed() = render("tv-1920-home") {
        // The harness must show the same state as the approved render: the
        // middle card focused, gold frame and warm gradient.
        com.uobidah.madridlauncher.ui.PreviewFocus.cardIndex = 1
        com.uobidah.madridlauncher.ui.theme.Tokens.install(
            java.io.File("/downloads/madrid-launcher/design/tokens.json").readText()
        )
        val slots = com.uobidah.madridlauncher.data.followedSlots(real, java.time.Instant.now())
        HomeScreen(apps = demoApps, slots = slots, allMatches = real)
    }

    @Test
    fun tvMatchDetail() = render("tv-1920-detail") {
        com.uobidah.madridlauncher.ui.theme.Tokens.install(
            java.io.File("/downloads/madrid-launcher/design/tokens.json").readText()
        )
        val raw = java.io.File("/downloads/match_stats.json").readText()
        // A finished match whose stats and head-to-head rows exist in the feed,
        // so the screen is rendered with real data rather than empty states.
        val match = real.firstOrNull {
            it.status == "finished" &&
                com.uobidah.madridlauncher.data.StatsBook.parse(raw, com.uobidah.madridlauncher.data.StatsBook.key(it)).isNotEmpty()
        } ?: real.first()
        com.uobidah.madridlauncher.ui.screens.MatchDetailScreen(match)
    }

    /**
     * The sparse case: a finished match whose feed carries only the basic rows.
     * The card must show the rows it has and must never fill the missing ones
     * with a zero, because a zero says "it happened and it was nil".
     */
    @Test
    fun tvMatchDetailSparse() = render("tv-1920-detail-sparse") {
        com.uobidah.madridlauncher.ui.theme.Tokens.install(
            java.io.File("/downloads/madrid-launcher/design/tokens.json").readText()
        )
        val raw = java.io.File("/downloads/match_stats.json").readText()
        val match = real.filter { it.status == "finished" }
            .map { it to com.uobidah.madridlauncher.data.StatsBook.parse(raw, com.uobidah.madridlauncher.data.StatsBook.key(it)).size }
            .filter { it.second in 1..7 }
            .minByOrNull { it.second }?.first
            ?: real.first()
        com.uobidah.madridlauncher.ui.screens.MatchDetailScreen(match)
    }

    /** A finished match the feed carries no stats rows for at all. */
    @Test
    fun tvMatchDetailNoStats() = render("tv-1920-detail-nostats") {
        com.uobidah.madridlauncher.ui.theme.Tokens.install(
            java.io.File("/downloads/madrid-launcher/design/tokens.json").readText()
        )
        val raw = java.io.File("/downloads/match_stats.json").readText()
        val match = real.firstOrNull {
            it.status == "finished" &&
                com.uobidah.madridlauncher.data.StatsBook.parse(raw, com.uobidah.madridlauncher.data.StatsBook.key(it)).isEmpty()
        } ?: real.first()
        com.uobidah.madridlauncher.ui.screens.MatchDetailScreen(match)
    }

    @Test
    fun tvHomeEmpty() = render("tv-1920-home-empty") {
        HomeScreen(apps = demoApps, mode = LauncherMode.REPLACEMENT_HOME)
    }

    /** Fills the panel on any aspect: 16:9, 4:3, 21:9 and a 4K surface. */
    @Test
    fun tvHomeFillsEveryAspect() {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HomeScreen(apps = demoApps, mode = LauncherMode.REPLACEMENT_HOME)
                }
            }
        }
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val sizes = listOf(
            "tv-fill-16x9" to (1920 to 1080),
            "tv-fill-4x3" to (1440 to 1080),
            "tv-fill-21x9" to (2520 to 1080),
            "tv-fill-4k" to (3840 to 2160),
            "tv-fill-phone2400" to (2400 to 1080),
        )
        for ((name, size) in sizes) {
            val bitmap = RenderHarness.capture(compose.activity.window.decorView, size.first, size.second)
            RenderHarness.assertRendered(bitmap, name)
            val file = RenderHarness.save(bitmap, name)
            println("HARNESS fill: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
        }
    }

    private fun render(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    content()
                }
            }
        }
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, name)
        val file = RenderHarness.save(bitmap, name)
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    private val demoApps = listOf(
        AppEntry("com.example.one", "شاهد"),
        AppEntry("com.example.two", "نتفليكس"),
        AppEntry("com.example.three", "يوتيوب"),
        AppEntry("com.example.four", "المتصفح"),
    )
}
