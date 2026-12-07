package com.uobidah.madridlauncher.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.NavyCard
import com.uobidah.madridlauncher.ui.theme.NavyCardAlt
import com.uobidah.madridlauncher.ui.theme.NavyDeep
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary

data class PrayerUi(val name: String, val time: String, val highlighted: Boolean = false)

@Composable
fun PrayerStrip(
    prayers: List<PrayerUi>,
    nextLabel: String,
    remaining: String,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(NavyCard)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                prayers.forEach { prayer ->
                    PrayerCell(prayer, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PrayerCell(prayer: PrayerUi, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(horizontal = 3.dp)
            .clip(shape)
            // The approved render fills the next prayer in solid gold, with dark
            // text on it, instead of an outline.
            .background(if (prayer.highlighted) Gold else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = prayer.name,
                color = if (prayer.highlighted) NavyDeep else TextSecondary,
                // Read at TV distance: the strip is the smallest thing on the
                // home screen and the times were set like a phone footer.
                fontSize = if (prayer.highlighted) 21.sp else 18.sp,
                fontWeight = if (prayer.highlighted) FontWeight.Bold else FontWeight.Medium,
            )
            Text(
                text = prayer.time,
                color = if (prayer.highlighted) NavyDeep else TextPrimary,
                fontSize = if (prayer.highlighted) 30.sp else 24.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
