package com.uobidah.madridtv

import android.app.Activity
import android.os.Looper
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import com.uobidah.madridtv.diag.StartupGuard
import org.robolectric.Shadows.shadowOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * StartupGuard registers an OnDrawListener on the window's ViewTreeObserver to record the first draw, and it never took
 * it off. After that first draw the listener does nothing, and it is still called on every frame for the life of the
 * window, holding the activity it was made for behind it: a per-frame callback that exists to say nothing, for as long
 * as the window lives.
 *
 * Written as the thing that would go red: after the first draw the observer holds no listener of the guard's.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class StartupGuardReleasesItsDrawListenerTest {

    /** The observer keeps its draw listeners in an internal CopyOnWriteArray; this counts what is in it. */
    private fun drawListenerCount(o: ViewTreeObserver): Int {
        val field = ViewTreeObserver::class.java.getDeclaredField("mOnDrawListeners")
        field.isAccessible = true
        val array = field.get(o) ?: return 0
        return array.javaClass.getMethod("size").invoke(array) as Int
    }

    /** The platform dispatches this on every frame; calling it is how a test delivers one draw. */
    private fun dispatchDraw(o: ViewTreeObserver) {
        val dispatch = ViewTreeObserver::class.java.getDeclaredMethod("dispatchOnDraw")
        dispatch.isAccessible = true
        dispatch.invoke(o)
    }

    @Test
    fun theFirstDrawListenerTakesItselfOffTheObserver() {
        val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        val wrap = FrameLayout(activity)
        activity.setContentView(wrap)
        StartupGuard.firstDraw = false

        StartupGuard.watch(activity, wrap)

        val observer = wrap.viewTreeObserver
        assertEquals("watch did not register a draw listener", 1, drawListenerCount(observer))
        dispatchDraw(observer)
        // The removal cannot happen inside onDraw, so the guard posts it: one pass of the queue later it is gone.
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("the first draw was not recorded", StartupGuard.firstDraw)
        assertEquals(
            "the guard's listener stayed on the window's observer after the draw it was made for",
            0,
            drawListenerCount(observer)
        )
    }
}
