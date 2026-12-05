package com.uobidah.madridtv.screenhome

import com.uobidah.madridtv.designkit.Palette

/** The home designs. The id is what a setting stores, so a label can change without losing the choice. */
enum class HomeStyle(val id: String) {
    ROYAL("royal"),
    EMERALD("emerald");

    companion object {
        fun of(id: String?): HomeStyle = entries.firstOrNull { it.id == id } ?: DEFAULT_HOME_STYLE
    }
}

/** The one line that decides the shipped home style. */
val DEFAULT_HOME_STYLE = HomeStyle.ROYAL

/**
 * One home design as values. These are the kit's slot names; a style whose colours the kit's theme sets carry later
 * swaps its table for a theme read, and no view reads a colour from anywhere else. No hex lives outside this file.
 */
data class HomeSkin(
    val style: HomeStyle,
    val bgTop: Int,
    val bgBottom: Int,
    val card: Int,
    val cardStroke: Int,
    val ink: Int,
    val inkSoft: Int,
    val accent: Int,
    /** Ink for text that sits on an accent fill. */
    val onAccent: Int,
    /** Fill of a small chip on a card (the source mark, a minute badge). */
    val chip: Int,
    /** Gold is the live colour, so a live chip never reads as a red card. */
    val live: Int,
    /** Ink for text on the live fill. */
    val onLive: Int,
    val liveText: Int,
    /** Softer accent for secondary highlights (competition, times, temperatures). */
    val accentSoft: Int,
    /** Dimmest readable ink: small labels. */
    val inkDim: Int,
    /** Fill of the day badge. */
    val badge: Int,
    /** Ink on the badge fill. */
    val onBadge: Int,
    val radiusDp: Float,
    /**
     * The live pill's own red. It is not the live colour: the approved card draws the live pill red on a blue card and
     * on a red one, so the pill carries its own fill and the card's colour never shows through it.
     */
    val livePill: Int,
    /** Ink for text on that red. */
    val onLivePill: Int
)

object HomeSkins {
    /** The kit's own palette: royal blue and gold on navy. */
    val ROYAL = HomeSkin(
        HomeStyle.ROYAL, Palette.accent800, Palette.bgDeep, Palette.card, Palette.stroke,
        Palette.textPrimary, Palette.textSecondary, Palette.gold400, Palette.textOnGold, Palette.cardStrong,
        Palette.gold400, Palette.textOnGold, Palette.gold400,
        Palette.gold300, Palette.accent200, Palette.accent500, Palette.textPrimary, 18f,
        0xFFD0202E.toInt(), 0xFFFFFFFF.toInt()
    )

    val EMERALD = HomeSkin(
        HomeStyle.EMERALD, 0xFF0C3223.toInt(), 0xFF04170F.toInt(), 0xFF0E3A28.toInt(), 0xFFD4AF37.toInt(),
        0xFFFFFFFF.toInt(), 0xFFC6DCCB.toInt(), 0xFFD4AF37.toInt(), 0xFF0A2A1C.toInt(), 0xFF1B5C3F.toInt(),
        0xFFD4AF37.toInt(), 0xFF0A2A1C.toInt(), 0xFFD4AF37.toInt(),
        0xFFE9CF6B.toInt(), 0xFFB8D4C0.toInt(), 0xFF1B5C3F.toInt(), 0xFFFFFFFF.toInt(), 18f,
        0xFFD0202E.toInt(), 0xFFFFFFFF.toInt()
    )

    fun of(style: HomeStyle): HomeSkin = when (style) {
        HomeStyle.ROYAL -> ROYAL
        HomeStyle.EMERALD -> EMERALD
    }
}
