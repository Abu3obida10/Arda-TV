package com.uobidah.madridtv.screenhome

import android.view.View
import com.uobidah.madridtv.designkit.DockWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The dock's band is the band [DockWindow.fit] computed, not a box that happens to sit under the tiles.
 *
 * The field `dockBand` is a control-shaped thing on the home that no press test covers, because it is not pressable: its
 * fact is geometry. This is that fact, asserted at his window. It is here because a band and the window inside it can
 * drift apart without a single tile looking wrong - the dock would draw its tiles correctly inside a box of the wrong
 * width, and the only symptom would be a clip at the edge or a row that scrolls when it fits.
 *
 * What it pins, for every dock length:
 *  - the window the view holds is the window DockWindow.fit returns for the band the view actually laid out;
 *  - the band holds exactly the window's tiles plus the all-apps tile, and nothing else;
 *  - no child of the band crosses its right edge, which is the clip rule the whole design rests on.
 *
 * Harness, Robolectric, not device proof: the layout and the arithmetic are real, the pixels are not drawn on his TV.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DockBandIsTheWindowsBandTest {
    private val ctx = RuntimeEnvironment.getApplication()

    /** The dock's own constants, as HomeScreenView.dock() uses them: allW 158, gap 12, band from the row's left edge. */
    private val allW = 158f
    private val gap = 12f
    private val floor = 160f
    private val ceiling = 300f

    private fun tiles(n: Int) = (0 until n).map { DockTile("a$it", "تطبيق ${it + 1}", "") }

    private fun model(n: Int) = HomeModel(
        status = StatusModel("الجمعة 4 ديسمبر", null, false, "6:52 م"),
        cards = emptyList(),
        prayer = PrayerModel.Absent,
        weather = WeatherModel.Absent,
        forecast = emptyList(),
        verse = null,
        ticker = emptyList(),
        newsBand = NewsBand(),
        radio = null,
        dock = tiles(n),
        placeName = null
    )

    private fun children(v: View): List<View> = (0 until (v as android.view.ViewGroup).childCount).map { v.getChildAt(it) }

    @Test
    fun theBandIsTheWindowDockWindowFitComputed() {
        val d = ctx.resources.displayMetrics.density
        for (n in listOf(0, 1, 3, 8, 14, 21)) {
            val v = HomeScreenView(ctx).apply { onApp = {}; onAllApps = {} }
            v.bind(model(n), HomeSkins.of(HomeStyle.ROYAL)) { null }
            HomeAudit.render(v, 2560, 1183)
            val win = v.dockWindow
            assertNotNull("dock $n: the home computed no window", win)
            win!!
            // The band as laid out, in the units DockWindow speaks: the box is measured in pixels, the window in design
            // units, and the density is what joins them.
            val bandUnits = v.dockBand.width / d
            assertTrue("dock $n: the band has no width", bandUnits > 0f)
            val expected = DockWindow.fit(bandUnits, allW, gap, floor, ceiling, n)
            assertEquals("dock $n: the band fits a different number of tiles than DockWindow.fit", expected.visible, win.visible)
            assertEquals("dock $n: the window is over a different list length", expected.count, win.count)
            assertEquals(
                "dock $n: the tile width is not the one DockWindow.fit gives for this band",
                expected.tileW, win.tileW, 1.5f
            )
            // The band holds the window's tiles and the all-apps tile, and nothing else: a tile drawn outside the
            // window would be a tile nobody can reach and everybody can see.
            assertEquals(
                "dock $n: the band does not hold exactly the window's tiles plus all-apps",
                win.visible + 1, v.dockBand.childCount
            )
            for (c in children(v.dockBand)) {
                assertTrue("dock $n: a child of the band has no size", c.width > 0 && c.height > 0)
                assertTrue(
                    "dock $n: a child of the band crosses its right edge (" + c.right + " of " + v.dockBand.width + ")",
                    c.right <= v.dockBand.width
                )
                assertTrue("dock $n: a child of the band starts left of it", c.left >= 0)
            }
        }
    }

    @Test
    fun aRowThatFitsDoesNotScrollAndOneThatDoesNotIsReachable() {
        val v = HomeScreenView(ctx).apply { onApp = {}; onAllApps = {} }
        v.bind(model(21), HomeSkins.of(HomeStyle.ROYAL)) { null }
        HomeAudit.render(v, 2560, 1183)
        val win = v.dockWindow!!
        assertTrue("21 apps in this band must scroll, or the tiles would be slivers", win.scrolls)
        assertTrue("the window draws fewer tiles than the list holds", win.visible < win.count)
        assertTrue("the window starts at the top of the list", win.first == 0)
        assertEquals("the window's last drawn index is its first plus what it holds", win.visible - 1, win.last)
        // Every index is reachable by moving the window, which is the promise the dock makes instead of shrinking.
        for (i in 0 until win.count) {
            val moved = win.reveal(i)
            assertTrue("app $i cannot be reached by moving the window", moved.holds(i))
            assertTrue("moving to app $i left the band", moved.first >= 0 && moved.last <= win.count - 1)
        }
    }
}
