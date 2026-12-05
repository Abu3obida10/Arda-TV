package com.uobidah.madridtv.browserplayer

import android.app.Application
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

/**
 * The stability table, as tests. Each row is a way the picture can fail, the stimulus the engine sends, and what the
 * viewer must see: never a black pane, never a closed app, always a way back.
 *
 * What this proves is the player's own behaviour on each path. What it does not prove is that a particular real stream
 * behaves this way on the TV, because no stream has been played on a device from this box.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1559dp-h720dp-263dpi")
class StabilityTableTest {

    private val app: Application get() = RuntimeEnvironment.getApplication()

    private class Engine : PaneEngine {
        override var listener: PaneEngine.Listener? = null
        private var playingState = false
        override val isPlaying: Boolean get() = playingState
        var retries = 0
        var diag: PaneDiagnostics? = null
        override fun attach(surface: android.view.SurfaceView?) {}
        override fun play(req: StreamRequest) { playingState = true }
        override fun setPlaying(playing: Boolean) { playingState = playing }
        override fun setMuted(muted: Boolean) {}
        override fun release() { playingState = false }
        override fun retry() { retries++ }
        override fun diagnostics(): PaneDiagnostics? = diag
    }

    private fun idle(ms: Long) = org.robolectric.shadows.ShadowLooper.idleMainLooper(ms, TimeUnit.MILLISECONDS)

    private fun layout(v: View) {
        v.measure(View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY))
        v.layout(0, 0, 1920, 1080)
    }

    /** One pane playing a stream, with its engine in hand so a row can make it fail. */
    private fun playing(): Triple<PanePlayerView, Engine, PaneEngine.Listener> {
        val e = Engine()
        val pane = PanePlayerView(app, 0) { e }
        pane.playVideo(StreamRequest("https://a.b/live.m3u8", StreamKind.HLS, null, null), AspectMode.FILL)
        layout(pane)
        return Triple(pane, e, e.listener!!)
    }

    private fun texts(v: View): List<String> {
        val out = ArrayList<String>()
        fun walk(x: View) {
            if (x is TextView && x.visibility == View.VISIBLE && x.text.isNotEmpty()) out += x.text.toString()
            if (x is ViewGroup) for (i in 0 until x.childCount) walk(x.getChildAt(i))
        }
        walk(v)
        return out
    }

    @Test fun row1_aDroppedConnectionReconnectsBeforeItTellsHimAnything() {
        val (pane, _, l) = playing()
        l.onRetrying(1)
        assertFalse("a retry showed him a failure", pane.errorVisibleForTest())
        assertTrue("a retry said nothing", texts(pane).any { it.contains("(1)") })
        // The stream comes back: the line goes away on its own, and the picture is never replaced by an error.
        l.onState(PlaybackState(positionMs = 5_000, durationMs = 0, live = true, playing = true))
        assertFalse("the reconnect line stayed after the stream returned", texts(pane).any { it.contains("(1)") })
        assertFalse(pane.errorVisibleForTest())
    }

    @Test fun row2_whenTheAttemptsRunOutHeGetsAReasonAndAWayBack() {
        val (pane, _, l) = playing()
        l.onFailed(unsupported = false)
        assertEquals(app.getString(R.string.bp_err_lost), pane.errorTextForTest())
        assertTrue("the failure did not stay on screen", pane.errorVisibleForTest())
        idle(5_000)
        assertTrue("the failure message faded and left him a black pane", pane.errorVisibleForTest())
    }

    @Test fun row3_aCodecNoDecoderOnThisBoxCanPlaySaysSoInArabic() {
        val (pane, _, l) = playing()
        l.onFailed(unsupported = true)
        assertEquals(app.getString(R.string.bp_err_unsupported), pane.errorTextForTest())
        assertTrue(pane.errorVisibleForTest())
    }

    @Test fun row4_theRetryControlIsOnePressAndItCallsTheEngine() {
        val (pane, e, l) = playing()
        l.onFailed(unsupported = false)
        pane.retryForTest()
        assertEquals("the retry control did not reach the engine", 1, e.retries)
        assertFalse("the failure stayed up after he pressed retry", pane.errorVisibleForTest())
        assertEquals("", pane.errorTextForTest())
    }

    @Test fun row5_aStallIsTreatedAsADropAndBackoffEndsInAFailureStateNotABlackPane() {
        // The engine's stall watchdog calls the same reconnect path; the policy is the part a JVM can prove.
        val policy = ReconnectPolicy()
        val delays = ArrayList<Long>()
        while (true) { val d = policy.nextDelayMs() ?: break; delays += d }
        assertTrue("backoff does not grow: $delays", delays.size >= 2 && delays[1] > delays[0])
        assertTrue("backoff never gives up", policy.nextDelayMs() == null)
    }

    @Test fun row6_theDiagnosticViewShowsTheEnginesOwnFacts() {
        val (pane, e, _) = playing()
        e.diag = PaneDiagnostics(
            url = "https://a.b/live.m3u8", kind = "HLS", container = "application/x-mpegURL",
            videoCodec = "video/avc (avc1.64001f)", audioCodec = "audio/mp4a-latm", bufferedMs = 12_000,
            attempts = 2, lastError = "ERROR_CODE_IO_NETWORK_CONNECTION_FAILED"
        )
        assertEquals("the pane did not pass the engine's facts through", "HLS", pane.diagnostics()?.kind)
        assertEquals(2, pane.diagnostics()?.attempts)
        assertTrue(pane.diagnostics()!!.lastError.startsWith("ERROR_CODE_IO"))
    }
}
