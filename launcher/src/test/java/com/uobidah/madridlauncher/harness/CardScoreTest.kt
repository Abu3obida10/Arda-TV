package com.uobidah.madridlauncher.harness

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.uobidah.madridlauncher.ui.sections.MatchCard
import com.uobidah.madridlauncher.ui.sections.MatchCardUi
import com.uobidah.madridlauncher.ui.theme.MadridLauncherTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The home match card at both score widths, side by side, on the TV surface:
 * a one-digit score and a two-digit score must leave the crests where they are.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class CardScoreTest {

    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun card(
        competition: String,
        state: String,
        home: String,
        away: String,
        homeScore: String?,
        awayScore: String?,
        score: String,
        whenLabel: String,
        homeScorers: List<String> = emptyList(),
        awayScorers: List<String> = emptyList(),
        live: Boolean = false,
    ) = MatchCardUi(
        competition = competition,
        stateLabel = state,
        homeName = home,
        awayName = away,
        homeColor = Color(0xFF1E5FA8),
        awayColor = Color(0xFFB3121F),
        score = score,
        homeScorers = homeScorers,
        awayScorers = awayScorers,
        broadcaster = "beIN 1 HD",
        commentator = "رؤوف خليف",
        isLive = live,
        whenLabel = whenLabel,
        homeScore = homeScore,
        awayScore = awayScore,
    )

    @Test
    fun bothScoreWidths() {
        compose.setContent {
            MadridLauncherTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Column(
                        Modifier.fillMaxSize().background(Color(0xFF080C17)).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            MatchCard(
                                card(
                                    "الدوري المصري", "النهاية", "الأهلي", "الزمالك",
                                    "4", "0", "4 - 0", "الأربعاء 2 ديسمبر · 20:00",
                                    listOf("إمام عاشور 12′", "وسام أبو علي 55′"),
                                ),
                                Modifier.width(598.dp).height(435.dp),
                            )
                            MatchCard(
                                card(
                                    "الدوري الإسباني", "مباشر", "ريال مدريد", "ريال سوسيداد",
                                    "10", "2", "10 - 2", "الأربعاء 2 ديسمبر · 22:00",
                                    listOf("فينيسيوس 23′", "بينغهام 50′", "أوزارتان 41′"),
                                    live = true,
                                ),
                                Modifier.width(598.dp).height(435.dp),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            MatchCard(
                                card(
                                    "الدوري الإنجليزي", "لم تبدأ", "مانشستر يونايتد", "نيوكاسل",
                                    null, null, "18:30", "الأربعاء 2 ديسمبر · 18:30",
                                ),
                                Modifier.width(598.dp).height(435.dp),
                            )
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val bitmap = RenderHarness.capture(compose.activity.window.decorView, 1920, 1080)
        RenderHarness.assertRendered(bitmap, "card-score-widths")
        val file = RenderHarness.save(bitmap, "card-score-widths")
        println("HARNESS screenshot: ${file.absolutePath} ${bitmap.width}x${bitmap.height}")
    }
}
