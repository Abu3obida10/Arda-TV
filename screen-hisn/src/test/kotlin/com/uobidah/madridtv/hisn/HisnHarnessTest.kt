package com.uobidah.madridtv.hisn

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class HisnHarnessTest {
    @Test fun harnessIs1280WideAndRtl() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        val m = c.resources.displayMetrics
        assertTrue("1280 wide, got ${m.widthPixels}", m.widthPixels in 1278..1280)
        assertTrue(m.heightPixels in 718..720)
        assertEquals(true, (c.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL) != 0)
    }
}
