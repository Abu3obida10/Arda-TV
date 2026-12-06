package com.uobidah.madridtv

import android.graphics.Color
import android.view.View
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The menu's blur on his Android 11 television is the home captured, downscaled hard and drawn back upscaled. The
 * capture used to allocate the whole window first - 1920x1080 in 565 is four megabytes - draw the home into it, and then
 * scale it down: a full frame plus a copy, for an image that is only ever shown at an eighth of its size.
 *
 * Written as the thing that would go red: the capture comes back at the downscaled size and still carries the pixels of
 * the view behind it, so the cheaper path is not a blank or a stretched one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30], qualifiers = "w960dp-h540dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SideMenuBlurCaptureTest {
    private val ctx = RuntimeEnvironment.getApplication()

    private fun host() = object : SideMenu.Host {
        override fun openHisn() {}
        override fun openAllMatches() {}
        override fun openQuran() {}
        override fun openPlayer() {}
        override fun openIptv() {}
        override fun openChannels() {}
    }

    @Test
    fun theBlurCaptureDrawsStraightIntoTheSmallBitmap() {
        val menu = SideMenu(ctx, host())
        val behind = FrameLayout(ctx).apply { setBackgroundColor(Color.RED) }
        val root = FrameLayout(ctx)
        root.addView(behind, 800, 480)
        root.addView(menu, 800, 480)
        root.measure(
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 800, 480)

        val shot = menu.captureDownscaled(behind)

        assertNotNull("the capture returned nothing", shot)
        assertEquals("the capture is not the downscale the blur layer draws", 100, shot!!.width)
        assertEquals("the capture is not the downscale the blur layer draws", 60, shot.height)
        assertEquals("the capture drew none of the view behind it", Color.RED, shot.getPixel(0, 0))
        assertEquals("the capture drew none of the view behind it", Color.RED, shot.getPixel(99, 59))
    }
}
