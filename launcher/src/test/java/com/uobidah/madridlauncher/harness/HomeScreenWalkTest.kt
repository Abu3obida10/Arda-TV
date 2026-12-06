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
import com.uobidah.madridlauncher.ui.Overlay
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Walks every state of the launcher shell and fails on a crash or an empty render.
 * Each state leaves a 1920x1080 PNG behind.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class HomeScreenWalkTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun homeReplacementMode() = render("01-home-replacement") {
        HomeScreen(apps = demoApps, mode = LauncherMode.REPLACEMENT_HOME)
    }

    @Test
    fun homeCompanionMode() = render("02-home-companion") {
        HomeScreen(apps = demoApps, mode = LauncherMode.COMPANION_APP)
    }

    @Test
    fun drawerOpen() = render("03-drawer") {
        HomeScreen(apps = demoApps, initialOverlay = Overlay.DRAWER)
    }

    @Test
    fun appGrid() = render("04-app-grid") {
        HomeScreen(apps = demoApps, initialOverlay = Overlay.APPS)
    }

    @Test
    fun appGridEmpty() = render("05-app-grid-empty") {
        HomeScreen(apps = emptyList(), initialOverlay = Overlay.APPS)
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
        val bitmap = RenderHarness.capture(compose.activity.window.decorView)
        RenderHarness.assertRendered(bitmap, name)
        val file = RenderHarness.save(bitmap, name)
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }

    private val demoApps = listOf(
        AppEntry("com.example.one", "شاهد"),
        AppEntry("com.example.two", "نتفليكس"),
        AppEntry("com.example.three", "يوتيوب"),
        AppEntry("com.example.four", "المتصفح"),
        AppEntry("com.example.five", "الملفات"),
        AppEntry("com.example.six", "موسيقى"),
        AppEntry("com.example.seven", "الإعدادات"),
    )
}
