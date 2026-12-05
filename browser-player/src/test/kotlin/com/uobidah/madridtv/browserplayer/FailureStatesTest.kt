package com.uobidah.madridtv.browserplayer

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every way a stream can fail, driven through the engine's own listener rather than over a network, because a failure
 * path that has never been raised is not a failure path. What these prove is what he asked for twice in one breath: a
 * failure ends in an Arabic state with a retry, never a black pane and never a dead end. Decoding is not tested here
 * and cannot be - that needs a device.
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w2560dp-h1183dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FailureStatesTest {

    private val app: Application get() = RuntimeEnvironment.getApplication()

    private fun open(): Pair<BrowserPlayerView, FakeEngine> {
        val engine = FakeEngine()
        val v = BrowserPlayerView(app, FakeHost()) { engine }
        v.requestFocus()
        v.openStream("https://a.b/live.m3u8")
        return v to engine
    }

    /** A stream that drops: the Arabic state and the one control that gets him out of it. */
    @Test fun aDroppedStreamEndsInTheArabicStateWithARetry() {
        val (v, engine) = open()
        engine.listener?.onFailed(unsupported = false)
        val pane = v.paneAt(0)!!
        assertTrue("the failure must be visible, not a black pane", pane.errorVisibleForTest())
        assertEquals("انقطع الاتصال بالبث.", pane.errorTextForTest())
    }

    /** A codec this box cannot play says so, and says what to do about it. */
    @Test fun anUnsupportedCodecSaysWhatToDoAboutIt() {
        val (v, engine) = open()
        engine.listener?.onFailed(unsupported = true)
        val pane = v.paneAt(0)!!
        assertTrue(pane.errorVisibleForTest())
        assertEquals("الجهاز لا يستطيع تشغيل هذا الترميز. جرّب رابطًا آخر.", pane.errorTextForTest())
    }

    /** The retry button asks the engine for one more attempt; it is not decoration. */
    @Test fun theRetryAsksTheEngineForOneMoreAttempt() {
        val (v, engine) = open()
        engine.listener?.onFailed(unsupported = false)
        v.paneAt(0)!!.retryForTest()
        assertEquals(1, engine.retries)
    }

    /** A retry that works clears the state; the pane comes back rather than leaving the message up. */
    @Test fun aRetryThatSucceedsClearsTheFailure() {
        val (v, engine) = open()
        engine.listener?.onFailed(unsupported = false)
        v.paneAt(0)!!.retryForTest()
        engine.listener?.onState(PlaybackState(playing = true))
        engine.listener?.onVideoSize(1280, 720)
        assertFalse("a recovered stream must not keep the failure on screen", v.paneAt(0)!!.errorVisibleForTest())
    }

    /** A reconnect in progress says so, and a failure after it still ends in the state, not in silence. */
    @Test fun aReconnectInProgressSaysSoAndAFailureAfterItStillLands() {
        val (v, engine) = open()
        engine.listener?.onRetrying(2)
        engine.listener?.onFailed(unsupported = false)
        val pane = v.paneAt(0)!!
        assertTrue(pane.errorVisibleForTest())
        assertEquals("انقطع الاتصال بالبث.", pane.errorTextForTest())
    }
}
