package com.uobidah.madridtv.browserplayer

/**
 * Screen split: one full pane, or two side by side. Two is the owner's decision and also the ceiling on a 1 GB TV
 * (one hardware decoder per pane). Pure math, JVM-testable.
 */
enum class SplitMode(val slotCount: Int) {
    FULL(1), HALVES(2);

    fun next(): SplitMode = entries[(ordinal + 1) % entries.size]

    companion object {
        /** Live video decoders the device can hold. [SplitMode.slotCount] never exceeds it. */
        const val MAX_DECODERS = 2

        /**
         * Rect (l, t, r, b) of pane [index] in a cw x ch container with [gap] pixels between panes.
         * In a right-to-left layout pane 0 sits on the right, the way an Arabic reader scans the screen.
         */
        fun rect(mode: SplitMode, index: Int, cw: Int, ch: Int, gap: Int, rtl: Boolean): IntArray {
            if (mode == FULL) return intArrayOf(0, 0, cw, ch)
            val g = gap / 2
            val w = cw / 2
            val left = intArrayOf(0, 0, w - g, ch)
            val right = intArrayOf(w + g, 0, cw, ch)
            val first = if (rtl) right else left
            val second = if (rtl) left else right
            return if (index == 0) first else second
        }
    }
}
