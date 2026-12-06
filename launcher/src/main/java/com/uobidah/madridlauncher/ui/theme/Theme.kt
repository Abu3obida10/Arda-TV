package com.uobidah.madridlauncher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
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
fun MadridLauncherTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = LauncherColors, typography = LauncherTypography) {
        // Every Text in the app inherits the Arabic face without repeating it.
        ProvideTextStyle(TextStyle(fontFamily = Tajawal, color = TextPrimary)) {
            content()
        }
    }
}
