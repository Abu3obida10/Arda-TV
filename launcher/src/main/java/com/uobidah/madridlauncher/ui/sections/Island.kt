package com.uobidah.madridlauncher.ui.sections

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.data.Goal
import com.uobidah.madridlauncher.data.IslandState
import com.uobidah.madridlauncher.data.MatchInfo
import com.uobidah.madridlauncher.data.MatchJson
import com.uobidah.madridlauncher.data.PlayerNames
import com.uobidah.madridlauncher.data.RemoteImages
import com.uobidah.madridlauncher.data.Scorer
import com.uobidah.madridlauncher.data.ltr
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.Tajawal
import com.uobidah.madridlauncher.ui.theme.TextPrimary
import com.uobidah.madridlauncher.ui.theme.TextSecondary
import kotlinx.coroutines.delay

/**
 * The island, drawn over the home screen, to the seven reference cards.
 *
 * One surface, one header row: an event chip on the right, the club it belongs
 * to, and the minute on the far left. Everything below the header is that
 * event's own body. The calm state is the same surface at the same corner
 * radius with the header and body removed, not a second shape.
 *
 * Design space is 1920x1080: every number below is a design pixel and is scaled
 * to the real surface width, so the card keeps its proportions on any TV.
 */
private val IslandSurface = Color(0xFF111B2B)
private val IslandBorder = Color(0xFF2A3A54)
private val IslandDivider = Color(0xFF243349)
private val ChipFill = Color(0x24E9B84C)
private val CardYellow = Color(0xFFF2C230)

/** Header chip labels, exactly as the reference cards word them. */
private const val CHIP_GOAL = "هدف"
private const val CHIP_KICKOFF = "بداية المباراة"
private const val CHIP_HT = "نهاية الشوط الأول"
private const val CHIP_FT = "نهاية المباراة"
private const val CHIP_SUB = "تبديل"
private const val CHIP_CARD = "إنذار"

/**
 * Prayer wins the top strip. It is not a co-tenant: a match event that lands
 * while the prayer is up is dropped, never stacked beside it.
 */
fun islandWithPriority(prayer: IslandState.Prayer?, match: IslandState?): IslandState? =
    prayer ?: match

/**
 * Shows each new moment for [showMillis] and hides itself. A state that does
 * not change does not re-show: the key is the moment, not the frame.
 */
@Composable
fun IslandOverlay(
    state: IslandState?,
    modifier: Modifier = Modifier,
    showMillis: Long? = null,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val dwell = showMillis ?: IslandPrefs.showMillis(context)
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
            delay(dwell)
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
        if (s != null) IslandCard(s)
    }
}

/**
 * How long the island stays up. A setting, not a constant: the default is 8
 * seconds and the settings screen writes the number in seconds.
 */
object IslandPrefs {
    const val FILE = "island"
    const val KEY_SECONDS = "show_seconds"
    const val DEFAULT_SECONDS = 8
    private const val MIN_SECONDS = 2
    private const val MAX_SECONDS = 60

    fun seconds(context: android.content.Context): Int {
        val prefs = context.applicationContext.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE)
        val raw = prefs.getInt(KEY_SECONDS, DEFAULT_SECONDS)
        return raw.coerceIn(MIN_SECONDS, MAX_SECONDS)
    }

    fun setSeconds(context: android.content.Context, seconds: Int) {
        context.applicationContext.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE)
            .edit().putInt(KEY_SECONDS, seconds.coerceIn(MIN_SECONDS, MAX_SECONDS)).apply()
    }

    fun showMillis(context: android.content.Context): Long = seconds(context) * 1_000L
}

