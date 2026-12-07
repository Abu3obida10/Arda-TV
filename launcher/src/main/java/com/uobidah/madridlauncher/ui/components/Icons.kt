package com.uobidah.madridlauncher.ui.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.ui.theme.Symbols

/** Codepoints from the Material Symbols codepoint map, subset into the bundled font. */
object Sym {
    const val Menu = "\uE5D2"
    const val Add = "\uE145"
    const val Apps = "\uE5C3"
    const val Settings = "\uE8B8"
    const val Mic = "\uE31D"
    const val Folder = "\uE2C7"
    const val Public = "\uE80B"
    const val Radio = "\uE03E"
    const val PlayArrow = "\uE037"
    const val MenuBook = "\uEA19"
    const val Mosque = "\uEAB2"
    const val Bolt = "\uEA0B"
    const val Search = "\uEF7A"
    const val Tune = "\uE429"
    const val Remote = "\uE8C7"
    const val Hdmi = "\uE8C2"
    const val Power = "\uF8C7"
    const val Star = "\uF09A"
    const val Newspaper = "\uEB81"
    const val LiveTv = "\uE63A"
    const val Sensors = "\uE51E"
    const val Sparkle = "\uE65F"
    const val NightsStay = "\uF174"
    const val Headphones = "\uF01F"
    const val CloudDownload = "\uE2C0"
}

@Composable
fun SymIcon(
    glyph: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: TextUnit = 24.sp,
) {
    Text(
        text = glyph,
        color = color,
        modifier = modifier,
        style = TextStyle(fontSize = size, lineHeight = size, fontFamily = Symbols),
    )
}
