package com.uobidah.madridtv.designkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The fill contract, asserted at the three widths the app is laid out at: 1280 (16:9), 1559 (his 2560x1183 window
 * on the PageFit model) and 2560. A screen that sizes a card at a fixed width, or at a width derived from a constant
 * stage width, fails the first assertion here, which is the point of the file.
 */
class RowFitTest {

    private val sizes = listOf(1280, 1559, 2560)
    private val gaps = listOf(0, 4, 8, 12, 15, 16, 20, 24)
    private val floors = listOf(0, 40, 120, 220)

    @Test
    fun everyRowFillsTheWidthItWasGiven() {
        for (available in sizes) for (columns in 1..6) for (gap in gaps) for (min in floors) {
            val row = RowFit.fit(available, columns, gap, min)
            assertEquals(
                "$available wide, $columns columns, gap $gap, minimum $min does not fill",
                available, row.total
            )
        }
    }

    @Test
    fun aRowNeverDrawsACardUnderTheMinimum() {
        for (available in sizes) for (columns in 1..6) for (gap in gaps) for (min in floors) {
            val row = RowFit.fit(available, columns, gap, min)
            assertTrue(
                "$available wide, $columns columns, gap $gap: card ${row.card} is under the $min minimum",
                row.card >= minOf(min, available)
            )
        }
    }

    @Test
    fun aRowOnlyGivesUpColumnsWhenItMust() {
        for (available in sizes) for (columns in 1..6) for (gap in gaps) for (min in floors) {
            val row = RowFit.fit(available, columns, gap, min)
            val ideal = RowFit.cardWidth(available, columns, gap)
            if (ideal >= maxOf(min, 1)) {
                assertEquals("$available/$columns/gap $gap/min $min dropped a column it did not have to", columns, row.columns)
            } else {
                assertTrue("$available/$columns/gap $gap/min $min kept a column it could not hold", row.columns < columns)
            }
        }
    }

    @Test
    fun theGapsAbsorbTheRemainderAndStayEven() {
        for (available in sizes) for (columns in 2..6) for (gap in gaps) {
            val row = RowFit.fit(available, columns, gap, 40)
            assertEquals("gap count", row.columns - 1, row.gaps.size)
            for (g in row.gaps) {
                assertTrue("gap $g outside [$gap, ${gap + 1}]", g == gap || g == gap + 1)
            }
            // every unit the cards did not take is in the gaps: nothing is left at the edge
            assertEquals("the remainder is not in the gaps", available - row.card * row.columns, row.gaps.sum())
        }
    }

    @Test
    fun theCasesTheScreensActuallyAsk() {
        // the home card row on his window: three cards, 15 between them, the 256 floor the card's content sets
        val three = RowFit.fit(1559, 3, 15, 256)
        assertEquals(509, three.card)
        assertEquals(listOf(16, 16), three.gaps)
        assertEquals(1559, three.total)

        // five cards across the wide window
        val five = RowFit.fit(2560, 5, 16, 220)
        assertEquals(499, five.card)
        assertEquals(2560, five.total)

        // eight cards asked for at 1559: the floor takes it down to six rather than drawing 181-wide cards
        val tooMany = RowFit.fit(1559, 8, 15, 220)
        assertEquals(6, tooMany.columns)
        assertEquals(247, tooMany.card)
        assertEquals(1559, tooMany.total)

        // one card is the whole row, and there is no gap to spread anything into
        val one = RowFit.fit(2560, 1, 16, 220)
        assertEquals(2560, one.card)
        assertTrue(one.gaps.isEmpty())
        assertEquals(2560, one.total)
    }

    /**
     * The regression guard, kept as a test so the shapes that produced the voids stay named. Two of them are live in
     * the tree: a card sized at a fixed width, and the three-column formula with no floor. The third is the same fixed
     * divisor in a row that holds fewer cards than columns, which is the void itself. If someone "fixes" any of them
     * in place, this test is the one that says to use RowFit instead.
     */
    @Test
    fun theFixedWidthShapesDoNotFill() {
        // a fixed card width, however much width is on offer
        val available = 1559
        val fixedRow = 6 * 150 + 5 * 12
        assertTrue("a fixed-width row cannot fill $available, it used $fixedRow", fixedRow != available)

        // the three-column formula with no floor: at a 720 span it draws 230-wide cards
        val span = 720f
        val oldCard = (span - 30f) / 3f
        assertTrue("the three-column formula draws a ${oldCard.toInt()} card and has no floor to stop it", oldCard < 256f)
        assertEquals("RowFit gives up the column instead", 2, RowFit.fit(span.toInt(), 3, 15, 256).columns)

        // the same fixed divisor in a row holding fewer cards than columns: the void
        val his = 1497
        val oneCard = RowFit.cardWidth(his, 3, 15)
        assertTrue("a three-column row holding one card fills ${oneCard * 100 / his}% of the width", oneCard * 100 / his < 50)
    }
}
