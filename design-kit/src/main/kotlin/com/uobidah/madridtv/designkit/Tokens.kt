package com.uobidah.madridtv.designkit

/**
 * The live palette. Every value comes from the active theme (see [Themes]), so a screen asks for a
 * slot and never for a colour: the same call draws the royal theme, the teal theme, the emerald
 * theme or the navy pattern theme without knowing which one is on.
 *
 * Purple is never allowed in any theme. Gold is the live colour; red is failure only.
 * Contrast floors hold in every theme (see ThemesTest).
 */
object Palette {
    private val s: ThemeSlots get() = Themes.current.slots

    val bgDeep: Int get() = s.bgDeep
    val bgRaise: Int get() = s.bgRaise
    val card: Int get() = s.card
    val cardStrong: Int get() = s.cardStrong

    val stroke: Int get() = s.stroke
    val strokeHi: Int get() = s.strokeHi

    /** The theme's main hue. 200 and 300 are text safe; 400 to 900 are fills and gradient stops. */
    val accent900: Int get() = s.accent900
    val accent800: Int get() = s.accent800
    val accent700: Int get() = s.accent700
    val accent600: Int get() = s.accent600
    val accent500: Int get() = s.accent500
    val accent400: Int get() = s.accent400
    val accent300: Int get() = s.accent300
    val accent200: Int get() = s.accent200

    /** The theme's second accent: gold in three themes, mint in the teal theme. */
    val gold700: Int get() = s.gold700
    val gold600: Int get() = s.gold600
    val gold500: Int get() = s.gold500
    val gold400: Int get() = s.gold400
    val gold300: Int get() = s.gold300
    val gold200: Int get() = s.gold200
    val gold100: Int get() = s.gold100

    val focus: Int get() = s.focus
    val amber: Int get() = s.amber

    val textPrimary: Int get() = s.textPrimary
    val textSecondary: Int get() = s.textSecondary
    val textMuted: Int get() = s.textMuted
    val textOnAccent: Int get() = s.textOnAccent
    val textOnGold: Int get() = s.textOnGold

    val live: Int get() = s.live
    val liveText: Int get() = s.liveText
    val liveSoft: Int get() = s.liveSoft
    val error: Int get() = s.error

    /** The first cut's green slot. It now follows the theme's second accent. */
    val ok: Int get() = s.gold500

    @Deprecated("Royal is one theme, not the palette. Use accent300.", ReplaceWith("Palette.accent300"))
    val royal300: Int get() = s.accent300

    @Deprecated("Royal is one theme, not the palette. Use accent200.", ReplaceWith("Palette.accent200"))
    val royal200: Int get() = s.accent200

    @Deprecated("Royal is one theme, not the palette. Use accent400.", ReplaceWith("Palette.accent400"))
    val royal400: Int get() = s.accent400

    @Deprecated("Royal is one theme, not the palette. Use accent500.", ReplaceWith("Palette.accent500"))
    val royal500: Int get() = s.accent500

    @Deprecated("Royal is one theme, not the palette. Use accent600.", ReplaceWith("Palette.accent600"))
    val royal600: Int get() = s.accent600

    @Deprecated("Royal is one theme, not the palette. Use accent700.", ReplaceWith("Palette.accent700"))
    val royal700: Int get() = s.accent700

    @Deprecated("Royal is one theme, not the palette. Use accent800.", ReplaceWith("Palette.accent800"))
    val royal800: Int get() = s.accent800

    @Deprecated("Royal is one theme, not the palette. Use accent900.", ReplaceWith("Palette.accent900"))
    val royal900: Int get() = s.accent900

    @Deprecated("Banned hue in the first cut. Use accent300.", ReplaceWith("Palette.accent300"))
    val teal: Int get() = s.accent300

    @Deprecated("Use accent400.", ReplaceWith("Palette.accent400"))
    val indigo: Int get() = s.accent400

    @Deprecated("Purple is never allowed. Use accent200.", ReplaceWith("Palette.accent200"))
    val violet: Int get() = s.accent200

    /** Every slot of the active theme, by name. */
    val ALL: Map<String, Int> get() = s.all()
}

/**
 * Type scale in sp on the 1280x720 dp stage. Nothing renders below MIN: 16sp is the smallest size
 * that reads from three metres on a 720p panel, so the kit has no smaller step at all.
 */
object Type {
    const val MIN = 16f
    const val CAPTION = 16f
    const val LABEL = 18f
    const val BODY = 20f
    const val BODY_L = 22f
    const val TITLE = 26f
    const val TITLE_L = 30f
    const val HEADLINE = 34f
    const val HERO = 38f
    const val DISPLAY = 56f
    const val SCORE = 64f

    const val LINE = 1.3f
    const val TRACK_DISPLAY = -0.02f
    const val TRACK_BODY = 0f

    val SCALE: Map<String, Float> = linkedMapOf(
        "CAPTION" to CAPTION, "LABEL" to LABEL, "BODY" to BODY, "BODY_L" to BODY_L,
        "TITLE" to TITLE, "TITLE_L" to TITLE_L, "HEADLINE" to HEADLINE, "HERO" to HERO,
        "DISPLAY" to DISPLAY, "SCORE" to SCORE
    )
}

/** Spacing on a 4dp grid. Every value is a multiple of 4, so nothing lands on a half pixel. */
object Space {
    const val XS = 4f
    const val S = 8f
    const val M = 12f
    const val L = 16f
    const val GAP = 16f
    const val XL = 24f
    const val XXL = 32f
    const val XXXL = 40f
    const val SCREEN = 48f
}

object Radius {
    const val CHIP = 12f
    const val CARD_S = 16f
    const val CARD = 24f
    const val HERO = 28f
    const val PANEL = 28f
    const val PILL = 999f
}

/**
 * The design height every screen lays out against, and the width a 16:9 window gives it.
 *
 * THE BOX A SCREEN LAYS OUT IN: a screen keeps [H_DP] units of height and derives its width from the window's aspect.
 * It does not keep [W_DP] of width and derive its height. His TV reports a 2560x1183 window, which is 2.16 to 1, so a
 * screen lays out at 1559x720 units there and gains 279 units of width; on a 16:9 window it lays out at 1280x720. No
 * screen ever lays out at 1280x591, and a screen that assumes 1280 across leaves the extra width dead on his TV.
 * [W_DP] is the 16:9 width, not a fixed width. [TvStage] implements this; see design-kit/DESIGN.md section 2c.
 *
 * MEASURED on his JVC (1920x1080 panel): the TV reports roughly 640dp across 1920 pixels, so displayMetrics.density is
 * about 3.0 and every dp is about 3 pixels. A window is therefore ~3840px wide in "1280dp" terms. Never decide a layout
 * branch with a dp threshold (`width / density >= N` sends a 1080p TV down the narrow branch): measure and branch in
 * pixels, and draw on this surface, scaling it to the window.
 */
object Stage {
    const val W_DP = 1280f
    const val H_DP = 720f
}

/** Motion, in milliseconds. */
object Motion {
    const val FOCUS_MS = 140L
    const val PANEL_MS = 220L
    const val FOCUS_SCALE = 1.045f
}
