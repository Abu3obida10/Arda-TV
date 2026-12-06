package com.uobidah.madridtv.screendetails

import android.app.Application
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.designkit.Kufi
import com.uobidah.madridtv.designkit.Type
import org.json.JSONObject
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

/**
 * The penalty part of the two-team stats block, read from the real published events rather than a made-up fixture.
 *
 * What is asserted is the difference the block turns on: a fixture with an events list and no penalty goal had none,
 * which is a real zero the block still does not draw; a fixture the feed has not covered is not a zero at all and gets
 * nothing; and a penalty with a taker is drawn with his face, or with his initial on the same disc when the feed has no
 * face for him.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ar-w1181dp-h664dp-land-260dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PenaltyBlockTest {

    private val root = JSONObject(File("../fixtures/match_events_sample.json").readText())

    /** Real rows: a cup tie with one away penalty, and a match with six events and no penalty at all. */
    private val withPenalty = "2026-12-01|17:00|vfb-stuttgart|dynamo-dresden"
    private val withoutPenalty = "2026-11-29|16:00|al-ahly-egypt|primeiro-de-agosto"

    private val photos: (String) -> android.graphics.drawable.Drawable = { ColorDrawable(0xFF224466.toInt()) }

    @Test
    fun aPublishedPenaltyIsReadWithItsTakerHisMinuteAndHisPhoto() {
        val ui = MatchEventsReader.penalties(root, withPenalty, "شتوتغارت", "دينامو دريسدن") ?: error("no row")
        assertEquals(1, ui.penalties.size)
        val p = ui.penalties.first()
        assertEquals("توماس كيلر", p.player)
        assertEquals(45, p.minute)
        assertEquals(false, p.home)
        assertEquals(0, ui.homeCount)
        assertEquals(1, ui.awayCount)
        assertNotNull("the published photo was dropped", p.photo)
    }

    @Test
    fun aFixtureWithEventsAndNoPenaltyIsARealZeroThatTheBlockStillDoesNotDraw() {
        val ui = MatchEventsReader.penalties(root, withoutPenalty) ?: error("the fixture is in the events file")
        assertEquals(0, ui.homeCount)
        assertEquals(0, ui.awayCount)
        assertTrue(ui.penalties.isEmpty())
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        assertNull("a row of two zeros was drawn", PenaltyBlock.build(ctx, ui, photos))
    }

    @Test
    fun aFixtureTheFeedHasNotCoveredDrawsNothingRatherThanAZero() {
        assertNull(MatchEventsReader.penalties(root, "2026-12-31|20:00|nobody|nowhere"))
        assertNull(MatchEventsReader.penalties(root, null))
        assertNull(MatchEventsReader.penalties(null, withPenalty))
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        assertNull(PenaltyBlock.build(ctx, null, photos))
    }

    private fun block(ui: PenaltyBlockUi, loader: ((String) -> android.graphics.drawable.Drawable?)? = photos): View {
        RuntimeEnvironment.setQualifiers("ar-w1181dp-h664dp-land-260dpi")
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val v = PenaltyBlock.build(ctx, ui, loader) ?: error("no block")
        v.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        v.layout(0, 0, 1920, v.measuredHeight)
        return v
    }

    private fun texts(v: View): List<TextView> {
        val out = ArrayList<TextView>()
        fun walk(x: View) {
            if (x is TextView) out += x
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
        }
        walk(v)
        return out
    }

    private fun findDisc(v: View): FrameLayout? {
        if (v is FrameLayout) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findDisc(v.getChildAt(i))?.let { return it }
        return null
    }

    @Test
    fun theHomeClubIsTheUpperLineOfTheCountsAndTheAwayClubTheLowerOne() {
        // One club per line, so no bidi run can swap them: the home club is the upper line, always.
        val ui = MatchEventsReader.penalties(root, withPenalty, "شتوتغارت", "دينامو دريسدن")!!
        val v = block(ui)
        val home = texts(v).first { it.text.toString() == "شتوتغارت" }
        val away = texts(v).first { it.text.toString() == "دينامو دريسدن" }
        val col = home.parent.parent as android.view.ViewGroup
        assertEquals("the home club is not the upper line", 0, col.indexOfChild(home.parent as View))
        assertEquals("the away club is not the lower line", 1, col.indexOfChild(away.parent as View))
        assertEquals("the home count is not beside the home name", home.parent.let { (it as android.view.ViewGroup).getChildAt(1) as TextView }.text.toString(), "0")
        assertEquals("the away count is not beside the away name", away.parent.let { (it as android.view.ViewGroup).getChildAt(1) as TextView }.text.toString(), "1")
    }

    @Test
    fun theBlockDrawsTheTitleTheTwoCountsAndOneLinePerPenalty() {
        val ui = MatchEventsReader.penalties(root, withPenalty, "شتوتغارت", "دينامو دريسدن")!!
        val v = block(ui)
        val all = texts(v).map { it.text.toString() }
        assertTrue("no title: $all", all.any { it == PenaltyBlock.TITLE })
        for (want in listOf("شتوتغارت", "0", "1", "دينامو دريسدن")) {
            assertTrue("the counts are missing $want: $all", all.any { it == want })
        }
        assertTrue("the taker is missing: $all", all.any { it == "توماس كيلر" })
        assertTrue("the minute is missing: $all", all.any { it == "45" })
        // Title, two club lines with their two counts, taker, minute: one penalty, and nothing invented beside it.
        assertEquals("unexpected lines: $all", 7, all.size)
    }

    @Test
    fun aTakerWithNoPublishedFaceIsDrawnAsHisInitialOnTheSameDisc() {
        val ui = MatchEventsReader.penalties(root, withPenalty, "شتوتغارت", "دينامو دريسدن")!!
        val withPhoto = block(ui)
        val discWith = findDisc(withPhoto)!!
        assertNotNull("the photo was not drawn", (discWith.getChildAt(0) as? ImageView)?.drawable)
        val noPhoto = block(ui) { null }
        val discWithout = findDisc(noPhoto)!!
        val text = discWithout.getChildAt(0) as TextView
        assertEquals("the initial is not the taker's first letter", "ت", text.text.toString())
        assertEquals("the disc changed size when the photo was missing", discWith.height, discWithout.height)
    }

    @Test
    fun everyNumberIsLatinAndTheTypeIsTheShippingFaceAtTheShippingSize() {
        val ui = MatchEventsReader.penalties(root, withPenalty, "شتوتغارت", "دينامو دريسدن")!!
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val v = block(ui)
        val kufi = Kufi.medium(ctx)
        val bold = Kufi.bold(ctx)
        for (t in texts(v)) {
            val s = t.text.toString()
            assertTrue("Arabic-Indic digits reached the page: $s", s.none { it in '٠'..'٩' || it in '۰'..'۹' })
            val expected = if (t.typeface == bold) bold else kufi
            assertEquals("'$s' is not drawn in the shipping face", expected.toString(), t.typeface.toString())
            val sp = t.textSize / 1.625f
            assertTrue("'$s' is drawn at $sp sp, which is not a shipped size", Math.abs(sp - Type.LABEL) < 0.5f || Math.abs(sp - Type.CAPTION) < 0.5f)
        }
    }
}
