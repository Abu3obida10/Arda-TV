package com.uobidah.madridlauncher.ui.theme

import androidx.compose.ui.graphics.Color

// Background and surfaces, sampled from the user's design screenshots.
val NavyDeep = Color(0xFF080D24)
val NavyMid = Color(0xFF111838)
val NavyCard = Color(0xFF0C1526)
val NavyCardAlt = Color(0xFF101D33)
val NavyBorder = Color(0xFF1C2740)   // tokens.json divider: the design has one border value

// Screen backdrop, sampled from the approved design render (backdrop-v13.png):
// a flat base with a soft glow in the top-right. Both are exact pixel values.
val BackdropBase = Color(0xFF05080F)   // (5,8,15), tokens.json page
val BackdropGlow = Color(0xFF11233E)   // (17,35,62) at the glow peak

// Accent.
val Gold = Color(0xFFE9B84C)
val GoldSoft = Color(0xFFFFD35C)

// Light cards (kept for dialogs/secondary screens).
val CardLight = Color(0xFFF3F5F9)
val CardLightAlt = Color(0xFFE7EAF1)
val InkOnLight = Color(0xFF16213A)
val InkMuted = Color(0xFF6C7891)

// Team / action accents.
val TeamRed = Color(0xFFC1121F)
val TeamRedDark = Color(0xFF5E0A11)
val TeamBlue = Color(0xFF1E4FC2)
val TeamBlueDark = Color(0xFF12306F)
val TeamAmber = Color(0xFFB4570C)
val TeamAmberDark = Color(0xFF5A2A05)

val Teal = Color(0xFF3FD3C6)
val LiveRed = Color(0xFFE5484D)
val TextPrimary = Color(0xFFF2F6FF)
val TextSecondary = Color(0xFF8E9BB3)

// Added with the token layer: the design has a blue and one border value, and
// the app had neither.
val Blue = Color(0xFF4C8DF6)
val Divider = NavyBorder

// Other companies' identities. These are not design colours and a palette change
// must never touch them; they are named so they stop being anonymous literals
// inside composables and so the census can tell a brand from a stray value.
object Brand {
    val Settings = Color(0xFF8FA0C4)
    val Files = Color(0xFF8FA0C4)
    val Music = Color(0xFFE0457B)
    val Browser = Color(0xFF2F6BFF)
    val Shahid = Color(0xFF12A594)
    val Netflix = Color(0xFFE4403F)
    val YouTube = Color(0xFFE4403F)
    val QuranRadio = Color(0xFF12A594)
    val Iptv = Color(0xFF6B3FE0)
    val HisnAlMuslim = Color(0xFFB4570C)
    val Recitations = Color(0xFFC2185B)
    val Mushaf = Color(0xFF12A594)
    val Adhkar = Color(0xFF1E4FC2)
    val AllMatches = Color(0xFFC1121F)
    val CleanMemory = Color(0xFF3E4A6B)
}
