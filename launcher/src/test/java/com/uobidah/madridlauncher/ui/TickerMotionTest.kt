package com.uobidah.madridlauncher.ui

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import com.uobidah.madridlauncher.data.TickerClock
import com.uobidah.madridlauncher.harness.RenderHarness
import com.uobidah.madridlauncher.ui.sections.NewsTicker
import java.io.File
import java.io.FileOutputStream
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * He asked twice for a line that moves like a train and is still moving when he
 * comes back. This measures the moving itself: two frames, the clock moved
 * between them, and the pixels that shifted, in pixels.
 *
 * The composition is drawn straight into a Bitmap rather than through the Compose
 * test rule, because a marquee never idles and the rule waits for idle.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "ar-rEG-w1920dp-h1080dp-mdpi")
class TickerMotionTest {

    private val line = "الأهلي يهزم بريميرو دي أغوستو بأربعة أهداف في كأس العالم للأندية"

    @Test
    fun theLineTravelsAtSixtyDpPerSecond() {
        var now = 1_000_000L
        TickerClock.nowMs = { now }
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val view = ComposeView(activity)
        activity.setContentView(view)
        view.setContent {
            Box(Modifier.width(900.dp).height(40.dp)) {
                // The line of headlines is what the strip draws now; the old
                // single-headline path is gone, so a test that passes only
                // `headlines` would measure an empty strip.
                NewsTicker(
                    headlines = line,
                    items = listOf(line),
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                )
            }
        }
        val looper = shadowOf(Looper.getMainLooper())
        repeat(4) { looper.idleFor(Duration.ofMillis(16)) }
        val at0 = RenderHarness.capture(view, 900, 40)

        // 60 dp/s at mdpi is 60 px/s, so one second must be 60 px and two
        // seconds 120 px. Three frames, two deltas, all printed.
        now += 1_000L
        repeat(3) { looper.idleFor(Duration.ofMillis(16)) }
        val at1 = RenderHarness.capture(view, 900, 40)

        now += 1_000L
        repeat(3) { looper.idleFor(Duration.ofMillis(16)) }
        val at2 = RenderHarness.capture(view, 900, 40)

        save(at0, "ticker-frame-0s")
        save(at1, "ticker-frame-1s")
        save(at2, "ticker-frame-2s")
        val d1 = bestShift(at0, at1, 40, 520, 300)
        val d2 = bestShift(at1, at2, 40, 520, 300)
        val total = bestShift(at0, at2, 40, 520, 300)
        println("HARNESS ticker px at t=0 -> t=1s: $d1 (expect 60)")
        println("HARNESS ticker px at t=1s -> t=2s: $d2 (expect 60)")
        println("HARNESS ticker px at t=0 -> t=2s: $total (expect 120)")
        assertTrue("the ticker did not move in the first second (shift=$d1)", d1 > 20)
        assertTrue("the ticker did not move in the second second (shift=$d2)", d2 > 20)
        assertEquals("the first second moved the wrong distance", 60.0, d1.toDouble(), 8.0)
        assertEquals("the second second moved the wrong distance", 60.0, d2.toDouble(), 8.0)
        assertEquals("the two seconds did not add up", 120.0, total.toDouble(), 10.0)
    }

    @Test
    fun aShortLineTravelsAtTheSameSpeedAsALongOne() {
        // The original defect: a headline narrower than the strip stood still.
        // Same two seconds, a fifth of the text, and the same 120 px.
        var now = 1_000_000L
        TickerClock.nowMs = { now }
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val view = ComposeView(activity)
        activity.setContentView(view)
        val short = "الأهلي يفوز"
        view.setContent {
            Box(Modifier.width(900.dp).height(40.dp)) {
                NewsTicker(
                    headlines = short,
                    items = listOf(short),
                    modifier = Modifier.fillMaxWidth().height(40.dp),
                )
            }
        }
        val looper = shadowOf(Looper.getMainLooper())
        repeat(4) { looper.idleFor(Duration.ofMillis(16)) }
        val first = RenderHarness.capture(view, 900, 40)
        now += 2_000L
        repeat(3) { looper.idleFor(Duration.ofMillis(16)) }
        val second = RenderHarness.capture(view, 900, 40)
        save(first, "ticker-short-a")
        save(second, "ticker-short-b")
        val shift = bestShift(first, second, 40, 520, 300)
        println("HARNESS short-line shift after 2000 ms = ${shift}px (expected 120)")
        assertEquals("a short line moved a different distance", 120.0, shift.toDouble(), 8.0)
    }

    @Test
    fun theSameClockPutsTheLineInTheSamePlace() {
        assertEquals(300f, TickerClock.offsetPx(5_000L, 600f, 60f), 0.01f)
        assertEquals(120f, TickerClock.offsetPx(12_000L, 600f, 60f), 0.01f)
        assertEquals(0f, TickerClock.offsetPx(0L, 600f, 60f), 0.01f)
    }

    private fun save(bitmap: android.graphics.Bitmap, name: String) {
        val dir = File(System.getProperty("harness.screenshots") ?: "build/screenshots")
        dir.mkdirs()
        FileOutputStream(File(dir, "$name.png")).use {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /** Horizontal displacement, in px, that best lines the two frames up. */
    private fun bestShift(a: android.graphics.Bitmap, b: android.graphics.Bitmap, from: Int, to: Int, max: Int): Int {
        var best = 0
        var bestScore = Long.MAX_VALUE
        for (s in -max..max) {
            var score = 0L
            var counted = 0
            var x = from
            while (x < to) {
                val bx = x + s
                if (bx in 0 until b.width) {
                    score += kotlin.math.abs(lum(a.getPixel(x, 20)) - lum(b.getPixel(bx, 20)))
                    counted++
                }
                x += 2
            }
            if (counted > 20 && score < bestScore) {
                bestScore = score
                best = s
            }
        }
        return kotlin.math.abs(best)
    }

    private fun lum(pixel: Int): Int {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val bl = pixel and 0xFF
        return (r * 299 + g * 587 + bl * 114) / 1000
    }
}