/** The card itself, with no visibility logic: the render harness draws this. */
@Composable
fun IslandCard(state: IslandState, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val scale = maxWidth.value / 1920f
        fun px(v: Float): Dp = (v * scale).dp
        val shape = RoundedCornerShape(px(30f))
        Box(
            Modifier
                .width(px(widthOf(state)))
                .clip(shape)
                .background(IslandSurface)
                .border(px(1.5f), IslandBorder, shape)
                .padding(horizontal = px(30f), vertical = px(22f)),
        ) {
            when (state) {
                is IslandState.Prayer -> PrayerBody(state, ::px)
                is IslandState.Collapsed -> CollapsedBody(state, ::px)
                is IslandState.Pre -> KickoffBody(state.info, ::px)
                is IslandState.Live -> CollapsedBody(
                    IslandState.Collapsed(state.info, state.tick),
                    ::px,
                )
                is IslandState.GoalMoment -> GoalBody(state.info, state.tick, state.goal, state.tick.homeGoals, state.tick.awayGoals, ::px)
                is IslandState.HalfTime -> ResultBody(state.info, CHIP_HT, state.tick, momentScore = true, px = ::px)
                is IslandState.FullTime -> ResultBody(state.info, CHIP_FT, state.tick, momentScore = false, px = ::px)
                is IslandState.Summary -> SummaryBody(state.info, state.tick, ::px)
                is IslandState.Substitution -> SubBody(state, ::px)
                is IslandState.Caution -> CautionBody(state, ::px)
            }
        }
    }
}

/**
 * Each card's design width, taken from the reference cards at 1920: the pill
 * sizes to its event, it does not stretch to the screen.
 */
private fun widthOf(state: IslandState): Float = when (state) {
    is IslandState.Collapsed -> 340f
    is IslandState.Prayer -> 560f
    is IslandState.Pre -> 600f
    is IslandState.Live -> 340f
    is IslandState.GoalMoment -> 560f
    is IslandState.HalfTime -> 660f
    is IslandState.FullTime -> 660f
    is IslandState.Summary -> 660f
    is IslandState.Substitution -> 470f
    is IslandState.Caution -> 440f
}

// ---------------------------------------------------------------- header

/** Chip, club, minute. The one row every open state shares. */
@Composable
private fun Header(
    chip: String,
    club: String?,
    crest: String?,
    minute: String?,
    px: (Float) -> Dp,
    leading: @Composable (() -> Unit)? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(px(10f)))
                .background(ChipFill)
                .padding(horizontal = px(14f), vertical = px(6f)),
        ) {
            Text(
                chip,
                color = Gold,
                fontFamily = Tajawal,
                fontWeight = FontWeight.Bold,
                fontSize = px(26f).value.sp,
                maxLines = 1,
            )
        }
        if (club != null) {
            Spacer(Modifier.width(px(14f)))
            Crest(crest, px(34f))
            Spacer(Modifier.width(px(10f)))
            Text(
                club,
                color = TextPrimary,
                fontFamily = Tajawal,
                fontWeight = FontWeight.SemiBold,
                fontSize = px(26f).value.sp,
                maxLines = 1,
            )
        }
        leading?.invoke()
        Spacer(Modifier.weight(1f))
        if (minute != null) {
            Text(
                minute,
                color = Gold,
                fontWeight = FontWeight.Bold,
                fontSize = px(30f).value.sp,
                maxLines = 1,
                style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr),
            )
        }
    }
}

@Composable
private fun Divider(px: (Float) -> Dp, top: Float = 14f, bottom: Float = 14f) {
    Spacer(Modifier.height(px(top)))
    Box(Modifier.fillMaxWidth().height(px(1f)).background(IslandDivider))
    Spacer(Modifier.height(px(bottom)))
}

// ---------------------------------------------------------------- bodies

