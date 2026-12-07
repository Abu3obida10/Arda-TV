package com.uobidah.madridlauncher.ui.sections

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.data.Goal
import com.uobidah.madridlauncher.data.IslandState
import com.uobidah.madridlauncher.data.MatchInfo
import com.uobidah.madridlauncher.data.MatchJson
import com.uobidah.madridlauncher.data.RemoteImages
import com.uobidah.madridlauncher.data.Scorer
import com.uobidah.madridlauncher.data.LiveTick
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.LiveRed
import com.uobidah.madridlauncher.ui.theme.Tajawal
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary
import kotlinx.coroutines.delay

/** Surface colour: rgba(19,30,48,.55) from the spec. */
// Spec material is rgba(19,30,48,.55) with a 12px backdrop blur. Compose cannot
// blur what is behind it on API 30 (RenderEffect is 31+), so until the snapshot
// blur lands the surface uses the spec documented 85% fallback so the capsule
// still reads as a surface instead of invisible text.
private val IslandSurface = Color(19, 30, 48).copy(alpha = 0.55f)
private val IslandDivider = Color(0xFF2B3B55)

/**
 * The island, drawn over the home screen. Design space is 1920x1080: every size
 * below is a design pixel and is scaled to the real surface width.
 *
 * Visibility: each new moment (goal, kickoff, half time, full time) shows the
 * island for [showMillis] and then it hides itself.
 */
@Composable
fun IslandOverlay(
    state: IslandState?,
    modifier: Modifier = Modifier,
    showMillis: Long = 8_000,
) {
    var visible by remember { mutableStateOf(false) }
    var shownKey by remember { mutableStateOf("") }

    LaunchedEffect(state?.key) {
        val current = state
        if (current == null) {
            visible = false
            return@LaunchedEffect
        }
        if (current.key != shownKey) {
            shownKey = current.key
            visible = true
            delay(showMillis)
            visible = false
        }
    }

    AnimatedVisibility(
        visible = visible && state != null,
        enter = fadeIn() + scaleIn(initialScale = 0.96f),
        exit = fadeOut() + scaleOut(targetScale = 0.96f),
        modifier = modifier,
    ) {
        val s = state
        if (s != null) IslandBody(s)
    }
}

@Composable
private fun IslandBody(state: IslandState) {
    BoxWithConstraints {
        val scale = maxWidth.value / 1920f
        fun px(v: Float): Dp = (v * scale).dp
        val height = if (state is IslandState.Summary) px(212f) else px(100f)
        Box(
            Modifier
                .height(height)
                .clip(RoundedCornerShape(px(26f)))
                .background(IslandSurface)
                .padding(horizontal = px(24f)),
            contentAlignment = Alignment.Center,
        ) {
            when (state) {
                is IslandState.Pre -> PreContent(state.info, ::px)
                is IslandState.Live -> ScoreRow(
                    state.info,
                    state.tick,
                    ::px,
                    // A finished or half-time tick must not show a running
                    // minute: the island follows the same state as the card.
                    label = when (state.tick.status?.uppercase()) {
                        "FT", "AET", "PEN", "FINISHED" -> "النهاية"
                        "HT" -> "بين الشوطين"
                        else -> null
                    },
                )
                is IslandState.GoalMoment -> GoalContent(state.info, state.tick, state.goal, ::px)
                is IslandState.HalfTime -> ScoreRow(state.info, state.tick, ::px, label = "بين الشوطين")
                is IslandState.FullTime -> ScoreRow(state.info, state.tick, ::px, label = "النهاية")
                is IslandState.Summary -> SummaryContent(state.info, state.tick, ::px)
            }
        }
    }
}

private fun kickoffText(info: MatchInfo): String = "لم تبدأ · ${MatchJson.kickoffLabel(info)}"

@Composable
private fun PreContent(info: MatchInfo, px: (Float) -> Dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(px(28f))) {
        TeamBlock(info.home, px)
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(px(230f))) {
            Text(kickoffText(info), color = TextPrimary, fontFamily = Tajawal, fontWeight = FontWeight.Bold, fontSize = px(24f).value.sp, maxLines = 1)
            info.competition?.let {
                Text(it, color = TextSecondary, fontFamily = Tajawal, fontSize = px(17f).value.sp, maxLines = 1)
            }
        }
        TeamBlock(info.away, px)
    }
}

@Composable
private fun ScoreRow(info: MatchInfo, tick: LiveTick, px: (Float) -> Dp, label: String? = null) {
    // The compact live island as the approved render draws it: home crest,
    // score, away crest, a 2px divider, the minute and a live dot. Team names
    // are deliberately absent: they made the capsule 867px against a 396 design.
    // Laid out left-to-right to match the approved render exactly:
    // crest, score, crest, divider, minute, live dot.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(px(24f)),
    ) {
        Crest(info.home.crestUrl, px(40f))
        Text(
            text = scoreText(tick),
            color = TextPrimary,
            fontWeight = FontWeight.Bold,
            fontSize = px(24f).value.sp,
            maxLines = 1,
            style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr),
        )
        Crest(info.away.crestUrl, px(40f))
        Box(Modifier.width(px(2f)).height(px(44f)).background(IslandDivider))
        val caption = label ?: tick.minute?.let { it.toString() + "\u2032" }
        if (caption != null) {
            Text(
                caption,
                color = if (label == null) Gold else TextSecondary,
                fontFamily = Tajawal,
                fontWeight = FontWeight.Bold,
                fontSize = px(24f).value.sp,
                maxLines = 1,
            )
        }
        if (label == null) {
            Box(Modifier.size(px(8f)).clip(CircleShape).background(Gold))
        }
    }
    }
}

