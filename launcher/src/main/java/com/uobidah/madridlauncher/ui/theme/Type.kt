package com.uobidah.madridlauncher.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.uobidah.madridlauncher.R

/** Arabic UI face: Tajawal, matching the weight contrast of the design. */
val Tajawal = FontFamily(
    Font(R.font.tajawal_regular, FontWeight.Normal),
    Font(R.font.tajawal_regular, FontWeight.Medium),
    Font(R.font.tajawal_bold, FontWeight.SemiBold),
    Font(R.font.tajawal_bold, FontWeight.Bold),
    Font(R.font.tajawal_extrabold, FontWeight.ExtraBold),
)

/** Icon face: Material Symbols Rounded, subset to the 26 glyphs this shell uses. */
val Symbols = FontFamily(Font(R.font.material_symbols, FontWeight.Normal))

val LauncherTypography = Typography()
