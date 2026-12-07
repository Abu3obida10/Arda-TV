package com.uobidah.madridlauncher.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.uobidah.madridlauncher.ui.theme.CardLight
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.NavyBorder
import com.uobidah.madridlauncher.ui.theme.NavyCard

/**
 * The one focus treatment for the whole launcher: a gold ring plus a small
 * scale, exactly like the selected satellite row and the booster buttons in
 * the user's design screenshots.
 */
@Composable
fun FocusableBox(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    background: Color = NavyCard,
    /** Card surfaces that are a gradient pass one here; it wins over [background]. */
    brush: Brush? = null,
    /** Drawn instead of [brush] while focused (the approved render's warm card). */
    focusBrush: Brush? = null,
    /** Render harness only: draw the focused state without a real focus event. */
    forceFocused: Boolean = false,
    borderColor: Color = NavyBorder,
    focusBorderColor: Color = Gold,
    focusedScale: Float = 1.03f,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    var focused by remember { mutableStateOf(forceFocused) }
    val scale by animateFloatAsState(
        targetValue = if (focused) focusedScale else 1f,
        label = "focusScale",
    )
    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (focused && focusBrush != null) focusBrush else (brush ?: SolidColor(background)))
            .border(
                width = if (focused) 3.dp else 1.dp,
                color = if (focused) focusBorderColor else borderColor,
                shape = shape,
            )
            .onFocusChanged { focused = it.isFocused || forceFocused }
            .focusable()
            .let { if (onClick != null) it.clickable { onClick() } else it },
        content = content,
    )
}

/** Near-white card used by the home screen (match card, prayer row, weather). */
@Composable
fun LightCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    FocusableBox(
        modifier = modifier,
        background = CardLight,
        borderColor = CardLight,
        onClick = onClick,
    ) {
        Column(Modifier.fillMaxSize().padding(18.dp), content = content)
    }
}

/** Dark card used by the channels list, upcoming matches and the ticker. */
@Composable
fun DarkCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    FocusableBox(
        modifier = modifier,
        background = NavyCard,
        borderColor = NavyBorder,
        onClick = onClick,
    ) {
        Column(Modifier.fillMaxSize().padding(16.dp), content = content)
    }
}
