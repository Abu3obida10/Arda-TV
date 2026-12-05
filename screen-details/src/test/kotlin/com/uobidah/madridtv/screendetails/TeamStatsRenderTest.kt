package com.uobidah.madridtv.screendetails

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchCard
import com.uobidah.madridtv.contracts.Side
import com.uobidah.madridtv.designkit.Palette
import com.uobidah.madridtv.designkit.Space
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The team block drawn by the real view: clipping is measured on the laid-out tree, the bars are measured by diffing
 * the frame with the bar hidden (so a card background can never be mistaken for a bar), and the scorer lines are
 * measured by where the name and its value sit.
 *
 * Renders are harness pictures, not app screenshots: they come from this test at the sizes below. Each picture is the
 * published team_stats.json row for one match, drawn under that match's own header. The page carries no score, no goals,
 * no lineups and no previous meetings, because the source publishes none of those for a fixture that has not kicked off:
 * no picture can be read as another match's page, or as a result that does not exist.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h540dp-tvdpi")
class TeamStatsRenderTest {

    private data class Screen(val name: String, val w: Int, val h: Int, val qualifiers: String)

    private val screens = listOf(
        // His TV as it reports itself: 1920x1080 at 640dp across, density 3.0.
        Screen("tv1920x1080dp640", 1920, 1080, "w640dp-h360dp-xxhdpi"),
        Screen("tv1280x720", 1280, 720, "w960dp-h540dp-tvdpi"),
        // His TV's other window: 1559x720, the same layout at a wider window than 1280x720. A row that fits at 1559 and
        // hangs off at 1280 is the defect he reports first, so both are rendered and both are audited.
        Screen("tv1559x720", 1559, 720, "w1169dp-h540dp-tvdpi"),
        Screen("tv2560x1183", 2560, 1183, "w1280dp-h592dp-xhdpi")
    )

    private val out = File(System.getProperty("am.renderDir") ?: "build/renders").apply { mkdirs() }

    private fun ctx(): Application {
        val c = ApplicationProvider.getApplicationContext<Application>()
        c.applicationInfo.flags = c.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
        return c
    }

    /**
     * The card of the real fixture the published row belongs to: the clubs, competition, kickoff and status that
     * match_live.json prints for that ys_match_id. Nothing on it is chosen for looks.
     */
    private fun cardOf(
        key: String, kickoffUtc: String, competition: String, home: String, away: String, homeSlug: String, awaySlug: String
    ): MatchCard {
        val millis = Instant.parse(kickoffUtc).toEpochMilli()
        val live = Fixtures.live(LiveStatus.NOT_STARTED, null, null).copy(
            matchKey = key, date = kickoffUtc.substring(0, 10), kickoffUtcMs = millis,
            homeAr = home, awayAr = away, competitionAr = competition
        )
        return Fixtures.card(live).copy(
            matchKey = key, kickoffUtcMs = millis, competitionAr = competition, roundAr = null,
            homeNameAr = home, awayNameAr = away, homeSlug = homeSlug, awaySlug = awaySlug
        )
    }

    private fun fullCard() = cardOf(
        "2026-12-06|15:15|athletic-club|real-madrid", "2026-12-06T15:15:00Z", "الدوري الإسباني",
        "أتلتيك بلباو", "ريال مدريد", "athletic-club", "real-madrid"
    )

    private fun halfCard() = cardOf(
        "2026-12-05|13:00|red-arrows-fc|as-maniema-union", "2026-12-05T13:00:00Z", "كأس الكونفيدرالية",
        "ريد أروز", "مانيما", "red-arrows-fc", "as-maniema-union"
    )

    private fun neitherCard() = cardOf(
        "2026-12-05|15:00|york-city|carlisle-united", "2026-12-05T15:00:00Z", "كأس الاتحاد الإنجليزي",
        "يورك سيتي", "كارلايل يونايتد", "york-city", "carlisle-united"
    )

    /**
     * The page for that card. The details are the empty shape on purpose: the source publishes no score, goal, lineup
     * or previous meeting for a fixture that has not kicked off, and a borrowed one is what put a 2-1 score under a
     * "not started" header in the last pictures.
     */
    private fun uiOf(card: MatchCard, t: TeamStatsMatch?) =
        DetailsModel.build(
            card,
            DataResult.Ok(Fixtures.bareDetails().copy(matchKey = card.matchKey, kickoffUtcMs = card.kickoffUtcMs)),
            teamStats = t
        )

