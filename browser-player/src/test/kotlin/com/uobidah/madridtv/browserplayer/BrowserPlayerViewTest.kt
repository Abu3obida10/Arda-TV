package com.uobidah.madridtv.browserplayer

import android.app.Application
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class FakeEngine : PaneEngine {
    override var listener: PaneEngine.Listener? = null
    private var playingState = false
    var mutedState = true
    override val isPlaying: Boolean get() = playingState
    var played: StreamRequest? = null
    var released = false
    override fun attach(surface: android.view.SurfaceView?) {}
    override fun play(req: StreamRequest) { played = req; playingState = true }
    override fun setPlaying(playing: Boolean) { playingState = playing }
    override fun setMuted(muted: Boolean) { mutedState = muted }
    override fun release() { released = true }
}

class FakeHost : BrowserPlayerHost {
    var exits = 0
    var picks = ArrayList<Int>()
    override fun onExit() { exits++ }
    override fun onPickRequested(pane: Int) { picks += pane }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w1280dp-h720dp-hdpi")
class BrowserPlayerViewTest {
    private val ctx: Application get() = org.robolectric.RuntimeEnvironment.getApplication()
    private val engines = ArrayList<FakeEngine>()

    private fun make(host: FakeHost = FakeHost()): BrowserPlayerView =
        BrowserPlayerView(ctx, host) { FakeEngine().also { engines += it } }

    private fun force(v: View) { v.forceLayout(); if (v is ViewGroup) for (i in 0 until v.childCount) force(v.getChildAt(i)) }

    private fun layout(v: BrowserPlayerView) {
        force(v)
        v.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1920, 1080)
    }

