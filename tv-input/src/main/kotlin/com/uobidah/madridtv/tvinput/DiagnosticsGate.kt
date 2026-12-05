package com.uobidah.madridtv.tvinput

import android.view.KeyEvent

/**
 * The hidden way into the diagnostics screen: eight remote keys in a fixed order, each within [gapMs] of the last.
 * Any other key, or a pause, starts over. The host feeds it key-downs from one screen only (settings > about).
 * Say the sequence to the owner when asking for the screenshot; it is not drawn anywhere.
 */
class DiagnosticsGate(private val clock: () -> Long = { System.currentTimeMillis() }, private val gapMs: Long = 2500, private val onOpen: () -> Unit) {
    private var at = 0
    private var last = 0L

    /** Returns true when this key completed the sequence (and opened the screen). */
    fun key(code: Int): Boolean {
        val now = clock()
        if (at > 0 && now - last > gapMs) at = 0
        last = now
        at = if (code == SEQUENCE[at]) at + 1 else if (code == SEQUENCE[0]) 1 else 0
        if (at == SEQUENCE.size) { at = 0; onOpen(); return true }
        return false
    }

    companion object {
        val SEQUENCE = listOf(
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT
        )
    }
}
