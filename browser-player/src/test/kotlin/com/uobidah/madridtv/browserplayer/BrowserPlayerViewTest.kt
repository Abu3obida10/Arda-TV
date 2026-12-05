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
    /** What this stream carries. A fake stream carries nothing until a test says it does. */
    var trackList = PaneTracks()
    var stateValue = PlaybackState(playing = false)
    val textPicks = ArrayList<String?>()
    val audioPicks = ArrayList<String?>()
    val videoPicks = ArrayList<String?>()
    val seeks = ArrayList<Long>()
    override fun attach(surface: android.view.SurfaceView?) {}
    override fun play(req: StreamRequest) { played = req; playingState = true }
    override fun setPlaying(playing: Boolean) { playingState = playing }
    override fun setMuted(muted: Boolean) { mutedState = muted }
    override fun release() { released = true }
    var diag: PaneDiagnostics? = null
    var retries = 0
    override fun diagnostics(): PaneDiagnostics? = diag
    override fun retry() { retries++ }
    override fun tracks(): PaneTracks = trackList
    override fun selectText(id: String?) { textPicks += id; trackList = trackList.copy(selectedText = id) }
    override fun selectAudio(id: String?) { audioPicks += id; trackList = trackList.copy(selectedAudio = id) }
    override fun selectVideo(id: String?) { videoPicks += id; trackList = trackList.copy(selectedVideo = id) }
    override fun seekTo(positionMs: Long) { seeks += positionMs }
    override fun seekBy(deltaMs: Long) { seeks += deltaMs }
    override val state: PlaybackState get() = stateValue
}

class FakeHost : BrowserPlayerHost {
    var exits = 0
    var picks = ArrayList<Int>()
    var displays = ArrayList<PlayerDisplay>()
    var entries = ArrayList<StreamEntry>()
    override fun onExit() { exits++ }
    override fun onPickRequested(pane: Int) { picks += pane }
    override fun onDisplayChanged(display: PlayerDisplay) { displays += display }
    override fun library(): List<StreamEntry> = entries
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

    /**
     * Back is the shrink control, not the stop control: leaving the player screen loses nothing, so the first BACK
     * shrinks the stream to the corner tile and keeps it decoding. The second BACK hands the screen back to the
     * launcher and still does not stop the stream; only release() does that.
     */
    @Test fun backShrinksToTheTileAndNeverStopsTheStream() {
        val h = FakeHost(); val v = make(h); layout(v); v.requestFocus()
        v.openStream("https://a.b/x.m3u8")
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        assertEquals(0, h.exits)
        assertEquals(PlayerDisplay.TILE, v.display)
        assertFalse("the stream keeps playing when it shrinks", engines[0].released)
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        assertEquals(1, h.exits)
        assertFalse(engines[0].released)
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

    /** Every chip the bar draws is a real focus stop with a name: no blank chip, no chip off the screen. */
    @Test fun everyChipIsNamedAndOnTheScreen() {
        for (split in SplitMode.entries) for (mode in AspectMode.entries) {
            val v = make(); v.setSplit(split); v.setAspect(mode); layout(v)
            val chips = v.logicalButtons().filter { it.visibility == View.VISIBLE }
            assertTrue("$split $mode: only ${chips.size} chips", chips.size >= 6)
            for (b in chips) {
                val tag = "$split $mode chip ${b.contentDescription}"
                assertFalse(tag, b.contentDescription.isNullOrBlank())
                assertEquals("$tag draws no text of its own", 0, b.text.length)
                assertTrue("$tag width ${b.width}", b.width > 0)
                val l = absLeft(b)
                assertTrue("$tag left $l", l >= 0)
                assertTrue("$tag right ${l + b.width}", l + b.width <= 1920)
            }
        }
    }

    private fun idle(ms: Long) = org.robolectric.shadows.ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS)

