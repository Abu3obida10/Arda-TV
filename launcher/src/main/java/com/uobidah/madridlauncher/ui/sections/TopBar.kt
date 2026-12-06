package com.uobidah.madridlauncher.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    onMenuClick: () -> Unit = {},
) {
    val gregorian = remember(now.toLocalDate()) { now.format(GregorianFormat) }
    val hijri = remember(now.toLocalDate()) { HijrahDate.now().format(HijriFormat) }

    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        CircleIconButton(Sym.Menu, onClick = onMenuClick)
        Spacer(Modifier.width(12.dp))
        LogoBadge()
        Spacer(Modifier.width(12.dp))
        Text("Madrid TV", color = TextPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.width(18.dp))
        Column {
            Text(now.format(TimeFormat), color = TextPrimary, fontSize = 38.sp, fontWeight = FontWeight.ExtraBold)
            Text(gregorian, color = TextSecondary, fontSize = 13.sp)
            Text("$hijri هـ", color = TextSecondary, fontSize = 13.sp)
        }
        Spacer(Modifier.weight(1f))
        PrayerPill(prayerName, prayerTime, remaining, progress)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Chip("HDMI 1")
            Chip("HDMI 2")
            Chip("بحث")
            Chip("إعدادات")
        }
        Spacer(Modifier.width(10.dp))
        CircleIconButton(Sym.Remote)
        Spacer(Modifier.width(10.dp))
        CircleIconButton(Sym.Search)
    }
}

@Composable
private fun LogoBadge() {
    Box(
        modifier = Modifier
            .size(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Gold),
        contentAlignment = Alignment.Center,
    ) {
        SymIcon(Sym.Star, color = NavyDeep, size = 24.sp)
    }
}

@Composable
private fun CircleIconButton(glyph: String, onClick: () -> Unit = {}) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(NavyCardAlt)
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        SymIcon(glyph, color = TextPrimary, size = 22.sp)
    }
}

@Composable
private fun Chip(label: String) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(50))
            .background(NavyCardAlt)
            .clickable { },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = TextPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp),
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
        Text(name, color = Gold, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp))
        Text(time, color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(12.dp))
        Text("متبقي $remaining", color = TextSecondary, fontSize = 12.sp)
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
