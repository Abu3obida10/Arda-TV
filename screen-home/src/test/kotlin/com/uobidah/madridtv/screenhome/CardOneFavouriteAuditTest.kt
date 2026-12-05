package com.uobidah.madridtv.screenhome

import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The one-card and two-card rows, at both widths.
 *
 * These frames exist because the three-card row is the best case and probably the rarest: most nights one of his clubs is
 * not playing, so his home opens on one card or two. A single card used to stretch to the whole row - 1496 units on his
 * surface - with the score floating in the middle of it, and the dead-space scan did NOT catch it, because the score in
 * the middle keeps the largest empty rectangle small while the card still reads as empty. The scan finds fields, not
 * impressions. Do not delete these frames as redundant with the three-card case: this is the only place the short row is
 * measured, and the number that catches it is the card's own width, not the share.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1558dp-h720dp-mdpi-notouch")
class CardOneFavouriteAuditTest : HomeRenderBase() {
    override val pxW = 1558
    override val pxH = 720

    @Test fun aShortRowKeepsTheCardWidthAndLaysFromTheRightEdge() {
        val d = ctx.resources.displayMetrics.density
        for (w in listOf(1280, 1558)) {
            for (n in listOf(1, 2, 3)) {
                val v = HomeScreenView(ctx)
                v.bind(model.copy(cards = model.cards.take(n)), HomeSkins.of(HomeStyle.ROYAL)) { null }
                val bmp = HomeAudit.render(v, w, 720)
                val first = v.cardViews.first()
                val cw = first.width / d
                val threeCol = ((w - 62f) - 30f) / 3f
                val dead = HomeAudit.deadSpaceShare(bmp, HomeAudit.bounds(first))
                println("SHORTROW w=" + w + " n=" + n + " cardW=" + cw.toInt() + " dead=" + "%.3f".format(dead))
                assertTrue("a card is never wider than the three-column width at " + w + ": " + cw, cw <= threeCol + 1f)
                assertTrue("the first card sits at the right edge at " + w + " n=" + n, first.right >= (w - 40) * d - 2f)
                assertTrue("dead space stays under the threshold: " + dead, dead <= 0.28)
            }
        }
    }
}
