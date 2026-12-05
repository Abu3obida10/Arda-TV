package com.uobidah.madridtv.quran

import android.app.Application
import android.graphics.Typeface
import android.text.Layout
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * docs/HARNESS-TRAPS.md names the trap: direction can be resolved LTR while the device is RTL, and then every render is
 * mirrored with nobody noticing. This module ships its own AndroidManifest with android:supportsRtl="true", and the
 * harness still reports the configuration as LTR (measured below). So nothing on this screen reads the configuration
 * direction: every line is laid out with TextDirectionHeuristics.RTL and an explicit alignment. That is what this test
 * pins, because it is what makes the renders evidence.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w960dp-h540dp-land-tvdpi")
class DirectionTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()

    @Test fun everyLineIsLaidOutRightToLeftWhateverTheHarnessConfigurationSays() {
        println("HARNESS-DIR layoutDirection=" + ctx.resources.configuration.layoutDirection + " (0 = LTR, 1 = RTL)")
        val p = QuranText.paint(Typeface.DEFAULT, 20f, 0xFF000000.toInt())
        val l = QuranText.build("بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ", 400, p, Layout.Alignment.ALIGN_NORMAL)
        assertEquals(Layout.DIR_RIGHT_TO_LEFT, l.getParagraphDirection(0))
    }
}