@Composable
private fun GoalBody(
    info: MatchInfo,
    tick: com.uobidah.madridlauncher.data.LiveTick,
    goal: Goal,
    homeGoals: Int?,
    awayGoals: Int?,
    px: (Float) -> Dp,
) {
    val side = if (goal.isHome) info.home else info.away
    Column {
        Header(
            chip = CHIP_GOAL,
            club = side.name,
            crest = side.crestUrl,
            minute = goal.minute?.let { ltr("$it", "\u2032") },
            px = px,
        )
        Divider(px)
        ScoreLine(info, homeGoals, awayGoals, px, crestSize = 62f, scoreSize = 46f)
        // The feed posts the goal before the scorer: `player_name` is null while
        // `name_state` is "pending". Until the name lands the card is the chip
        // and the score, with no placeholder and no empty disc, and the name
        // fills the same card when it arrives (the moment key is the goal's seq,
        // so the fill is not a second event).
        if (goal.player != null) {
            Spacer(Modifier.height(px(16f)))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                Face(goal.photo, px(46f))
                Spacer(Modifier.width(px(12f)))
                Text(
                    PlayerNames.ar(goal.player),
                    color = TextPrimary,
                    fontFamily = Tajawal,
                    fontWeight = FontWeight.Bold,
                    fontSize = px(30f).value.sp,
                    maxLines = 1,
                )
            }
        }
        // A name is written once on the card: the line under it is the minute
        // and the kind of goal, and the assist only when it names someone else.
        val minuteText = goal.minute?.let { "الدقيقة " + ltr("$it", "\u2032") }
        val kind = when (goal.type) {
            "pen_shootout" -> "ركلة ترجيح"
            "goal_disallowed" -> "هدف ملغي"
            else -> "هدف"
        }
        // An assist that repeats the scorer (the feed can serve it that way) is
        // not a second line about him, and an assister from the other team is
        // impossible: when the name is known to belong to the opponent it is
        // dropped and the line keeps the minute and the kind of goal.
        val sameSide = sideNames(info, tick, goal.isHome)
        val otherSide = sideNames(info, tick, !goal.isHome)
        val assist = goal.assist
            ?.takeIf { it != goal.player }
            ?.takeIf { it !in otherSide || it in sameSide }
        val subline = listOfNotNull(minuteText, kind, assist?.let { "صناعة: " + PlayerNames.ar(it) })
            .joinToString(" · ")
        Spacer(Modifier.height(px(8f)))
        Text(
            subline,
            color = TextSecondary,
            fontFamily = Tajawal,
            fontSize = px(23f).value.sp,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
        )
        // The island is the moment, not the record: a goal card names its
        // scorer and stops there. The log belongs to half time and full time.
    }
}

@Composable
private fun KickoffBody(info: MatchInfo, px: (Float) -> Dp) {
    Column {
        Header(
            chip = CHIP_KICKOFF,
            club = null,
            crest = null,
            minute = null,
            px = px,
        )
        Divider(px)
        Row(verticalAlignment = Alignment.CenterVertically) {
            NamedTeam(info.home, px, align = Alignment.End)
            Spacer(Modifier.width(px(20f)))
            Text(
                MatchJson.kickoffLabel(info),
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                fontSize = px(40f).value.sp,
                maxLines = 1,
                style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr),
            )
            Spacer(Modifier.width(px(20f)))
            NamedTeam(info.away, px, align = Alignment.Start)
        }
    }
}

@Composable
private fun NamedTeam(
    side: com.uobidah.madridlauncher.data.TeamSide,
    px: (Float) -> Dp,
    align: Alignment.Horizontal,
) {
    // Wide enough for the served names: a clipped club reads as a different club.
    Column(horizontalAlignment = align, modifier = Modifier.width(px(210f))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Crest(side.crestUrl, px(56f))
        }
        Spacer(Modifier.height(px(8f)))
        Text(
            side.name,
            color = TextPrimary,
            fontFamily = Tajawal,
            fontWeight = FontWeight.Bold,
            fontSize = px(26f).value.sp,
            maxLines = 1,
        )
    }
}

