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
 * The launcher is drawn once in a fixed 1920x1080 design space and then scaled
 * uniformly to whatever window it is on, letterboxed and centred.
 *
 * This is the guarantee the owner asked for: the three-card row, the clock, the
 * prayer and weather pair, the quick tiles and the ticker keep their exact
 * proportions on a phone in landscape, on a tablet and on the TV, and nothing
 * can overlap or clip because no breakpoint is involved - the whole picture is
 * one picture, shrunk.
 */
@Composable
fun DesignSurface(
    modifier: Modifier = Modifier,
    designWidth: Int = 1920,
    designHeight: Int = 1080,
    content: @Composable () -> Unit,
) {
    // Black bars: the letterbox is not part of the design.
    BoxWithConstraints(modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color.Black)) {
        val w = maxWidth.value
        val h = maxHeight.value
        val scale = minOf(w / designWidth, h / designHeight)
        // An outer box of exactly the scaled size is centred in the window both
        // ways; the full-size design box is centred inside it and scaled about
        // its centre, so equal bars fall on both sides.
        Box(
            Modifier.align(Alignment.Center).requiredSize((designWidth * scale).dp, (designHeight * scale).dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .requiredSize(designWidth.dp, designHeight.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = TransformOrigin.Center
                    },
            ) {
                content()
            }
        }
    }
}
