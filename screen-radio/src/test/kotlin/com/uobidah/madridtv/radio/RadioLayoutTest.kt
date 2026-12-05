package com.uobidah.madridtv.radio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the screen will draw, proved without a device. */
class RadioLayoutTest {

    private fun state(status: RadioStatus): RadioController {
        val e = FakeEngine()
        val c = RadioController(RadioStations.ALL, e)
        when (status) {
            RadioStatus.IDLE -> Unit
            RadioStatus.LOADING -> c.select(0)
            RadioStatus.PLAYING -> { c.select(0); e.playing() }
            RadioStatus.PAUSED -> { c.select(0); e.playing(); c.pause() }
            RadioStatus.ERROR -> { c.select(0); e.failed("A"); e.failed("B") }
        }
        return c
    }

    @Test
    fun thePlanDrawsExactlyTheControlsTheControllerHandlesInEveryState() {
        for (status in RadioStatus.values()) {
            val c = state(status)
            val drawn = RadioLayout.drawnControls(RadioLayout.plan(c, 0f))
            // Nothing is drawn that the controller cannot act on, and the column draws exactly the page it is on.
            assertTrue("$status: every drawn control is handled", c.controls().containsAll(drawn))
            assertEquals(
                "$status: drawn rows",
                RadioLayout.drawnRows(c).map { Control.StationRow(it) },
                drawn.filterIsInstance<Control.StationRow>()
            )
            assertEquals(
                "$status: the button",
                c.controls().filter { it !is Control.StationRow },
                drawn.filter { it !is Control.StationRow }
            )
        }
    }

    @Test
    fun theColumnShowsTheRowsThatFitAndNeverHalfARow() {
        val c = state(RadioStatus.PLAYING)
        assertEquals(RadioLayout.VISIBLE_ROWS, RadioLayout.drawnRows(c).count())
        for (i in RadioLayout.drawnRows(c)) {
            val r = RadioLayout.rowRect(i, c.firstVisible)
            assertTrue("row $i starts above the column: ${r.t}", r.t >= RadioLayout.VIEW_TOP)
            assertTrue("row $i ends below the column: ${r.b}", r.b <= RadioLayout.VIEW_BOTTOM)
        }
    }

    @Test
    fun theRingIsOnScreenForEveryStationFromTheFirstToTheLast() {
        val c = state(RadioStatus.IDLE)
        val reached = ArrayList<Int>()
        for (step in c.stations.indices) {
            val f = c.focus as Control.StationRow
            reached.add(f.index)
            val rows = RadioLayout.plan(c, 0f).filterIsInstance<Element.Row>()
            val row = rows.firstOrNull { it.index == f.index }
            assertTrue("station ${f.index} is not drawn at all", row != null)
            assertTrue("station ${f.index} is not the focused row", row!!.focused)
            assertTrue(
                "station ${f.index} is outside the column: ${row.rect.t}..${row.rect.b}",
                row.rect.t >= RadioLayout.VIEW_TOP && row.rect.b <= RadioLayout.VIEW_BOTTOM
            )
            c.key(HKey.DOWN)
        }
        assertEquals("every station was reachable with the ring", c.stations.indices.toList(), reached)
    }

    @Test
    fun theColumnScrollsByOneRowAndStopsAtItsEnds() {
        val c = state(RadioStatus.IDLE)
        assertEquals(0, c.firstVisible)
        repeat(RadioLayout.VISIBLE_ROWS - 1) { c.key(HKey.DOWN) }
        assertEquals("the first page still holds the ring", 0, c.firstVisible)
        c.key(HKey.DOWN)
        assertEquals("one row further", 1, c.firstVisible)
        repeat(c.stations.size) { c.key(HKey.DOWN) }
        assertEquals("the last page, not past it", c.stations.size - RadioLayout.VISIBLE_ROWS, c.firstVisible)
        repeat(c.stations.size) { c.key(HKey.UP) }
        assertEquals("back at the first page", 0, c.firstVisible)
    }

