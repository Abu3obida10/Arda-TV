package com.uobidah.madridlauncher.harness

import android.graphics.Bitmap
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Proves the empty-render assertion has teeth: a blank bitmap must be rejected.
 * Without this, a green harness could just mean a harness that never fails.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
class HarnessSelfCheckTest {

    @Test
    fun blankScreenIsRejected() {
        val blank = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        var rejected = false
        try {
            RenderHarness.assertRendered(blank, "self-check")
        } catch (expected: AssertionError) {
            rejected = true
        }
        assertTrue("harness accepted a blank 1920x1080 render", rejected)
    }

    @Test
    fun flatColourIsRejected() {
        val flat = Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888)
        flat.eraseColor(0xFF081229.toInt())
        var rejected = false
        try {
            RenderHarness.assertRendered(flat, "self-check-flat")
        } catch (expected: AssertionError) {
            rejected = true
        }
        assertTrue("harness accepted a single flat colour", rejected)
    }
}
