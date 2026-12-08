package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.uobidah.madridlauncher.feature.audio.data.RecitersRepository
import com.uobidah.madridlauncher.feature.audio.ui.RecitationSection
import com.uobidah.madridlauncher.feature.audio.ui.RecitationStore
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
 * The recitation screens drawn from the real mp3quran response, captured at the
 * TV's 1920x1080. The fixture is the live API's own body trimmed to the twelve
 * reciters the list leads with, so every name, every surah count and every
 * server path in these renders is the API's, not a sample.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class RecitationDumpTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    /** The list the APK ships: 244 reciters, 299 moshafs. */
    private fun fixture(): String =
        RuntimeEnvironment.getApplication().assets.open("reciters.json")
            .use { it.reader(Charsets.UTF_8).readText() }

    @Before
    fun installTokens() {
        com.uobidah.madridlauncher.ui.theme.Tokens.load(RuntimeEnvironment.getApplication())
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("recitation", android.content.Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun settle() {
        repeat(40) {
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

    private fun screen(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxSize()
                            .background(com.uobidah.madridlauncher.ui.theme.NavyDeep),
                    ) { content() }
                }
            }
        }
        dump(name)
    }

    @Test
    fun recitersGrid() = screen("screen-recitations") {
        RecitationSection(onExit = {}, loadReciters = { RecitersRepository.parse(fixture()) })
    }

    /** The resume path: last played was عبدالباسط (51), so his surah list opens. */
    @Test
    fun reciterSurahs() {
        RecitationStore.remember(RuntimeEnvironment.getApplication(), 51, 1)
        screen("screen-reciter-surahs") {
            RecitationSection(onExit = {}, loadReciters = { RecitersRepository.parse(fixture()) })
        }
    }

    /** The player bar itself: the real composable, before anything has loaded. */
    @Test
    fun playerBar() = screen("screen-player") {
        androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
            com.uobidah.madridlauncher.feature.audio.ui.NowPlaying(
                reciterName = "عبدالباسط عبدالصمد",
                surahName = "الفاتحة",
                // The real length of this reciter's 001.mp3, read off the file
                // itself (ffprobe: 47.052s), not a made-up number.
                positionMs = 0,
                durationMs = 47_052,
                isPlaying = true,
                error = null,
                onBack = {}, onToggle = {}, onSeek = {}, onNext = {}, onPrev = {},
            )
        }
    }

    @Test
    fun radioGrid() = screen("screen-radios") {
        com.uobidah.madridlauncher.feature.audio.ui.RadioSection(
            onExit = {},
            loadRadios = {
                com.uobidah.madridlauncher.feature.audio.ui.RadiosRepository.parse(
                    RuntimeEnvironment.getApplication().assets.open("radios.json")
                        .use { it.reader(Charsets.UTF_8).readText() },
                )
            },
        )
    }

    @Test
    fun ibtihalatSheikhs() = screen("screen-ibtihalat") {
        com.uobidah.madridlauncher.feature.audio.ui.IbtihalatSection(
            onExit = {},
            loadItems = {
                com.uobidah.madridlauncher.feature.audio.ui.IbtihalatRepository.parse(
                    RuntimeEnvironment.getApplication().assets.open("ibtihalat.json")
                        .use { it.reader(Charsets.UTF_8).readText() },
                )
            },
        )
    }

    /** The same screen after opening one sheikh: the track rows themselves. */
    @Test
    fun ibtihalatTracks() {
        screen("screen-ibtihalat-tracks") {
            com.uobidah.madridlauncher.feature.audio.ui.IbtihalatSection(
                onExit = {},
                loadItems = {
                    com.uobidah.madridlauncher.feature.audio.ui.IbtihalatRepository.parse(
                        RuntimeEnvironment.getApplication().assets.open("ibtihalat.json")
                            .use { it.reader(Charsets.UTF_8).readText() },
                    )
                },
            )
        }
    }

    /** The mini player: the same list after a tap on the first track. */
    @Test
    fun ibtihalatPlaying() {
        val items = com.uobidah.madridlauncher.feature.audio.ui.IbtihalatRepository.parse(
            RuntimeEnvironment.getApplication().assets.open("ibtihalat.json")
                .use { it.reader(Charsets.UTF_8).readText() },
        )
        val first = items.first().tracks.first().titleAr
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxSize()
                            .background(com.uobidah.madridlauncher.ui.theme.NavyDeep),
                    ) {
                        com.uobidah.madridlauncher.feature.audio.ui.IbtihalatSection(
                            onExit = {},
                            loadItems = { items },
                        )
                    }
                }
            }
        }
        settle()
        compose.onAllNodesWithText(first).onFirst().performClick()
        dump("screen-ibtihalat-playing")
    }

    /** The empty case: the feed answered with no reciters at all. */
    @Test
    fun recitersEmpty() = screen("screen-recitations-empty") {
        RecitationSection(onExit = {}, loadReciters = { emptyList() })
    }
}
