package com.uobidah.madridtv.browserplayer

import android.app.Application
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The menus and the band: a control that opens says what the stream actually carries, and a stream that carries
 * nothing gets an honest answer instead of a dead button.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w1280dp-h720dp-hdpi")
class PlayerMenusTest {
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

    private fun playing(): BrowserPlayerView {
        val v = make(); layout(v); v.requestFocus()
        v.openStream("https://a.b/live.m3u8")
        return v
    }

    private val OPTIONS = "خيارات"

    /** Opens the settings panel the way the remote does: the options control, then the row that opens the list. */
    private fun openOptions(v: BrowserPlayerView) {
        assertTrue("the options control is not on the bar", v.clickChipForTest(OPTIONS))
        assertTrue("the settings panel did not open", v.isPanelOpen())
    }

    private fun openRow(v: BrowserPlayerView, row: String) {
        assertTrue("the row «$row» is not in the panel: ${v.menuRowsForTest()}", v.clickMenuRowForTest(row))
    }

    @Test fun aStreamWithNoSubtitlesSaysSoAndSelectsNothing() {
        val v = playing()
        openOptions(v); openRow(v, "الترجمة")
        assertEquals(listOf("لا ترجمة في هذا البث"), v.menuRowsForTest())
        assertFalse("a note row is not pressable", v.clickMenuRowForTest("لا ترجمة في هذا البث"))
        assertTrue(engines[0].textPicks.isEmpty())
    }


    @Test fun theSubtitleMenuListsTheStreamsOwnTracksAndPicksOne() {
        val v = playing()
        engines[0].trackList = PaneTracks(text = listOf(TrackOption("3:0:0", "عربي"), TrackOption("3:0:1", "English")))
        openOptions(v); openRow(v, "الترجمة")
        assertEquals(listOf("بدون ترجمة", "عربي", "English"), v.menuRowsForTest())
        assertTrue(v.clickMenuRowForTest("English"))
        assertEquals(listOf<String?>("3:0:1"), engines[0].textPicks)
        assertFalse("picking closes the panel", v.isPanelOpen())
    }


    @Test fun theOptionsPanelShowsEveryChoiceThePlayerHasAndSaysWhenThereIsNothingToChoose() {
        val v = playing()
        openOptions(v)
        assertEquals(listOf("الصوت", "الترجمة", "الجودة", "السرعة", "المصدر", "تقسيم الشاشة"), v.menuRowsForTest())
        assertEquals(listOf("خيارات المشاهدة"), v.menuHeadersForTest())
        openRow(v, "الصوت")
        assertTrue("audio: ${v.menuRowsForTest()}", v.menuRowsForTest().contains("صوت واحد فقط"))
        // BACK from a list returns to the panel, it does not close the player.
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        assertTrue("back from a list left the panel", v.isPanelOpen())
        assertEquals(listOf("الصوت", "الترجمة", "الجودة", "السرعة", "المصدر", "تقسيم الشاشة"), v.menuRowsForTest())
        openRow(v, "الجودة")
        assertTrue("quality: ${v.menuRowsForTest()}", v.menuRowsForTest().contains("جودة واحدة يقدمها البث"))
    }


    @Test fun aStreamWithTwoQualitiesOffersAutoAndBothOfThem() {
        val v = playing()
        engines[0].trackList = PaneTracks(video = listOf(TrackOption("2:0:0", "720p"), TrackOption("2:0:1", "1080p")))
        openOptions(v); openRow(v, "الجودة")
        assertEquals(listOf("تلقائي", "720p", "1080p"), v.menuRowsForTest())
        assertTrue(v.clickMenuRowForTest("1080p"))
        assertEquals(listOf<String?>("2:0:1"), engines[0].videoPicks)
    }


    @Test fun automaticQualityIsOfferedAndAsksForAuto() {
        val v = playing()
        engines[0].trackList = PaneTracks(video = listOf(TrackOption("2:0:0", "720p"), TrackOption("2:0:1", "1080p")))
        openOptions(v); openRow(v, "الجودة")
        assertTrue(v.clickMenuRowForTest("تلقائي"))
        assertEquals(listOf<String?>(null), engines[0].videoPicks)
    }


    @Test fun aLiveStreamDrawsNoSeekAndNoSkips() {
        val v = playing()
        engines[0].stateValue = PlaybackState(live = true, playing = true)
        v.paneAt(0)!!.onState?.invoke(engines[0].stateValue)
        val chips = v.chipDescriptionsForTest()
        assertFalse("a live stream has no timeline: $chips", chips.contains("تقديم 10 ثوانٍ"))
        assertFalse("a live stream has no timeline: $chips", chips.contains("رجوع 10 ثوانٍ"))
        assertFalse("the progress line cannot move on a live stream", chips.contains("شريط التقدم"))
        assertTrue("the chip is hidden, not pressable", !v.clickChipForTest("تقديم 10 ثوانٍ"))
    }

    @Test fun aSeekableStreamShowsTheSkipsAndTheyMoveTenSeconds() {
        val v = playing()
        engines[0].stateValue = PlaybackState(positionMs = 30_000, durationMs = 120_000, playing = true)
        v.paneAt(0)!!.onState?.invoke(engines[0].stateValue)
        val chips = v.chipDescriptionsForTest()
        assertTrue(chips.toString(), chips.contains("تقديم 10 ثوانٍ"))
        assertTrue(v.clickChipForTest("تقديم 10 ثوانٍ"))
        assertTrue(v.clickChipForTest("رجوع 10 ثوانٍ"))
        assertEquals(listOf(10_000L, -10_000L), engines[0].seeks)
    }

