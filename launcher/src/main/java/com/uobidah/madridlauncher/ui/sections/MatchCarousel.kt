package com.uobidah.madridlauncher.ui.sections

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.Image
import com.uobidah.madridlauncher.data.RemoteImages
import androidx.compose.ui.graphics.Brush
import com.uobidah.madridlauncher.ui.theme.NavyCardAlt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.uobidah.madridlauncher.ui.components.FocusableBox
import com.uobidah.madridlauncher.ui.theme.Gold
import com.uobidah.madridlauncher.ui.theme.NavyBorder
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
    val homeCrest: String? = null,
    val awayCrest: String? = null,
    /** Feed key, so a tap on the card can open the real match. */
    val key: String = "",
    /** Kickoff date and time line, e.g. "الأربعاء 2 ديسمبر · 22:00". */
    val whenLabel: String = "",
    /** Set only once the match has started; the two digits are drawn from these. */
    val homeScore: String? = null,
    val awayScore: String? = null,
    /**
     * Satellite position of the channel, printed on the card every time. The
     * owner reads it to know where the channel sits; 26E is the position his
     * sports channels are on.
     */
    /** Empty unless the channel book actually places this channel on a satellite. */
    val satellite: String = "",
    /** Seconds into the live minute; null whenever the clock must not tick. */
    val seconds: Int? = null,
    /** True when the feed behind the minute has gone quiet. */
    val stale: Boolean = false,
    /** A followed club with no fixture: the card carries the club and one line, nothing else. */
    val emptyState: Boolean = false,
)

@Composable
fun MatchCarousel(
    matches: List<MatchCardUi>,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onOpen: ((MatchCardUi) -> Unit)? = null,
) {
    // Card geometry is a fraction of whatever width the screen gives us, capped
    // at the approved design size, so the same composable fills a phone in
    // portrait, a tablet and the 1920x1080 TV. The design card is 598 wide and
    // 467 tall, an aspect ratio of 0.781.
    if (compact) {
        BoxWithConstraints(modifier.fillMaxWidth()) {
            val cardWidth = maxWidth
            val cardHeight = (cardWidth * 0.77f).coerceIn(250.dp, 470.dp)
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                matches.forEach { match ->
                    MatchCard(match, Modifier.fillMaxWidth().height(cardHeight))
                }
            }
        }
        return
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val gaps = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.cards.gap", 17f) * (minOf(matches.size, 3) - 1).coerceAtLeast(0)
        // 598 is the design card width at the 1836 canvas the approved 16:9
        // render uses. The cap scales with the canvas so a wider panel is
        // actually used instead of leaving empty bands at the sides, while the
        // 16:9 picture stays exactly as approved.
        val widthScale = maxWidth.value / 1836f
        val perCard = ((maxWidth - gaps) / minOf(matches.size, 3).coerceAtLeast(1))
            .coerceAtMost(598.dp * widthScale)
        // The slot on a 1080 screen is taller than the design card. Rather than
        // leaving one wide empty band under the row, the card grows to fill the
        // slot less a 40px gap at each edge, and the gap then matches the space
        // the approved render leaves between the card and the row below it.
        // The approved render's card is 600 x 462 at 1920: the row is not
        // stretched to the slot, the card keeps that shape and the leftover
        // space stays empty above and below it.
        val cardHeight = com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.cards.height", 435f)
        CarouselBody(matches, perCard, cardHeight, modifier, onOpen)
    }
}

@Composable
private fun CarouselBody(
    matches: List<MatchCardUi>,
    cardWidth: Dp,
    cardHeight: Dp,
    modifier: Modifier = Modifier,
    onOpen: ((MatchCardUi) -> Unit)? = null,
) {
    // Cards keep the approved design size (598 x full height, 27px gaps) and are
    // centred when the feed has fewer than three matches. They never stretch to
    // fill the row: a two-match day shows two design-sized cards in the middle.
    if (matches.size <= 3) {
        // The slot is taller than the design card on a 1080 screen; centring the
        // row inside it keeps the card at its approved size and splits the
        // leftover space evenly above and below instead of leaving one band.
        Box(modifier.fillMaxWidth().fillMaxHeight(), contentAlignment = Alignment.Center) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.cards.gap", 17f), Alignment.CenterHorizontally),
            ) {
                matches.forEachIndexed { index, match ->
                    MatchCard(
                        match,
                        Modifier.width(cardWidth).height(cardHeight).testTag("match-card-$index"),
                        forceFocused = com.uobidah.madridlauncher.ui.PreviewFocus.cardIndex == index,
                    ) { onOpen?.invoke(match) }
                }
            }
        }
    } else {
        LazyRow(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.cards.gap", 17f)),
        ) {
            itemsIndexed(matches) { _, match ->
                MatchCard(match, Modifier.width(cardWidth).fillMaxHeight()) { onOpen?.invoke(match) }
            }
        }
    }
}