/** The players the served data puts on one side of this fixture. */
private fun sideNames(
    info: MatchInfo,
    tick: com.uobidah.madridlauncher.data.LiveTick,
    home: Boolean,
): Set<String> {
    val fromTicks = tick.goals.filter { it.isHome == home }.mapNotNull { it.player }
    val fromFeed = (if (home) info.scorersHome else info.scorersAway).map { it.name }
    return (fromTicks + fromFeed).toSet()
}

/**
 * The two columns under a card: who scored for each side and the minute. Home
 * sits on the right like everywhere else. A side shows at most as many named
 * goals as that side has goals, so the rows can fall short of the score but
 * never past it. Neither side named: no log at all, no dash, no "unknown".
 */
@Composable
private fun ScorerLog(
    info: MatchInfo,
    home: List<Scorer>,
    away: List<Scorer>,
    px: (Float) -> Dp,
) {
    if (home.isEmpty() && away.isEmpty()) return
    Spacer(Modifier.height(px(14f)))
    Row(
        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.Top,
    ) {
        ScorerColumn(info.home.name, home, px)
        Box(Modifier.padding(horizontal = px(16f)).width(px(1f)).fillMaxHeight().background(IslandDivider))
        ScorerColumn(info.away.name, away, px)
    }
}

/** Half time and full time: the same body, a different chip. */
@Composable
private fun ResultBody(
    info: MatchInfo,
    chip: String,
    tick: com.uobidah.madridlauncher.data.LiveTick,
    momentScore: Boolean,
    px: (Float) -> Dp,
) {
    val upTo = tick.minute
    val home = namedGoals(info.scorersHome, tick.goals.filter { it.isHome }, upTo, tick.homeGoals)
    val away = namedGoals(info.scorersAway, tick.goals.filter { !it.isHome }, upTo, tick.awayGoals)
    // The score on a card is the score of the moment the card names. A 45' card
    // cannot carry the full-time result, and no card may show more than its own
    // moment allows. With no explicit half-time score from the feed, that score
    // is the goals named up to the minute; when none is named there is no score
    // at all rather than a 0-0 nobody said.
    val named = home.isNotEmpty() || away.isNotEmpty()
    val homeGoals = if (momentScore) home.size.takeIf { named } else tick.homeGoals
    val awayGoals = if (momentScore) away.size.takeIf { named } else tick.awayGoals
    Column {
        Header(
            chip = chip,
            club = null,
            crest = null,
            minute = upTo?.let { ltr("$it", "\u2032") },
            px = px,
        )
        Divider(px)
        ScoreLine(info, homeGoals, awayGoals, px, crestSize = 58f, scoreSize = 44f)
        ScorerLog(info, home, away, px)
    }
}

/**
 * The goals a side can name on a card frozen at [upTo], capped at that side's
 * own score. A feed that returns more goals than the score allows is a data
 * problem: the card shows what the score permits and the rest stays out of it.
 */
private fun namedGoals(
    fromFeed: List<Scorer>,
    fromTicks: List<Goal>,
    upTo: Int?,
    score: Int?,
): List<Scorer> {
    val named = scorersFor(fromFeed, fromTicks)
        .filter { it.minute != null && (upTo == null || it.minute!! <= upTo) }
        .sortedBy { it.minute!! }
    return if (score != null) named.take(score.coerceAtLeast(0)) else named
}

@Composable
private fun SummaryBody(
    info: MatchInfo,
    tick: com.uobidah.madridlauncher.data.LiveTick,
    px: (Float) -> Dp,
) {
    val home = scorersFor(info.scorersHome, tick.goals.filter { it.isHome })
    val away = scorersFor(info.scorersAway, tick.goals.filter { !it.isHome })
    Column {
        Header(
            chip = CHIP_FT,
            club = null,
            crest = null,
            minute = tick.minute?.let { ltr("$it", "\u2032") },
            px = px,
        )
        Divider(px)
        ScoreLine(info, tick.homeGoals, tick.awayGoals, px, crestSize = 54f, scoreSize = 42f)
        Spacer(Modifier.height(px(16f)))
        Row(
            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            verticalAlignment = Alignment.Top,
        ) {
            ScorerColumn(info.home.name, home, px)
            Box(Modifier.padding(horizontal = px(18f)).width(px(1f)).fillMaxHeight().background(IslandDivider))
            ScorerColumn(info.away.name, away, px)
        }
    }
}

