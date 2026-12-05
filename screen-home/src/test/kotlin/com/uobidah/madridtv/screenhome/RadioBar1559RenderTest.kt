package com.uobidah.madridtv.screenhome

import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The owner's TV layout box: 1559x720. Renders the real bar with the radio playing, next to the 1280x720 harness, so
 * the radio chip's width can be seen where it will actually be drawn.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1559dp-h720dp-mdpi-notouch")
class RadioBar1559RenderTest : HomeRenderBase() {
    override val pxW = 1559
    override val pxH = 720
}
