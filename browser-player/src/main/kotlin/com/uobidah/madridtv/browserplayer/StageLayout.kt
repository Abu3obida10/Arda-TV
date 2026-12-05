package com.uobidah.madridtv.browserplayer

import android.content.Context
import android.view.View
import android.view.ViewGroup
import com.uobidah.madridtv.designkit.dp

/**
 * Places each pane by [PlayerDisplay.rect] and then [SplitMode.rect] inside that box, so a window or a tile keeps the
 * same split maths as the full screen. Pane order in the child list is the pane index.
 */
internal class StageLayout(context: Context) : ViewGroup(context) {
    var split: SplitMode = SplitMode.FULL
        set(v) { field = v; requestLayout() }

    var display: PlayerDisplay = PlayerDisplay.FULL
        set(v) { field = v; requestLayout() }

    private val gap = context.dp(6f)
    private val edge = context.dp(PlayerDisplay.EDGE_DP)
    private val tileW = context.dp(PlayerDisplay.TILE_W_DP)
    private val tileH = context.dp(PlayerDisplay.TILE_H_DP)

    /** The player is Arabic and right to left; kept as a fixed flag so it holds before the view is attached. */
    var rightToLeft: Boolean = true

    private fun rtl() = rightToLeft

    /** The picture box inside this stage: the whole stage when full, a window or a tile otherwise. */
    fun box(w: Int, h: Int): IntArray = PlayerDisplay.rect(display, w, h, edge, tileW, tileH)

    private fun rectFor(index: Int, w: Int, h: Int): IntArray {
        val b = box(w, h)
        val inner = SplitMode.rect(split, index.coerceAtMost(split.slotCount - 1), b[2] - b[0], b[3] - b[1], gap, rtl())
        return intArrayOf(b[0] + inner[0], b[1] + inner[1], b[0] + inner[2], b[1] + inner[3])
    }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val w = MeasureSpec.getSize(widthSpec) - paddingLeft - paddingRight
        val h = MeasureSpec.getSize(heightSpec) - paddingTop - paddingBottom
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), MeasureSpec.getSize(heightSpec))
        for (i in 0 until childCount) {
            val r = rectFor(i, w, h)
            getChildAt(i).measure(
                MeasureSpec.makeMeasureSpec((r[2] - r[0]).coerceAtLeast(0), MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec((r[3] - r[1]).coerceAtLeast(0), MeasureSpec.EXACTLY)
            )
        }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val w = r - l - paddingLeft - paddingRight
        val h = b - t - paddingTop - paddingBottom
        for (i in 0 until childCount) {
            val c: View = getChildAt(i)
            val rc = rectFor(i, w, h)
            c.layout(paddingLeft + rc[0], paddingTop + rc[1], paddingLeft + rc[2], paddingTop + rc[3])
        }
    }
}
