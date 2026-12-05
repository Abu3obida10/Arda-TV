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
    /** A missing or unreadable asset is named, not swallowed: the failure view has to be able to say which file. */
    @Test fun aMissingAssetIsNamedAndShowsTheFailureView() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        try { QuranEntry.loadData(c, "quran/nope.json"); throw AssertionError("loadData did not throw for a missing asset") }
        catch (e: QuranDataException) { assertEquals("quran/nope.json", e.asset) }
        val v = QuranEntry.create(c, surahAsset = "quran/nope.json")
        assertTrue("a failed read returned ${v.javaClass.simpleName} instead of the failure view", v is QuranFailureView)
        val f = v as QuranFailureView
        assertEquals("quran/nope.json", f.foot.substringBefore(" · "))
        assertTrue("the failure view does not name a failure type", f.foot.substringAfter(" · ").isNotBlank())
    }

    /** Forced throw on the asset path, through create() itself: the failure view is what appears, and it draws its words. */
    @Test fun theFailureViewDrawsItsWordsAtOrAboveTheFloor() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        val v = QuranEntry.create(c, reciterAsset = "quran/nope.json") as QuranFailureView
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(1559, android.view.View.MeasureSpec.EXACTLY),
                  android.view.View.MeasureSpec.makeMeasureSpec(720, android.view.View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1559, 720)
        val bmp = android.graphics.Bitmap.createBitmap(1559, 720, android.graphics.Bitmap.Config.ARGB_8888)
        v.draw(android.graphics.Canvas(bmp))
        // the frame, so the words can be looked at rather than only asserted
        java.io.File(System.getProperty("am.renderDir") ?: "build/quran-renders").apply { mkdirs() }
            .resolve("quran_failure_1559x720.png").outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val texts = v.drawn.map { it.first }
        assertTrue("the message is not on the frame: $texts", texts.contains(v.message))
        assertTrue("the advice is not on the frame: $texts", texts.contains(v.advice))
        assertTrue("the foot is not on the frame: $texts", texts.contains(v.foot))
        for ((s, sp) in v.drawn) assertTrue("'$s' at $sp is under the kit floor", sp >= com.uobidah.madridtv.designkit.Type.MIN)
    }

    @Test fun entryLoadsBundledAssets() {
        val c = ApplicationProvider.getApplicationContext<Context>()
        val d = QuranEntry.loadData(c)
        assertEquals(114, d.surahs.size); assertTrue(d.reciters.size > 200)
    }
}
