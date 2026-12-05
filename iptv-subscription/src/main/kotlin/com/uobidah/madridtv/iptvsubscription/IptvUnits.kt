package com.uobidah.madridtv.iptvsubscription

import android.content.res.Resources

/**
 * This module's unit: a 1280th of the window's width, the same stage the screens draw on.
 *
 * It used to be a dp, and a dp is not a stage unit on a television. At 2560x1183 and density 1 a dp is one pixel while a
 * stage unit is two, so every size in this module came out at half what the design frame drew: 24 units of type landed
 * as 11 pixels and the whole screen read as a thumbnail of itself.
 */
internal object IptvUnits {
    /** The stage's width in design units, the same 1280 the kit's TvStage is defined on. */
    const val STAGE_W = 1280f

    /** [v] design units as pixels for a window [res] belongs to. */
    fun px(res: Resources, v: Float): Int = (v * res.displayMetrics.widthPixels / STAGE_W).toInt()

    /** [v] design units as the sp value a TextView wants, so a unit stays a unit at any density. */
    fun sp(res: Resources, v: Float): Float = v * res.displayMetrics.widthPixels / STAGE_W / res.displayMetrics.density
}
