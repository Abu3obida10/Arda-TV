package com.uobidah.madridtv.browserplayer

/**
 * How much of the screen the stream takes. He asked for a player that is full screen by default with one control that
 * makes it bigger and smaller, so there are three sizes and one key walks them.
 *
 * FULL: the picture owns the window and the chrome floats over it.
 * WINDOW: a large 16:9 window over the launcher.
 * TILE: the 384x216 corner tile the design gives a stream that keeps playing while he browses the launcher.
 *
 * Both small sizes sit at the bottom left on purpose: the floating audio player owns the bottom right, so the two never
 * compete. That is a position on the screen, not an alignment, so it stays left in both directions. // rtl:position
 */
enum class PlayerDisplay {
    FULL, WINDOW, TILE;

    fun next(): PlayerDisplay = entries[(ordinal + 1) % entries.size]

    companion object {
        /** A window takes this share of the screen's width and keeps 16:9 whatever shape the screen is. */
        const val WINDOW_FRACTION = 0.66f
        const val TILE_W_DP = 384f
        const val TILE_H_DP = 216f
        const val EDGE_DP = 48f

        /** Rect (l, t, r, b) of the picture area inside a cw x ch screen. Pure math, JVM-testable. */
        fun rect(display: PlayerDisplay, cw: Int, ch: Int, edge: Int, tileW: Int, tileH: Int): IntArray {
            if (display == FULL) return intArrayOf(0, 0, cw, ch)
            if (cw <= 0 || ch <= 0) return intArrayOf(0, 0, 0, 0)
            val e = edge.coerceAtLeast(0)
            val maxW = (cw - 2 * e).coerceAtLeast(0)
            val maxH = (ch - 2 * e).coerceAtLeast(0)
            val wantW = if (display == TILE) tileW else (cw * WINDOW_FRACTION).toInt()
            val wantH = if (display == TILE) tileH else (wantW * 9 / 16)
            val w = wantW.coerceIn(0, maxW)
            val h = wantH.coerceIn(0, maxH)
            val left = e
            val top = (ch - e - h).coerceAtLeast(0)
            return intArrayOf(left, top, left + w, top + h)
        }
    }
}
