package com.uobidah.madridlauncher.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.wrapContentWidth
import android.os.SystemClock
import com.uobidah.madridlauncher.data.TickerClock
import com.uobidah.madridlauncher.data.TickerLine
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.LiveRed
import com.uobidah.madridlauncher.ui.theme.NavyCardAlt
import com.uobidah.madridlauncher.ui.theme.NavyDeep
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary

@Composable
fun VerseBar(verse: String, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(NavyCardAlt)) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.clip(RoundedCornerShape(8.dp)).background(Gold).padding(horizontal = 12.dp, vertical = 4.dp),
            ) {
                Text("آية", color = NavyDeep, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(16.dp))
            Text(verse, color = TextPrimary, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * One strip, two kinds of line. Headlines travel, because there is a list and the
 * strip shows it in order. A status sentence - the feed has not arrived, here is
 * when it last did - stands still and is drawn once, centred: tiling a sentence
 * to fill the width printed it twice side by side, which read as a bug.
 */
@Composable
fun NewsTicker(headlines: String, modifier: Modifier = Modifier, still: Boolean = false) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(NavyCardAlt.copy(alpha = 0.6f))) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.clip(RoundedCornerShape(6.dp)).background(LiveRed).padding(horizontal = 10.dp, vertical = 3.dp),
            ) {
                Text("عاجل", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(14.dp))
            if (still) {
                Text(
                    headlines,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).fillMaxHeight().wrapContentHeight(Alignment.CenterVertically),
                )
            } else {
                Marquee(headlines, Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

/**
 * One line moving continuously across the width it is given.
 *
 * The position is read from [TickerClock] inside the layer's draw lambda, so a
 * frame changes a transform and nothing else: no recomposition, no layout pass,
 * no string built and no list walked per frame. The text is shaped once when the
 * headlines change, and the same layer is translated after that.
 *
 * The line is laid out twice, one copy behind the other, so it never shows a gap
 * where it wraps.
 */
@Composable
private fun Marquee(text: String, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val gap = 72.dp
    // Width of one copy plus its gap: the distance after which the second copy
    // stands exactly where the first one started.
    var periodPx by remember { mutableFloatStateOf(0f) }
    val offset = remember { mutableFloatStateOf(0f) }
    val speedPxPerSec = with(density) { TickerClock.SPEED_DP_PER_SEC * this.density }

    LaunchedEffect(periodPx, speedPxPerSec) {
        if (periodPx <= 0f) return@LaunchedEffect
        while (true) {
            withFrameNanos {
                // Wall clock, not frame count: this is what keeps the line moving
                // while he is on another screen.
                val elapsed = TickerLine.phaseMs(TickerClock.nowMs() - TickerClock.anchorMs)
                offset.floatValue = TickerClock.offsetPx(elapsed, periodPx, speedPxPerSec)
            }
        }
    }

    val style = androidx.compose.ui.text.TextStyle(
        color = TextPrimary,
        fontSize = 15.sp,
    )
    Box(modifier.clipToBounds()) {
        Row(
            Modifier
                .wrapContentWidth(Alignment.Start)
                .graphicsLayer {
                    // Read in the draw phase only, which is why a frame costs a
                    // transform rather than a layout.
                    translationX = if (rtl) offset.floatValue else -offset.floatValue
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                style = style,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.onSizeChanged { size ->
                    periodPx = size.width + with(density) { gap.toPx() }
                },
            )
            Spacer(Modifier.width(gap))
            Text(text = text, style = style, maxLines = 1, softWrap = false)
            Spacer(Modifier.width(gap))
        }
    }
}

@Composable
fun FooterBar(version: String, connection: String, lastUpdated: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text("Madrid TV $version", color = TextSecondary, fontSize = 15.sp)
        Spacer(Modifier.width(10.dp))
        Text("·", color = TextSecondary, fontSize = 15.sp)
        Spacer(Modifier.width(10.dp))
        Text(connection, color = TextSecondary, fontSize = 15.sp)
        Spacer(Modifier.width(10.dp))
        Text("·", color = TextSecondary, fontSize = 15.sp)
        Spacer(Modifier.width(10.dp))
        Text(lastUpdated, color = TextSecondary, fontSize = 15.sp)
    }
}
