package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.feature.deen.ui.AdhkarSection
import com.uobidah.madridlauncher.feature.deen.ui.DeenReaderPreferences
import com.uobidah.madridlauncher.feature.deen.ui.DeenThemeMode
import com.uobidah.madridlauncher.feature.deen.ui.QuranSection
import com.uobidah.madridlauncher.ui.screens.SettingsScreen
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders of the deen screens and إعدادات at the TV's own size.
 *
 * These are Robolectric renders at 1920x1080 with the real assets loaded: the
 * app's real composables, fonts and data, drawn by the same layout engine the
 * TV uses, but not on the device. The device's own shaping and the remote's
 * focus behaviour are not covered here.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class DeenDumpTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(
            org.robolectric.RuntimeEnvironment.getApplication(),
        )
    }

    /** The reader loads its assets off the main thread; give it time to land. */
    private fun settle() {
        repeat(60) {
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

    private fun prefs(mode: DeenThemeMode) = object : DeenReaderPreferences {
        private var font = "amiri_quran"
        private var m = mode
        private var page = false
        override fun fontId(): String = font
        override fun setFontId(fontId: String) { font = fontId }
        override fun themeMode(): DeenThemeMode = m
        override fun setThemeMode(mode: DeenThemeMode) { m = mode }
        override fun showPageNumber(): Boolean = page
        override fun setShowPageNumber(show: Boolean) { page = show }
    }

    @Test
    fun quranIndex() {
        compose.setContent {
            MadridLauncherTheme { QuranSection(onExit = {}) }
        }
        dump("deen-quran-index")
    }

    private fun page(number: Int, mode: DeenThemeMode, name: String) {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    QuranSection(onExit = {}, preferences = prefs(mode), initialPage = number)
                }
            }
        }
        dump(name)
    }

    @Test fun page1Paper() = page(1, DeenThemeMode.PAPER, "deen-page1-paper")
    @Test fun page2Paper() = page(2, DeenThemeMode.PAPER, "deen-page2-paper")
    @Test fun page552Paper() = page(552, DeenThemeMode.PAPER, "deen-page552-paper")
    @Test fun page1Night() = page(1, DeenThemeMode.NIGHT, "deen-page1-night")
    @Test fun page2Night() = page(2, DeenThemeMode.NIGHT, "deen-page2-night")
    @Test fun page552Night() = page(552, DeenThemeMode.NIGHT, "deen-page552-night")

    @Test
    fun adhkarIndex() {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    AdhkarSection(initialOccasionId = null, onExit = {}, preferences = prefs(DeenThemeMode.PAPER))
                }
            }
        }
        dump("deen-adhkar-index")
    }

    @Test
    fun adhkarMorning() {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    AdhkarSection(
                        initialOccasionId = "morning_evening",
                        onExit = {},
                        preferences = prefs(DeenThemeMode.PAPER),
                    )
                }
            }
        }
        dump("deen-adhkar-morning")
    }

    /**
     * إعدادات as it is actually reached: inside the drawer screen, which is
     * what supplies the page padding and the back button. Rendering the screen
     * alone shows a page that never appears in the app.
     */
    @Test
    fun settingsInDrawer() {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    com.uobidah.madridlauncher.ui.screens.DrawerScreen(
                        title = "الإعدادات",
                        matches = emptyList(),
                        detail = null,
                        onOpenMatch = {},
                        onBack = {},
                        modifier = androidx.compose.ui.Modifier.fillMaxSize(),
                    )
                }
            }
        }
        dump("dump-settings-drawer")
    }

    @Test
    fun settings() {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    SettingsScreen(androidx.compose.ui.Modifier.fillMaxSize())
                }
            }
        }
        dump("dump-settings")
    }
}
