package com.uobidah.madridlauncher.feature.deen.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * A row that answers to both the D-pad and a finger.
 *
 * One [onClick] behind two paths: the centre/Enter key for the remote, and `clickable` for touch.
 * The focus ring is drawn here, not by `clickable`, so a TV screen looks the same as it did; the
 * ripple only ever shows under a finger. Every deen tile, chip, chapter row and back button goes
 * through this function, so a screen added later cannot be remote-only by accident.
 */
@Composable
fun TvRow(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null,
    onFocus: (Boolean) -> Unit = {},
    content: @Composable (focused: Boolean) -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val focusModifier = if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier
    Box(
        modifier
            .then(focusModifier)
            .onFocusChanged { state ->
                val now = state.isFocused
                if (now != focused) {
                    focused = now
                    onFocus(now)
                }
            }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.DirectionCenter || event.key == Key.Enter)
                ) {
                    onClick()
                    true
                } else {
                    false
                }
            }
            .focusable()
            // الريموت بيدوس Enter واللمس بيدوس بإصبعه — نفس الفعل، مسارين على نفس المربع.
            .clickable { onClick() }
    ) {
        content(focused)
    }
}

/**
 * قلب الصفحات باللمس في القارئين (المصحف والأذكار): نفس اتجاه الريموت.
 * الصفحة التالية على الشمال لأن الكتاب عربي — نفس ما يقوله [DeenPaging.NEXT_KEY].
 */
@Composable
fun rememberDeenPageTaps(
    onNext: () -> Unit,
    onPrevious: () -> Unit
): Modifier {
    val next by rememberUpdatedState(onNext)
    val previous by rememberUpdatedState(onPrevious)
    return Modifier.pointerInput(Unit) {
        detectTapGestures { offset ->
            when {
                offset.x < size.width / 3f -> next()
                offset.x > size.width * 2f / 3f -> previous()
            }
        }
    }
}

/** Sends D-pad focus to a row once the screen is composed. */
@Composable
fun RequestFocusOnStart(focusRequester: FocusRequester) {
    LaunchedEffect(focusRequester) {
        runCatching { focusRequester.requestFocus() }
    }
}

@Composable
fun DeenChip(
    label: String,
    selected: Boolean,
    metrics: DeenMetrics,
    colors: DeenColors,
    fontFamily: FontFamily,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(metrics.dp(26f))
    TvRow(onClick = onClick, modifier = modifier.height(metrics.dp(52f))) { focused ->
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .background(
                    color = if (selected) colors.chipSelectedBackground else Color.Transparent,
                    shape = shape
                )
                .border(
                    width = metrics.dp(if (focused) 3f else 1.5f),
                    color = when {
                        focused -> colors.focusRing
                        selected -> colors.chipSelectedBackground
                        else -> colors.chipOutline
                    },
                    shape = shape
                )
                .padding(horizontal = metrics.dp(22f)),
            contentAlignment = Alignment.Center
        ) {
            BasicText(
                text = label,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = metrics.sp(DeenType.META),
                    color = if (selected) colors.chipSelectedText else colors.text
                )
            )
        }
    }
}

@Composable
fun DeenBadge(
    label: String,
    metrics: DeenMetrics,
    colors: DeenColors,
    fontFamily: FontFamily
) {
    Box(
        modifier = Modifier
            .background(colors.badgeBackground, RoundedCornerShape(metrics.dp(18f)))
            .padding(horizontal = metrics.dp(16f), vertical = metrics.dp(7f))
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = fontFamily,
                fontSize = metrics.sp(DeenType.META),
                color = colors.accent
            )
        )
    }
}

/** A chevron drawn rather than typed, so it cannot mirror itself in an RTL layout. */
@Composable
fun DeenChevron(
    color: Color,
    size: androidx.compose.ui.unit.Dp,
    stroke: androidx.compose.ui.unit.Dp
) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val line = stroke.toPx()
        drawLine(
            color = color,
            start = Offset(w * 0.16f, h * 0.12f),
            end = Offset(w * 0.72f, h * 0.5f),
            strokeWidth = line,
            cap = StrokeCap.Round
        )
        drawLine(
            color = color,
            start = Offset(w * 0.16f, h * 0.88f),
            end = Offset(w * 0.72f, h * 0.5f),
            strokeWidth = line,
            cap = StrokeCap.Round
        )
    }
}

