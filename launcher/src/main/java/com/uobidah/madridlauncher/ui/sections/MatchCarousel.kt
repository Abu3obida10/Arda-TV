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
import androidx.compose.ui.text.style.TextOverflow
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
    /** True when the centre refused an id for this side: say it, do not draw a box. */
    val homeRefused: Boolean = false,
    val awayRefused: Boolean = false,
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
    /** The centre's channel state, so the slot can say which case it is. */
    val channelState: String? = null,
    /** A called-off fixture: the card says مؤجلة and never a kickoff time. */
    val postponed: Boolean = false,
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
                // The ladder sets the card's height budget, not the other way
                // round: a side with five or more goals needs three or four rows
                // two-across, so the crest gives up height instead of the last
                // scorer being cut by the card's bottom edge. Measured on the
                // served centre: the longest side carries 8 goals (4 rows).
                val ladderRows = maxOf(
                    (match.homeScorers.size + 1) / 2,
                    (match.awayScorers.size + 1) / 2,
                )
                val crestDp = when {
                    ladderRows >= 5 -> 40.dp
                    ladderRows == 4 -> 48.dp
                    ladderRows == 3 -> 96.dp
                    else -> com.uobidah.madridlauncher.ui.theme.Tokens.dp("geometry.cards.crest_px", 123f)
                }
                // The columns are not equal halves: they follow the goals. In an
                // 8-1 the side with eight needs the room for four rows of two
                // names and the side with one needs a narrow column, so the width
                // follows the ladder instead of the card being split down the
                // middle. Both sides keep a floor, so a 1-0 still reads as two
                // teams and not as one column with a sliver beside it.
                val hg = match.homeScorers.size
                val ag = match.awayScorers.size
                val total = (hg + ag).coerceAtLeast(1).toFloat()
                val homeW = 0.36f + 0.64f * (hg / total)
                val awayW = 0.36f + 0.64f * (ag / total)
                Row(Modifier.fillMaxWidth()) {
                    TeamSide(match.homeName, match.homeCrest, match.homeScorers, crestDp, Modifier.weight(homeW), match.homeRefused)
                    ScoreBand(match, Modifier.width(SCORE_BAND_WIDTH))
                    TeamSide(match.awayName, match.awayCrest, match.awayScorers, crestDp, Modifier.weight(awayW), match.awayRefused)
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
            val channelText = com.uobidah.madridlauncher.data.channelLine(
                match.channelState, match.broadcaster, match.satellite,
            )
            // An empty channel slot is a stated absence, not a blank: «القناة
            // لم تُعلن». It is never a dash and never the word «مؤجلة», which
            // belongs to a called-off fixture and to nothing else.
            Text(
                if (channelText.isEmpty()) "القناة لم تُعلن" else channelText,
                color = Gold,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
            // The channel is gold and the commentator teal: two existing
            // palette values, far enough apart to separate at TV distance and
            // both distinct from the card's body text.
            // No commentator named: the line is simply absent. Printing
            // «غير معروف» where a person would go is a claim about the feed,
            // not about the match.
            if (!com.uobidah.madridlauncher.data.isUnknownValue(match.commentator)) {
                Text(
                    "المعلق: " + match.commentator.trim(),
                    color = com.uobidah.madridlauncher.ui.theme.Teal, fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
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
            // A kickoff the feed does not carry is a sentence, not a score. Drawn
            // at score size it broke into three lines and pushed the club name out
            // of the card, which reads as a broken card, not as an unknown time.
            val unknown = match.score == com.uobidah.madridlauncher.data.MatchJson.UNKNOWN_TIME
            Text(
                match.score,
                color = TextPrimary,
                fontSize = if (unknown) 24.sp else 56.sp,
                lineHeight = if (unknown) 32.sp else 62.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                maxLines = if (unknown) 2 else 1,
                softWrap = unknown,
                style = if (unknown) {
                    androidx.compose.ui.text.TextStyle(textAlign = TextAlign.Center)
                } else {
                    androidx.compose.ui.text.TextStyle(textDirection = TextDirection.Ltr)
                },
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

/** Scorer name size: TV body, one step under the team name, and legible at sofa distance. */
private val SCORER_TEXT_SP = 17

/** The score keeps the middle; the sides get the rest, wide enough for two names a row. */
private val SCORE_BAND_WIDTH = 210.dp

@Composable
private fun TeamSide(
    name: String,
    crestUrl: String?,
    scorers: List<String>,
    crestSize: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
    refused: Boolean = false,
) {
    // Two names to a row, always, and neither of them wraps: a row that wraps
    // reads as one name per row and hides the second. When the rows will not
    // fit, the crest and the type give way together down to the 15px floor,
    // never the pair.
    val rows = (scorers.size + 1) / 2
    val scorerSp = when {
        rows >= 4 -> 15f
        rows == 3 -> 16f
        else -> 17f
    }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // Measured on image-f3d0b3e9.jpg: the crest band is y213..335, 123px tall.
        // A card whose ladder needs more rows shrinks the crest, never the text.
        CrestImage(crestUrl, crestSize, name, refused)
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
        // Goals ladder, two names to a row: five goals read 2, 2, 1 and four read
        // 2, 2. Every scorer the feed names is named - nothing is replaced by a
        // count and nothing is cut. A name may wrap to a second line rather than
        // being clipped, because a cut Arabic name is a different person.
        scorers.chunked(2).forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.Top,
            ) {
                row.forEach { scorer ->
                    Text(
                        scorer,
                        color = TextPrimary.copy(alpha = 0.9f),
                        fontSize = scorerSp.sp,
                        fontWeight = FontWeight.Medium,
                        // Two lines, and an ellipsis if even those run out: a
                        // name clipped mid-word reads as a different player.
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CrestImage(
    url: String?,
    size: androidx.compose.ui.unit.Dp,
    name: String = "",
    refused: Boolean = false,
) {
    var bmp by remember(url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(url) { bmp = url?.let { RemoteImages.load(it) } }
    val image = bmp
    if (refused) {
        // The club is real, its badge is not known: a word, never an empty box.
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Text(
                "غير معرَّف",
                color = TextSecondary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
        return
    }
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
