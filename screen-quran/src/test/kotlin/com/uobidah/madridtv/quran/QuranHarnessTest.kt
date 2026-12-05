package com.uobidah.madridtv.quran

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
class QuranHarnessTest {
    @Test fun harnessIs1280WideAndRtl() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        assertTrue(c.resources.displayMetrics.widthPixels in 1278..1280)
        assertEquals(true, (c.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_SUPPORTS_RTL) != 0)
    }
    @Test fun entryLoadsBundledAssets() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        val d = QuranEntry.loadData(c)
        assertEquals(114, d.surahs.size); assertTrue(d.reciters.size > 200)
    }
}
