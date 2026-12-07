package com.uobidah.madridlauncher.feature.deen.ui

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Paper and night are the only two looks; the reader switches between them. */
enum class DeenThemeMode(val arabicLabel: String) {
    PAPER("نهاري"),
    NIGHT("ليلي")
}

@Immutable
data class DeenColors(
    val background: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val divider: Color,
    val chipOutline: Color,
    val chipSelectedBackground: Color,
    val chipSelectedText: Color,
    val focusRing: Color,
    val ayahMarker: Color,
    val badgeBackground: Color,
    val rowFocusedBackground: Color
)

/** Warm paper, dark ink. */
val DeenPaperColors = DeenColors(
    background = Color(0xFFF6EFE2),
    text = Color(0xFF1E1710),
    muted = Color(0xFF7C6A52),
    accent = Color(0xFF8B6A34),
    divider = Color(0xFFE0D3BC),
    chipOutline = Color(0xFFD3C3A6),
    chipSelectedBackground = Color(0xFF8B6A34),
    chipSelectedText = Color(0xFFFDF8EE),
    focusRing = Color(0xFFC08A3E),
    ayahMarker = Color(0xFF9C7C43),
    badgeBackground = Color(0xFFEADCC0),
    rowFocusedBackground = Color(0xFFEFE5D2)
)

/** Night reading: ink-dark ground, warm text, and an ayah marker that stays legible. */
val DeenNightColors = DeenColors(
    background = Color(0xFF0F1318),
    text = Color(0xFFEDE6D7),
    muted = Color(0xFF9B9284),
    accent = Color(0xFFD3AC6B),
    divider = Color(0xFF232A33),
    chipOutline = Color(0xFF2E3844),
    chipSelectedBackground = Color(0xFFD3AC6B),
    chipSelectedText = Color(0xFF101419),
    focusRing = Color(0xFFEBC98E),
    ayahMarker = Color(0xFFD9B676),
    badgeBackground = Color(0xFF1D242E),
    rowFocusedBackground = Color(0xFF171D25)
)

fun colorsFor(mode: DeenThemeMode): DeenColors =
    if (mode == DeenThemeMode.NIGHT) DeenNightColors else DeenPaperColors