    private fun laidOut(s: Screen, ui: DetailsUi, images: DetailsImages = DetailsImages.None): DetailsView {
        RuntimeEnvironment.setQualifiers(s.qualifiers)
        val v = DetailsView(ctx())
        v.bind(ui, images)
        fun lay() {
            v.measure(View.MeasureSpec.makeMeasureSpec(s.w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(s.h, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, s.w, s.h)
        }
        lay()
        v.selectTab(0)
        forceAll(v); lay(); forceAll(v); lay()
        return v
    }

    private fun forceAll(v: View) {
        v.forceLayout()
        if (v is ViewGroup) for (i in 0 until v.childCount) forceAll(v.getChildAt(i))
    }

    private fun findText(v: View, needle: String): TextView? {
        if (v is TextView && v.text.contains(needle)) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), needle)?.let { return it }
        return null
    }

    /** How many drawn labels carry [needle]: a name on three rows is a different picture from a name on two. */
    private fun countText(v: View, needle: String): Int {
        var n = if (v is TextView && v.text.contains(needle)) 1 else 0
        if (v is ViewGroup) for (i in 0 until v.childCount) n += countText(v.getChildAt(i), needle)
        return n
    }

    /** Every picture the page actually draws, found by type: a face slot that holds an image. */
    private fun collectPictures(v: View, out: MutableList<ImageView>) {
        if (v is ImageView) { if (v.drawable != null) out += v; return }
        if (v is ViewGroup) for (i in 0 until v.childCount) collectPictures(v.getChildAt(i), out)
    }

    /**
     * Harness pictures for the face slot: a plain disc, so a row that has a face can be seen to hold one. Not a face, and
     * no crest, because this test is about the player rows and a crest would change the header under the audit.
     */
    private object HarnessFaces : DetailsImages {
        private fun disc(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
        override fun crest(side: Side, header: HeaderUi) = null
        override fun playerPhoto(playerId: String?, playerName: String, imageUrl: String) = disc(0xFFA8C0FA.toInt())
    }

    /**
     * The two things the block was asked for by voice, drawn and counted rather than assumed: the penalties row with the
     * away side's own leader, and a face in every player row whose file row carries one. The loader stands in with a
     * plain disc, so what this proves is the row and the slot, never the face itself.
     *
     * The home side's only listed player has a published 0, which is a count and not a leader: that side of the row is
     * empty, and this picture is where that shape is seen rather than described.
     */
    @Test
    fun theBlockDrawsThePenaltiesRowAndAFaceForEveryPlayerWhoHasOne() {
        for (s in listOf(
            Screen("tv1280x720", 1280, 720, "w960dp-h540dp-tvdpi"),
        // His TV's other window: 1559x720, the same layout at a wider window than 1280x720. A row that fits at 1559 and
        // hangs off at 1280 is the defect he reports first, so both are rendered and both are audited.
        Screen("tv1559x720", 1559, 720, "w1169dp-h540dp-tvdpi"),
            Screen("tv2560x1183", 2560, 1183, "w1280dp-h592dp-xhdpi")
        )) {
            val v = laidOut(s, uiOf(fullCard(), TeamStatsFixtures.fullWithPenalties), HarnessFaces)
            val col = v.content
            assertNotNull("${s.name}: the penalties row is not drawn", findText(col, Ar.BLOCK_PENALTIES))
            // The rule, not a count of rows in one fixture: the same page without the penalties row must name this man
            // exactly once fewer. A hard 3 here was a number written against one data set, and it broke the moment the
            // fixture changed; the difference between the two pages is the row the block was asked for.
            val without = laidOut(s, uiOf(fullCard(), TeamStatsFixtures.full), HarnessFaces)
            val withRow = countText(col, "كيليان مبابي")
            val withoutRow = countText(without.content, "كيليان مبابي")
            assertEquals(
                "${s.name}: the away leader must gain exactly one row when the penalties row is drawn",
                withoutRow + 1, withRow
            )
            val pictures = ArrayList<ImageView>()
            collectPictures(col, pictures)
            // The three rows of this fixture whose own row carries a face: the home scorer, the away scorer, and the
            // away penalty leader, whose count and face come off that same row.
            assertTrue(
                "${s.name}: ${pictures.size} face slots hold an image: the three rows that carry a face must hold one",
                pictures.size >= 3
            )
        }
    }

