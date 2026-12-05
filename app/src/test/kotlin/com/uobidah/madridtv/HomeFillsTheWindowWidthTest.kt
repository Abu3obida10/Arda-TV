package com.uobidah.madridtv

import android.view.View
import android.view.ViewGroup
import com.uobidah.madridtv.screenhome.DockTile
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * His TV reports a 2560x1183 window, which is 2.16 to 1, and the home is drawn on a 16:9 design surface fitted inside it,
 * so 228 pixels on each side of every build he has looked at tonight were the window behind the app, not the app. He read
 * that as the screen being cut short and he was right.
 *
 * This asserts the thing no audit here could see: the drawn home covers the window it was given, measured through the app's
 * own composition, HomeHost inside TvStage, at his window and at the 16:9 window every harness render so far assumed.
 *
 * Red on purpose until TvStage stops fitting a 16:9 box inside a wider window.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w853dp-h394dp-land-xxhdpi")
class HomeFillsTheWindowWidthTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private class Fake : HomeHost.Host {
        override fun openMatch(matchKey: String?) {}
        override fun openFavourites() {}
        override fun openSettings() {}
        override fun openHisn() {}
        override fun openIptv() {}
        override fun openMenu() {}
        override fun openRadio() {}
        override fun openHdmi(port: Int) {}
        override fun canSwitchInput(port: Int) = false
        override fun openApp(tile: DockTile) {}
        override fun openAllApps() {}
    }

    /** The home the app builds, laid out in a window of [w] x [h] pixels, returning the drawn size of the design surface. */
    private fun drawn(w: Int, h: Int): Pair<Float, Float> {
        val host = HomeHost(ctx, Fake(), NoCrest)
        host.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        )
        host.layout(0, 0, w, h)
        val stage = host.getChildAt(0) as ViewGroup
        val surface = stage.getChildAt(0)
        return Pair(surface.width * surface.scaleX, surface.height * surface.scaleY)
    }

    @Test
    fun theHomeCoversHisWindow() {
        val (dw, dh) = drawn(2560, 1183)
        assertEquals("the home must cover his window's width: drawn " + dw + " of 2560", 2560f, dw, 1f)
        assertEquals("and its height: drawn " + dh + " of 1183", 1183f, dh, 1f)
    }

    @Test
    fun theHomeCoversASixteenByNineWindow() {
        val (dw, dh) = drawn(1920, 1080)
        assertEquals("the home must cover a 1920x1080 window's width: drawn " + dw + " of 1920", 1920f, dw, 1f)
        assertEquals("and its height: drawn " + dh + " of 1080", 1080f, dh, 1f)
    }

    @Test
    fun theHomeCoversTheHarnessWindowToo() {
        val (dw, dh) = drawn(1280, 720)
        assertEquals("the home must cover a 1280x720 window's width: drawn " + dw + " of 1280", 1280f, dw, 1f)
        assertEquals("and its height: drawn " + dh + " of 720", 720f, dh, 1f)
    }
}
