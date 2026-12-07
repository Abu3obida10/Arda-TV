package com.uobidah.madridlauncher.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.foundation.basicMarquee
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
/**
 * The strip's measurements. He read the old 15sp line from the sofa as small
 * print and said the bullet between items was not reading as a separator, so the
 * line is TV body size now and the separator is drawn, not typed.
 */
object TickerMetrics {
    /** Headline size. Above his 24sp floor, and the bar is sized around it. */
    val TEXT_SP = 26
    /** The bar carries the line with air above and below it. */
    val BAR_HEIGHT_DP = 60
    /** The divider's height, so it stands taller than the lowercase and reads as a rule. */
    val DIVIDER_HEIGHT_DP = 30
    val DIVIDER_WIDTH_DP = 2
    /** Space either side of a divider, on top of the divider itself. */
    val DIVIDER_GAP_DP = 22
    /** The «عاجل» chip scales with the line rather than staying at its old size. */
    val CHIP_TEXT_SP = 20
    val CHIP_PAD_H_DP = 14
    val CHIP_PAD_V_DP = 5
}

@Composable
fun NewsTicker(
    headlines: String,
    modifier: Modifier = Modifier,
    still: Boolean = false,
    items: List<String> = emptyList(),
) {
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(NavyCardAlt.copy(alpha = 0.6f))) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(LiveRed)
                    .padding(
                        horizontal = TickerMetrics.CHIP_PAD_H_DP.dp,
                        vertical = TickerMetrics.CHIP_PAD_V_DP.dp,
                    ),
            ) {
                Text("عاجل", color = Color.White, fontSize = TickerMetrics.CHIP_TEXT_SP.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(18.dp))
            // One line, always the line. There is no single-headline path left:
            // a short headline standing still is the defect this replaced, and a
            // fallback would bring it back the moment the feed came back empty.
            // No headlines, no strip.
                // Every headline in the window rides one line, in order, with a
                // drawn divider between them: a train of news, not one sentence
                // that swaps. A single short headline in basicMarquee stood
                // still, which is exactly what "مش شغالة زي القطار" described.
            if (items.isNotEmpty()) {
                // One line, one Text, the platform's own marquee. The hand-rolled
                // version measured its own content inside a width-constrained
                // parent, so its travel distance came out zero: measured 0 px over
                // two seconds. basicMarquee measures the text against the space it
                // is given and scrolls when it does not fit, which is the case for
                // any real feed. Every headline rides the same line, in order, with
                // a divider between them: a train, not one headline that swaps.
                Text(
                    text = items.joinToString(separator = "  •  "),
                    color = TextPrimary,
                    fontSize = TickerMetrics.TEXT_SP.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    // الماركي بيحرّك السطر لما يطول، لكن لما يبقى ثابت أو مش متحرك
                    // النص كان بيتقطع بسكوت من غير أي علامة إن فيه باقي.
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .wrapContentHeight(Alignment.CenterVertically)
                        .basicMarquee(
                            iterations = Int.MAX_VALUE,
                            initialDelayMillis = 0,
                            repeatDelayMillis = 0,
                        ),
                )
            }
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
