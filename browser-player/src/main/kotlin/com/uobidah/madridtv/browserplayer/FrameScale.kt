package com.uobidah.madridtv.browserplayer

import android.content.Context
import com.uobidah.madridtv.designkit.dp

/**
 * The chrome is drawn at the size the designer's 1559 render draws it, on every panel.
 *
 * dp is not a stable unit across the launcher's devices: a 1280x720 set reports 1280x720 dp at density 1 and a
 * 1920x1080 set reports the same 1280x720 dp at density 1.5, so anything sized in dp is a different shape on a
 * different television. The frame height in pixels is the number that is the same for everyone watching the same
 * layout, so one factor is taken from it and every design number is multiplied by that factor.
 */
internal object FrameScale {

    /** The designer's reference render is 2560x1183, drawn at 2 px per design dp. */
    const val DESIGN_HEIGHT_PX = 1183f
    const val DESIGN_PX_PER_DP = 2f

    var factor = 1f
        private set

    fun update(frameHeightPx: Int, density: Float) {
        factor = if (frameHeightPx <= 0 || density <= 0f) 1f
        else (DESIGN_PX_PER_DP * frameHeightPx / DESIGN_HEIGHT_PX) / density
    }
}

/** A design dp, drawn at the frame's scale. */
internal fun Context.fdp(value: Float): Int = (dp(value) * FrameScale.factor).toInt()

/** A design sp, drawn at the frame's scale. */
internal fun designSp(value: Float): Float = value * FrameScale.factor