@Composable
private fun ScorerColumn(club: String, scorers: List<Scorer>, px: (Float) -> Dp) {
    Column(modifier = Modifier.width(px(240f))) {
        Text(
            club,
            color = TextSecondary,
            fontFamily = Tajawal,
            fontWeight = FontWeight.Bold,
            fontSize = px(22f).value.sp,
            maxLines = 1,
        )
        Spacer(Modifier.height(px(8f)))
        scorers.forEach { scorer ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = px(4f)),
            ) {
                Face(scorer.photo, px(34f))
                Spacer(Modifier.width(px(10f)))
                Text(
                    PlayerNames.ar(scorer.name),
                    color = TextPrimary,
                    fontFamily = Tajawal,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = px(22f).value.sp,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    scorer.minute?.let { ltr("$it", "\u2032") } ?: "",
                    color = TextSecondary,
                    fontSize = px(19f).value.sp,
                )
            }
        }
    }
}

@Composable
private fun SubBody(state: IslandState.Substitution, px: (Float) -> Dp) {
    val side = if (state.home) state.info.home else state.info.away
    Column {
        Header(
            chip = CHIP_SUB,
            club = side.name,
            crest = side.crestUrl,
            minute = state.minute?.let { ltr("$it", "\u2032") },
            px = px,
        )
        Divider(px)
        SwapRow("خرج", state.outName, state.outPhoto, px)
        Spacer(Modifier.height(px(12f)))
        SwapRow("دخل", state.inName, state.inPhoto, px)
    }
}

@Composable
private fun SwapRow(label: String, name: String?, photo: String?, px: (Float) -> Dp) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            color = TextSecondary,
            fontFamily = Tajawal,
            fontSize = px(23f).value.sp,
            modifier = Modifier.width(px(70f)),
            textAlign = TextAlign.Start,
        )
        Spacer(Modifier.width(px(14f)))
        Face(photo, px(44f))
        Spacer(Modifier.width(px(12f)))
        Text(
            name?.let { PlayerNames.ar(it) } ?: "الاسم لم يصل بعد",
            color = if (name == null) TextSecondary else TextPrimary,
            fontFamily = Tajawal,
            fontWeight = FontWeight.Bold,
            fontSize = px(28f).value.sp,
            maxLines = 1,
        )
    }
}

@Composable
private fun CautionBody(state: IslandState.Caution, px: (Float) -> Dp) {
    val side = if (state.home) state.info.home else state.info.away
    Column {
        Header(
            chip = CHIP_CARD,
            club = side.name,
            crest = side.crestUrl,
            minute = state.minute?.let { ltr("$it", "\u2032") },
            px = px,
        )
        Divider(px)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .rotate(-12f)
                    .size(width = px(20f), height = px(28f))
                    .clip(RoundedCornerShape(px(5f)))
                    .background(if (state.red) Color(0xFFD7263D) else CardYellow)
                    .border(px(1.5f), Color(0xFF8A6A12), RoundedCornerShape(px(5f))),
            )
            Spacer(Modifier.width(px(16f)))
            Face(state.photo, px(44f))
            Spacer(Modifier.width(px(12f)))
            Text(
                state.player?.let { PlayerNames.ar(it) } ?: "الاسم لم يصل بعد",
                color = if (state.player == null) TextSecondary else TextPrimary,
                fontFamily = Tajawal,
                fontWeight = FontWeight.Bold,
                fontSize = px(28f).value.sp,
                maxLines = 1,
            )
        }
    }
}

