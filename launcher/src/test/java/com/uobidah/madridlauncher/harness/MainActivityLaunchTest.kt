package com.uobidah.madridlauncher.harness

import androidx.test.core.app.ActivityScenario
import com.uobidah.madridlauncher.MainActivity
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Smoke test: the real launcher activity must start and stay alive. The box has
 * no network, so the data lanes fall back; what this proves is that startup
 * itself does not throw and the activity reaches RESUMED.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class MainActivityLaunchTest {

    @Test
    fun launches() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                check(!activity.isFinishing) { "MainActivity finished during startup" }
                check(activity.window.decorView.width >= 0)
            }
        }
    }
}
