package com.uobidah.madridtv.screenhome

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.uobidah.madridtv.designkit.dp
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The card draws a row only when the feed gave its value. His rule: a missing value collapses, because a row reading a
 * word we invented tells him the feed answered when it did not. Before this, a fixture with no commentator printed
 * "لسه" under المعلق on the home screen he reads the scores from.
 *
 * These go red if any absent field comes back as invented text, and the second one goes red if the rows are dropped
 * altogether rather than only when the feed has nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1920dp-h1080dp-mdpi-notouch")
class MatchCardInventedTextTest {
    /** The word the card used to print wherever the feed had nothing. Written as escapes: his font has no glyph for it. */
    private val BANNED = "\u0644\u0633\u0647"

    private val ctx = RuntimeEnvironment.getApplication()
    private val skin = HomeSkins.of(DEFAULT_HOME_STYLE)

    private fun card(channel: String?, commentator: String?, oppName: String?) = CardModel(
        matchKey = "2026-12-06|15:15|athletic-club|real-madrid",
        clubName = "ريال مدريد", clubSlug = "real-madrid", clubFotmobId = null,
        oppName = oppName, oppSlug = "athletic-club", oppFotmobId = null,
        competition = "الدوري الإسباني", round = null, state = CardState.UPCOMING,
        pill = null, clubScore = null, oppScore = null,
        kickoffText = "5:15 م", dateText = "الأحد 6 ديسمبر",
        channel = channel, commentator = commentator, sourceMark = null, venue = null,
        clubScorers = emptyList(), oppScorers = emptyList()
    )

    private fun texts(v: View): List<String> {
        val out = ArrayList<String>()
        if (v is TextView) v.text?.toString()?.let { out.add(it) }
        if (v is ViewGroup) for (i in 0 until v.childCount) out.addAll(texts(v.getChildAt(i)))
        return out
    }

    private fun bound(channel: String?, commentator: String?, oppName: String?) = MatchCardView(ctx).also {
        it.bind(card(channel, commentator, oppName), skin, null, null)
        val w = ctx.dp(360f)
        val h = ctx.dp(246f)
        it.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        it.layout(0, 0, w, h)
    }

    @Test
    fun aCardWithNothingFromTheFeedPrintsNoWordOfItsOwn() {
        val all = texts(bound(null, null, null))
        assertTrue("no text on a card may be the placeholder: " + all, all.none { it == BANNED })
        assertTrue("an absent commentator draws no المعلق row: " + all, all.none { it == HomeText.COMMENTATOR_LABEL })
        assertTrue("an absent channel draws no القناة row: " + all, all.none { it == HomeText.CHANNEL_LABEL })
    }

    @Test
    fun aCardWithTheFeedsValuesStillPrintsTheRows() {
        val all = texts(bound("بي إن سبورت 3", "علي سعيد الكعبي", "أتلتيك بلباو"))
        // The approved card's strip reads "beIN 1 HD | المعلق: رؤوف خليف": the commentator's label carries its colon and
        // the channel is drawn bare, with no label of its own.
        assertTrue("the commentator label must still be drawn when the feed names one: " + all, all.any { it.startsWith(HomeText.COMMENTATOR_LABEL) })
        assertTrue("the commentator the feed named must be on the card: " + all, all.contains("علي سعيد الكعبي"))
        assertTrue("the channel the feed named must be on the card: " + all, all.contains("بي إن سبورت 3"))
        assertTrue("the opponent the feed named must be on the card: " + all, all.contains("أتلتيك بلباو"))
        assertTrue("a card the feed answered carries no placeholder: " + all, all.none { it == BANNED })
    }
}