/** The calm state: minute, both crests, the score. Nothing else. */
@Composable
private fun CollapsedBody(state: IslandState.Collapsed, px: (Float) -> Dp) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val minute = state.tick.minute
            if (minute != null) {
                Text(
                    ltr("$minute", "\u2032"),
                    color = Gold,
                    fontWeight = FontWeight.Bold,
                    fontSize = px(28f).value.sp,
                    maxLines = 1,
                    style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr),
                )
                Spacer(Modifier.width(px(18f)))
            }
            Crest(state.info.away.crestUrl, px(38f))
            Spacer(Modifier.width(px(14f)))
            val score = scoreText(state.tick.homeGoals, state.tick.awayGoals)
            if (score.isNotBlank()) {
                Text(
                    score,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = px(30f).value.sp,
                    maxLines = 1,
                    style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr),
                )
            }
            Spacer(Modifier.width(px(14f)))
            Crest(state.info.home.crestUrl, px(38f))
        }
    }
}

@Composable
private fun PrayerBody(state: IslandState.Prayer, px: (Float) -> Dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .clip(RoundedCornerShape(px(10f)))
                .background(ChipFill)
                .padding(horizontal = px(16f), vertical = px(8f)),
        ) {
            Text(
                "أذكار",
                color = Gold,
                fontFamily = Tajawal,
                fontWeight = FontWeight.Bold,
                fontSize = px(24f).value.sp,
            )
        }
        Spacer(Modifier.width(px(30f)))
        Column(horizontalAlignment = Alignment.Start) {
            Text(
                state.title,
                color = TextPrimary,
                fontFamily = Tajawal,
                fontWeight = FontWeight.Bold,
                fontSize = px(30f).value.sp,
                maxLines = 1,
            )
            if (state.subtitle != null) {
                Text(
                    state.subtitle,
                    color = TextSecondary,
                    fontFamily = Tajawal,
                    fontSize = px(21f).value.sp,
                    maxLines = 1,
                )
            }
        }
    }
}

// ---------------------------------------------------------------- parts

/** Home on the right, away on the left: the same side everywhere. */
@Composable
private fun ScoreLine(
    info: MatchInfo,
    homeGoals: Int?,
    awayGoals: Int?,
    px: (Float) -> Dp,
    crestSize: Float,
    scoreSize: Float,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Crest(info.away.crestUrl, px(crestSize))
            Spacer(Modifier.width(px(22f)))
            val score = scoreText(homeGoals, awayGoals)
            if (score.isNotBlank()) {
                Text(
                    score,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold,
                    fontSize = px(scoreSize).value.sp,
                    maxLines = 1,
                    style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr),
                )
            }
            Spacer(Modifier.width(px(22f)))
            Crest(info.home.crestUrl, px(crestSize))
        }
    }
}

/**
 * The score as the card draws it: away first, then home, because the row is laid
 * out left to right with the away crest on the left. Each number therefore sits
 * beside its own crest, which is the only way a viewer reads who is winning
 * without reading the log.
 */
internal fun scoreText(home: Int?, away: Int?): String {
    // Unknown goals mean no score at all: the field is removed, never a dash.
    val h = home ?: return ""
    val a = away ?: return ""
    return "$a - $h"
}

private fun scorersFor(fromFeed: List<Scorer>, fromTicks: List<Goal>): List<Scorer> {
    // The live tick is the record of what has actually happened: a goal the
    // feed named there is a goal of this match, with the minute it was scored.
    // The served scorer list is the fallback for a match with no live goal
    // events (a card built from the fixture alone). A goal whose name has not
    // arrived yet contributes no row, rather than a dash or an invented name.
    val live = fromTicks.sortedBy { it.minute ?: 0 }
        .mapNotNull { g -> g.player?.let { Scorer(name = it, minute = g.minute, photo = g.photo) } }
    if (live.isNotEmpty()) return live
    return fromFeed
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