    /**
     * The cue answers "is there more below". It has to be right in both directions: a cue on the last page says there
     * is a station that does not exist, and a missing cue says the list is shorter than it is.
     */
    @Test
    fun theCueIsThereExactlyWhenThereIsMoreBelow() {
        val c = state(RadioStatus.PLAYING)
        var sawCue = false
        var sawNone = false
        for (page in 0..(c.stations.size - RadioLayout.VISIBLE_ROWS)) {
            while (c.firstVisible < page) c.key(HKey.DOWN)
            val cues = RadioLayout.plan(c, 0f).filterIsInstance<Element.Cue>()
            val more = c.firstVisible + RadioLayout.VISIBLE_ROWS < c.stations.size
            assertEquals("page ${page + 1}: more below is $more", if (more) 1 else 0, cues.size)
            if (more) sawCue = true else sawNone = true
            for (e in cues) {
                assertTrue("the cue enters the column (${e.cy - e.halfH})", e.cy - e.halfH >= RadioLayout.VIEW_BOTTOM)
                assertTrue("the cue reaches the footer (${e.cy + e.halfH})", e.cy + e.halfH <= RadioLayout.FOOTER_TOP)
            }
        }
        assertTrue("the cue never appeared", sawCue)
        assertTrue("the cue never went away", sawNone)
    }

    @Test
    fun theCueIsNotAControl() {
        val c = state(RadioStatus.PLAYING)
        assertTrue("the cue is drawn, not pressed", RadioLayout.drawnControls(RadioLayout.plan(c, 0f)).none { it !is Control.StationRow && it !is Control.PlayPause && it != Control.Retry })
    }

    @Test
    fun theColumnDoesNotJumpWhenTheFocusLeavesIt() {
        val c = state(RadioStatus.PLAYING)
        repeat(c.stations.size) { c.key(HKey.DOWN) }
        assertEquals(Control.PlayPause, c.focus)
        assertEquals("the page stayed where he left it", c.stations.size - RadioLayout.VISIBLE_ROWS, c.firstVisible)
        assertEquals(
            "the last page is still the one on screen",
            (c.stations.size - RadioLayout.VISIBLE_ROWS until c.stations.size).toList(),
            RadioLayout.plan(c, 0f).filterIsInstance<Element.Row>().map { it.index }
        )
    }

    @Test
    fun theRetryButtonExistsOnlyAfterAFailureAndThePlayButtonOnlyWhenThereIsSomethingToControl() {
        fun buttons(status: RadioStatus) =
            RadioLayout.plan(state(status), 0f).filterIsInstance<Element.Button>().map { it.control }
        assertEquals(emptyList<Control>(), buttons(RadioStatus.IDLE))
        assertEquals(listOf(Control.PlayPause), buttons(RadioStatus.LOADING))
        assertEquals(listOf(Control.PlayPause), buttons(RadioStatus.PLAYING))
        assertEquals(listOf(Control.PlayPause), buttons(RadioStatus.PAUSED))
        assertEquals(listOf(Control.Retry), buttons(RadioStatus.ERROR))
    }

    @Test
    fun everyStationOnThePageGetsARowAndOnlyTheFocusedOneIsMarked() {
        val c = state(RadioStatus.IDLE)
        val rows = RadioLayout.plan(c, 0f).filterIsInstance<Element.Row>()
        assertEquals(RadioLayout.drawnRows(c).toList(), rows.map { it.index })
        assertTrue(rows.first().focused)
        assertFalse(rows.drop(1).any { it.focused })
    }

    @Test
    fun thePanelIsNeverAFrameAroundNothing() {
        for (status in RadioStatus.values()) {
            val plan = RadioLayout.plan(state(status), 0f)
            val panel = plan.filterIsInstance<Element.Panel>().single().rect
            val inside = plan.filter {
                (it is Element.Label && it.text.isNotEmpty() && it.rect.cx in panel.l..panel.r) ||
                    it is Element.Button
            }.map { if (it is Element.Label) it.rect.b else (it as Element.Button).rect.b }
            assertTrue("$status: the panel holds something", inside.isNotEmpty())
            val slack = panel.b - inside.max()
            assertTrue("$status: the panel ends ${slack}dp below its last line", slack in 12f..80f)
        }
    }