private fun scoreText(tick: LiveTick): String {
    // Home first, always: the same side the home crest sits on.
    // Unknown goals mean no score at all: the field is removed, never a dash.
    val h = tick.homeGoals ?: return ""
    val a = tick.awayGoals ?: return ""
    return "$h - $a"
}

@Composable
private fun TeamBlock(side: com.uobidah.madridlauncher.data.TeamSide, px: (Float) -> Dp, showScore: Int? = null) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(px(12f)),
        modifier = Modifier.width(px(56f)),
    ) {
        Crest(side.crestUrl, px(40f))
    }
}

@Composable
private fun Crest(url: String?, size: Dp) {
    var bmp by remember(url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(url) { bmp = url?.let { RemoteImages.load(it) } }
    val image = bmp
    if (image != null) {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size),
        )
    } else {
        Spacer(Modifier.size(size))
    }
}

@Composable
private fun GoalContent(info: MatchInfo, tick: LiveTick, goal: Goal, px: (Float) -> Dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(px(16f))) {
        Face(goal.photo, px(64f))
        Column {
            Text("هدف", color = Gold, fontFamily = Tajawal, fontWeight = FontWeight.Bold, fontSize = px(24f).value.sp)
            goal.player?.let { p ->
                Text(
                    com.uobidah.madridlauncher.data.PlayerNames.ar(p),
                    color = TextPrimary,
                    fontFamily = Tajawal,
                    fontWeight = FontWeight.Bold,
                    fontSize = px(24f).value.sp,
                )
            }
            Text(
                listOfNotNull(goal.minute?.let { "$it′" }, scoreText(tick)).joinToString(" · "),
                color = TextSecondary,
                fontSize = px(17f).value.sp,
            )
        }
    }
}

@Composable
private fun SummaryContent(info: MatchInfo, tick: LiveTick, px: (Float) -> Dp) {
    val home = scorersFor(info.scorersHome, tick.goals.filter { it.isHome }, tick.homeGoals)
    val away = scorersFor(info.scorersAway, tick.goals.filter { !it.isHome }, tick.awayGoals)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(px(14f))) {
            Crest(info.home.crestUrl, px(34f))
            Text(info.home.name, color = TextPrimary, fontFamily = Tajawal, fontWeight = FontWeight.Bold, fontSize = px(20f).value.sp, maxLines = 1)
            if (scoreText(tick).isNotBlank()) {
                Text(
                    scoreText(tick),
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = px(34f).value.sp,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = px(10f)),
                )
            }
            Text(info.away.name, color = TextPrimary, fontFamily = Tajawal, fontWeight = FontWeight.Bold, fontSize = px(20f).value.sp, maxLines = 1)
            Crest(info.away.crestUrl, px(34f))
        }
        Spacer(Modifier.height(px(8f)))
        Row(verticalAlignment = Alignment.Top) {
            ScorerColumn(home, px)
            Box(
                Modifier
                    .padding(horizontal = px(16f))
                    .width(px(2f))
                    .height(px(104f))
                    .background(IslandDivider),
            )
            ScorerColumn(away, px)
        }
    }
}

private fun scorersFor(fromFeed: List<Scorer>, fromTicks: List<Goal>, goals: Int?): List<Scorer> {
    if (fromFeed.isNotEmpty()) return fromFeed
    // A goal with no player name contributes no row, rather than a dash.
    return fromTicks.sortedBy { it.minute ?: 0 }.mapNotNull { g ->
        g.player?.let { Scorer(name = it, minute = g.minute, photo = g.photo) }
    }
}

@Composable
private fun ScorerColumn(scorers: List<Scorer>, px: (Float) -> Dp) {
    Column(horizontalAlignment = Alignment.Start, modifier = Modifier.padding(horizontal = px(8f))) {
        scorers.take(4).forEach { scorer ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(px(10f))) {
                Face(scorer.photo, px(44f))
                Text(
                    scorer.name,
                    color = TextPrimary,
                    fontFamily = Tajawal,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = px(20f).value.sp,
                    textAlign = TextAlign.Start,
                )
                Text(
                    scorer.minute?.let { "$it′" } ?: "",
                    color = TextSecondary,
                    fontSize = px(17f).value.sp,
                )
            }
            Spacer(Modifier.height(px(2f)))
        }
    }
}

@Composable
private fun Face(url: String?, size: Dp) {
    var bmp by remember(url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(url) { bmp = url?.let { RemoteImages.load(it) } }
    val image = bmp
    if (image != null) {
        Image(
            bitmap = image.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(CircleShape),
        )
    } else {
        // No photo: draw nothing. A bare disc reads as a broken image.
        Box(Modifier.size(size))
    }
}
