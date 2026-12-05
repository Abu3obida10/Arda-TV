package com.uobidah.madridtv.browserplayer

import android.content.Context
import android.view.View
import android.view.ViewGroup

/** Places each pane by [SplitMode.rect]. Pane order in the child list is the pane index. */
internal class StageLayout(context: Context) : ViewGroup(context) {
    var split: SplitMode = SplitMode.FULL
        set(v) { field = v; requestLayout() }
    private val gap = (resources.displayMetrics.density * 6).toInt()

    /** The player is Arabic and right to left; kept as a fixed flag so it holds before the view is attached. */
    var rightToLeft: Boolean = true

    private fun rtl() = rightToLeft

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val w = MeasureSpec.getSize(widthSpec) - paddingLeft - paddingRight
        val h = MeasureSpec.getSize(heightSpec) - paddingTop - paddingBottom
        setMeasuredDimension(MeasureSpec.getSize(widthSpec), MeasureSpec.getSize(heightSpec))
        for (i in 0 until childCount) {
            val r = SplitMode.rect(split, i.coerceAtMost(split.slotCount - 1), w, h, gap, rtl())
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
            val rc = SplitMode.rect(split, i.coerceAtMost(split.slotCount - 1), w, h, gap, rtl())
            c.layout(paddingLeft + rc[0], paddingTop + rc[1], paddingLeft + rc[2], paddingTop + rc[3])
        }
    }
}
