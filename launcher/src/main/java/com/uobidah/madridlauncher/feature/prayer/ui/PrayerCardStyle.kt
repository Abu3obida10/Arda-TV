package com.uobidah.madridlauncher.feature.prayer.ui

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Card colours. The values are the launcher's own paper and night palette, so a card dropped on
 * the home screen belongs to the same design system as the reader. Pass your own
 * [PrayerCardColors] if the launcher moves first; nothing here is hard-wired into the composables.
 */
@Immutable
data class PrayerCardColors(
    val background: Color,
    val border: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val track: Color
)

val PrayerCardNightColors = PrayerCardColors(
    background = Color(0xF20F1318),
    border = Color(0xFF2E3844),
    text = Color(0xFFEDE6D7),
    muted = Color(0xFF9B9284),
    accent = Color(0xFFD3AC6B),
    track = Color(0xFF232A33)
)

val PrayerCardPaperColors = PrayerCardColors(
    background = Color(0xF2F6EFE2),
    border = Color(0xFFD3C3A6),
    text = Color(0xFF1E1710),
    muted = Color(0xFF7C6A52),
    accent = Color(0xFF8B6A34),
    track = Color(0xFFE0D3BC)
)

/** Geometry in canvas units: the app composes on a 1080-unit-tall canvas. */
object PrayerCardSize {
    const val WIDTH = 960f
    const val ADHAN_HEIGHT = 176f
    const val WEATHER_WIDTH = 900f
    const val WEATHER_HEIGHT = 140f
    const val PADDING = 32f
    const val RADIUS = 24f
    const val BORDER = 2f
    const val PROGRESS_HEIGHT = 4f
    const val GAP = 10f
    /** The adhkar card is one line tall, the same height as the adhan card. */
    const val ADHKAR_HEIGHT = ADHAN_HEIGHT
    const val ADHKAR_ART_ASPECT = 1.6f
}

/** Type sizes in canvas units. Nothing below 17, per the launcher's rule. */
object PrayerCardType {
    const val ADHAN_SENTENCE = 30f
    const val ADHAN_CLOCK = 30f
    /** The adhkar title is set to the largest size that keeps it on one line, up to this cap. */
    const val ADHKAR_TITLE_MAX = 72f
    const val ADHKAR_TITLE_MIN = 24f
    const val ADHKAR_TITLE_LINE = 1.35f
    const val MATN = 28f
    const val LINE_HEIGHT_MATN = 1.6f
    const val WEATHER_SENTENCE = 30f
}

/**
 * One layout for every screen: the scale comes from the real height, so 1920x1080 and
 * 2560x1183 both fill the screen without a second variant. Inside a DesignSurface that has
 * already scaled the density this resolves to 1, which is the default.
 */
@Immutable
data class PrayerCardScale(val scale: Float) {

    fun dp(units: Float): Dp = (units * scale).dp

    fun sp(units: Float): TextUnit = (units * scale).sp

    companion object {
        const val CANVAS_HEIGHT = 1080f

        val One = PrayerCardScale(1f)

        fun of(widthDp: Float, heightDp: Float): PrayerCardScale {
            val height = if (heightDp > 0f) heightDp else CANVAS_HEIGHT
            return PrayerCardScale(height / CANVAS_HEIGHT)
        }
    }
}

@Composable
fun BoxWithConstraintsScope.rememberPrayerCardScale(): PrayerCardScale {
    val width = maxWidth.value
    val height = maxHeight.value
    return remember(width, height) { PrayerCardScale.of(width, height) }
}
