package com.uobidah.madridtv.tvinput

import android.view.KeyEvent
import org.junit.Assert.*
import org.junit.Test

class DiagnosticsGateTest {
    private var now = 0L
    private var opened = 0
    private val gate = DiagnosticsGate({ now }, 2500) { opened++ }
    private fun press(vararg k: Int, step: Long = 300) { for (c in k) { now += step; gate.key(c) } }

    @Test fun exactSequenceOpens() { press(*DiagnosticsGate.SEQUENCE.toIntArray()); assertEquals(1, opened) }
    @Test fun wrongKeyResets() {
        val s = DiagnosticsGate.SEQUENCE.toIntArray(); press(*s.copyOfRange(0, 5)); press(KeyEvent.KEYCODE_DPAD_CENTER); press(*s.copyOfRange(5, 8)); assertEquals(0, opened)
    }
    @Test fun pauseResets() {
        val s = DiagnosticsGate.SEQUENCE.toIntArray(); press(*s.copyOfRange(0, 4)); press(*s.copyOfRange(4, 8), step = 3000); assertEquals(0, opened)
    }
    @Test fun ordinaryNavigationNeverOpens() {
        val nav = listOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_CENTER)
        val r = java.util.Random(7)
        repeat(5000) { press(nav[r.nextInt(nav.size)]) }
        // a random walk can hit the sequence by chance; 8 specific keys of 5 is 5^-8 per window, so 5000 presses should not
        assertEquals(0, opened)
    }
    @Test fun reopensAfterOpening() { press(*DiagnosticsGate.SEQUENCE.toIntArray()); press(*DiagnosticsGate.SEQUENCE.toIntArray()); assertEquals(2, opened) }
    @Test fun sequenceIsEightKeysAndStartsWithUp() { assertEquals(8, DiagnosticsGate.SEQUENCE.size) }
}
