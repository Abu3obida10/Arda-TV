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
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.ui.screens.SettingsScreen
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import com.uobidah.madridlauncher.ui.theme.NavyDeep
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** الإعدادات: the page that now ends with المصادر. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class SettingsDumpTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(RuntimeEnvironment.getApplication())
    }

    @Test
    fun settingsPage() {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Box(Modifier.fillMaxSize().background(NavyDeep)) {
                        SettingsScreen(Modifier.fillMaxSize())
                    }
                }
            }
        }
        repeat(30) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle()
            Thread.sleep(40)
        }
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        val file = RenderHarness.save(bitmap, "screen-settings")
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }
}
