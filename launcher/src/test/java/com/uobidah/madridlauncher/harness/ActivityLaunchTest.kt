package com.uobidah.madridlauncher.harness

import android.os.Looper
import com.uobidah.madridlauncher.MainActivity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Boots the real activity through the real manifest path and draws it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class ActivityLaunchTest {

    @Test
    fun launcherActivityStartsAndRenders() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull("activity did not start", activity)
        shadowOf(Looper.getMainLooper()).idle()

        val bitmap = RenderHarness.capture(activity.window.decorView)
        RenderHarness.assertRendered(bitmap, "activity-launch")
        RenderHarness.save(bitmap, "00-activity-launch")

        assertFalse("activity finished during launch", activity.isFinishing)
        controller.pause().stop().destroy()
    }
}
