package com.uobidah.madridtv

import android.view.View
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The menu, opened the way the app opens it, on the window his TV actually reports: 1920x1080 at 640dp across, density 3.0.
 *
 * This is the guard for the defect that survived three reports: the menu was added to the router's container before the
 * first destination, and the router cleared that container, so open() ran on a view that was never in the window. A test
 * that calls open() on a menu it holds cannot see that. This one goes through the real Router, in the real order.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w640dp-h360dp-land-xxhdpi")
class RouterMenuOnHisTvTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private fun menu() = SideMenu(ctx, object : SideMenu.Host {
        override fun openHisn() {}
        override fun openAllMatches() {}
        override fun openPlayer() {}
        override fun openChannels() {}
        override fun openIptv() {}
override fun openQuran() {}
    })

    @Test
    fun theMenuOpensThroughTheRouterAndDrawsItsPanel() {
        val wrap = FrameLayout(ctx)
        val m = menu()
        // The order MainActivity uses: the menu is in the container before the first destination is shown.
        wrap.addView(m, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        val router = Router(ctx, wrap)
        router.register(Dest.HOME) { View(ctx) }
        router.open(Dest.HOME)
        assertSame("the router must not detach the menu", wrap, m.parent)

        val spec = View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
        val hspec = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY)
        wrap.measure(spec, hspec); wrap.layout(0, 0, 1920, 1080)

        m.open(wrap)
        wrap.measure(spec, hspec); wrap.layout(0, 0, 1920, 1080)

        assertTrue("the menu is visible", m.visibility == View.VISIBLE)
        assertSame("the menu is still in the window", wrap, m.parent)
        assertEquals("the menu is the last child, so nothing opaque is drawn over it", wrap.childCount - 1, wrap.indexOfChild(m))
        assertTrue("the panel has width", m.panel.width > 0)
        assertTrue("the panel has height", m.panel.height > 0)
        assertTrue("the panel is inside the window", m.panel.width <= 1920 && m.panel.left >= 0)
        assertTrue("the panel carries its rows", m.panel.childCount >= 3)
    }
}
