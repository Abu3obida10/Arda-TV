package com.uobidah.madridtv

import android.widget.FrameLayout
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** No placeholder path: an unregistered destination is refused, so a title-only screen cannot be reached at all. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RouterRefusesUnregisteredTest {
    private val ctx = RuntimeEnvironment.getApplication()

    @Test
    fun anUnregisteredDestinationIsRefused() {
        val router = Router(ctx, FrameLayout(ctx))
        assertFalse(router.isRegistered(Dest.SETTINGS))
        assertThrows(IllegalStateException::class.java) { router.open(Dest.SETTINGS) }
        assertTrue("a refused open must not leave a destination on the back stack", router.depth == 0)
    }
}
