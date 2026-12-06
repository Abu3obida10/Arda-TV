package com.uobidah.madridlauncher.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.LauncherMode
import com.uobidah.madridlauncher.ui.theme.CardLight
import com.uobidah.madridlauncher.ui.theme.InkMuted
import com.uobidah.madridlauncher.ui.theme.InkOnLight

/**
 * The one region whose content depends on the open product question.
 *
 * REPLACEMENT_HOME: the launcher is the TV home screen and owns the match cards.
 * COMPANION_APP: the old Madrid TV app stays home and this is a hand-off tile.
 */
@Composable
fun MatchSlot(
    mode: LauncherMode,
    matches: List<MatchCardUi>,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onOpen: ((MatchCardUi) -> Unit)? = null,
) {
    when (mode) {
        LauncherMode.REPLACEMENT_HOME -> MatchCarousel(matches, modifier, compact, onOpen)
        LauncherMode.COMPANION_APP -> LegacyHandoffCard(modifier)
    }
}

@Composable
private fun LegacyHandoffCard(modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(CardLight)
            .padding(20.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Text("المباريات", color = InkOnLight, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(8.dp))
            Text(
                text = "تُفتح داخل تطبيق Madrid TV الحالي. هذا المشغّل يعمل بجانبه.",
                color = InkMuted,
                fontSize = 15.sp,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "افتح تطبيق Madrid TV ←",
                color = InkOnLight,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
