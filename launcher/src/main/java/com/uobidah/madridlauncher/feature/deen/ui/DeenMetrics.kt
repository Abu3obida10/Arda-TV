package com.uobidah.madridlauncher.feature.deen.ui

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The app composes on a 1080-unit-tall canvas; every size in the spec is in those units.
 *
 * A 1920x1080 window is 1920 units wide, a 2560x1183 window is 2337 units wide. Deriving the
 * scale from the real height means one layout fills any screen without a second variant, and it
 * stays correct inside a DesignSurface that has already scaled the density, where it resolves to
 * a scale of 1.
 */
@Immutable
data class DeenMetrics(val scale: Float, val canvasWidth: Float) {

    fun dp(units: Float): Dp = (units * scale).dp

    fun sp(units: Float): TextUnit = (units * scale).sp

    /** The reading column: min(0.72 x canvas width, 1400) units, centred. */
    // The screen's full width, with a small inset so text never touches the edge.
    // A narrow column in the middle of a 1920 screen is dead space either side,
    // which is what he named: «كبر المساحه خلي كل حاجه تبقى من الشاشه».
    val readingColumn: Dp get() = dp(canvasWidth * 0.94f)

    companion object {
        const val CANVAS_HEIGHT = 1080f

        fun of(widthDp: Float, heightDp: Float): DeenMetrics {
            val height = if (heightDp > 0f) heightDp else CANVAS_HEIGHT
            val scale = height / CANVAS_HEIGHT
            return DeenMetrics(scale = scale, canvasWidth = widthDp / scale)
        }
    }
}

@Composable
fun BoxWithConstraintsScope.rememberDeenMetrics(): DeenMetrics {
    val width = maxWidth.value
    val height = maxHeight.value
    return remember(width, height) { DeenMetrics.of(width, height) }
}