@Composable
fun DeenBackButton(
    metrics: DeenMetrics,
    colors: DeenColors,
    onBack: () -> Unit
) {
    val shape = RoundedCornerShape(metrics.dp(28f))
    TvRow(onClick = onBack, modifier = Modifier.size(metrics.dp(56f))) { focused ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (focused) colors.rowFocusedBackground else Color.Transparent, shape)
                .border(metrics.dp(if (focused) 3f else 0f), colors.focusRing, shape),
            contentAlignment = Alignment.Center
        ) {
            DeenChevron(color = colors.text, size = metrics.dp(24f), stroke = metrics.dp(3f))
        }
    }
}

/** Screen title, sub-line, and the way back. */
@Composable
fun DeenHeader(
    title: String,
    subtitle: String?,
    metrics: DeenMetrics,
    colors: DeenColors,
    fontFamily: FontFamily,
    onBack: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(metrics.dp(16f))
    ) {
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = title,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = metrics.sp(DeenType.SCREEN_TITLE),
                    fontWeight = FontWeight.Bold,
                    color = colors.text
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrEmpty()) {
                Spacer(Modifier.height(metrics.dp(6f)))
                BasicText(
                    text = subtitle,
                    style = TextStyle(
                        fontFamily = fontFamily,
                        fontSize = metrics.sp(DeenType.META),
                        color = colors.muted
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        DeenBackButton(metrics = metrics, colors = colors, onBack = onBack)
    }
}

@Composable
fun DeenDivider(metrics: DeenMetrics, colors: DeenColors) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(metrics.dp(1f))
            .background(colors.divider)
    )
}

/** The attribution line at the foot of every screen in this section. */
@Composable
fun DeenSourceLine(
    text: AnnotatedString,
    metrics: DeenMetrics,
    colors: DeenColors,
    fontFamily: FontFamily
) {
    BasicText(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        style = TextStyle(
            fontFamily = fontFamily,
            fontSize = metrics.sp(DeenType.FOOTER),
            color = colors.muted
        ),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
    )
}

/** A titled empty state. Never a blank box, never a spinner that does not resolve. */
@Composable
fun DeenEmptyState(
    title: String,
    subtitle: String?,
    metrics: DeenMetrics,
    colors: DeenColors,
    fontFamily: FontFamily,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize().padding(metrics.dp(32f)),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                fontFamily = fontFamily,
                fontSize = metrics.sp(DeenType.CHAPTER_HEADER),
                fontWeight = FontWeight.Bold,
                color = colors.text
            )
        )
        if (!subtitle.isNullOrEmpty()) {
            Spacer(Modifier.height(metrics.dp(12f)))
            BasicText(
                text = subtitle,
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = metrics.sp(DeenType.META),
                    color = colors.muted
                )
            )
        }
    }
}

/**
 * The one thing this section draws while an asset is being parsed. A blank screen is not a state:
 * on a 1 GB box the Quran asset takes a moment, and an empty surface reads as a dead screen.
 */
@Composable
fun DeenLoadingState(
    metrics: DeenMetrics,
    colors: DeenColors,
    fontFamily: FontFamily
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        BasicText(
            text = "بيتفتح…",
            style = TextStyle(
                fontFamily = fontFamily,
                fontSize = metrics.sp(DeenType.META),
                color = colors.muted
            )
        )
    }
}

/**
 * Font and theme controls. They live on the index screens, because the page reader carries no
 * chrome but its footer; the choice is stored through [DeenReaderPreferences].
 */
@Composable
fun DeenReaderControls(
    ui: DeenReaderUiState,
    metrics: DeenMetrics,
    modifier: Modifier = Modifier
) {
    val colors = ui.colors
    val fontFamily = ui.fontFamily
    // Two rows, not one: a control that runs off the edge of the reading column is a control
    // nobody can reach, and the launcher runs at more than one resolution.
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(metrics.dp(10f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.dp(10f))
        ) {
            BasicText(
                text = "الخط",
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = metrics.sp(DeenType.FOOTER),
                    color = colors.muted
                )
            )
            ui.catalog.forEach { font ->
                DeenChip(
                    label = font.label,
                    selected = font.id == ui.fontId,
                    metrics = metrics,
                    colors = colors,
                    fontFamily = font.family,
                    onClick = { ui.selectFont(font.id) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(metrics.dp(10f))
        ) {
            BasicText(
                text = "الوضع",
                style = TextStyle(
                    fontFamily = fontFamily,
                    fontSize = metrics.sp(DeenType.FOOTER),
                    color = colors.muted
                )
            )
            DeenThemeMode.values().forEach { mode ->
                DeenChip(
                    label = mode.arabicLabel,
                    selected = mode == ui.mode,
                    metrics = metrics,
                    colors = colors,
                    fontFamily = fontFamily,
                    onClick = { ui.selectMode(mode) }
                )
            }
        }
    }
}
