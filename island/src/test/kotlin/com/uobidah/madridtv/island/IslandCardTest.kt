package com.uobidah.madridtv.island

import android.app.Activity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N5: the audio pill opens into a card on focus. The card shows the app's own circle, the title over the subtitle, the
 * elapsed over the total, a track that fills from the right, and the two buttons his render shows: فتح, which leads to the
 * full player, and إيقاف, which stops the sound. A press on the card itself is the play/pause toggle.
 *
 * The island owns none of that: it asks through [IslandCommands] and the next [PlaybackSnapshot] is what changes the card,
 * so the player stays the one owner of the play/pause state. And the island never takes focus on its own, so the
 * launcher's D-pad order is untouched until a host hands the island a press.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-mdpi-notouch")
class IslandCardTest {
    private val act: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()

    private class Recorder : IslandCommands {
        val calls = ArrayList<String>()
        override fun openPlayer() { calls += "open" }
        override fun stopPlayback() { calls += "stop" }
        override fun togglePlayback() { calls += "toggle" }
    }

    private fun audio(playing: Boolean = true, total: Long? = 2_710_000, pkg: String? = null) =
        IslandState.Audio("سورة الإخلاص", "مشاري العفاسي", 754_000, total, playing, pkg)

    private fun all(v: View): List<View> = if (v is ViewGroup) listOf(v) + (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else listOf(v)

    private fun texts(v: View): List<String> = all(v).filterIsInstance<TextView>().map { it.text.toString() }

    private fun tagged(v: View, tag: String): View? = all(v).firstOrNull { it.tag == tag }

    /** The island laid out in a 1280x720 window, which is the stage one design unit is a pixel of. */
    private fun view(s: IslandState, focused: Boolean, commands: IslandCommands = IslandCommands.NONE, room: Int = 460): IslandView {
        val island = IslandView(act).apply {
            maxWidthPx = room
            this.commands = commands
            bind(s)
            focusedState = focused
        }
        val host = FrameLayout(act)
        host.addView(island, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        host.measure(View.MeasureSpec.makeMeasureSpec(1280, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY))
        host.layout(0, 0, 1280, 720)
        return island
    }

    @Test fun theAudioPillStaysAStripUntilTheIslandIsFocused() {
        val rest = view(audio(), focused = false)
        assertFalse("the card is drawn before the island has focus", rest.cardShown)
        assertNull("a resting pill grew a button", tagged(rest, IslandView.CARD_OPEN_TAG))

        val open = view(audio(), focused = true)
        assertTrue("the focused audio pill did not open into a card", open.cardShown)
        assertNotNull("the card has no body", tagged(open, IslandView.CARD_TAG))
        assertNotNull("the card has no open button", tagged(open, IslandView.CARD_OPEN_TAG))
        assertNotNull("the card has no stop button", tagged(open, IslandView.CARD_STOP_TAG))
    }

    @Test fun onlyTheAudioPillOpensIntoACard() {
        val live = IslandState.LiveScore("k", "ريال مدريد", "مانشستر يونايتد", 2, 1, "67", null, false, null)
        assertFalse("a live score grew a player card", view(live, focused = true).cardShown)
        assertFalse("a prayer pill grew a player card", view(IslandState.PrayerNow("العصر", "14:40"), focused = true).cardShown)
    }

    @Test fun theOpenButtonAsksTheHostForTheFullPlayer() {
        val rec = Recorder()
        val v = view(audio(), focused = true, commands = rec)
        tagged(v, IslandView.CARD_OPEN_TAG)!!.performClick()
        assertEquals("the open button did not ask the host once", listOf("open"), rec.calls)
    }

    @Test fun theStopButtonAsksTheHostToStopTheSound() {
        val rec = Recorder()
        val v = view(audio(), focused = true, commands = rec)
        tagged(v, IslandView.CARD_STOP_TAG)!!.performClick()
        assertEquals("the stop button did not ask the host once", listOf("stop"), rec.calls)
    }

    @Test fun aPressOnTheCardItselfIsThePlayPauseToggle() {
        val rec = Recorder()
        val v = view(audio(playing = true), focused = true, commands = rec)
        tagged(v, IslandView.CARD_TAG)!!.performClick()
        assertEquals("a press on the card is not the toggle", listOf("toggle"), rec.calls)
    }

    @Test fun theCardChangesNothingUntilTheNextSnapshotArrives() {
        val rec = Recorder()
        val v = view(audio(playing = true), focused = true, commands = rec)
        val before = texts(v)
        tagged(v, IslandView.CARD_TAG)!!.performClick()
        assertEquals("the island changed what it draws without a new snapshot", before, texts(v))
        assertTrue("the card closed on a press that the host has not answered yet", v.cardShown)
        assertEquals(listOf("toggle"), rec.calls)
    }

    @Test fun theIslandNeverTakesFocusOnItsOwn() {
        val v = view(audio(), focused = true)
        assertFalse("the island made itself focusable", v.isFocusable)
        assertFalse("the island took the focus", v.hasFocus())
        assertTrue("a host that hands the island focus has no target in the card",
            tagged(v, IslandView.CARD_OPEN_TAG)!!.isFocusable)
    }

    @Test fun aHostThatWiredNothingGetsNoCrashAndNoLie() {
        val v = view(audio(), focused = true)
        tagged(v, IslandView.CARD_OPEN_TAG)!!.performClick()
        tagged(v, IslandView.CARD_STOP_TAG)!!.performClick()
        tagged(v, IslandView.CARD_TAG)!!.performClick()
        // Nothing to assert beyond reaching this line: the default asks nobody, and the card is still the same card.
        assertTrue(v.cardShown)
    }

    @Test fun theCardNeverWidensPastTheRoomItIsGiven() {
        val narrow = view(audio(), focused = true, room = 300)
        assertTrue("the card is ${tagged(narrow, IslandView.CARD_TAG)!!.width} wide in 300 of room",
            tagged(narrow, IslandView.CARD_TAG)!!.width <= 300)
    }

    @Test fun theCardCarriesOnlyWhatTheSnapshotHas() {
        val full = Face.card(audio())
        assertEquals("the times are not the snapshot's own", "45:10 / 12:34", full.times)
        assertEquals("the bar is not the snapshot's own fraction", 754_000f / 2_710_000f, full.progress, 0.0005f)
        assertEquals("the card lost the app it came from", null, full.sourcePackage)

        val bare = Face.card(IslandState.Audio("عنوان", null, 30_000, null, false, null))
        assertNull("a card with no subtitle invented one", bare.subtitle)
        assertEquals("a card with no total did not fall back to the elapsed alone", "00:30", bare.times)
        assertEquals("a card with no total filled the bar anyway", 0f, bare.progress, 0f)
    }

    /** A station is live: it has no position, so the card shows neither a clock nor a track that never fills. */
    @Test fun aLiveStreamCarriesNoClockAndNoTrack() {
        val station = IslandState.Audio("إذاعة القرآن الكريم من القاهرة", "بث مباشر", 0, null, true, null, live = true)
        val card = Face.card(station)
        assertNull("a live stream was given a position", card.times)
        assertEquals("a live stream was given a filled bar", 0f, card.progress, 0f)
        assertTrue("the card lost the fact that it is live", card.live)

        val v = view(station, focused = true)
        assertTrue("the live station did not open into a card", v.cardShown)
        assertFalse("a live stream drew a position", texts(v).any { it.contains("/") })
        assertTrue("the live station lost its title", texts(v).contains("إذاعة القرآن الكريم من القاهرة"))
    }

    /**
     * The host re-binds the island every second while a stream plays. A second of the same sound is painted over the card
     * that is already there, so the press he is standing on is never taken away by the clock.
     */
    @Test fun aSecondOfTheSameSoundKeepsTheCardHeIsOn() {
        val island = view(audio(), focused = true)
        val chip = tagged(island, IslandView.CARD_OPEN_TAG)
        assertNotNull("the card has no open button", chip)
        island.bind(audio().copy(elapsedMs = 755_000))
        assertSame("the card was rebuilt for a second of the same sound", chip, tagged(island, IslandView.CARD_OPEN_TAG))
        assertTrue("the card closed on a second of the same sound", island.cardShown)
    }
}