    /** Every disc the page draws in a face slot, found by its shape, never by its place in the tree. */
    private fun collectDiscs(v: View, out: MutableList<TextView>) {
        val bg = v.background
        // A crest slot is also a disc now - it holds the club's monogram when no crest arrived - and it is a different
        // thing from a player's face fallback, so it is skipped by its tag rather than by its shape.
        val isCrest = (v.tag as? String)?.startsWith("crestSlot") == true
        if (v is TextView && bg is GradientDrawable && bg.shape == GradientDrawable.OVAL && !isCrest) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) collectDiscs(v.getChildAt(i), out)
    }

    private fun collectNames(v: View, out: MutableList<TextView>, skip: View) {
        if (v is TextView && v !== skip) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) collectNames(v.getChildAt(i), out, skip)
    }

    /**
     * What a player row draws when the loader returns nothing for his face: his own initial on a disc, in the muted ink,
     * in the face's own square. Nothing asserted this before, and an unasserted fallback is how a blank row or a
     * silhouette reaches the screen. The letter is checked against the names in the disc's own row, so it can only be
     * his own.
     */
    @Test
    fun aPlayerWithoutAFaceDrawsHisInitialOnADisc() {
        val s = Screen("tv1280x720", 1280, 720, "w960dp-h540dp-tvdpi")
        val v = laidOut(s, uiOf(fullCard(), TeamStatsFixtures.full), DetailsImages.None)
        val col = v.content
        val discs = ArrayList<TextView>()
        collectDiscs(col, discs)
        assertTrue("the loader returned nothing and only ${discs.size} face slots drew a disc", discs.size >= 5)
        val face = (ctx().resources.displayMetrics.density * 32f).roundToInt()
        for (d in discs) {
            assertEquals("a disc is not the face's own width: ${d.width}", face, d.width)
            assertEquals("a disc is not the face's own height: ${d.height}", face, d.height)
            val letter = d.text.toString()
            assertEquals("a disc does not carry one letter: '$letter'", 1, letter.length)
            assertEquals("a disc is not in the muted ink", Palette.textMuted, d.currentTextColor)
            val bg = d.background as GradientDrawable
            assertEquals("a disc is not on the card ink", Palette.cardStrong, bg.color?.defaultColor)
            val row = d.parent as? ViewGroup ?: error("a disc is not inside a row")
            val names = ArrayList<TextView>()
            collectNames(row, names, d)
            assertTrue(
                "the disc's letter '$letter' starts no name in its own row",
                names.any { it.text.toString().trim().startsWith(letter) }
            )
        }
    }

    private fun rectIn(root: View, v: View): Rect {
        var x = 0
        var y = 0
        var c: View? = v
        while (c != null && c !== root) { x += c.left; y += c.top; c = c.parent as? View }
        return Rect(x, y, x + v.width, y + v.height)
    }

    /** The width every value cell of the card has: one number column at each edge. */
    private fun cellWidth(): Int = DetailsView.valueCellPx(ctx())

    /**
     * The value cell of one side that belongs to [label]: the cell of the shared width nearest it on its own line, on
     * the requested side of the card. Found by where it sits, not by walking the tree up from the label, so it does not
     * depend on how deep the label is nested or on which view wraps it.
     */
    private fun valueCell(col: ViewGroup, label: String, home: Boolean): TextView {
        val t = findText(col, label) ?: error("no row $label")
        val lr = rectIn(col, t)
        val cells = ArrayList<TextView>()
        collectCells(col, cells)
        val gapOf = { r: Rect -> if (home) r.left - lr.right else lr.left - r.right }
        val line = cells.map { it to rectIn(col, it) }
            .filter { (_, r) -> if (home) r.centerX() > col.width / 2 else r.centerX() <= col.width / 2 }
            .filter { (_, r) -> r.top <= lr.centerY() && r.bottom >= lr.centerY() }
        check(line.isNotEmpty()) {
            "'$label' at $lr has no ${if (home) "home" else "away"} value cell on its line; " +
                "the card's cells are at " + cells.map { rectIn(col, it).toString() }
        }
        val pick = line.sortedBy { gapOf(it.second) }.first()
        // A player row carries his rank chip and his face between the name and the value cell, so the air between them
        // is the chip, the face, their margins and the slack this check always allowed. The chip is bound to the value
        // rather than to the name, which is what RankBesideValueTest asserts; here the bound only has to catch a value
        // pinned to the far edge of the other side's half.
        val slack = dp(32f + 2f * Space.XS + 24f + 40f)
        assertTrue(
            "'$label': the nearest ${if (home) "home" else "away"} value cell '${pick.first.text}' is " +
                "${gapOf(pick.second)}px away, not beside it",
            gapOf(pick.second) <= slack
        )
        return pick.first
    }

    private fun drawColumn(v: DetailsView): Bitmap {
        val col = v.content
        val bmp = Bitmap.createBitmap(col.width, col.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        // The page paints its own ground. Filling the canvas first would hide a wrong background behind a right one,
        // and the agreed design's ground is a gradient that a flat fill would erase.
        v.background?.let { it.setBounds(0, 0, bmp.width, bmp.height); it.draw(canvas) }
        v.drawFullPage(canvas)
        return bmp
    }

    /** Clipping and occupancy, measured on the laid-out tree the page draws. */
    private fun audit(v: View, path: String, rootW: Int, out: MutableList<String>) {
        if (v.right > rootW + 1 || v.left < -1) out += "$path: ${v.javaClass.simpleName} outside width l=${v.left} r=${v.right} root=$rootW"
        if (v.visibility == View.GONE) return
        if (v is TextView) {
            val l = v.layout
            val label = "$path '${v.text.toString().take(30)}'"
            if (l == null) out += "$label: no layout"
            else {
                for (i in 0 until l.lineCount) if (l.getEllipsisCount(i) > 0) out += "$label: ellipsized line $i"
                val avail = v.width - v.paddingLeft - v.paddingRight
                for (i in 0 until l.lineCount) if (l.getLineRight(i) - l.getLineLeft(i) > avail + 1) out += "$label: line $i wider than box"
                if (v.height < l.height) out += "$label: height ${v.height} < text ${l.height}"
                if (v.width <= 0 && v.text.isNotEmpty()) out += "$label: zero width"
            }
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) {
            val ch = v.getChildAt(i)
            if (ch.visibility == View.VISIBLE && v.width > 0 && (ch.right > v.width + 1 || ch.left < -1)) out += "$path: child ${ch.javaClass.simpleName} escapes parent ${v.javaClass.simpleName}"
            audit(ch, path, rootW, out)
        }
    }

    @Test
    fun theBlockDrawsCleanForEveryShapeTheFileContains() {
        val problems = ArrayList<String>()
        val shapes = listOf(
            Triple("full", fullCard(), TeamStatsFixtures.full),
            Triple("half", halfCard(), TeamStatsFixtures.half),
            Triple("neither", neitherCard(), TeamStatsFixtures.neither)
        )
        for (s in screens) for ((name, card, t) in shapes) {
            val v = laidOut(s, uiOf(card, t))
            val col = v.content
            val c = ctx()
            if (col.width < s.w - c.resources.displayMetrics.density * 24) problems += "${s.name}/$name: the page does not span the window: ${col.width} of ${s.w}"
            if (col.right != s.w) problems += "${s.name}/$name: the page is not anchored to the window edge: right=${col.right} window=${s.w}"
            audit(col, "${s.name}/$name", s.w, problems)
            // What the shape must actually contain.
            if (name == "full" || name == "half") {
                assertNotNull("${s.name}/$name: no team card", findText(col, Ar.SEC_TEAMS))
                assertNotNull("${s.name}/$name: no table block", findText(col, Ar.BLOCK_TABLE))
                assertNotNull("${s.name}/$name: no legend home", findText(col, card.homeNameAr!!))
                assertNotNull("${s.name}/$name: no legend away", findText(col, card.awayNameAr!!))
            } else {
                assertNull("${s.name}/$name: a row too thin for a card drew one", findText(col, Ar.BLOCK_TABLE))
            }
            // The frame is pinned to the window this run claims: a wrong-size config cannot satisfy its own check.
            assertEquals("${s.name}: the page is not laid out at the window the render names", s.w, v.width)
            val bmp = Bitmap.createBitmap(s.w, col.height.coerceAtLeast(s.h), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            // The page paints its own ground, so the render shows the background the app would draw.
            v.background?.let { it.setBounds(0, 0, bmp.width, bmp.height); it.draw(canvas) }
            v.drawFullPage(canvas)
            File(out, "team-block-$name-${s.name}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun theAveragesNoteAndTheScorerLinesAreDrawnInWords() {
        RuntimeEnvironment.setQualifiers("w960dp-h540dp-tvdpi")
        val v = laidOut(Screen("tv1280x720", 1280, 720, "w960dp-h540dp-tvdpi"), uiOf(fullCard(), TeamStatsFixtures.full))
        val col = v.content
        assertNotNull("the averages block does not say in words that the numbers are per match", findText(col, Ar.AVERAGE_NOTE))
        assertNotNull("the coach row is gone", findText(col, Ar.COACH))
        assertNotNull(findText(col, "إيدين تيرزيتش"))
        assertNotNull(findText(col, "كيليان مبابي"))
        assertNotNull(findText(col, "أليكس بيرينغر"))
    }

    /**
     * The layout assertions below only mean something if the harness draws Arabic with real advances. A fallback font
     * that measures every Arabic string as a few pixels would make them all pass for the wrong reason, so this checks
     * the font itself on four labels the full fixture always draws, each of which must measure several times its own
     * font size. A label from a block the fixture does not carry would test nothing, so none is used here.
     */
    @Test
    fun theHarnessDrawsArabicWithRealMetrics() {
        RuntimeEnvironment.setQualifiers("w960dp-h540dp-tvdpi")
        val v = laidOut(Screen("tv1280x720", 1280, 720, "w960dp-h540dp-tvdpi"), uiOf(fullCard(), TeamStatsFixtures.full))
        for (label in listOf(Ar.SEC_TEAMS, Ar.BLOCK_TABLE, Ar.BLOCK_FORM, Ar.AVERAGE_NOTE)) {
            val t = findText(v.content, label) ?: error("no label '$label' in the card")
            val measured = t.paint.measureText(t.text.toString())
            val ratio = measured / t.textSize
            assertTrue(
                "the harness measures '${t.text}' (${t.text.length} chars) at ${measured.toInt()}px, " +
                    "${"%.2f".format(ratio)} of its font size: Arabic is being measured with fallback metrics",
                ratio >= 4f
            )
        }
    }

    /** Every view in the tab whose width is the one value cell width the card uses. */
    private fun collectCells(v: View, out: MutableList<TextView>) {
        if (v is TextView && v.visibility == View.VISIBLE && abs(v.width - cellWidth()) <= 1) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) collectCells(v.getChildAt(i), out)
    }

    /** Every bar of the card, found by type, never by its place in the tree. */
    private fun collectBars(v: View, out: MutableList<View>) {
        if (v !is TextView && v.javaClass.simpleName.endsWith("BarView")) { out += v; return }
        if (v is ViewGroup) for (i in 0 until v.childCount) collectBars(v.getChildAt(i), out)
    }

    /**
     * Every number in the card sits in one of two columns: the same left edge for the home side and the same right
     * edge for the away side, whatever block it is in. Cells are found by the one width they all share and sorted by
     * which half of the card they are in, so the test never depends on the order of children in a row.
     */
    @Test
    fun everyNumberSitsInTheSameTwoColumnsInEveryBlock() {
        RuntimeEnvironment.setQualifiers("w960dp-h540dp-tvdpi")
        val v = laidOut(Screen("tv1280x720", 1280, 720, "w960dp-h540dp-tvdpi"), uiOf(fullCard(), TeamStatsFixtures.full))
        val col = v.content
        val slack = (ctx().resources.displayMetrics.density * 2f).toInt()
        val cells = ArrayList<TextView>()
        collectCells(col, cells)
        assertTrue("the card drew ${cells.size} value cells of the shared width: it should have more than a dozen", cells.size >= 12)
        val placed = cells.map { it to rectIn(col, it) }
        val home = placed.filter { it.second.centerX() > col.width / 2 }
        val away = placed.filter { it.second.centerX() <= col.width / 2 }
        assertTrue("no home value cells", home.isNotEmpty())
        assertTrue("no away value cells", away.isNotEmpty())
        val h0 = home.first().second.left
        for ((view, r) in home) assertTrue("home cell '${view.text}' moved from $h0 to ${r.left}", abs(h0 - r.left) <= slack)
        val a0 = away.first().second.right
        for ((view, r) in away) assertTrue("away cell '${view.text}' moved from $a0 to ${r.right}", abs(a0 - r.right) <= slack)
        assertTrue("the home column is not on the card's right half: $h0 of ${col.width}", h0 > col.width / 2)
        assertTrue("the away column is not on the card's left half: $a0 of ${col.width}", a0 < col.width / 2)
    }

    /**
     * The page opens at the top of the card and can reach the last row. The card got taller when it went to one grid,
     * and a taller card in a page that does not scroll would put its bottom out of reach.
     */
    @Test
    fun theCardOpensAtItsTopAndScrollsToItsLastRow() {
        RuntimeEnvironment.setQualifiers("w960dp-h540dp-tvdpi")
        val s = Screen("tv1280x720", 1280, 720, "w960dp-h540dp-tvdpi")
        val v = laidOut(s, uiOf(fullCard(), TeamStatsFixtures.full))
        val col = v.content
        val dp = ctx().resources.displayMetrics.density
        assertEquals("the page did not open at its top", 0, v.scroll.scrollY)
        assertTrue("the card is taller than the window: ${col.height}", col.height > s.h)
        // The first thing in the column is the page header: nothing sits above it, so nothing is cut at the top. Its top
        // may carry the page's own small margin, so the check is that it starts at the top, not that it starts at 0.
        val first = col.getChildAt(0)
        assertTrue("the card does not start at the top of the page: top=${first.top}", first.top in 0..(dp * 8).toInt())
        v.scrollPageTo(col.height)
        v.measure(View.MeasureSpec.makeMeasureSpec(s.w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(s.h, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, s.w, s.h)
        assertTrue(
            "the last row is out of reach: scrollY=${v.scroll.scrollY} window=${s.h} column=${col.height}",
            v.scroll.scrollY + s.h >= col.height - 2
        )
    }

    /**
     * A scorer's value sits against its own name, on its own side: home lines on the right half, away lines on the
     * left half, and the value within a few dp of the name it belongs to. This is the check that failed before: the
     * value was pinned to the far edge of the other side's half.
     */
    @Test
    fun everyScorerValueIsBesideItsOwnName() {
        RuntimeEnvironment.setQualifiers("w960dp-h540dp-tvdpi")
        val v = laidOut(Screen("tv1280x720", 1280, 720, "w960dp-h540dp-tvdpi"), uiOf(fullCard(), TeamStatsFixtures.full))
        val col = v.content
        // The order on the line is value, rank, face, name from the card's edge inward, so the value is bound to its
        // rank rather than to the name: the rank is the number's annotation and must sit immediately beside it. The name
        // then sits one face plus its two margins further in. What this still catches is the old defect: a number pinned
        // to the far edge of the other side's half, hundreds of pixels from the player it belongs to.
        val near = dp(32f + 2f * Space.XS + 20f)
        val valueBound = dp(24f)
        val minGap = dp(Space.XS.toFloat())
        fun ranksOnTheLine(t: TextView): List<TextView> {
            val all = ArrayList<TextView>(); collectNames(col, all, col)
            val r = rectIn(col, t)
            return all.filter { it.text?.toString()?.startsWith("#") == true && Math.abs(rectIn(col, it).centerY() - r.centerY()) <= 4 }
        }
        fun check(name: String, value: String, home: Boolean) {
            val t = findText(col, name) ?: error("no scorer line $name")
            val cell = valueCell(col, name, home)
            assertEquals("$name: the value beside it is not $value", value, cell.text.toString())
            val nr = rectIn(col, t)
            val vr = rectIn(col, cell)
            val rk = ranksOnTheLine(t).minByOrNull { rr0 ->
                val rr = rectIn(col, rr0)
                Math.max(0, Math.max(rr.left, vr.left) - Math.min(rr.right, vr.right))
            } ?: error("$name has no rank on its line")
            val rr = rectIn(col, rk)
            val vGap = Math.max(0, Math.max(rr.left, vr.left) - Math.min(rr.right, vr.right))
            assertTrue("$name: the rank sits $vGap px from its value, bound $valueBound px", vGap <= valueBound)
            val gap = Math.max(0, Math.max(rr.left, nr.left) - Math.min(rr.right, nr.right))
            assertTrue("$name: the rank sits $gap px from its name", gap <= near)
            assertTrue(
                "$name: the rank touches its name, $gap px apart where the card's own spacing is $minGap px",
                gap >= minGap
            )
            val centre = nr.centerX()
            if (home) assertTrue("$name: home line is not on the right half ($centre of ${col.width})", centre > col.width / 2)
            else assertTrue("$name: away line is not on the left half ($centre of ${col.width})", centre < col.width / 2)
        }
        check("أليكس بيرينغر", "5", home = true)
        check("كيليان مبابي", "14", home = false)
        check("جود بيلينغهام", "5", home = false)
    }

    /**
     * The bars are measured by drawing the page twice, once with the bar hidden, and counting the pixels that changed:
     * those are exactly the pixels the bar painted, so the card's own background can never be mistaken for a bar. A
     * real 0 paints no segment, a row with 0 on both sides paints no segment either, and a row with one side absent
     * paints nothing at all, not even the track. Bars are found by type and paired to their row by position, so the
     * test does not depend on how many views deep the bar sits.
     */
    @Test
    fun aGenuineZeroDrawsNoSegmentAndAZeroOnBothSidesDrawsNoBar() {
        RuntimeEnvironment.setQualifiers("w960dp-h540dp-tvdpi")
        val v = laidOut(Screen("tv1280x720", 1280, 720, "w960dp-h540dp-tvdpi"), uiOf(fullCard(), TeamStatsFixtures.full))
        val col = v.content
        val shown = drawColumn(v)
        val bars = ArrayList<View>()
        collectBars(col, bars)
        assertTrue("the card drew no bars at all: ${bars.size}", bars.size >= 6)

        fun barOn(label: String): View {
            val t = findText(col, label) ?: error("no row $label")
            val lr = rectIn(col, t)
            // A row's bar sits one clear gap under its label, so its top is just below the label's bottom edge. The next
            // row's bar is a whole caption lower again, so this window takes the row's own bar and nothing else.
            val hits = bars.map { it to rectIn(col, it) }
                .filter { (_, r) ->
                    r.top >= lr.bottom + dp(Space.XS.toFloat()) - 1 && r.top <= lr.bottom + dp(16f) &&
                        r.left < lr.right && r.right > lr.left
                }
            check(hits.size == 1) {
                "the row '$label' at $lr has ${hits.size} bars under it; the card's bars are at " +
                    bars.map { rectIn(col, it).toString() }
            }
            val clear = hits.first().second.top - lr.bottom
            assertTrue("the caption '$label' sits $clear px above its bar", clear >= dp(Space.XS.toFloat()))
            return hits.first().first
        }

        fun painted(bar: View): Pair<Rect, List<IntArray>> {
            val r = rectIn(col, bar)
            bar.visibility = View.INVISIBLE
            val hidden = drawColumn(v)
            bar.visibility = View.VISIBLE
            val changed = ArrayList<IntArray>()
            for (y in maxOf(0, r.top) until minOf(shown.height, r.bottom)) for (x in maxOf(0, r.left) until minOf(shown.width, r.right)) {
                if (shown.getPixel(x, y) != hidden.getPixel(x, y)) changed += intArrayOf(x, y)
            }
            return r to changed
        }

        fun segments(px: List<IntArray>): Int = px.count { near(shown.getPixel(it[0], it[1]), Palette.gold400) }

        // Own goals: 0 on both sides. The bar paints its track and no segment at all.
        val (_, bothPx) = painted(barOn(Ar.OWN_GOALS))
        assertEquals("a 0-0 row painted a segment", 0, segments(bothPx))

        // Disallowed goals: 0 at home, 4 away. The away half paints a segment, the home half paints none.
        val (oneRect, onePx) = painted(barOn(Ar.DISALLOWED))
        val mid = oneRect.left + oneRect.width() / 2
        assertEquals("the home side of a 0-4 row painted a segment", 0, onePx.count { it[0] >= mid && near(shown.getPixel(it[0], it[1]), Palette.gold400) })
        assertTrue("the away side of a 0-4 row painted no segment", onePx.count { it[0] < mid && near(shown.getPixel(it[0], it[1]), Palette.gold400) } > 0)

        // The half fixture's goals-against row: absent at home, 0 away. Neither a segment nor the track is painted.
        val halfV = laidOut(Screen("tv1280x720", 1280, 720, "w960dp-h540dp-tvdpi"), uiOf(halfCard(), TeamStatsFixtures.half))
        val halfCol = halfV.content
        val halfShown = drawColumn(halfV)
        val halfBars = ArrayList<View>()
        collectBars(halfCol, halfBars)
        val t = findText(halfCol, Ar.GOALS_AGAINST) ?: error("no goals-against row in the half card")
        val lr = rectIn(halfCol, t)
        val hit = halfBars.map { it to rectIn(halfCol, it) }
            .filter { (_, r) ->
                r.top >= lr.bottom + dp(Space.XS.toFloat()) - 1 && r.top <= lr.bottom + dp(16f) &&
                    r.left < lr.right && r.right > lr.left
            }
        check(hit.size == 1) { "the goals-against row at $lr has ${hit.size} bars under it; bars at ${halfBars.map { rectIn(halfCol, it) }}" }
        assertTrue(
            "the goals-against caption sits ${hit.first().second.top - lr.bottom} px above its bar",
            hit.first().second.top - lr.bottom >= dp(Space.XS.toFloat())
        )
        val halfBar = hit.first().first
        val hr = rectIn(halfCol, halfBar)
        halfBar.visibility = View.INVISIBLE
        val halfHidden = drawColumn(halfV)
        halfBar.visibility = View.VISIBLE
        var halfChanged = 0
        for (y in maxOf(0, hr.top) until minOf(halfShown.height, hr.bottom)) for (x in maxOf(0, hr.left) until minOf(halfShown.width, hr.right)) {
            if (halfShown.getPixel(x, y) != halfHidden.getPixel(x, y)) halfChanged++
        }
        assertEquals("a row with one side absent painted something", 0, halfChanged)
    }

    /** Every text the card draws. */
    private fun collectTexts(v: View, out: MutableList<TextView>) {
        if (v is TextView && v.visibility == View.VISIBLE) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) collectTexts(v.getChildAt(i), out)
    }

    private fun dp(v: Float): Int = (ctx().resources.displayMetrics.density * v).toInt()

    /**
     * Every caption keeps a clear gap above its own bar. With the bar sitting on the caption's descenders the label read
     * as struck through by the bar line in the dense blocks, so the gap is measured on every bar the card draws.
     */
    @Test
    fun everyCaptionSitsClearOfItsBar() {
        RuntimeEnvironment.setQualifiers("w960dp-h540dp-tvdpi")
        val v = laidOut(Screen("tv1280x720", 1280, 720, "w960dp-h540dp-tvdpi"), uiOf(fullCard(), TeamStatsFixtures.full))
        val col = v.content
        val bars = ArrayList<View>()
        collectBars(col, bars)
        assertTrue("the card drew no bars at all: ${bars.size}", bars.size >= 6)
        val texts = ArrayList<TextView>()
        collectTexts(col, texts)
        val clear = dp(Space.XS.toFloat())
        for (b in bars) {
            val br = rectIn(col, b)
            val above = texts.map { it to rectIn(col, it) }
                .filter { (_, r) ->
                    r.bottom <= br.top && r.bottom >= br.top - dp(24f) && r.left < br.right && r.right > br.left
                }
            assertTrue("the bar at $br has no caption above it", above.isNotEmpty())
            val nearest = above.sortedBy { br.top - it.second.bottom }.first()
            val gap = br.top - nearest.second.bottom
            assertTrue("the caption '${nearest.first.text}' sits $gap px above its bar at $br", gap >= clear)
        }
    }

    private fun near(a: Int, b: Int): Boolean =
        abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b)) < 40
}
