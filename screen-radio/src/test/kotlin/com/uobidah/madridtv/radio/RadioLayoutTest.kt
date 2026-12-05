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
            val plan = RadioLayout.plan(c, 0f)
            assertEquals("$status: drawn controls", c.controls(), RadioLayout.drawnControls(plan))
        }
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
    fun everyStationGetsARowAndTheFocusedOneIsMarked() {
        val c = state(RadioStatus.IDLE)
        val rows = RadioLayout.plan(c, 0f).filterIsInstance<Element.Row>()
        assertEquals(c.stations.size, rows.size)
        assertTrue(rows.first().focused)
        assertFalse(rows.drop(1).any { it.focused })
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
