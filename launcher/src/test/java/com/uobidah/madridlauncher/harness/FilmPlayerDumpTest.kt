package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.feature.player.FilmPlayerScreen
import com.uobidah.madridlauncher.feature.player.FilmPlayerUiState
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

/**
 * مشغل الأفلام — نفس بيانات الرندر (2:37:30 من 3:24:13) عشان المقارنة تبقى
 * على نفس الحالة. المقبض والتعبئة بيتحسبوا من النسبة، مش من أرقام مكتوبة.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class FilmPlayerDumpTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(RuntimeEnvironment.getApplication())
    }

    @Test
    fun filmPlayer() {
        val state = FilmPlayerUiState(
            title = "الفيلم الأزرق 2",
            rating = "7.6",
            genres = listOf("إثارة", "دراما"),
            ageRating = "19+",
            quality = "4K",
            positionMs = 2L * 3600_000 + 37 * 60_000 + 30_000,
            durationMs = 3L * 3600_000 + 24 * 60_000 + 13_000,
            isPlaying = true,
            qualityLabel = "1080",
            audioLabel = "عربي",
            subtitlesOn = false,
        )
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    FilmPlayerScreen(state = state, modifier = Modifier.fillMaxSize())
                }
            }
        }
        repeat(30) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.waitForIdle()
            Thread.sleep(40)
        }
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        val file = RenderHarness.save(bitmap, "screen-film-player")
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }
}