private val LiveRedCard = Color(0xFFE4403F)

@Composable
fun MatchCard(
    match: MatchCardUi,
    modifier: Modifier = Modifier,
    forceFocused: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val shape = RoundedCornerShape(18.dp)
    // Measured off the approved render at the focused middle card, x=672:
    // y150 (32,19,26) -> y400 (4,8,14) -> y570 (5,0,13). A warm top that cools
    // into the normal card surface.
    val focusedWarm = Brush.verticalGradient(
        0f to Color(0xFF20131A),
        0.55f to Color(0xFF04080E),
        1f to Color(0xFF05000D),
    )
    // Rest is a thin neutral frame; gold means the remote is standing on this
    // card. Nothing else on the home screen is gold, so the focus is unique.
    FocusableBox(
        modifier = modifier,
        shape = shape,
        // Measured off the approved render: the card is darker than the page,
        // (4,7,14) against the screen's (8,12,23).
        background = com.uobidah.madridlauncher.ui.theme.Tokens.color("card", Color(0xFF04070E)),
        borderColor = NavyBorder,
        focusBorderColor = Gold,
        focusBrush = focusedWarm,
        focusedScale = 1.02f,
        forceFocused = forceFocused,
        onClick = onClick,
    ) {
        MatchCardBody(match, Modifier.fillMaxSize())
    }
}

