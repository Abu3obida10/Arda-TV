package com.uobidah.madridtv.tvinput

import android.app.Application
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class EntryAndFailureTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val inv = Inventory.Present(listOf(hdmi("a", 1), hdmi("b", 2)))
    private fun all(v: View): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } } ?: emptyList())

    @Test fun failureWithoutInputsAppPointsAtTheRemoteAndWithOneTheTvList() {
        val (s, _, p) = chain(inv, v = Outcome.FAILED, t = Outcome.FAILED, a = Outcome.SKIPPED)
        val v = HdmiChips(ctx, s); v.chips[2]!!.performClick()
        assertEquals(Strings.failedNoApp(2), v.statusText); assertTrue(v.statusText.contains("الريموت"))
        p.inputsApp = "pkg"; v.chips[2]!!.performClick()
        assertEquals(Strings.failed(2), v.statusText)
    }
    @Test fun rowIsHiddenWhenNothingCouldSwitch() {
        assertFalse(HdmiEntry.visible(chain(Inventory.NoService).first))
        assertFalse(HdmiEntry.visible(chain(Inventory.Present(emptyList())).first))
        assertTrue(HdmiEntry.visible(chain(inv).first))
        val (s, _, p) = chain(Inventory.Present(emptyList())); p.inputsApp = "pkg"; assertTrue(HdmiEntry.visible(s))
    }
    @Test fun entryScreenShowsTwoLiveChipsAndBackCloses() {
        val (s, aps, _) = chain(inv); var closed = 0
        val v = HdmiEntry.screen(ctx, s) { closed++ }
        assertTrue(all(v).filterIsInstance<TextView>().any { it.text == HdmiEntry.TITLE })
        val stops = all(v).filter { it.isFocusable }
        assertEquals(2, stops.size); for (c in stops) { assertTrue(c.hasOnClickListeners()); c.performClick() }
        assertEquals(listOf(1, 2), aps[0].requests.map { it.port })
        v.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK)); assertEquals(1, closed)
    }
}
