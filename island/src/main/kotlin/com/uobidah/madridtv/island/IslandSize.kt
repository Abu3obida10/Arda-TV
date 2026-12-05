package com.uobidah.madridtv.island

/**
 * The size row in settings. An unknown or missing id is the default, never a guess at something else.
 * Heights and text are set by the design kit's 16sp floor: a 16sp line with Kufi's 1.3 line height needs about 21dp,
 * so the strip is 28/34/40dp and text is 16/18/20sp. (Decided with the owner's rule: nothing clipped at three metres.)
 */
enum class IslandSize(val id: String, val restDp: Int, val textSp: Float) {
    SMALL("small", 28, 16f),
    MEDIUM("medium", 34, 18f),
    LARGE("large", 40, 20f);

    companion object {
        val DEFAULT = SMALL
        fun of(id: String?): IslandSize = values().firstOrNull { it.id == id } ?: DEFAULT
    }
}

/** The strip's numbers, in one place so a test can pin them. */
object IslandGeometry {
    /** The remote reaching the island grows it by exactly this and nothing else. */
    const val FOCUS_GROWTH_DP = 6

    /** Gap between the top edge and the strip. */
    const val TOP_MARGIN_DP = 6

    /** The gold hairline under the strip (35% gold at rest, full on focus). */
    const val HAIRLINE_DP = 2

    fun bodyDp(size: IslandSize, focused: Boolean): Int = size.restDp + if (focused) FOCUS_GROWTH_DP else 0

    /** Vertical room the island takes from the top edge: margin, body and hairline. */
    fun stackDp(size: IslandSize, focused: Boolean): Int = TOP_MARGIN_DP + bodyDp(size, focused) + HAIRLINE_DP
}
