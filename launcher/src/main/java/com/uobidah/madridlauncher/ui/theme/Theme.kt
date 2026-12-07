package com.uobidah.madridlauncher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle

private val LauncherColors = darkColorScheme(
    primary = Gold,
    onPrimary = NavyDeep,
    secondary = Teal,
    background = NavyDeep,
    onBackground = TextPrimary,
    surface = NavyCard,
    onSurface = TextPrimary,
    surfaceVariant = NavyCardAlt,
    onSurfaceVariant = TextSecondary,
    error = LiveRed,
)

@Composable
fun MadridLauncherTheme(
    palette: Palette = Palettes.default,
    content: @Composable () -> Unit,
) {
    val scheme = LauncherColors.copy(
        primary = palette.accent,
        onPrimary = palette.accentOn,
        background = palette.background,
        surface = palette.surface,
        onSurface = palette.textPrimary,
        surfaceVariant = palette.surfaceRaised,
        onSurfaceVariant = palette.textSecondary,
        error = palette.liveBadge,
    )
    CompositionLocalProvider(LocalPalette provides palette) {
    MaterialTheme(colorScheme = scheme, typography = LauncherTypography) {
        // Every Text in the app inherits the Arabic face without repeating it.
        ProvideTextStyle(TextStyle(fontFamily = Tajawal, color = palette.textPrimary)) {
            content()
        }
    }
    }
}