    @Test fun thePickerSaysThereIsNothingWhenTheAppHasNoStreams() {
        val v = playing()
        v.showPicker()
        assertEquals(listOf("رابط جديد", "لا توجد روابط محفوظة بعد"), v.menuRowsForTest())
    }

    @Test fun thePickerPlaysWhatTheAppOffers() {
        val h = FakeHost()
        h.entries += StreamEntry("بي إن سبورت 1", "https://a.b/be1.m3u8")
        h.entries += StreamEntry("نايل سبورت", "https://a.b/nile.m3u8")
        val v = make(h); layout(v); v.requestFocus()
        v.showPicker()
        assertEquals(listOf("رابط جديد", "بي إن سبورت 1", "نايل سبورت"), v.menuRowsForTest())
        assertTrue(v.clickMenuRowForTest("نايل سبورت"))
        assertEquals("https://a.b/nile.m3u8", engines[0].played?.url)
    }

    @Test fun backClosesThePanelBeforeItShrinksThePlayer() {
        val v = playing()
        openOptions(v)
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK))
        assertFalse(v.isPanelOpen())
        assertEquals(PlayerDisplay.FULL, v.display)
    }


    /**
     * The split itself. The approved chrome draws no split control, so nothing on the bar reaches this: the test drives
     * the player's own call and the Arabic answer it gives, and the missing control is reported rather than hidden by
     * an assertion that pretends it is there.
     */
    @Test fun aOneDecoderBoxIsToldWhyThereIsNoSplit() {
        val v = playing()
        v.setDecoderBudget(DecoderBudget.single())
        openOptions(v)
        assertTrue("the split row is missing from the panel: ${v.menuRowsForTest()}", v.menuRowsForTest().contains("تقسيم الشاشة"))
        openRow(v, "تقسيم الشاشة")
        assertEquals("a box with one decoder is offered a list: ${v.menuRowsForTest()}", 1, v.menuRowsForTest().size)
        assertTrue("note: ${v.menuRowsForTest()}", v.menuRowsForTest().any { it.contains("بثًّا واحدًا") })
        assertFalse("a note row is not pressable", v.clickMenuRowForTest(v.menuRowsForTest().first()))
        assertEquals(SplitMode.FULL, v.split)
    }


    @Test fun aTwoDecoderBoxSplitsWhenAsked() {
        val v = playing()
        v.setDecoderBudget(DecoderBudget.fromReported(2))
        openOptions(v); openRow(v, "تقسيم الشاشة")
        assertEquals(listOf("شاشة واحدة", "بثين جنب بعض"), v.menuRowsForTest())
        assertTrue(v.clickMenuRowForTest("بثين جنب بعض"))
        assertEquals(SplitMode.HALVES, v.split)
        assertEquals(2, v.paneCount())
        assertFalse("picking closes the panel", v.isPanelOpen())
    }


    @Test fun subtitlesReachTheBandAndLeaveWhenTheStreamStopsTalking() {
        val v = playing()
        v.paneAt(0)!!.onCues?.invoke(listOf("هدف لريال مدريد"))
        assertTrue(v.bandVisibleForTest())
        assertEquals("هدف لريال مدريد", v.bandTextForTest())
        v.paneAt(0)!!.onCues?.invoke(emptyList())
        assertFalse(v.bandVisibleForTest())
    }

    @Test fun theSizeControlWalksToTheWindowAndTellsTheApp() {
        val h = FakeHost()
        val v = make(h); layout(v); v.requestFocus()
        assertTrue("the size control is not on the bar", v.clickChipForTest("تصغير إلى نافذة"))
        assertEquals(PlayerDisplay.WINDOW, v.display)
        assertEquals(listOf(PlayerDisplay.WINDOW), h.displays)
        // A tile is a picture with no controls, so the bar is gone there and the last step is the player's own call.
        v.cycleDisplay()
        assertEquals(PlayerDisplay.TILE, v.display)
        assertEquals(listOf(PlayerDisplay.WINDOW, PlayerDisplay.TILE), h.displays)
    }

    /**
     * The card is placed against the chrome's top edge, not at a fraction of the frame, so the two never overlap at any
     * frame size. This is the relationship the design draws, not the pixel count of one render.
     */
    @Test fun thePanelSitsAboveTheChromeAtEveryFrameSize() {
        for (size in listOf(2560 to 1183, 1920 to 1080, 1280 to 720)) {
            val (w, hgt) = size
            val v = playing()
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hgt, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, w, hgt)
            openOptions(v)
            force(v)
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(hgt, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, w, hgt)
            val card = v.panelCardForTest()
            val bar = v.controlBar() as PlayerChrome
            // The chrome's frame fills the player, so the edge that matters is where its content starts, not its top.
            val contentTop = bar.top + bar.contentTop()
            assertTrue("$w x $hgt: the card bottom ${card[3]} is not above the chrome's content top $contentTop", card[3] < contentTop)
            assertTrue("$w x $hgt: the card sits on the chrome (${card[3]} / $contentTop)", contentTop - card[3] >= 8)
            assertTrue("$w x $hgt: the card is off the frame (${card[0]}..${card[2]})", card[0] >= 0 && card[2] <= w)
        }
    }


    @Test fun thePlayerOpensFullScreen() {
        val v = playing()
        assertEquals(PlayerDisplay.FULL, v.display)
        assertTrue(v.isBarShown())
    }
}
