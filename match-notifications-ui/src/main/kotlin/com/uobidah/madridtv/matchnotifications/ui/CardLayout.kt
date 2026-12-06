package com.uobidah.madridtv.matchnotifications.ui

import com.uobidah.madridtv.matchnotifications.Moment

/** Width of a string at a size, measured in the face that role is drawn in. */
interface TextMetrics {
    fun width(text: String, size: Float, role: PlacedText.Role): Float
}

/** Which side of the card a crest belongs to. The view maps it to a logo; with no slug there is no crest at all. */
enum class CrestSide { HOME, AWAY }

/** A string placed on the card. x is the alignment edge: RIGHT means the text ends at x, LEFT means it starts at x. */
data class PlacedText(
    val text: String,
    val size: Float,
    val x: Float,
    val y: Float,
    val align: Align,
    val role: Role
) {
    enum class Align { LEFT, RIGHT }
    enum class Role { SCORE, MINUTE, CLUBS, NAME, TAG }
}

data class Circle(val cx: Float, val cy: Float, val r: Float)
data class CrestSlot(val side: CrestSide, val cx: Float, val cy: Float, val r: Float)
data class Bar(val x: Float, val y: Float, val w: Float, val h: Float, val radius: Float)
data class Rule(val x1: Float, val y: Float, val x2: Float)

/** One line of the people block: the photo, the name, and the gold tag on the far side. Any of them may be absent. */
data class PersonLine(
    val photo: Circle?,
    val name: PlacedText?,
    val tag: PlacedText?,
    /** The goal this row shows, so the view can ask for that scorer's loaded image. */
    val goal: com.uobidah.madridtv.contracts.Goal? = null
)

/**
 * Everything one card draws, in the card's own space at the scale it was laid out at, plus the notes that say when a
 * rule could not be kept. Nothing is truncated: a string either fits its box or it is reported here.
 */
data class CardFrame(
    val width: Float,
    val height: Float,
    val radius: Float,
    val stroke: Float,
    val accent: Bar,
    val score: PlacedText,
    val minute: PlacedText?,
    val crests: List<CrestSlot>,
    val clubs: PlacedText,
    val divider: Rule?,
    val people: List<PersonLine>,
    /** "+N" for scorers beyond the rows the card can hold, on the last row beside its tag. Null when none. */
    val more: PlacedText?,
    val notes: List<String>
)

/**
 * The compact alert card, solved from the designer's locked 720-space numbers. Every constant below is that number;
 * [layout] multiplies by [scale] so 1.0 is the 720 space and 1.5 the 1080 one, and nothing is hand-placed per screen.
 *
 * Missing data removes its element and moves nothing else. A crest with no slug is not in [CardFrame.crests], a
 * moment with no minute has no [CardFrame.minute] and the score keeps its anchor, and a match with no scorer has no
 * people block at all.
 */
object CardLayout {
    const val BASE_WIDTH = 320f
    const val BASE_HEIGHT = 135f
    const val HEIGHT_WITHOUT_PEOPLE = 94f
    const val LINE_STEP = 48f
    /** The card never shows more than this many scorer rows, so it can never grow past [MAX_HEIGHT]. */
    const val MAX_ROWS = 2
    const val MAX_HEIGHT = BASE_HEIGHT + LINE_STEP * (MAX_ROWS - 1)
    const val MORE_GAP = 6f
    const val PADDING = 16f
    const val RADIUS = 18f
    const val STROKE = 1.5f

    const val SCORE_SIZE = 36f
    const val SCORE_RIGHT = 304f
    const val SCORE_TOP = 10f
    const val MINUTE_SIZE = 14f
    const val MINUTE_RIGHT = 212f
    const val MINUTE_TOP = 22f
    const val CLUBS_SIZE = 10f
    const val CLUBS_TOP = 60f
    const val CLUBS_MAX_WIDTH = 200f
    /** The smallest the club line may be set to before it is reported: a pair that does not fit shrinks, it does not spill. */
    const val CLUBS_FLOOR = 7f
    const val DIVIDER_Y = 78f
    const val CREST_R = 13f
    const val PHOTO_R = 15f
    const val PHOTO_CX = 289f
    const val PHOTO_CY = 106f
    const val NAME_SIZE = 11.5f
    const val NAME_FLOOR = 11f
    const val NAME_RIGHT = 266f
    const val NAME_TOP = 97f
    const val NAME_MAX_WIDTH = 150f
    const val TAG_SIZE = 9.5f
    const val TAG_LEFT = 18f
    const val TAG_TOP = 96f
    const val TAG_AR = "هدف"

    /** Goals by match time, newest first. Equal times keep the feed's order, later entries first. */
    fun newestFirst(moment: Moment) = moment.goals.withIndex()
        .sortedWith(compareByDescending<IndexedValue<com.uobidah.madridtv.contracts.Goal>> {
            it.value.minute * 1000 + (it.value.added ?: 0)
        }.thenByDescending { it.index })
        .map { it.value }

    /** The number of scorer lines this moment shows. A kickoff has none. */
    fun peopleCount(moment: Moment): Int = minOf(moment.goals.size, MAX_ROWS)

    /** Card height in the 720 space: one scorer is the locked 135, each further scorer adds exactly one line. */
    fun baseHeight(people: Int): Float =
        if (people <= 0) HEIGHT_WITHOUT_PEOPLE else BASE_HEIGHT + LINE_STEP * (people - 1)

