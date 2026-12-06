package com.uobidah.madridlauncher.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.NavyDeep
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary

/**
 * One card's worth of match state. Nothing fills it yet: the wiring phase maps
 * the real match source onto this type and the card needs no changes.
 */
data class MatchCardUi(
    val competition: String,
    val stateLabel: String,
    val homeName: String,
    val awayName: String,
    val homeColor: Color,
    val awayColor: Color,
    val score: String,
    val homeScorers: List<String> = emptyList(),
    val awayScorers: List<String> = emptyList(),
    val broadcaster: String = "",
    val commentator: String = "",
    val isLive: Boolean = false,
)

@Composable
fun MatchCarousel(
    matches: List<MatchCardUi>,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(matches) { _, match ->
            MatchCard(match, Modifier.width(438.dp).fillMaxSize())
        }
    }
}

@Composable
fun MatchCard(match: MatchCardUi, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .drawBehind {
                drawRect(match.awayColor)
                val path = Path().apply {
                    moveTo(size.width * 0.38f, 0f)
                    lineTo(size.width, 0f)
                    lineTo(size.width, size.height)
                    lineTo(size.width * 0.06f, size.height)
                    close()
                }
                drawPath(path, match.homeColor)
            }
            .border(
                width = if (match.isLive) 3.dp else 1.dp,
                color = if (match.isLive) Gold else Color.White.copy(alpha = 0.06f),
                shape = shape,
            ),
    ) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    StateBadge(match.stateLabel, match.isLive)
                    Spacer(Modifier.weight(1f))
                    Text(match.competition, color = TextPrimary.copy(alpha = 0.85f), fontSize = 13.sp)
                }
                Row(Modifier.fillMaxWidth().weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    TeamBlock(match.homeName, match.homeScorers, Modifier.weight(1f))
                    Text(
                        text = match.score,
                        color = TextPrimary,
                        fontSize = 42.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center,
                    )
                    TeamBlock(match.awayName, match.awayScorers, Modifier.weight(1f))
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NavyDeep.copy(alpha = 0.35f))
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(match.broadcaster, color = TextPrimary.copy(alpha = 0.9f), fontSize = 12.sp)
                Spacer(Modifier.width(10.dp))
                Text("|", color = TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.width(10.dp))
                Text(match.commentator, color = TextPrimary.copy(alpha = 0.9f), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun StateBadge(label: String, isLive: Boolean) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (isLive) Gold else Color.Black.copy(alpha = 0.35f))
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isLive) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFC1121F)))
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label,
            color = if (isLive) NavyDeep else TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun TeamBlock(name: String, scorers: List<String>, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.92f)),
        )
        Spacer(Modifier.height(6.dp))
        Text(name, color = TextPrimary, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        scorers.take(2).forEach { scorer ->
            Text(scorer, color = TextPrimary.copy(alpha = 0.8f), fontSize = 11.sp)
        }
    }
}
