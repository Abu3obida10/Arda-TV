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
    // The launcher is drawn on a design canvas 1080 units tall and as wide as
    // the window really is, then scaled by height alone. That is what fills the
    // panel edge to edge: no letterbox, no black bars, and nothing cut off,
    // because the canvas takes the window's own aspect instead of forcing 16:9.
    // On a 16:9 TV the canvas is exactly 1920x1080, so the approved design is
    // unchanged pixel for pixel.
    BoxWithConstraints(modifier.fillMaxSize()) {
        val scale = maxHeight.value / designHeight
        val canvasWidth = maxWidth.value / scale
        Box(
            Modifier
                .requiredSize(canvasWidth.dp, designHeight.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    transformOrigin = TransformOrigin(0f, 0f)
                },
        ) {
            content()
        }
    }
}
