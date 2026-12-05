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
 * The side menu lives in the router's container. Router.show() used to call removeAllViews(), which detached the menu
 * on the first destination, so open() ran on a view that was not in the window.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RouterKeepsMenuTest {
    private val ctx = RuntimeEnvironment.getApplication()

    @Test
    fun showingAndReturningNeverDetachesTheMenu() {
        val wrap = FrameLayout(ctx)
        val menu = View(ctx)
        wrap.addView(menu)
        val router = Router(ctx, wrap)
        router.register(Dest.HOME) { View(ctx) }
        router.register(Dest.ALL_MATCHES) { View(ctx) }
        router.open(Dest.HOME)
        assertSame("the menu is still attached after the first destination", wrap, menu.parent)
        router.open(Dest.ALL_MATCHES)
        router.back()
        assertSame("the menu is still attached after a screen change and a back", wrap, menu.parent)
        assertEquals("one screen plus the menu, never a pile of old screens", 2, wrap.childCount)
        assertTrue("the screen sits under the menu", wrap.indexOfChild(menu) > 0)
    }
}