    /**
     * Lays one card out. [figure] is the prominent number already formatted: the score, or the kickoff time in the
     * viewer's zone. [metrics] measures a string in the face its role is drawn in, in the space the layout is in, so
     * tests drive it with the measured widths of the real Arabic strings and the view with the platform's own.
     */
    fun layout(moment: Moment, figure: String, scale: Float, metrics: TextMetrics): CardFrame {
        val notes = ArrayList<String>()
        val people = peopleCount(moment)

        val score = PlacedText(
            figure, SCORE_SIZE * scale, SCORE_RIGHT * scale, SCORE_TOP * scale,
            PlacedText.Align.RIGHT, PlacedText.Role.SCORE
        )
        val minute = moment.minuteAr?.let {
            PlacedText(
                it, MINUTE_SIZE * scale, MINUTE_RIGHT * scale, MINUTE_TOP * scale,
                PlacedText.Align.RIGHT, PlacedText.Role.MINUTE
            )
        }
        if (minute != null) {
            val scoreLeft = SCORE_RIGHT * scale - metrics.width(figure, SCORE_SIZE * scale, PlacedText.Role.SCORE)
            if (scoreLeft < minute.x) notes += "the figure runs into the minute: $figure"
        }

        val crests = ArrayList<CrestSlot>()
        if (moment.homeSlug != null) crests += CrestSlot(CrestSide.HOME, 26f * scale, 30f * scale, CREST_R * scale)
        if (moment.awaySlug != null) crests += CrestSlot(CrestSide.AWAY, 54f * scale, 30f * scale, CREST_R * scale)

        val clubsText = "${moment.homeAr} — ${moment.awayAr}"
        val clubsWidth = metrics.width(clubsText, CLUBS_SIZE * scale, PlacedText.Role.CLUBS) / scale
        // The line shrinks to the floor before it is reported. A club pair that did not fit its box used to be drawn at
        // its full size and run past the card, because a note is not a fix.
        val clubsSize = when {
            clubsWidth <= CLUBS_MAX_WIDTH -> CLUBS_SIZE
            clubsWidth * CLUBS_FLOOR / CLUBS_SIZE <= CLUBS_MAX_WIDTH -> CLUBS_FLOOR
            else -> {
                notes += "the club line needs ${clubsWidth.toInt()} of ${CLUBS_MAX_WIDTH.toInt()} even at $CLUBS_FLOOR"
                CLUBS_FLOOR
            }
        }
        val clubs = PlacedText(
            clubsText, clubsSize * scale, SCORE_RIGHT * scale, CLUBS_TOP * scale,
            PlacedText.Align.RIGHT, PlacedText.Role.CLUBS
        )

        val lines = ArrayList<PersonLine>()
        for ((i, goal) in newestFirst(moment).take(MAX_ROWS).withIndex()) {
            val top = i * LINE_STEP
            val nameWidth = metrics.width(goal.playerNameAr, NAME_SIZE * scale, PlacedText.Role.NAME) / scale
            val nameSize = when {
                nameWidth <= NAME_MAX_WIDTH -> NAME_SIZE
                nameWidth * NAME_FLOOR / NAME_SIZE <= NAME_MAX_WIDTH -> NAME_FLOOR
                else -> {
                    notes += "the name does not fit its box at the $NAME_FLOOR floor: ${goal.playerNameAr}"
                    NAME_FLOOR
                }
            }
            lines += PersonLine(
                goal = goal,
                photo = Circle(PHOTO_CX * scale, (PHOTO_CY + top) * scale, PHOTO_R * scale),
                name = PlacedText(
                    goal.playerNameAr, nameSize * scale, NAME_RIGHT * scale, (NAME_TOP + top) * scale,
                    PlacedText.Align.RIGHT, PlacedText.Role.NAME
                ),
                tag = PlacedText(
                    TAG_AR, TAG_SIZE * scale, TAG_LEFT * scale, (TAG_TOP + top) * scale,
                    PlacedText.Align.LEFT, PlacedText.Role.TAG
                )
            )
        }

        val hidden = moment.goals.size - people
        val more = if (hidden > 0) {
            val tagWidth = metrics.width(TAG_AR, TAG_SIZE * scale, PlacedText.Role.TAG) / scale
            val left = TAG_LEFT + tagWidth + MORE_GAP
            val moreText = "+$hidden"
            val moreWidth = metrics.width(moreText, TAG_SIZE * scale, PlacedText.Role.TAG) / scale
            val nameLeft = NAME_RIGHT - NAME_MAX_WIDTH
            if (left + moreWidth > nameLeft) notes += "the extra-scorers mark does not fit beside the tag: $moreText"
            PlacedText(
                moreText, TAG_SIZE * scale, left * scale, (TAG_TOP + (people - 1) * LINE_STEP) * scale,
                PlacedText.Align.LEFT, PlacedText.Role.TAG
            )
        } else null

        return CardFrame(
            width = BASE_WIDTH * scale,
            height = baseHeight(people) * scale,
            radius = RADIUS * scale,
            stroke = STROKE * scale,
            accent = Bar(313f * scale, 20f * scale, 4f * scale, (baseHeight(people) - 40f) * scale, 2f * scale),
            score = score,
            minute = minute,
            crests = crests,
            clubs = clubs,
            divider = if (people == 0) null else Rule(PADDING * scale, DIVIDER_Y * scale, SCORE_RIGHT * scale),
            people = lines,
            more = more,
            notes = notes
        )
    }
}
