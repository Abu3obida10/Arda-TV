package com.uobidah.madridtv.browserplayer

/**
 * How the picture fills its pane. Pure math, JVM-testable.
 *
 * He wants the screen literally full, so FILL is the default and it covers: the picture keeps its ratio and the
 * overflow is cropped, never squashed. FIT shows the whole picture and leaves bars where the ratios differ. STRETCH
 * bends the ratio to fill both ways. ZOOM and ORIGINAL stay for the older callers.
 */
enum class AspectMode {
    FIT, FILL, ZOOM, STRETCH, ORIGINAL;

    /** The three the chrome offers, in the order its control walks them. FILL is the one a fresh install opens in. */
    fun next(): AspectMode = when (this) {
        FIT -> FILL
        FILL -> STRETCH
        else -> FIT
    }

    companion object {
        /** What the viewer can pick, in the order the control walks them. */
        val USER_MODES: List<AspectMode> = listOf(FIT, FILL, STRETCH)

        /** Surface size (w, h) for a video of vw x vh in a cw x ch pane. The surface is centred in the pane. */
        fun targetSize(mode: AspectMode, cw: Int, ch: Int, vw: Int, vh: Int): IntArray {
            if (cw <= 0 || ch <= 0) return intArrayOf(cw.coerceAtLeast(0), ch.coerceAtLeast(0))
            // Until the decoder reports a size the surface fills the pane, so the first frame is never a sliver.
            if (vw <= 0 || vh <= 0) return intArrayOf(cw, ch)
            if (mode == STRETCH) return intArrayOf(cw, ch)
            if (mode == ORIGINAL) return intArrayOf(vw, vh)
            val fit = minOf(cw.toFloat() / vw, ch.toFloat() / vh)
            val cover = maxOf(cw.toFloat() / vw, ch.toFloat() / vh)
            val scale = if (mode == FIT) fit else cover
            return intArrayOf((vw * scale).toInt().coerceAtLeast(1), (vh * scale).toInt().coerceAtLeast(1))
        }

        /**
         * How much of the picture a mode crops, as a share of one axis: 0 for FIT and STRETCH, and for FILL the share
         * of the picture that falls outside the pane. At his window (2560x1183) a 16:9 stream loses about 0.18 of its
         * height, half at the top and half at the bottom, and none of its width.
         */
        fun cropShare(mode: AspectMode, cw: Int, ch: Int, vw: Int, vh: Int): Float {
            if (cw <= 0 || ch <= 0 || vw <= 0 || vh <= 0) return 0f
            if (mode != FILL && mode != ZOOM) return 0f
            val cover = maxOf(cw.toFloat() / vw, ch.toFloat() / vh)
            val drawnW = vw * cover
            val drawnH = vh * cover
            return 1f - minOf(cw / drawnW, ch / drawnH)
        }
    }
}
