package com.uobidah.madridtv.screendetails

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.uobidah.madridtv.contracts.DataResult
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The page as the window first sees it: one measure, one layout, nothing forced afterwards.
 *
 * Every other render test in this module lays the page out, forces a full re-layout and lays it out twice more before
 * it looks at anything, so a page that draws its rows only on the second traversal passes all of them. That is the same
 * shape of hole that let this page live at one pixel wide for weeks: the test measured the settled page, and the window
 * shows the first one.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h592dp-xhdpi")
class FirstFrameTest {

    private fun ctx(): Application {
        val c = ApplicationProvider.getApplicationContext<Application>()
        c.applicationInfo.flags = c.applicationInfo.flags or android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL
        return c
    }

    private fun findText(v: View, needle: String): TextView? {
        if (v is TextView && v.text.contains(needle)) return v
        if (v is ViewGroup) for (i in 0 until v.childCount) findText(v.getChildAt(i), needle)?.let { return it }
        return null
    }

    @Test
    fun thePageIsCompleteOnItsFirstTraversal() {
        val ui = DetailsModel.build(Fixtures.card(), DataResult.Ok(Fixtures.fullDetails()), teamStats = TeamStatsFixtures.full)
        val v = DetailsView(ctx())
        v.bind(ui)
        // Exactly what the window does the first time: one measure at the real size, one layout. No forceLayout, no
        // second pass. A page that answers here draws on the first frame; one that builds during layout does not.
        v.measure(
            View.MeasureSpec.makeMeasureSpec(2560, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1183, View.MeasureSpec.EXACTLY)
        )
        v.layout(0, 0, 2560, 1183)

        val goalsFor = findText(v, "38")
        assertNotNull("the goals-for value is on the page after one measure and one layout", goalsFor)
        assertTrue("and it has a width on that first traversal, not zero", goalsFor!!.width > 0)
        val row = goalsFor.parent as? View
        assertTrue("its row has a width too", (row?.width ?: 0) > 0)
    }
}
