package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.ui.screens.DrawerScreen
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * «كل المباريات» with the served centre, rendered through the drawer screen rather
 * than the home screen, because the home screen carries the moving ticker and never
 * idles. The question this answers: do the cards print the channel and the
 * commentator the file actually carries, or the "not announced" line?
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class AllMatchesLiveRenderTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val matches by lazy {
        com.uobidah.madridlauncher.data.CrestBook.set(File("/downloads/team_crests.json").readText())
        com.uobidah.madridlauncher.data.MatchJson.matchList(File("/downloads/match_center.json").readText())
    }

    @Test
    fun allMatchesFromTheServedCentre() {
        println("HARNESS rows=${matches.size} withCommentator=${matches.count { !it.commentator.isNullOrBlank() }} withChannel=${matches.count { !it.broadcasters.isEmpty() }}")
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
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, "allmatches-live")
        val file = RenderHarness.save(bitmap, "allmatches-live")
        println("HARNESS screenshot: ${file.absolutePath}")
    }
}