    private fun focus(v: BrowserPlayerView, i: Int) {
        v.requestFocus()
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, if (i == 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT))
    }

    private fun feed(v: BrowserPlayerView, vw: Int, vh: Int) {
        for (i in 0 until v.paneCount()) {
            focus(v, i)
            v.openStream("https://a.b/s$i.m3u8")
            v.paneAt(i)!!.setVideoSizeForTest(vw, vh)
        }
    }

    @Test fun surfaceMatchesTargetInEveryModeAndSplit() {
        for (split in SplitMode.entries) for (mode in AspectMode.entries) {
            val v = make()
            v.setSplit(split)
            v.setAspect(mode)
            layout(v)
            for (i in 0 until v.paneCount()) {
                focus(v, i)
                v.openStream("https://a.b/x.m3u8")
                v.paneAt(i)!!.setVideoSizeForTest(1280, 720)
            }
            layout(v)
            for (i in 0 until v.paneCount()) {
                val p = v.paneAt(i)!!
                val want = AspectMode.targetSize(mode, p.width, p.height, 1280, 720)
                val b = p.surfaceBounds()
                assertEquals("$split $mode pane $i w", want[0], b[2] - b[0])
                assertEquals("$split $mode pane $i h", want[1], b[3] - b[1])
                // centred
                assertEquals(Math.abs((p.width - want[0]) / 2), Math.abs(b[0]))
            }
        }
    }

    @Test fun fullscreenPaneIsTheWholeScreenAndHalvesDoNotOverlap() {
        val v = make(); layout(v)
        assertEquals(1, v.paneCount())
        assertEquals(1920, v.paneAt(0)!!.width); assertEquals(1080, v.paneAt(0)!!.height)
        v.setSplit(SplitMode.HALVES); layout(v)
        assertEquals(2, v.paneCount())
        val a = v.paneAt(0)!!; val b = v.paneAt(1)!!
        assertTrue(a.left >= b.right)            // pane 0 on the right
        assertTrue(a.right <= 1920 && b.left >= 0)
        assertTrue(a.width > 900 && b.width > 900)
    }

    @Test fun onlyTheActivePaneHasSound() {
        val v = make(); v.setSplit(SplitMode.HALVES); layout(v)
        v.openStream("https://a.b/1.m3u8")
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
        v.openStream("https://a.b/2.m3u8")
        assertEquals(1, v.activeIndex())
        assertEquals(2, engines.size)
        assertEquals(1, engines.count { !it.mutedState })
        assertFalse(engines[1].mutedState)
    }

    @Test fun rightKeyReachesPaneZeroInRtl() {
        val v = make(); v.setSplit(SplitMode.HALVES); layout(v)
        v.requestFocus()
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
        assertEquals(1, v.activeIndex())
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(0, v.activeIndex())
    }

    @Test fun okOnEmptyPaneAsksTheApp() {
        val h = FakeHost(); val v = make(h); layout(v); v.requestFocus()
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals(listOf(0), h.picks)
        assertEquals(PanePlayerView.Content.EMPTY, v.paneAt(0)!!.content)
    }

    @Test fun backLeavesOnlyFromPanes() {
        val h = FakeHost(); val v = make(h); layout(v); v.requestFocus()
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        assertEquals(1, h.exits)
    }

    @Test fun nonWebAddressesAreRefused() {
        val v = make(); layout(v)
        for (u in listOf("intent://x#Intent;end", "market://details?id=a", "file:///a.mp4", "javascript:alert(1)", "vnd.youtube:x", "content://a/b")) {
            v.openStream(u); v.openPage(u)
        }
        assertEquals(0, engines.size)
        assertEquals(PanePlayerView.Content.EMPTY, v.paneAt(0)!!.content)
    }

    @Test fun halvesNeverCreateMoreDecodersThanTheCeiling() {
        val v = make(); v.setSplit(SplitMode.HALVES)
        repeat(4) { v.cycleSplit() }
        assertTrue(v.paneCount() <= SplitMode.MAX_DECODERS)
    }

    @Test fun leavingHalvesReleasesTheSecondDecoder() {
        val v = make(); v.setSplit(SplitMode.HALVES); layout(v)
        feed(v, 1280, 720)
        v.setSplit(SplitMode.FULL)
        assertEquals(1, v.paneCount())
        assertTrue(engines[1].released)
        assertFalse(engines[0].released)
    }

    private fun buttons(v: View, out: MutableList<Button> = ArrayList()): List<Button> {
        if (v is Button && v.visibility == View.VISIBLE) out += v
        if (v is ViewGroup) for (i in 0 until v.childCount) buttons(v.getChildAt(i), out)
        return out
    }

    private fun absLeft(v: View): Int { var x = 0; var c: View? = v; while (c != null) { x += c.left; c = c.parent as? View }; return x }

    @Test fun labelGuardNothingClippedInAnyMode() {
        for (split in SplitMode.entries) for (mode in AspectMode.entries) {
            val v = make(); v.setSplit(split); v.setAspect(mode); layout(v)
            val bs = buttons(v.controlBar())
            assertTrue(bs.size >= 5)
            for (b in bs) {
                val tag = "$split $mode '${b.text}'"
                assertTrue(tag, b.text.isNotBlank())
                assertEquals("$tag lines", 1, b.layout.lineCount)
                assertEquals("$tag ellipsis", 0, b.layout.getEllipsisCount(0))
                val textW = b.layout.getLineWidth(0)
                assertTrue("$tag text ${textW} > button ${b.width}", textW <= b.width - b.paddingLeft - b.paddingRight + 1 || textW <= b.width)
                val l = absLeft(b)
                assertTrue("$tag left $l", l >= 0)
                assertTrue("$tag right ${l + b.width}", l + b.width <= 1920)
            }
        }
    }

    private fun idle(ms: Long) = org.robolectric.shadows.ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS)

    @Test fun barHidesAfterThreeSecondsAndAnyKeyBringsItBack() {
        val v = make(); layout(v); v.requestFocus()
        assertTrue(v.isBarShown())
        idle(2900); assertTrue(v.isBarShown())
        idle(200); assertFalse(v.isBarShown())
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
        assertTrue(v.isBarShown())
        idle(2000)
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
        idle(2000); assertTrue("timer restarts on a key press", v.isBarShown())
        idle(1100); assertFalse(v.isBarShown())
    }

    @Test fun barStaysUpWhileFocused() {
        val v = make(); layout(v); v.requestFocus()
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
        assertTrue(v.controlBar().hasFocus())
        idle(10000)
        assertTrue(v.isBarShown())
    }

    @Test fun neitherPanesNorBarCoverTheScoreStrip() {
        val strip = 120
        for (split in SplitMode.entries) {
            val v = make(); v.setSplit(split); v.setScoreStripHeight(strip); layout(v)
            val limit = 1080 - strip
            val bar = v.controlBar()
            assertTrue("$split bar bottom ${bar.bottom}", bar.bottom <= limit)
            for (i in 0 until v.paneCount()) {
                val p = v.paneAt(i)!!
                val top = (p.parent as View).top
                assertTrue("$split pane $i bottom", top + p.bottom <= limit)
            }
        }
    }

    @Test fun noStripMeansFullHeight() {
        val v = make(); layout(v)
        assertEquals(1080, v.controlBar().bottom)
        assertEquals(1080, v.paneAt(0)!!.bottom)
    }

    @Test fun barOrderIsRightToLeftAndIdenticalInEveryMode() {
        val seen = HashSet<List<String>>()
        for (split in SplitMode.entries) for (mode in AspectMode.entries) {
            val v = make(); v.setSplit(split); v.setAspect(mode); layout(v)
            val vis = v.logicalButtons().filter { it.visibility == View.VISIBLE }
            val xs = vis.map { absLeft(it) }
            for (i in 1 until xs.size) assertTrue("$split $mode: button $i must sit left of button ${i - 1}: $xs", xs[i] < xs[i - 1])
            assertEquals("$split $mode play at the right end", vis.first(), vis.maxByOrNull { absLeft(it) })
            assertEquals("$split $mode close at the left end", vis.last(), vis.minByOrNull { absLeft(it) })
            // The words that are always present keep the same relative order everywhere.
            val common = listOf(v.logicalButtons()[0], v.logicalButtons()[1], v.logicalButtons()[2], v.logicalButtons()[5], v.logicalButtons()[6])
            seen += common.sortedByDescending { absLeft(it) }.map { v.logicalButtons().indexOf(it).toString() }
        }
        assertEquals(1, seen.size)
    }
}
