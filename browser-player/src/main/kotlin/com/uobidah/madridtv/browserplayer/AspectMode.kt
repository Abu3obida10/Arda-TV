package com.uobidah.madridtv.browserplayer

/**
 * Video display size inside one pane. Pure math, JVM-testable.
 * FIT: whole picture, original ratio, bars where the ratio differs.
 * FILL: original ratio, grows to hide the bars but crops at most [FILL_MAX_CROP] of the picture.
 * ZOOM: original ratio, covers the pane completely, the overflow is cropped.
 * STRETCH: fills the pane exactly, the ratio is bent.
 * ORIGINAL: the decoded pixels 1:1, centred; clipped by the pane when the video is bigger.
 */
enum class AspectMode {
    FIT, FILL, ZOOM, STRETCH, ORIGINAL;

    fun next(): AspectMode = entries[(ordinal + 1) % entries.size]

    companion object {
        /** FILL never crops more than this share of the picture. */
        const val FILL_MAX_CROP = 0.12f

        /** Surface size (w, h) for a video of vw x vh in a cw x ch pane. The surface is centred in the pane. */
        fun targetSize(mode: AspectMode, cw: Int, ch: Int, vw: Int, vh: Int): IntArray {
            if (cw <= 0 || ch <= 0) return intArrayOf(cw.coerceAtLeast(0), ch.coerceAtLeast(0))
            // Until the decoder reports a size the surface fills the pane, so the first frame is never a sliver.
            if (vw <= 0 || vh <= 0) return intArrayOf(cw, ch)
            if (mode == STRETCH) return intArrayOf(cw, ch)
            if (mode == ORIGINAL) return intArrayOf(vw, vh)
            val fit = minOf(cw.toFloat() / vw, ch.toFloat() / vh)
            val cover = maxOf(cw.toFloat() / vw, ch.toFloat() / vh)
            val scale = when (mode) {
                FIT -> fit
                ZOOM -> cover
                else -> minOf(cover, fit / (1f - FILL_MAX_CROP))
            }
            return intArrayOf((vw * scale).toInt().coerceAtLeast(1), (vh * scale).toInt().coerceAtLeast(1))
        }
    }
}