@Composable
private fun MatchCardBody(match: MatchCardUi, modifier: Modifier = Modifier) {
    Column(modifier) {
        Column(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 18.dp, vertical = 14.dp)) {
            Text(
                match.competition,
                color = com.uobidah.madridlauncher.ui.theme.Tokens.color("competition_grey", Color(0xFF8C9BAF)),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().testTag("match-competition"),
                textAlign = TextAlign.End,
            )
            // The approved render puts the state at the top of the card, above
            // the crests, centred, with the date and time under it.
            Text(
                buildString {
                    append(match.stateLabel)
                    match.seconds?.let { append(" \u00B7 "); append(it.toString().padStart(2, '0')); append("\u2033") }
                    if (match.stale) append(" \u00B7 متأخر")
                },
                color = if (match.isLive) LiveRedCard else TextPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            if (match.whenLabel.isNotBlank()) {
                Text(
                    match.whenLabel,
                    color = TextSecondary,
                    fontSize = 15.sp,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(6.dp))
            // Approved layout: the crests hold the card's two sides and never
            // move, the score owns the middle at one-digit and two-digit size,
            // and the scorers run as a column under each crest.
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Row(Modifier.fillMaxWidth()) {
                    TeamSide(match.homeName, match.homeCrest, match.homeScorers, Modifier.weight(1f))
                    ScoreBand(match, Modifier.width(296.dp))
                    TeamSide(match.awayName, match.awayCrest, match.awayScorers, Modifier.weight(1f))
                }
            }
        }
        // A card for a club with no fixture carries the club and one line and
        // nothing else: no "channel not announced" and no "commentator not
        // announced" under a match that does not exist.
        if (match.emptyState) return@Column
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The approved render puts the channel on the right and the
            // commentator, with his label, on the left.
            // No field on this line ever prints "غير معروف" or a bare dash: an
            // unknown channel and an unknown satellite drop out, and a line with
            // nothing left says so once, in the same wording the detail screen
            // uses.
            val channelParts = listOf(match.broadcaster, match.satellite)
                .map { it.trim() }
                .filter { !com.uobidah.madridlauncher.data.isUnknownValue(it) }
            Text(
                if (channelParts.isEmpty()) "لم تعلن القناة بعد" else channelParts.joinToString(" \u00B7 "),
                color = Gold,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
            // The channel is gold and the commentator teal: two existing
            // palette values, far enough apart to separate at TV distance and
            // both distinct from the card's body text.
            Text(
                if (!com.uobidah.madridlauncher.data.isUnknownValue(match.commentator)) "المعلق: ${match.commentator.trim()}" else "لم يعلن المعلق بعد",
                color = com.uobidah.madridlauncher.ui.theme.Teal, fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

/**
 * The middle of the card. A started match draws two score digits either side of
 * a dash; a match that has not started draws its kickoff time in the same band.
 * Both sides are the same width, so a one-digit score sits big and centred and a
 * two-digit one fits without pushing the crests outward.
 */
@Composable
private fun ScoreBand(match: MatchCardUi, modifier: Modifier = Modifier) {
    val home = match.homeScore
    val away = match.awayScore
    Box(modifier.padding(top = 6.dp), contentAlignment = Alignment.TopCenter) {
        if (home != null && away != null) {
            // Two slots, not one string. The teams are the first and last child
            // of the row that holds them, so the home digit is the first slot
            // here and the home team is the first side there: under RTL both
            // land on the right, and no paragraph direction can separate them.
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    home,
                    color = TextPrimary,
                    fontSize = 72.sp,
                    lineHeight = 114.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    style = androidx.compose.ui.text.TextStyle(
                        textDirection = TextDirection.Ltr,
                        fontFeatureSettings = "tnum",
                    ),
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "\u2013",
                    color = TextSecondary,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
                Text(
                    away,
                    color = TextPrimary,
                    fontSize = 72.sp,
                    lineHeight = 114.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                    style = androidx.compose.ui.text.TextStyle(
                        textDirection = TextDirection.Ltr,
                        fontFeatureSettings = "tnum",
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Text(
                match.score,
                color = TextPrimary,
                fontSize = 56.sp,
                lineHeight = 62.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                style = androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

/** Measured off the approved render: the score digits stand 78 px tall. */
@Composable
private fun ScoreDigit(value: String, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Text(
            value,
            color = TextPrimary,
            fontSize = 72.sp,
            lineHeight = 114.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            softWrap = false,
            textAlign = TextAlign.Center,
            style = androidx.compose.ui.text.TextStyle(
                textDirection = TextDirection.Ltr,
                fontFeatureSettings = "tnum",
            ),
        )
    }
}

/**
 * How many goal lines the card holds at 1080 before the block runs into the
 * channel row underneath it. Measured on the card render: four lines sit
 * inside the card, a fifth is cut by the bottom edge.
 */
private const val SCORER_LINES = 3

@Composable
private fun TeamSide(name: String, crestUrl: String?, scorers: List<String>, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // Measured on image-f3d0b3e9.jpg: the crest band is y213..335, 123px tall.
        CrestImage(crestUrl, com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.cards.crest_px", 123f), name)
        Spacer(Modifier.height(6.dp))
        Text(
            name,
            color = TextPrimary,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        // Goals ladder: one name per line, as the approved render shows them.
        // The block is fitted to the card rather than left to run past its
        // bottom edge: three lines, and when the side has more names than that
        // the last line is the count of the rest. A name is never cut to make
        // room, and nothing here is a number the feed did not give: the count
        // is the goals it listed minus the ones already named.
        val shown = if (scorers.size <= SCORER_LINES) scorers else scorers.take(SCORER_LINES - 1)
        val rest = scorers.size - shown.size
        shown.forEach { scorer ->
            // A clipped Arabic name is a different person. The name wraps to a
            // second line rather than being cut: «طاهر محمد طاهر» must read the
            // same on the second goal as on the first.
            Text(
                scorer,
                color = TextPrimary.copy(alpha = 0.85f),
                fontSize = 15.sp,
                maxLines = 2,
                softWrap = true,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (rest > 0) {
            Text(
                "+$rest",
                color = Gold,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CrestImage(url: String?, size: androidx.compose.ui.unit.Dp, name: String = "") {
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
        Box(Modifier.size(size))
    }
}
