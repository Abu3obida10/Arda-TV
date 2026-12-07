package com.uobidah.madridlauncher.feature.prayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection

/**
 * Three cards, add-only. They draw; they decide nothing.
 *
 * The launcher lane owns when each one is on screen: the adhan card from
 * AdhanSchedule.isDue, the reminder from AdhkarWindows.isDue, and the weather card first thing
 * after boot. Every word comes from PrayerCardText, which is compiled and checked on a JVM;
 * these composables are the only part of the feature that has never been compiled here.
 *
 * The progress bar under the adhan sentence measures the card's own window: it starts empty at
 * showAt (ten minutes before the prayer) and is full at the prayer time.
 *
 * No card carries a source line. The drawings are flat, two or three colours from the card
 * palette, sized to the card's content height, and they never take space from the text.
 */

/** «اقتراب وقت صلاة المغرب بعد عشر دقايق», the mosque on the right, the clock on the left. */
@Composable
fun AdhanCard(
    text: AdhanCardText,
    modifier: Modifier = Modifier,
    colors: PrayerCardColors = PrayerCardNightColors,
    scale: PrayerCardScale = PrayerCardScale.One
) {
    val m = scale
    val shape = RoundedCornerShape(m.dp(PrayerCardSize.RADIUS))
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(
            modifier
                .width(m.dp(PrayerCardSize.WIDTH))
                .height(m.dp(PrayerCardSize.ADHAN_HEIGHT))
                .clip(shape)
                .background(colors.background)
                .border(m.dp(PrayerCardSize.BORDER), colors.border, shape)
                .padding(m.dp(PrayerCardSize.PADDING)),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PrayerDrawing(art = text.art, colors = colors, scale = m)
                BasicText(
                    text.sentence,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = m.dp(PrayerCardSize.GAP)),
                    style = TextStyle(
                        color = colors.text,
                        fontSize = m.sp(PrayerCardType.ADHAN_SENTENCE),
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Start
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Clip
                )
                BasicText(
                    text.clock,
                    style = TextStyle(
                        color = colors.accent,
                        fontSize = m.sp(PrayerCardType.ADHAN_CLOCK),
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Start
                    )
                )
            }
            // The bar spans the text column only, so the drawing keeps its own clear column.
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(start = m.dp(PrayerArtBox.WIDTH + PrayerCardSize.GAP))
                    .height(m.dp(PrayerCardSize.PROGRESS_HEIGHT))
                    .clip(RoundedCornerShape(m.dp(PrayerCardSize.PROGRESS_HEIGHT / 2f)))
                    .background(colors.track)
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(text.progress.coerceIn(0f, 1f))
                        .fillMaxSize()
                        .clip(RoundedCornerShape(m.dp(PrayerCardSize.PROGRESS_HEIGHT / 2f)))
                        .background(colors.accent)
                )
            }
        }
    }
}

/**
 * «وقت أذكار المساء» as a small gold line, one whole dhikr beside the drawing.
 *
 * The drawing keeps a column at the start of the card, vertically centred, and it is drawn to the
 * card's own height so it keeps the same visual weight as the card grows. The dhikr is the hero:
 * it wraps inside 55% of the card, one fixed alignment, and the card grows with it rather than
 * shrinking the type.
 */
@Composable
fun AdhkarReminderCard(
    text: AdhkarCardText,
    modifier: Modifier = Modifier,
    colors: PrayerCardColors = PrayerCardNightColors,
    scale: PrayerCardScale = PrayerCardScale.One
) {
    // The title is the whole card: one line, centred on the card rather than on the text column,
    // set to the largest size that still fits on that line (cap ADHKAR_TITLE_MAX). The height is
    // the adhan card's height unless the title needs more; the type never shrinks to fit the card.
    val m = scale
    val shape = RoundedCornerShape(m.dp(PrayerCardSize.RADIUS))
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val artHeight = PrayerCardSize.ADHKAR_HEIGHT - 2f * PrayerCardSize.PADDING
    val artWidth = artHeight * PrayerCardSize.ADHKAR_ART_ASPECT
    val centre = PrayerCardSize.WIDTH / 2f
    // Centred on the card, so the art column limits how wide the line may grow: each half of the
    // title gets the smaller of the two margins.
    val maxLineWidth = 2f * minOf(
        centre - PrayerCardSize.PADDING,
        PrayerCardSize.WIDTH - PrayerCardSize.PADDING - artWidth - PrayerCardSize.GAP - centre
    )
    var size = PrayerCardType.ADHKAR_TITLE_MAX
    val limitPx = with(density) { m.dp(maxLineWidth).toPx() }
    while (size > PrayerCardType.ADHKAR_TITLE_MIN) {
        val measured = measurer.measure(
            text = AnnotatedString(text.title),
            style = TextStyle(
                fontSize = m.sp(size),
                fontWeight = FontWeight.Bold
            ),
            maxLines = 1
        )
        if (measured.size.width <= limitPx) break
        size -= 1f
    }
    val lineHeight = size * PrayerCardType.ADHKAR_TITLE_LINE
    val cardHeight = maxOf(PrayerCardSize.ADHKAR_HEIGHT, lineHeight + 2f * PrayerCardSize.PADDING)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Box(
            modifier
                .width(m.dp(PrayerCardSize.WIDTH))
                .height(m.dp(cardHeight))
                .clip(shape)
                .background(colors.background)
                .border(m.dp(PrayerCardSize.BORDER), colors.border, shape)
                .padding(m.dp(PrayerCardSize.PADDING))
        ) {
            AdhkarDrawing(
                art = text.art,
                colors = colors,
                scale = m,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .height(m.dp(artHeight))
                    .aspectRatio(PrayerCardSize.ADHKAR_ART_ASPECT)
            )
            BasicText(
                text.title,
                modifier = Modifier
                    .align(Alignment.Center)
                    .fillMaxWidth(),
                style = TextStyle(
                    color = colors.accent,
                    fontSize = m.sp(size),
                    lineHeight = m.sp(lineHeight),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                ),
                maxLines = 1,
                overflow = TextOverflow.Clip
            )
        }
    }
}

/**
 * The weather card that should already be on screen when the device finishes booting: the sky
 * drawing and one sentence.
 *
 * A null [text] draws nothing at all: no dash, no zero, no guess, no sky.
 */
@Composable
fun BootWeatherCard(
    text: WeatherCardText?,
    modifier: Modifier = Modifier,
    colors: PrayerCardColors = PrayerCardNightColors,
    scale: PrayerCardScale = PrayerCardScale.One
) {
    if (text == null) return
    val m = scale
    val shape = RoundedCornerShape(m.dp(PrayerCardSize.RADIUS))
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Row(
            modifier
                .width(m.dp(PrayerCardSize.WEATHER_WIDTH))
                .height(m.dp(PrayerCardSize.WEATHER_HEIGHT))
                .clip(shape)
                .background(colors.background)
                .border(m.dp(PrayerCardSize.BORDER), colors.border, shape)
                .padding(m.dp(PrayerCardSize.PADDING)),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            SkyDrawing(sky = text.sky, colors = colors, scale = m)
            BasicText(
                text.sentence,
                style = TextStyle(
                    color = colors.text,
                    fontSize = m.sp(PrayerCardType.WEATHER_SENTENCE),
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Start
                ),
                maxLines = 2,
                overflow = TextOverflow.Clip
            )
        }
    }
}
