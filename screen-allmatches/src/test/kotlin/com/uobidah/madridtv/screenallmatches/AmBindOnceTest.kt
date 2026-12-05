package com.uobidah.madridtv.screenallmatches

import android.app.Application
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.MatchDay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A bind is not a rebuild. The host hands the screen a fresh read and then the same read again with the crests, and a
 * live minute moves without the list changing: neither may tear the tree down. What he saw was the opposite - the count
 * jumping and the list emptying before it settled - and this is the test that says it cannot come back.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class AmBindOnceTest {
    private val d = Harness.tv

    private fun screen(): AllMatchesScreen {
        RuntimeEnvironment.setQualifiers("+" + d.qualifiers)
        RuntimeEnvironment.setFontScale(1f)
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        return AllMatchesScreen(ctx, Samples.cairo, clock = { Samples.nowMs })
    }

    private fun live(minute: String): DataResult<List<MatchDay>> = DataResult.Ok(listOf(MatchDay(Samples.TODAY, listOf(
        Samples.card("x1", Samples.ms(Samples.TODAY, 20), "\u0627\u0644\u0623\u0647\u0644\u064A", "\u0627\u0644\u0632\u0645\u0627\u0644\u0643",
            live = Samples.live("x1", LiveStatus.LIVE, 1, 0, minute))
    ))))

    @Test fun theSameReadHandedTwiceLeavesTheTreeStanding() {
        val s = screen()
        s.bind(live("75'"), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        val card = Harness.byTag<View>(s, "card:x1")
        val count = Harness.byTag<TextView>(s, "count")?.text?.toString()
        s.bind(live("75'"), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        assertSame("the second bind of the same read rebuilt the list", card, Harness.byTag<View>(s, "card:x1"))
        assertEquals("the count changed on an identical read", count, Harness.byTag<TextView>(s, "count")?.text?.toString())
    }

    @Test fun aMinuteThatMovesUpdatesThePillAndNotTheCard() {
        val s = screen()
        s.bind(live("75'"), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        val card = Harness.byTag<View>(s, "card:x1")
        s.bind(live("76'"), Samples.favourites, AmLayout.LIST)
        Harness.settle(s, d)
        assertSame("a moved minute rebuilt the card", card, Harness.byTag<View>(s, "card:x1"))
        val minute = Harness.byTag<TextView>(Harness.byTag<View>(s, "card:x1")!!, "kickoff")?.text?.toString()
        assertEquals("the pill did not follow the minute", "76'", minute)
    }

    // Focus is restored by match key, not by index: render() reads the tag of the card that holds focus before it
    // rebuilds and lands on the card with that same tag afterwards (focusLanding). That is what alpha.25 already did and
    // this patch does not change it. It has no test here because a Robolectric window would not give a card focus in the
    // fixture - requestFocus returned false on a hosted, laid-out screen - and a test that cannot take focus cannot
    // prove where focus lands. Saying so is better than a green assertion that proves nothing.
}
