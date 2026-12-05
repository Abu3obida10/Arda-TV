package com.uobidah.madridtv.screendetails

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.LiveStatus
import com.uobidah.madridtv.contracts.Side
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The two things that would regress silently if someone tidied the card model: a card whose player is still unconfirmed
 * keeps its row, and a second yellow is not drawn as a red.
 *
 * Both come from the base's own CardEvent, so the test pins the behaviour at the page: whatever the model does, the
 * words on the screen have to say the right thing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CardRowTest {

    private val nothing = object : DetailsImages {
        override fun crest(side: Side, header: HeaderUi) = null
        override fun playerPhoto(playerId: String?, playerName: String, imageUrl: String) = null
    }

    private fun drawn(cards: List<CardEvent>): List<String> {
        RuntimeEnvironment.setQualifiers("w1575dp-h728dp-land-260dpi")
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        ctx.applicationInfo.flags = ctx.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
        val ui = DetailsModel.build(
            Fixtures.card(Fixtures.live(LiveStatus.LIVE, 1, 0, "40'")),
            DataResult.Ok(Fixtures.fullDetails()),
            nowMs = 1_795_953_600_000L + 40 * 60_000L,
            cards = cards
        )
        val v = DetailsView(ctx)
        v.bind(ui, nothing)
        repeat(2) {
            v.measure(View.MeasureSpec.makeMeasureSpec(2560, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1183, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, 2560, 1183)
        }
        val out = ArrayList<String>()
        fun walk(x: View) {
            if (x is TextView && x.visibility == View.VISIBLE) out += x.text.toString()
            if (x is ViewGroup && x.visibility == View.VISIBLE) for (i in 0 until x.childCount) walk(x.getChildAt(i))
        }
        walk(v)
        return out
    }

    /** The event happened, so the row is drawn with its minute and its kind; only the name is absent. */
    @Test fun anUnconfirmedNameStillDrawsItsRow() {
        val texts = drawn(listOf(CardEvent("34'", Side.HOME, CardKind.YELLOW, name = null, photo = null, pending = true)))
        assertTrue(texts.any { it.contains("34") }, "the minute is on the page: $texts")
        assertTrue(texts.any { it.contains(Ar.YELLOW) }, "the kind is on the page: $texts")
        // It must not have fallen back to the empty state, which would say nothing happened at all.
        assertTrue(texts.none { it == Ar.CARDS_NONE }, "a pending card is not an empty cards block: $texts")
    }

    /** A second yellow is its own kind: the feed says which, so the page draws which. */
    @Test fun aSecondYellowIsNotDrawnAsARed() {
        val texts = drawn(listOf(CardEvent("52'", Side.AWAY, CardKind.SECOND_YELLOW, name = "محمد صلاح", photo = null, pending = false)))
        assertTrue(texts.any { it.contains(Ar.SECOND_YELLOW) }, "the second yellow is named as one: $texts")
        assertTrue(texts.none { it.contains(Ar.RED) }, "a second yellow is not a red: $texts")
    }

    /** And a real red still reads as a red, so the test above cannot pass by drawing nothing. */
    @Test fun aRedStillReadsAsARed() {
        val texts = drawn(listOf(CardEvent("77'", Side.HOME, CardKind.RED, name = "كالفرت لوين", photo = null, pending = false)))
        assertTrue(texts.any { it.contains(Ar.RED) }, "a red is drawn as a red: $texts")
        assertEquals(false, texts.any { it.contains(Ar.SECOND_YELLOW) })
    }
}
