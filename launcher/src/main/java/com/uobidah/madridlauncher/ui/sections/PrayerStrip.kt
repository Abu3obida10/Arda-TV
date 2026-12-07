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
    /** Non-null when the device clock makes the countdown meaningless. */
    clockNote: String? = null,
) {
    Box(modifier.clip(RoundedCornerShape(18.dp)).background(NavyCard)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                prayers.forEach { prayer ->
                    PrayerCell(prayer, nextLabel, remaining, Modifier.weight(1f))
                }
            }
            // The bar runs down as the next prayer approaches. It is drawn from
            // the device clock, and when that clock cannot produce a sensible
            // countdown the bar is replaced by a sentence rather than a lie.
            Box(
                Modifier.fillMaxWidth().height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(NavyCardAlt),
            ) {
                if (clockNote == null) {
                    Box(
                        Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight()
                            .clip(RoundedCornerShape(3.dp))
                            .background(Gold),
                    )
                }
            }
            if (clockNote != null) {
                Text(clockNote, color = TextSecondary, fontSize = 16.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun PrayerCell(
    prayer: PrayerUi,
    nextLabel: String,
    remaining: String,
    modifier: Modifier = Modifier,
) {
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
            if (prayer.highlighted) {
                // Which prayer this box is: the big gold box said nothing about
                // itself, and a bigger cell alone does not say "next".
                Text(
                    text = "الصلاة القادمة",
                    color = NavyDeep.copy(alpha = 0.75f),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = prayer.name,
                color = if (prayer.highlighted) NavyDeep else TextSecondary,
                // Read at TV distance: the strip is the smallest thing on the
                // home screen and the times were set like a phone footer.
                fontSize = if (prayer.highlighted) 21.sp else 18.sp,
                fontWeight = if (prayer.highlighted) FontWeight.Bold else FontWeight.Medium,
            )
            if (prayer.highlighted && remaining.isNotBlank()) {
                // How long is left, in the same box, so the bar has a number.
                Text(
                    text = "بعد " + remaining,
                    color = NavyDeep.copy(alpha = 0.85f),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = prayer.time,
                color = if (prayer.highlighted) NavyDeep else TextPrimary,
                fontSize = if (prayer.highlighted) 30.sp else 24.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
