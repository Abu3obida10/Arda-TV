package com.uobidah.madridtv.island

/**
 * The size row in settings. An unknown or missing id is the default, never a guess at something else.
 *
 * The three sizes are the design kit's own units, 40/48/56, not dp: the island is drawn on the same 1280-unit stage the
 * screens are, so it must keep its share of the window when the window is not 16:9. A 40dp strip on a 2560x1183 box at
 * density 1 is 40 pixels, half the 80 a design unit is there, and that is how it ended up unreadable at his density.
 * Text is 20/24/28 units, half the strip, so a line of Kufi at its 1.3 line height fits with air above and below.
 */
enum class IslandSize(val id: String, val restUnits: Int, val textUnits: Float) {
    SMALL("small", 40, 20f),
    MEDIUM("medium", 48, 24f),
    LARGE("large", 56, 28f);

    companion object {
        val DEFAULT = SMALL
        fun of(id: String?): IslandSize = values().firstOrNull { it.id == id } ?: DEFAULT
    }
}

/** The strip's numbers, in one place so a test can pin them. */
object IslandGeometry {
    /** The stage's width in design units: one unit is a 1280th of the window, whatever its pixels and density. */
    const val STAGE_W = 1280f

    /** The remote reaching the island grows it by exactly this and nothing else. */
    const val FOCUS_GROWTH_UNITS = 6

    /** Gap between the top edge and the strip. */
    const val TOP_MARGIN_UNITS = 6

    /** The gold hairline under the strip (35% gold at rest, full on focus). */
    const val HAIRLINE_UNITS = 2

    /**
     * Pixels in one design unit: a 1280th of the window's width. A window that has not been measured yet falls back to
     * the density, which is the same thing at the 1280dp window the stage is defined on.
     */
    fun unitPx(windowWidthPx: Int, density: Float): Float =
        if (windowWidthPx > 0) windowWidthPx / STAGE_W else density

    fun bodyUnits(size: IslandSize, focused: Boolean): Int = size.restUnits + if (focused) FOCUS_GROWTH_UNITS else 0

    /** Vertical room the island takes from the top edge: margin, body and hairline. */
    fun stackUnits(size: IslandSize, focused: Boolean): Int = TOP_MARGIN_UNITS + bodyUnits(size, focused) + HAIRLINE_UNITS
}
