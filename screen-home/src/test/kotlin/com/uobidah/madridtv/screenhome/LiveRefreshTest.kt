package com.uobidah.madridtv.screenhome

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A live read must not rebuild the home. The card views keep their identity and their listeners, so the D-pad can never
 * land on a view that has been thrown away and the picture cannot shake every three seconds. Focus is not asserted here
 * because an unattached harness tree never takes focus; the instances are what this proves.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1280dp-h720dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LiveRefreshTest {

    private val ctx: Application get() = ApplicationProvider.getApplicationContext()

    private fun card(key: String, club: String, score: Int, minute: String) = CardModel(
        key, club, "real-madrid", "1", "ريال سوسيداد", "real-sociedad", "2",
        "الدوري الإسباني", "الجولة 23", CardState.LIVE, HomeModelBuilder.liveWord(minute, false),
        score, 0, null, "الجمعة 4 ديسمبر", "بي إن سبورت 1", "خليل البلوشي", null, null,
        emptyList(), emptyList()
    )

    private fun model(score: Int, minute: String) = HomeModel(
        StatusModel("الجمعة 4 ديسمبر", "24 جمادى الآخرة 1448", false, "3:50:12 ص"),
        listOf(card("a", "ريال مدريد", score, minute), card("b", "مانشستر يونايتد", 0, minute)),
        PrayerModel.Ready(emptyList(), "الفجر", "01:13:48", 0.4f, false),
        WeatherModel.Ready("16°", "صافي", WeatherIcon.SUN, false),
        emptyList(), null, emptyList(), NewsBand(), null, emptyList(), "ساقولة"
    )

    private fun texts(v: View): List<String> {
        val out = ArrayList<String>()
        if (v is TextView) out += v.text.toString()
        if (v is ViewGroup) for (i in 0 until v.childCount) out += texts(v.getChildAt(i))
        return out
    }

    @Test fun aLiveReadKeepsTheCardViewsAndChangesTheirContent() {
        val v = HomeScreenView(ctx)
        v.bind(model(1, "51"), HomeSkins.of(DEFAULT_HOME_STYLE)) { null }
        val before = v.cardViews.toList()
        // Three columns on the home: the two cards the fixture carries, plus the held place of the club with no card.
        // The held place holds its column and is not a card, so the cards are two and the columns are three.
        assertEquals("the fixture should draw two cards", 2, before.size)
        assertEquals("the fixture should draw three columns", 3, v.cardSlots)

        v.refreshLive(model(3, "67"))

        assertEquals("a live read rebuilt the cards instead of updating them", before, v.cardViews.toList())
        assertTrue("the same card views must still be the ones on screen", before[0] === v.cardViews[0])
        val after = texts(v.cardViews[0])
        assertTrue("the new score was not drawn: $after", after.any { it.trim() == "3" })
        assertTrue("the new minute was not drawn: $after", after.any { it.contains("67") })
    }
}
