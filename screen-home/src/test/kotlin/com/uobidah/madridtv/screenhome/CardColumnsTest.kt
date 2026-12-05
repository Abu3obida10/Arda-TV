package com.uobidah.madridtv.screenhome

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * How wide a card is at each window shape and column count - measured, and held to the three-column width.
 *
 * This is the check that would have caught the stretch. A single card on his 1558-wide surface used to be 1496 units
 * wide, and nothing failed: the dead-space scan cannot see it, because a centred score keeps the largest empty rectangle
 * small while the card still reads as an empty field. The number that catches it is the card's own width, so the width
 * is asserted at n=1, 2, 3 and 4 on both surfaces rather than printed and read by a person.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class CardColumnsTest : HomeRenderBase() {
    override val pxW = 1280
    override val pxH = 720

    /** The three-column width for a surface: the row's span less the two gaps between three cards. */
    private fun threeColumnWidth(w: Int) = ((w - 62f) - 15f * 2f) / 3f

    @Test fun oneFavouriteAndTheCardStretchesToTheWholeRow() {
        for (w in listOf(1280, 1559, 2560)) {
            val v = HomeScreenView(ctx)
            v.bind(model.copy(cards = listOf(model.cards[0])), HomeSkins.of(HomeStyle.ROYAL)) { null }
            val bmp = HomeAudit.render(v, w, 720)
            // The single-card frame is kept as a picture as well as a number: the stretch was invisible to the scan and
            // obvious to the eye, so the eye gets a frame to look at.
            java.io.FileOutputStream(java.io.File(java.io.File(System.getProperty("home.out") ?: "build/home-shots").apply { mkdirs() }, "one_card_" + w + ".png")).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            val card = v.cardViews.first()
            val share = HomeAudit.deadSpaceShare(bmp, HomeAudit.bounds(card))
            println("ONECARD w=" + w + " cardW=" + (card.width / ctx.resources.displayMetrics.density).toInt() + " crest=" + card.crestSizeDrawn.toInt() + " dead=" + "%.3f".format(share))
        }
    }

    /** A card is never wider than it is in a row of three, and a short row lays from the right edge. */
    @Test fun noCardIsWiderThanTheThreeColumnWidthAtAnyColumnCount() {
        val d = ctx.resources.displayMetrics.density
        val four = model.cards + model.cards[0].copy(matchKey = "e", clubName = "برشلونة", clubSlug = "barcelona", oppName = "أتلتيكو مدريد", oppSlug = "atletico")
        for (w in listOf(1280, 1559, 2560)) {
            val limit = threeColumnWidth(w)
            for (n in listOf(1, 2, 3, 4)) {
                val v = HomeScreenView(ctx)
                v.bind(model.copy(cards = four.take(n)), HomeSkins.of(HomeStyle.ROYAL)) { null }
                HomeAudit.layoutOnly(v, w, 720)
                val card = v.cardViews.first()
                val cw = card.width / d
                val ch = card.height / d
                val bmp = HomeAudit.render(v, w, 720)
                val dead = HomeAudit.deadSpaceShare(bmp, HomeAudit.bounds(card))
                println("CARDW w=$w n=$n card=${cw.toInt()}x${ch.toInt()} dead=" + "%.3f".format(dead))
                assertTrue("a card is never wider than the three-column width: w=$w n=$n card=$cw limit=$limit", cw <= limit + 1f)
                // A card is exactly the smaller of its own share of the row and the three-column cap: the cap may narrow
                // a card, and nothing else may change its width.
                val share = ((w - 62f) - 15f * (n - 1)) / n
                // Three columns on the home whatever the count: a missing fixture holds its column, so the width of a
                // card never depends on how many cards happen to have data.
                val want = minOf(share, limit)
                assertTrue("a card is its share or the cap, never another width: w=$w n=$n card=$cw want=$want", cw >= want - 1f && cw <= want + 1f)
                // The row lays from the right edge: the first card's right edge is the row's own right edge, not centred.
                val right = HomeAudit.bounds(card).right / d
                assertTrue("the first card sits at the right edge: w=$w n=$n right=$right", right >= (w - 40) - 2f)
                // Three columns are drawn even when the model carries fewer cards: the held places hold their columns,
                // and they are not cards - a count of the cards on this home is a count of the matches.
                assertTrue("three columns are drawn: w=$w n=$n slots=" + v.cardSlots, v.cardSlots == maxOf(3, n))
                assertTrue("only real matches are cards: w=$w n=$n cards=" + v.cardViews.size, v.cardViews.size == n)
            }
        }
    }
}
