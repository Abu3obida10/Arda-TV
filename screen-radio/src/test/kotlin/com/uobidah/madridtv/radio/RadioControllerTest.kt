package com.uobidah.madridtv.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The state machine on its own: no device, no player, no view. */
class RadioControllerTest {

    /** Three stations, so the D-pad walk and the focus rules are tested on a list that can actually be walked. */
    private val fixture = listOf(RadioStations.CAIRO_QURAN, RadioStations.ABDULBASIT, RadioStations.HUSSARY)

    private fun controller(): Pair<RadioController, FakeEngine> {
        val engine = FakeEngine()
        return RadioController(fixture, engine) to engine
    }

    private fun rows(n: Int = 3) = (0 until n).map { Control.StationRow(it) }

    @Test
    fun idleDrawsOnlyTheStationRows() {
        val (c, _) = controller()
        assertEquals(RadioStatus.IDLE, c.status)
        assertEquals(rows(), c.controls())
    }

    @Test
    fun pressingAStationStartsItFromItsPrimaryUrl() {
        val (c, e) = controller()
        assertTrue(c.key(HKey.OK))
        assertEquals(RadioStatus.LOADING, c.status)
        assertEquals(RadioStations.CAIRO_QURAN, c.nowPlaying)
        assertEquals(listOf(RadioStations.CAIRO_QURAN.urls[0]), e.played)
        assertEquals(0, c.attempt)
        assertTrue(c.controls().contains(Control.PlayPause))
    }

    @Test
    fun theEnginePlayingMovesLoadingToPlaying() {
        val (c, e) = controller()
        c.select(0)
        e.playing()
        assertEquals(RadioStatus.PLAYING, c.status)
        assertNull(c.errorText)
    }

    @Test
    fun aFailedPrimaryFallsBackToTheSecondUrlWithoutShowingAnError() {
        val (c, e) = controller()
        c.select(0)
        e.failed("EDGE_DOWN")
        assertEquals(RadioStatus.LOADING, c.status)
        assertEquals(1, c.attempt)
        assertEquals(RadioStations.CAIRO_QURAN.urls[1], e.played.last())
        assertNull(c.errorText)
        e.playing()
        assertEquals(RadioStatus.PLAYING, c.status)
    }

    @Test
    fun whenEveryUrlFailsTheScreenShowsAnErrorAndOffersRetry() {
        val (c, e) = controller()
        c.select(0)
        e.failed("EDGE_DOWN")
        e.failed("EDGE_DOWN_TOO")
        assertEquals(RadioStatus.ERROR, c.status)
        assertEquals("EDGE_DOWN_TOO", c.errorText)
        assertEquals(rows() + Control.Retry, c.controls())
        assertFalse("no play button while failed", c.controls().contains(Control.PlayPause))
    }

    @Test
    fun retryGoesBackToThePrimaryUrl() {
        val (c, e) = controller()
        c.select(0)
        e.failed("A")
        e.failed("B")
        assertTrue(c.retry())
        assertEquals(RadioStatus.LOADING, c.status)
        assertEquals(0, c.attempt)
        assertEquals(RadioStations.CAIRO_QURAN.urls[0], e.played.last())
        assertNull(c.errorText)
    }

    @Test
    fun playPausePausesResumesAndStops() {
        val (c, e) = controller()
        c.select(0)
        e.playing()
        repeat(3) { c.key(HKey.DOWN) }
        assertEquals(Control.PlayPause, c.focus)
        c.key(HKey.OK)
        assertEquals(RadioStatus.PAUSED, c.status)
        assertEquals(1, e.pauses)
        c.key(HKey.OK)
        assertEquals(RadioStatus.PLAYING, c.status)
        assertEquals(1, e.resumes)
        c.key(HKey.OK)
        assertEquals(RadioStatus.PAUSED, c.status)
    }

    @Test
    fun okOnTheStationThatIsPlayingTogglesIt() {
        val (c, e) = controller()
        c.select(0)
        e.playing()
        c.select(0)
        assertEquals(RadioStatus.PAUSED, c.status)
        c.select(0)
        assertEquals(RadioStatus.PLAYING, c.status)
        assertEquals(1, e.played.size)
    }

    @Test
    fun cancellingWhileLoadingStopsTheStreamAndClearsTheStation() {
        val (c, e) = controller()
        c.select(0)
        c.toggle()
        assertEquals(RadioStatus.IDLE, c.status)
        assertNull(c.nowPlaying)
        assertEquals(1, e.stops)
        assertEquals(rows(), c.controls())
    }

    @Test
    fun downMovesThroughTheStationsThenTheButtonAndStops() {
        val (c, e) = controller()
        c.select(0)
        e.playing()
        assertEquals(Control.StationRow(0), c.focus)
        assertTrue(c.key(HKey.DOWN))
        assertEquals(Control.StationRow(1), c.focus)
        assertTrue(c.key(HKey.DOWN))
        assertEquals(Control.StationRow(2), c.focus)
        assertTrue(c.key(HKey.DOWN))
        assertEquals(Control.PlayPause, c.focus)
        assertFalse("nothing below the button", c.key(HKey.DOWN))
        assertTrue(c.key(HKey.UP))
        assertEquals(Control.StationRow(2), c.focus)
        repeat(2) { assertTrue(c.key(HKey.UP)) }
        assertEquals(Control.StationRow(0), c.focus)
        assertFalse("nothing above the first row", c.key(HKey.UP))
    }

    @Test
    fun backIsLeftToTheHost() {
        val (c, _) = controller()
        assertFalse(c.key(HKey.BACK))
    }

    @Test
    fun focusStaysValidWhenTheControlItWasOnDisappears() {
        val (c, e) = controller()
        c.select(0)
        e.playing()
        repeat(3) { c.key(HKey.DOWN) }
        assertEquals(Control.PlayPause, c.focus)
        c.stop()
        assertEquals("the focus goes back to the station it was acting on", Control.StationRow(0), c.focus)
        assertTrue(c.controls().contains(c.focus))
    }

    @Test
    fun everyControlInEveryStateChangesSomethingWhenPressed() {
        // The owner's rule: a control that does nothing must not be drawn. For each state, every control the
        // controller exposes is reached with the D-pad and pressed, and it must change something.
        for (state in listOf("idle", "loading", "playing", "paused", "error")) {
            val probe = controller()
            setup(probe.first, probe.second, state)
            val controls = probe.first.controls()
            assertTrue("$state has controls", controls.isNotEmpty())
            for (ctl in controls) {
                val (c, e) = controller()
                setup(c, e, state)
                var guard = 0
                while (c.focus != ctl && guard++ < 20) c.key(HKey.DOWN)
                assertEquals("$state: $ctl is reachable with the D-pad", ctl, c.focus)
                val before = Snapshot(c.status, e.played.size, e.pauses, e.resumes, e.stops, c.nowPlaying)
                assertTrue("$state: $ctl consumes OK", c.key(HKey.OK))
                val after = Snapshot(c.status, e.played.size, e.pauses, e.resumes, e.stops, c.nowPlaying)
                assertTrue("$state: pressing $ctl does something", before != after)
            }
        }
    }

    private fun setup(c: RadioController, e: FakeEngine, state: String) {
        when (state) {
            "idle" -> Unit
            "loading" -> c.select(0)
            "playing" -> { c.select(0); e.playing() }
            "paused" -> { c.select(0); e.playing(); c.pause() }
            "error" -> { c.select(0); e.failed("A"); e.failed("B") }
        }
    }

    private data class Snapshot(
        val status: RadioStatus, val plays: Int, val pauses: Int, val resumes: Int, val stops: Int, val station: Station?
    )
}
