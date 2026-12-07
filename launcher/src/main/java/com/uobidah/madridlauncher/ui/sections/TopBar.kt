package com.uobidah.madridlauncher.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.ui.components.Sym
import com.uobidah.madridlauncher.ui.components.SymIcon
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.NavyCardAlt
import com.uobidah.madridlauncher.ui.theme.NavyDeep
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary
import java.time.LocalDateTime
import java.time.chrono.HijrahDate

@Composable
fun TopBar(
    now: LocalDateTime,
    prayerName: String,
    prayerTime: String,
    remaining: String,
    progress: Float,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    verse: String = "",
    onMenuClick: () -> Unit = {},
    onChip: (String) -> Unit = {},
) {
    val gregorian = remember(now.toLocalDate()) { now.format(GregorianFormat) }
    // Both halves of the line come from the same date. HijrahDate.now() reads the
    // system clock, so with a supplied date the pair could disagree by a whole
    // year; the calendar is Umm al-Qura (java.time's Hijrah-umalqura), which is
    // what the TV should show.
    val hijri = remember(now.toLocalDate()) { HijrahDate.from(now.toLocalDate()).format(HijriFormat) }

    // Approved layout (reference v13): no Madrid TV lockup. The clock owns the
    // right-hand block with the date line underneath, then the two round icons.
    Box(modifier = modifier.fillMaxWidth().height(if (compact) 72.dp else 96.dp)) {
        // The clock is part of the menu group, not a centred title: he asked for it
        // beside the three lines, and in RTL that is on the inside of the button,
        // sharing its baseline and the gap this bar already uses between icons.
        Row(
            modifier = Modifier.align(Alignment.CenterStart),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircleIconButton(Sym.NightsStay)
            Spacer(Modifier.width(10.dp))
            Box(Modifier.testTag("topbar-menu")) {
                CircleIconButton(Sym.Menu, onClick = onMenuClick)
            }
            Spacer(Modifier.width(18.dp))
            Column(
                modifier = Modifier.testTag("topbar-clock"),
                horizontalAlignment = Alignment.Start,
            ) {
                Text(
                    now.format(TimeFormat),
                    color = TextPrimary,
                    fontSize = if (compact) 44.sp else 56.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
                Text("$gregorian · $hijri هـ", color = TextSecondary, fontSize = 15.sp)
            }
        }
        // On a phone the four chips would push the clock off centre, so the
        // top bar keeps the clock and the two icons and drops the chips.
        if (!compact) {
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                horizontalArrangement = Arrangement.spacedBy(com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.header.chip_gap", 42f)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Chip("HDMI 1", Sym.Hdmi) { onChip("HDMI 1") }
                Chip("HDMI 2", Sym.Hdmi) { onChip("HDMI 2") }
                Chip("بحث", Sym.Search) { onChip("بحث") }
                Chip("الإعدادات", Sym.Settings) { onChip("الإعدادات") }
            }
        }
    }
}

@Composable
private fun CircleIconButton(glyph: String, onClick: () -> Unit = {}) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(NavyCardAlt)
            .then(if (focused) Modifier.border(2.dp, Gold, CircleShape) else Modifier)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        SymIcon(glyph, color = TextPrimary, size = 22.sp)
    }
}

@Composable
private fun Chip(label: String, glyph: String? = null, onClick: () -> Unit = {}) {
    var focused by remember { mutableStateOf(false) }
    val chipW = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.header.chip_width", 58f)
    val chipH = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.header.chip_height", 60f)
    val labelGap = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.header.label_gap", 17f)
    val shape = RoundedCornerShape(18.dp)
    // The approved render draws a 78x78 square with the glyph inside and the
    // name underneath, outside the square.
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .width(chipW)
                .height(chipH)
                .clip(shape)
                .background(NavyCardAlt)
                .then(if (focused) Modifier.border(2.dp, Gold, shape) else Modifier)
                .onFocusChanged { focused = it.isFocused }
                .focusable()
                .clickable { onClick() },
            contentAlignment = Alignment.Center,
        ) {
            if (glyph != null) SymIcon(glyph, color = TextPrimary, size = 22.sp)
        }
        Spacer(Modifier.height(labelGap))
        Text(
            text = label,
            color = TextPrimary,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun PrayerPill(name: String, time: String, remaining: String, progress: Float) {
    Row(
        modifier = Modifier
            .height(52.dp)
            .clip(RoundedCornerShape(50))
            .background(NavyCardAlt)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(name, color = Gold, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp))
        Text(time, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(12.dp))
        Text("متبقي $remaining", color = TextSecondary, fontSize = 15.sp)
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .width(70.dp)
                .height(6.dp)
                .clip(RoundedCornerShape(50))
                .background(NavyDeep),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress.coerceIn(0f, 1f))
                    .clip(RoundedCornerShape(50))
                    .background(Gold),
            )
        }
    }
}