    @Test
    fun theSpinnerIsTheButtonsOnlyIconWhileAStreamOpens() {
        val plan = RadioLayout.plan(state(RadioStatus.LOADING), 0f)
        val button = plan.filterIsInstance<Element.Button>().single()
        assertEquals("the spinner and a glyph would sit on the same spot", Glyph.NONE, button.glyph)
        assertEquals(1, plan.filterIsInstance<Element.Spinner>().size)
    }

    @Test
    fun theLoadingStateDrawsASpinnerAndNoOtherStateDoes() {
        for (status in RadioStatus.values()) {
            val spinners = RadioLayout.plan(state(status), 90f).filterIsInstance<Element.Spinner>()
            assertEquals("$status spinner", if (status == RadioStatus.LOADING) 1 else 0, spinners.size)
        }
    }

    @Test
    fun everyControlIsInsideTheSafeAreaAndNoTwoShareAFootprint() {
        val c = state(RadioStatus.ERROR)
        val plan = RadioLayout.plan(c, 0f)
        val rects = ArrayList<Rect>()
        for (e in plan) when (e) {
            is Element.Row -> rects.add(e.rect)
            is Element.Button -> rects.add(e.rect)
            else -> Unit
        }
        for (r in rects) {
            assertTrue("inside the safe area: $r", r.l >= RadioLayout.MARGIN && r.r <= RadioLayout.W - RadioLayout.MARGIN)
            assertTrue("inside the safe area: $r", r.t >= 0f && r.b <= RadioLayout.H)
            assertTrue("a target is at least 88dp tall", r.h >= 88f)
        }
        for (i in rects.indices) for (j in i + 1 until rects.size) {
            val a = rects[i]
            val b = rects[j]
            val overlap = a.l < b.r && b.l < a.r && a.t < b.b && b.t < a.b
            assertFalse("two controls overlap: $a and $b", overlap)
        }
    }

    @Test
    fun theErrorDetailIsDrawnOnlyWithAnError() {
        val error = RadioLayout.plan(state(RadioStatus.ERROR), 0f).filterIsInstance<Element.Label>()
            .filter { it.role == TextRole.DETAIL }
        assertEquals(1, error.size)
        assertEquals("تعذّر الوصول إلى البث، أعد المحاولة بعد قليل", error.first().text)
        val playing = RadioLayout.plan(state(RadioStatus.PLAYING), 0f).filterIsInstance<Element.Label>()
            .filter { it.role == TextRole.DETAIL }
        assertTrue(playing.isEmpty())
    }

    @Test
    fun aNetworkFailureGetsAnArabicLineAndNeverTheRawCode() {
        assertEquals("تأكد من اتصال الإنترنت ثم أعد المحاولة", RadioLayout.errorLine("ERROR_CODE_IO_NETWORK_CONNECTION_FAILED"))
        assertEquals("تعذّر التشغيل", RadioLayout.errorLine(null))
        for (raw in listOf("ERROR_CODE_IO_NETWORK_CONNECTION_FAILED", "ERROR_CODE_PARSING_CONTAINER_MALFORMED", null)) {
            assertFalse("raw code never reaches the screen: $raw", RadioLayout.errorLine(raw).contains("ERROR_CODE"))
        }
    }

    @Test
    fun theStatusLineSaysWhatTheStateIs() {
        assertEquals("جارٍ التحميل…", RadioLayout.statusText(state(RadioStatus.LOADING)))
        assertEquals("يُشغَّل الآن", RadioLayout.statusText(state(RadioStatus.PLAYING)))
        assertEquals("متوقف مؤقتاً", RadioLayout.statusText(state(RadioStatus.PAUSED)))
        assertEquals("تعذّر التشغيل", RadioLayout.statusText(state(RadioStatus.ERROR)))
        assertEquals("لم يتم اختيار إذاعة", RadioLayout.statusText(state(RadioStatus.IDLE)))
    }

    @Test
    fun theButtonSaysWhatItWillDo() {
        fun label(status: RadioStatus) =
            RadioLayout.plan(state(status), 0f).filterIsInstance<Element.Button>().first().label
        assertEquals("إيقاف مؤقت", label(RadioStatus.PLAYING))
        assertEquals("تشغيل", label(RadioStatus.PAUSED))
        assertEquals("إلغاء", label(RadioStatus.LOADING))
        assertEquals("إعادة المحاولة", label(RadioStatus.ERROR))
    }
}
