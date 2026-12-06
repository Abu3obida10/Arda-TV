package com.uobidah.madridlauncher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * The launcher fills whatever window it is given. The design canvas is 1080
 * units tall and as wide as the window's aspect makes it, scaled by height, so
 * there is never a black bar and nothing is cropped.
 */
@Composable
fun DesignSurface(
    modifier: Modifier = Modifier,
    designWidth: Int = 1920,
    designHeight: Int = 1080,
    content: @Composable () -> Unit,
) {
    // The launcher fills whatever window it is given. Instead of drawing at a
    // fixed size and scaling the result, the composition is given a density
    // that makes 1080 design units exactly as tall as the window, and a canvas
    // as wide as the window's own aspect makes it. Nothing is letterboxed and
    // nothing is cropped; on a 16:9 panel the canvas is exactly 1920x1080, so
    // the approved design is unchanged pixel for pixel.
    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val wPx = with(density) { maxWidth.toPx() }
        val hPx = with(density) { maxHeight.toPx() }
        val designDensity = if (hPx.isFinite() && hPx > 0f) hPx / designHeight else density.density
        val canvasWidth = if (wPx.isFinite() && wPx > 0f) wPx / designDensity else designWidth.toFloat()
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.ui.platform.LocalDensity provides
                androidx.compose.ui.unit.Density(designDensity, density.fontScale),
        ) {
            Box(Modifier.requiredSize(canvasWidth.dp, designHeight.dp)) { content() }
        }
    }
}