    @Test fun changingTheModeNamesItOverThePictureThenFades() {
        val v = make(); layout(v)
        assertEquals("a fresh player showed a mode name before any change", "", v.modeNameForTest())
        v.setAspect(AspectMode.FILL)
        assertEquals("ملء الشاشة", v.modeNameForTest())
        idle(1_500)
        assertEquals("the mode name stayed on the picture", "", v.modeNameForTest())
        // The bar keeps its icon only: no chip in the row carries a word. The two ten-second stops are the
        // exception the design draws, a ring with the number in it, so a numeric label is not a word.
        for (b in v.logicalButtons()) {
            val label = b.text.toString()
            if (label.isNotEmpty()) assertTrue(
                "chip ${b.contentDescription} draws a word: $label",
                label.toIntOrNull() != null
            )
        }
    }

    @Test fun barHidesAfterItsTimeoutAndAnyKeyBringsItBack() {
        val v = make(); layout(v); v.requestFocus()
        val hide = v.barHideMsForTest()
        assertTrue(v.isBarShown())
        idle(hide - 200); assertTrue("the bar hid early", v.isBarShown())
        idle(300); assertFalse("the bar did not hide", v.isBarShown())
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
        assertTrue("a key press did not bring the bar back", v.isBarShown())
        idle(hide - 1_000)
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_LEFT))
        idle(hide - 1_000); assertTrue("the timer does not restart on a key press", v.isBarShown())
        idle(1_200); assertFalse("the restarted timer did not hide the bar", v.isBarShown())
    }


    @Test fun barStaysUpWhileFocused() {
        val v = make(); layout(v); v.requestFocus()
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN))
        assertTrue(v.controlBar().hasFocus())
        idle(10000)
        assertTrue(v.isBarShown())
    }

    /**
     * The score strip belongs to the launcher, not to the player: with a strip set, the picture ends above it, so a
     * window or a tile over the home never covers the score. The chrome's own frame is the other half of the rule and
     * runs to the bottom edge, which is correct for a full-screen player because there is no strip under it.
     */
    @Test fun thePictureEndsAboveTheLaunchersScoreStrip() {
        val strip = 120
        for (split in SplitMode.entries) {
            val v = make(); v.setSplit(split); v.setScoreStripHeight(strip); layout(v)
            val limit = 1080 - strip
            for (i in 0 until v.paneCount()) {
                val p = v.paneAt(i)!!
                val top = (p.parent as View).top
                assertTrue("$split pane $i bottom ${top + p.bottom}", top + p.bottom <= limit)
            }
        }
    }

    /**
     * Full screen means full screen: the frame runs to the bottom edge with no black band under it, and the controls
     * float inside the frame instead of parking in a strip of their own. Both halves matter, so both are asserted.
     */
    @Test fun theChromeFrameReachesTheBottomEdgeAndItsControlsFloatInsideIt() {
        val v = make(); layout(v)
        assertEquals("the picture does not use the whole height", 1080, v.paneAt(0)!!.bottom)
        val bar = v.controlBar()
        assertEquals("the chrome frame stops short of the bottom edge", 1080, bar.bottom)
        val disc = (bar as PlayerChrome).playButton
        val discBottom = bar.top + disc.bottom
        assertTrue("the play disc runs past the frame: $discBottom", discBottom <= 1080)
        assertTrue("the play disc sits on the bottom edge: $discBottom", discBottom <= 1080 - 40)
    }


    /**
     * Two clusters, the same two in every mode and every split: the frame's left end holds the mode controls and its
     * right end the transport. Inside a cluster the order is fixed, and the order never changes with the mode, which is
     * what keeps the remote's walk the same after a size or aspect change.
     */
    @Test fun theTwoClustersAndTheirOrderAreIdenticalInEveryMode() {
        val seen = HashSet<String>()
        for (split in SplitMode.entries) for (mode in AspectMode.entries) {
            val v = make(); v.setSplit(split); v.setAspect(mode); layout(v)
            val bar = v.controlBar() as PlayerChrome
            val vis = v.logicalButtons().filter { it.visibility == View.VISIBLE }
            assertTrue("$split $mode: only ${vis.size} controls", vis.size >= 6)
            val clusters = vis.groupBy { bar.clusterOf(it) }
            assertEquals("$split $mode clusters ${clusters.keys}", 2, clusters.size)
            for ((c, group) in clusters) {
                val xs = group.map { absLeft(it) }
                for (i in 1 until xs.size) {
                    assertTrue("$split $mode cluster $c: control $i must sit right of control ${i - 1}: $xs", xs[i] > xs[i - 1])
                }
            }
            val left = clusters.keys.min()
            val leftEnd = clusters.getValue(left).map { absLeft(it) + it.width }.max()
            val rightStart = clusters.filterKeys { it != left }.values.flatMap { it }.map { absLeft(it) }.min()
            assertTrue("$split $mode: the clusters overlap ($leftEnd / $rightStart)", leftEnd < rightStart)
            // The order is compared inside a split: the split adds the swap control, and that is the one difference
            // the design asks for. Aspect must never reorder anything.
            seen += (split.name + ":" + vis.joinToString(",") { v.logicalButtons().indexOf(it).toString() })
        }
        assertEquals("the controls change order between modes", SplitMode.entries.size, seen.size)
    }

    /**
     * Swap exchanges what the two screens show. The marker follows the stream that was under the controls, so the
     * remote keeps pointing at the same match after the press.
     */
    @Test fun theSwapControlExchangesTheTwoScreens() {
        val v = make(); v.setSplit(SplitMode.HALVES); layout(v)
        v.openStream("https://live.madridtv.tv/one.m3u8")
        v.paneAt(1)!!.playVideo(StreamRequest("https://live.madridtv.tv/two.m3u8", StreamKind.MP4, null, null), AspectMode.FILL)
        val wasActive = v.activeIndex()
        val onFirst = v.paneAt(0)!!.currentRequest()?.url
        val onSecond = v.paneAt(1)!!.currentRequest()?.url
        assertTrue("nothing to swap: $onFirst / $onSecond", onFirst != null && onSecond != null && onFirst != onSecond)
        (v.controlBar() as PlayerChrome).swapButton.performClick()
        assertEquals(onSecond, v.paneAt(0)!!.currentRequest()?.url)
        assertEquals(onFirst, v.paneAt(1)!!.currentRequest()?.url)
        assertEquals("the marker did not follow the stream", 1 - wasActive, v.activeIndex())
    }

    /** Swap is drawn only when there are two screens to swap, and it is a real stop in the walk then. */
    @Test fun theSwapControlIsDrawnOnlyInTheSplit() {
        val v = make(); layout(v)
        val bar = v.controlBar() as PlayerChrome
        assertEquals("swap is drawn in one pane", View.GONE, bar.swapButton.visibility)
        v.setSplit(SplitMode.HALVES); layout(v)
        assertEquals("swap is not drawn in the split", View.VISIBLE, bar.swapButton.visibility)
        assertTrue("swap is not a stop in the split", bar.focusPath().contains(bar.swapButton))
        v.setSplit(SplitMode.FULL); layout(v)
        assertFalse("swap stayed a stop in one pane", bar.focusPath().contains(bar.swapButton))
    }

    /** The bar says which screen the controls are on, and the label follows them. */
    @Test fun theBarSaysWhichScreenTheControlsAreOn() {
        val v = make(); v.setSplit(SplitMode.HALVES); layout(v)
        val bar = v.controlBar() as PlayerChrome
        fun says(label: String) = bar.metaView.text.contains(label) || bar.paneLabelView.text.toString() == label
        assertTrue("the bar does not say which screen: '${bar.metaView.text}' / '${bar.paneLabelView.text}'",
            says(ctx.getString(R.string.bp_screen_n, "\u0661")))
        v.swapPanes()
        assertTrue("the label did not follow the controls: '${bar.metaView.text}' / '${bar.paneLabelView.text}'",
            says(ctx.getString(R.string.bp_screen_n, "\u0662")))
        v.setSplit(SplitMode.FULL); layout(v)
        assertFalse("one screen still carries a screen label", bar.metaView.text.contains("\u0627\u0644\u0634\u0627\u0634\u0629"))
        assertEquals(View.GONE, bar.paneLabelView.visibility)
    }
}
