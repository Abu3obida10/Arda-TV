package com.uobidah.madridlauncher.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Every colour a screen is allowed to use. Screens read these tokens; nothing
 * hardcodes a hex. One layout, seven palettes, switchable from settings.
 *
 * Navy is the app's own dark palette, sampled from the approved renders. The
 * other six carry the structure the design lane's set will fill in; their
 * values are placeholders until that set lands, so treat them as provisional.
 */
data class Palette(
    val id: String,
    val label: String,
    val background: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentOn: Color,
    val liveBadge: Color,
    val divider: Color,
    val focusRing: Color,
    val gold: Color,
    /** True for palettes whose backdrop is light, so ink flips. */
    val light: Boolean = false,
)

object Palettes {

    val Navy = Palette(
        id = "navy",
        label = "كحلي",
        background = BackdropBase,
        surface = NavyCard,
        surfaceRaised = NavyCardAlt,
        textPrimary = TextPrimary,
        textSecondary = TextSecondary,
        accent = Gold,
        accentOn = NavyDeep,
        liveBadge = LiveRed,
        divider = NavyBorder,
        focusRing = Gold,
        gold = Gold,
    )

    val Olive = Palette(
        id = "olive",
        label = "زيتي",
        background = Color(0xFF0B100A),
        surface = Color(0xFF141C12),
        surfaceRaised = Color(0xFF1C2619),
        textPrimary = Color(0xFFF1F4EC),
        textSecondary = Color(0xFFA3AE9A),
        accent = Color(0xFFC8D96B),
        accentOn = Color(0xFF10160C),
        liveBadge = Color(0xFFE4403F),
        divider = Color(0xFF2C3A26),
        focusRing = Color(0xFFC8D96B),
        gold = Color(0xFFD7C25A),
    )

    val Violet = Palette(
        id = "violet",
        label = "بنفسجي",
        background = Color(0xFF0A0817),
        surface = Color(0xFF141029),
        surfaceRaised = Color(0xFF1D1838),
        textPrimary = Color(0xFFF3F0FB),
        textSecondary = Color(0xFFA9A1C4),
        accent = Color(0xFFA98BFF),
        accentOn = Color(0xFF120E22),
        liveBadge = Color(0xFFE4403F),
        divider = Color(0xFF2E2751),
        focusRing = Color(0xFFA98BFF),
        gold = Color(0xFFE9C46A),
    )

    val Magenta = Palette(
        id = "magenta",
        label = "أرجواني",
        background = Color(0xFF14060F),
        surface = Color(0xFF23101D),
        surfaceRaised = Color(0xFF2E1728),
        textPrimary = Color(0xFFFCEFF6),
        textSecondary = Color(0xFFC6A3B6),
        accent = Color(0xFFFF5FA2),
        accentOn = Color(0xFF1A0812),
        liveBadge = Color(0xFFFF4D4D),
        divider = Color(0xFF40223A),
        focusRing = Color(0xFFFF5FA2),
        gold = Color(0xFFF0B860),
    )

    val White = Palette(
        id = "white",
        label = "أبيض",
        background = Color(0xFFF4F6FA),
        surface = Color(0xFFFFFFFF),
        surfaceRaised = Color(0xFFE9EDF5),
        textPrimary = Color(0xFF101728),
        textSecondary = Color(0xFF5A6478),
        accent = Color(0xFF1F6FEB),
        accentOn = Color(0xFFFFFFFF),
        liveBadge = Color(0xFFD21F2C),
        divider = Color(0xFFD5DBE6),
        focusRing = Color(0xFF1F6FEB),
        gold = Color(0xFFB07A10),
        light = true,
    )

    val Amber = Palette(
        id = "amber",
        label = "عنبري",
        background = Color(0xFF120D05),
        surface = Color(0xFF1F1710),
        surfaceRaised = Color(0xFF2A2017),
        textPrimary = Color(0xFFFDF6EA),
        textSecondary = Color(0xFFC4AE92),
        accent = Color(0xFFF2B01E),
        accentOn = Color(0xFF150F05),
        liveBadge = Color(0xFFE4403F),
        divider = Color(0xFF3A2C1D),
        focusRing = Color(0xFFF2B01E),
        gold = Color(0xFFF2B01E),
    )

    val Red = Palette(
        id = "red",
        label = "أحمر",
        background = Color(0xFF120607),
        surface = Color(0xFF20100F),
        surfaceRaised = Color(0xFF2B1715),
        textPrimary = Color(0xFFFDF0EF),
        textSecondary = Color(0xFFC9A3A0),
        accent = Color(0xFFE4403F),
        accentOn = Color(0xFF170606),
        liveBadge = Color(0xFFFF5A57),
        divider = Color(0xFF3D2220),
        focusRing = Color(0xFFE4403F),
        gold = Color(0xFFE9B84C),
    )

    /** Order is the order the settings screen shows them in. */
    val all = listOf(Navy, Olive, Violet, Magenta, White, Amber, Red)

    val default: Palette = Navy

    fun byId(id: String?): Palette = all.firstOrNull { it.id == id } ?: default
}

/** The palette every screen reads. */
val LocalPalette = staticCompositionLocalOf { Palettes.default }
