package com.uobidah.madridlauncher.feature.deen.ui

import android.content.res.AssetManager
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.uobidah.madridlauncher.feature.deen.data.DeenAssets
import com.uobidah.madridlauncher.feature.deen.data.hasDeenAsset

/** One selectable reading font. */
data class DeenFont(val id: String, val label: String, val family: FontFamily)

/**
 * The selectable fonts.
 *
 * Amiri Quran ships in the APK (133 KB, SIL OFL). It is a Quran typeface: it carries every mark
 * the Uthmani text uses, and every code point in both assets is in its cmap, so the text shapes
 * correctly at any size instead of falling back glyph by glyph. The two system families are there
 * so a missing asset degrades to something readable rather than crashing.
 */
object DeenFonts {

    const val AMIRI_QURAN = "amiri_quran"
    const val SYSTEM_NASKH = "system_naskh"
    const val SYSTEM_SANS = "system_sans"

    const val DEFAULT_ID = AMIRI_QURAN

    fun catalog(assets: AssetManager?): List<DeenFont> {
        val fonts = ArrayList<DeenFont>(3)
        if (assets != null && assets.hasDeenAsset(DeenAssets.QURAN_FONT)) {
            fonts.add(DeenFont(AMIRI_QURAN, "أميري قرآن", FontFamily(Font(DeenAssets.QURAN_FONT, assets))))
        }
        fonts.add(DeenFont(SYSTEM_NASKH, "نسخ", FontFamily.Serif))
        fonts.add(DeenFont(SYSTEM_SANS, "خط النظام", FontFamily.SansSerif))
        return fonts
    }

    fun familyOf(catalog: List<DeenFont>, fontId: String): FontFamily {
        val match = catalog.firstOrNull { it.id == fontId }
        if (match != null) return match.family
        return catalog.firstOrNull()?.family ?: FontFamily.Default
    }

    fun labelOf(catalog: List<DeenFont>, fontId: String): String =
        catalog.firstOrNull { it.id == fontId }?.label ?: ""
}
