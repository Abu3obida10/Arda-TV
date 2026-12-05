package com.uobidah.madridtv.designkit
/**
 * The kit ships four themes. Every theme fills the same named slots and carries its own nine
 * gradient stops, so a screen never knows which theme is on. Each theme also carries its own
 * layout variant: the user's rule is that a style is a different structure, not the same layout
 * recoloured.
 *
 * Purple is the one hue that is never allowed, in any theme. Gold is the live colour and red is failure only,
 * so a live badge can never read as a red card. The [ThemeSlots.live] family is derived from gold and cannot be set.
 */
/** One theme's colours. Slot names are identical across themes. */
data class ThemeSlots(
    val bgDeep: Int, val bgRaise: Int, val card: Int, val cardStrong: Int,
    val stroke: Int, val strokeHi: Int,
    val accent900: Int, val accent800: Int, val accent700: Int, val accent600: Int,
    val accent500: Int, val accent400: Int, val accent300: Int, val accent200: Int,
    val gold700: Int, val gold600: Int, val gold500: Int, val gold400: Int,
    val gold300: Int, val gold200: Int, val gold100: Int,
    val textPrimary: Int, val textSecondary: Int, val textMuted: Int,
    val textOnAccent: Int, val textOnGold: Int,
    val error: Int,
    /** The focus ring colour. Gold400 on dark themes, a deeper gold on the light one so it holds 3:1. */
    val focus: Int
) {
    val amber: Int get() = gold400

    /**
     * Gold is the live colour in every theme; red is failure only. These are derived, not constructor slots,
     * so no theme can hand a screen a red live badge. [focus] is the theme's gold that holds its contrast.
     */
    val live: Int get() = focus
    val liveSoft: Int get() = gold600

    /** The readable form of the live gold: the step of this theme's gold ramp that clears the text floor. */
    val liveText: Int get() {
        val surfaces = listOf(bgDeep, bgRaise, card, cardStrong)
        fun worst(c: Int) = surfaces.minOf { Contrast.ratio(c, it) }
        return listOf(gold700, gold600, gold500, gold400, gold300, gold200, gold100)
            .filter { worst(it) >= Contrast.TEXT_MIN }
            .maxByOrNull { worst(it) } ?: focus
    }

    fun all(): Map<String, Int> = linkedMapOf(
        "bgDeep" to bgDeep, "bgRaise" to bgRaise, "card" to card, "cardStrong" to cardStrong,
        "stroke" to stroke, "strokeHi" to strokeHi,
        "accent900" to accent900, "accent800" to accent800, "accent700" to accent700, "accent600" to accent600,
        "accent500" to accent500, "accent400" to accent400, "accent300" to accent300, "accent200" to accent200,
        "gold700" to gold700, "gold600" to gold600, "gold500" to gold500, "gold400" to gold400,
        "gold300" to gold300, "gold200" to gold200, "gold100" to gold100,
        "textPrimary" to textPrimary, "textSecondary" to textSecondary, "textMuted" to textMuted,
        "textOnAccent" to textOnAccent, "textOnGold" to textOnGold,
        "live" to live, "liveText" to liveText, "liveSoft" to liveSoft, "error" to error,
        "focus" to focus
    )
}

/** One theme's nine gradients, same ids in every theme. */
data class ThemeGradients(
    val hero: Gradient, val card: Gradient, val cardFocused: Gradient, val cardStrong: Gradient,
    val goldSheen: Gradient, val goldFocus: Gradient, val island: Gradient, val ticker: Gradient,
    val veil: Gradient
) {
    val all: List<Gradient> get() = listOf(hero, card, cardFocused, cardStrong, goldSheen, goldFocus, island, ticker, veil)
    fun byId(id: String): Gradient? = all.firstOrNull { it.id == id }
}

/** A structurally different home layout, one per theme. */
enum class LayoutVariant { ROYAL_ROW, MINT_ASYMMETRIC, EMERALD_SPLIT, NAVY_CUT, DAY_AIRY, SILVER_BANDS }

/** Theme level art: the corner language and the background pattern. Not per screen decoration. */
/** SOFT is the day theme's large radius, SQUARE the silver theme's near-square corner. */
enum class CornerStyle { ROUND, CUT, SOFT, SQUARE }

enum class PatternStyle { NONE, ISLAMIC_GEOMETRIC, DIAGONAL_HAIRLINE }

data class ThemeArt(val corner: CornerStyle, val pattern: PatternStyle, val cutDp: Float = 20f)

/** One theme: colours, gradients, layout variant and art. */
data class ArdaTheme(
    val id: String,
    val label: String,
    val labelAr: String,
    val slots: ThemeSlots,
    val gradients: ThemeGradients,
    val layout: LayoutVariant,
    val art: ThemeArt
)

object Themes {
    private fun g(id: String, angle: Int, vararg stops: Stop) =
        Gradient(id, angle, stops.toList())

    val ROYAL = ArdaTheme(
        id = "ROYAL",
        label = "Royal",
        labelAr = "الأزرق الملكي",
        slots = ThemeSlots(
            bgDeep = 0xFF060A18.toInt(),
            bgRaise = 0xFF0B1330.toInt(),
            card = 0xFF111C3D.toInt(),
            cardStrong = 0xFF16244C.toInt(),
            stroke = 0xFF7E8CAE.toInt(),
            strokeHi = 0xFFB4C4E0.toInt(),
            accent900 = 0xFF081334.toInt(),
            accent800 = 0xFF0D1E52.toInt(),
            accent700 = 0xFF14307A.toInt(),
            accent600 = 0xFF1B3E9C.toInt(),
            accent500 = 0xFF2450C4.toInt(),
            accent400 = 0xFF3D6FE0.toInt(),
            accent300 = 0xFF6E96F0.toInt(),
            accent200 = 0xFFA8C0FA.toInt(),
            gold700 = 0xFF7A5E14.toInt(),
            gold600 = 0xFFA8821F.toInt(),
            gold500 = 0xFFC9A227.toInt(),
            gold400 = 0xFFF0C860.toInt(),
            gold300 = 0xFFF2CD6B.toInt(),
            gold200 = 0xFFF8E2A0.toInt(),
            gold100 = 0xFFFDF3D6.toInt(),
            textPrimary = 0xFFF5F2E9.toInt(),
            textSecondary = 0xFFC7D0E8.toInt(),
            textMuted = 0xFF94A1C0.toInt(),
            textOnAccent = 0xFFFFFFFF.toInt(),
            textOnGold = 0xFF17110A.toInt(),
            error = 0xFFF0705F.toInt(),
            focus = 0xFFF0C860.toInt(),
        ),
        gradients = ThemeGradients(
            hero = g("hero", 90, Stop(0xFF0D1E52.toInt(), 0f), Stop(0xFF14307A.toInt(), 0.55f), Stop(0xFF060A18.toInt(), 1f)),
            card = g("card", 45, Stop(0xFF16244C.toInt(), 0f), Stop(0xFF0B1330.toInt(), 1f)),
            cardFocused = g("cardFocused", 45, Stop(0xFF2450C4.toInt(), 0f), Stop(0xFF14307A.toInt(), 1f)),
            cardStrong = g("cardStrong", 45, Stop(0xFF1B3E9C.toInt(), 0f), Stop(0xFF0D1E52.toInt(), 1f)),
            goldSheen = g("goldSheen", 45, Stop(0xFFF8E2A0.toInt(), 0f), Stop(0xFFF0C860.toInt(), 0.5f), Stop(0xFFC9A227.toInt(), 1f)),
            goldFocus = g("goldFocus", 90, Stop(0xFFFDF3D6.toInt(), 0f), Stop(0xFFF0C860.toInt(), 1f)),
            island = g("island", 90, Stop(0xEE0B1330.toInt(), 0f), Stop(0x9E0B1330.toInt(), 1f)),
            ticker = g("ticker", 0, Stop(0xFF0B1330.toInt(), 0f), Stop(0xFF14307A.toInt(), 1f)),
            veil = g("veil", 90, Stop(0xFF060A18.toInt(), 0f), Stop(0xFF0B1330.toInt(), 1f)),
        ),
        layout = LayoutVariant.ROYAL_ROW,
        art = ThemeArt(CornerStyle.ROUND, PatternStyle.NONE),
    )

    val TEAL_MINT = ArdaTheme(
        id = "TEAL_MINT",
        label = "Teal Mint",
        labelAr = "الفيروزي",
        slots = ThemeSlots(
            bgDeep = 0xFF04141A.toInt(),
            bgRaise = 0xFF07242A.toInt(),
            card = 0xFF0A2E33.toInt(),
            cardStrong = 0xFF0C3C42.toInt(),
            stroke = 0xFF6FA3A0.toInt(),
            strokeHi = 0xFFA9D2CD.toInt(),
            accent900 = 0xFF052A2C.toInt(),
            accent800 = 0xFF073B3A.toInt(),
            accent700 = 0xFF0B504C.toInt(),
            accent600 = 0xFF106A60.toInt(),
            accent500 = 0xFF1C9E8A.toInt(),
            accent400 = 0xFF2FAE99.toInt(),
            accent300 = 0xFF5AD3BC.toInt(),
            accent200 = 0xFF8FEBD8.toInt(),
            gold700 = 0xFF0E5C50.toInt(),
            gold600 = 0xFF17806E.toInt(),
            gold500 = 0xFF23A78E.toInt(),
            gold400 = 0xFF3ACAB3.toInt(),
            gold300 = 0xFF5FDFC8.toInt(),
            gold200 = 0xFF8FEBD8.toInt(),
            gold100 = 0xFFCBF8EE.toInt(),
            textPrimary = 0xFFF2FBFA.toInt(),
            textSecondary = 0xFFC8E8E3.toInt(),
            textMuted = 0xFF97C6C0.toInt(),
            textOnAccent = 0xFF04141A.toInt(),
            textOnGold = 0xFF04141A.toInt(),
            error = 0xFFFF7A6B.toInt(),
            focus = 0xFF3ACAB3.toInt(),
        ),
        gradients = ThemeGradients(
            hero = g("hero", 90, Stop(0xFF073B3A.toInt(), 0f), Stop(0xFF0B504C.toInt(), 0.55f), Stop(0xFF04141A.toInt(), 1f)),
            card = g("card", 45, Stop(0xFF0C3C42.toInt(), 0f), Stop(0xFF07242A.toInt(), 1f)),
            cardFocused = g("cardFocused", 45, Stop(0xFF1C9E8A.toInt(), 0f), Stop(0xFF0B504C.toInt(), 1f)),
            cardStrong = g("cardStrong", 45, Stop(0xFF106A60.toInt(), 0f), Stop(0xFF073B3A.toInt(), 1f)),
            goldSheen = g("goldSheen", 45, Stop(0xFF8FEBD8.toInt(), 0f), Stop(0xFF3ACAB3.toInt(), 0.5f), Stop(0xFF23A78E.toInt(), 1f)),
            goldFocus = g("goldFocus", 90, Stop(0xFFCBF8EE.toInt(), 0f), Stop(0xFF3ACAB3.toInt(), 1f)),
            island = g("island", 90, Stop(0xEE07242A.toInt(), 0f), Stop(0x9E07242A.toInt(), 1f)),
            ticker = g("ticker", 0, Stop(0xFF07242A.toInt(), 0f), Stop(0xFF0B504C.toInt(), 1f)),
            veil = g("veil", 90, Stop(0xFF04141A.toInt(), 0f), Stop(0xFF07242A.toInt(), 1f)),
        ),
        layout = LayoutVariant.MINT_ASYMMETRIC,
        art = ThemeArt(CornerStyle.ROUND, PatternStyle.NONE),
    )

    val EMERALD_GOLD = ArdaTheme(
        id = "EMERALD_GOLD",
        label = "Emerald Gold",
        labelAr = "الزمردي",
        slots = ThemeSlots(
            bgDeep = 0xFF04140F.toInt(),
            bgRaise = 0xFF062018.toInt(),
            card = 0xFF08281D.toInt(),
            cardStrong = 0xFF0C3A2A.toInt(),
            stroke = 0xFF78A88F.toInt(),
            strokeHi = 0xFFB2D4C0.toInt(),
            accent900 = 0xFF062A1C.toInt(),
            accent800 = 0xFF083C27.toInt(),
            accent700 = 0xFF0A5033.toInt(),
            accent600 = 0xFF0C6640.toInt(),
            accent500 = 0xFF0F7E4F.toInt(),
            accent400 = 0xFF17995F.toInt(),
            accent300 = 0xFF2FB377.toInt(),
            accent200 = 0xFF58D094.toInt(),
            gold700 = 0xFF6B5A12.toInt(),
            gold600 = 0xFF94801B.toInt(),
            gold500 = 0xFFC0A424.toInt(),
            gold400 = 0xFFE1C24A.toInt(),
            gold300 = 0xFFEFD778.toInt(),
            gold200 = 0xFFF7E7A8.toInt(),
            gold100 = 0xFFFDF6D8.toInt(),
            textPrimary = 0xFFF6F4EA.toInt(),
            textSecondary = 0xFFCEDCCF.toInt(),
            textMuted = 0xFF9CB8A6.toInt(),
            textOnAccent = 0xFFFFFFFF.toInt(),
            textOnGold = 0xFF04140F.toInt(),
            error = 0xFFF0705F.toInt(),
            focus = 0xFFE1C24A.toInt(),
        ),
        gradients = ThemeGradients(
            hero = g("hero", 90, Stop(0xFF083C27.toInt(), 0f), Stop(0xFF0A5033.toInt(), 0.55f), Stop(0xFF04140F.toInt(), 1f)),
            card = g("card", 45, Stop(0xFF0C3A2A.toInt(), 0f), Stop(0xFF062018.toInt(), 1f)),
            cardFocused = g("cardFocused", 45, Stop(0xFF0F7E4F.toInt(), 0f), Stop(0xFF0A5033.toInt(), 1f)),
            cardStrong = g("cardStrong", 45, Stop(0xFF0C6640.toInt(), 0f), Stop(0xFF083C27.toInt(), 1f)),
            goldSheen = g("goldSheen", 45, Stop(0xFFF7E7A8.toInt(), 0f), Stop(0xFFE1C24A.toInt(), 0.5f), Stop(0xFFC0A424.toInt(), 1f)),
            goldFocus = g("goldFocus", 90, Stop(0xFFFDF6D8.toInt(), 0f), Stop(0xFFE1C24A.toInt(), 1f)),
            island = g("island", 90, Stop(0xEE062018.toInt(), 0f), Stop(0x9E062018.toInt(), 1f)),
            ticker = g("ticker", 0, Stop(0xFF062018.toInt(), 0f), Stop(0xFF0A5033.toInt(), 1f)),
            veil = g("veil", 90, Stop(0xFF04140F.toInt(), 0f), Stop(0xFF062018.toInt(), 1f)),
        ),
        layout = LayoutVariant.EMERALD_SPLIT,
        art = ThemeArt(CornerStyle.ROUND, PatternStyle.NONE),
    )

    val NAVY_GOLD_PATTERN = ArdaTheme(
        id = "NAVY_GOLD_PATTERN",
        label = "Navy Gold Pattern",
        labelAr = "الذهبي الليلي",
        slots = ThemeSlots(
            bgDeep = 0xFF050D26.toInt(),
            bgRaise = 0xFF081533.toInt(),
            card = 0xFF0C1E45.toInt(),
            cardStrong = 0xFF122A5C.toInt(),
            stroke = 0xFF7F8CB4.toInt(),
            strokeHi = 0xFFB4BFDD.toInt(),
            accent900 = 0xFF040C22.toInt(),
            accent800 = 0xFF081533.toInt(),
            accent700 = 0xFF0C1E45.toInt(),
            accent600 = 0xFF122A5C.toInt(),
            accent500 = 0xFF1A3A78.toInt(),
            accent400 = 0xFF2450A0.toInt(),
            accent300 = 0xFF6E96E8.toInt(),
            accent200 = 0xFFA8C0FA.toInt(),
            gold700 = 0xFF7A5E14.toInt(),
            gold600 = 0xFFA8821F.toInt(),
            gold500 = 0xFFC9A227.toInt(),
            gold400 = 0xFFE3B84F.toInt(),
            gold300 = 0xFFF0CE72.toInt(),
            gold200 = 0xFFF7E3A6.toInt(),
            gold100 = 0xFFFCF3D8.toInt(),
            textPrimary = 0xFFF7F4EA.toInt(),
            textSecondary = 0xFFCDD6E9.toInt(),
            textMuted = 0xFF9AA7C7.toInt(),
            textOnAccent = 0xFFFFFFFF.toInt(),
            textOnGold = 0xFF14100A.toInt(),
            error = 0xFFF0705F.toInt(),
            focus = 0xFFE3B84F.toInt(),
        ),
        gradients = ThemeGradients(
            hero = g("hero", 90, Stop(0xFF081533.toInt(), 0f), Stop(0xFF0C1E45.toInt(), 0.55f), Stop(0xFF050D26.toInt(), 1f)),
            card = g("card", 45, Stop(0xFF122A5C.toInt(), 0f), Stop(0xFF081533.toInt(), 1f)),
            cardFocused = g("cardFocused", 45, Stop(0xFF1A3A78.toInt(), 0f), Stop(0xFF0C1E45.toInt(), 1f)),
            cardStrong = g("cardStrong", 45, Stop(0xFF122A5C.toInt(), 0f), Stop(0xFF081533.toInt(), 1f)),
            goldSheen = g("goldSheen", 45, Stop(0xFFF7E3A6.toInt(), 0f), Stop(0xFFE3B84F.toInt(), 0.5f), Stop(0xFFC9A227.toInt(), 1f)),
            goldFocus = g("goldFocus", 90, Stop(0xFFFCF3D8.toInt(), 0f), Stop(0xFFE3B84F.toInt(), 1f)),
            island = g("island", 90, Stop(0xEE081533.toInt(), 0f), Stop(0x9E081533.toInt(), 1f)),
            ticker = g("ticker", 0, Stop(0xFF081533.toInt(), 0f), Stop(0xFF0C1E45.toInt(), 1f)),
            veil = g("veil", 90, Stop(0xFF050D26.toInt(), 0f), Stop(0xFF081533.toInt(), 1f)),
        ),
        layout = LayoutVariant.NAVY_CUT,
        art = ThemeArt(CornerStyle.CUT, PatternStyle.ISLAMIC_GEOMETRIC),
    )

    val DAY = ArdaTheme(
        id = "DAY",
        label = "Day",
        labelAr = "النهاري",
        slots = ThemeSlots(
            bgDeep = 0xFFF4F1E8.toInt(),
            bgRaise = 0xFFFBF9F3.toInt(),
            card = 0xFFFFFFFF.toInt(),
            cardStrong = 0xFFE9E4D6.toInt(),
            stroke = 0xFF6B7596.toInt(),
            strokeHi = 0xFF47517A.toInt(),
            accent900 = 0xFF0A1A4A.toInt(),
            accent800 = 0xFF10286E.toInt(),
            accent700 = 0xFF14307A.toInt(),
            accent600 = 0xFF1B3E9C.toInt(),
            accent500 = 0xFF2450C4.toInt(),
            accent400 = 0xFF3D6FE0.toInt(),
            accent300 = 0xFF6E96F0.toInt(),
            accent200 = 0xFFC9D8FB.toInt(),
            gold700 = 0xFF7A5E14.toInt(),
            gold600 = 0xFFA8821F.toInt(),
            gold500 = 0xFFC9A227.toInt(),
            gold400 = 0xFFE3B341.toInt(),
            gold300 = 0xFFF2CD6B.toInt(),
            gold200 = 0xFFF8E2A0.toInt(),
            gold100 = 0xFFFDF3D6.toInt(),
            textPrimary = 0xFF14203F.toInt(),
            textSecondary = 0xFF34405F.toInt(),
            textMuted = 0xFF536080.toInt(),
            textOnAccent = 0xFFFFFFFF.toInt(),
            textOnGold = 0xFF17110A.toInt(),
            error = 0xFFB3361F.toInt(),
            focus = 0xFF8A6A10.toInt(),
        ),
        gradients = ThemeGradients(
            hero = g("hero", 90, Stop(0xFFFBF9F3.toInt(), 0f), Stop(0xFFE9E4D6.toInt(), 0.55f), Stop(0xFFF4F1E8.toInt(), 1f)),
            card = g("card", 45, Stop(0xFFE9E4D6.toInt(), 0f), Stop(0xFFFBF9F3.toInt(), 1f)),
            cardFocused = g("cardFocused", 45, Stop(0xFFFFFFFF.toInt(), 0f), Stop(0xFFC9D8FB.toInt(), 1f)),
            cardStrong = g("cardStrong", 45, Stop(0xFFE9E4D6.toInt(), 0f), Stop(0xFFF4F1E8.toInt(), 1f)),
            goldSheen = g("goldSheen", 45, Stop(0xFFF8E2A0.toInt(), 0f), Stop(0xFFE3B341.toInt(), 0.5f), Stop(0xFFC9A227.toInt(), 1f)),
            goldFocus = g("goldFocus", 90, Stop(0xFFFDF3D6.toInt(), 0f), Stop(0xFFE3B341.toInt(), 1f)),
            island = g("island", 90, Stop(0xEEFBF9F3.toInt(), 0f), Stop(0x9EFBF9F3.toInt(), 1f)),
            ticker = g("ticker", 0, Stop(0xFFFBF9F3.toInt(), 0f), Stop(0xFFC9D8FB.toInt(), 1f)),
            veil = g("veil", 90, Stop(0xFFF4F1E8.toInt(), 0f), Stop(0xFFFBF9F3.toInt(), 1f)),
        ),
        layout = LayoutVariant.DAY_AIRY,
        art = ThemeArt(CornerStyle.SOFT, PatternStyle.NONE),
    )

    val SILVER_GREY = ArdaTheme(
        id = "SILVER_GREY",
        label = "Silver Grey",
        labelAr = "الرمادي الفضي",
        slots = ThemeSlots(
            bgDeep = 0xFF0E1116.toInt(),
            bgRaise = 0xFF151A21.toInt(),
            card = 0xFF1C232C.toInt(),
            cardStrong = 0xFF252E3A.toInt(),
            stroke = 0xFF7C889C.toInt(),
            strokeHi = 0xFFB7C0D0.toInt(),
            accent900 = 0xFF12151B.toInt(),
            accent800 = 0xFF1A1F27.toInt(),
            accent700 = 0xFF242B36.toInt(),
            accent600 = 0xFF2F3846.toInt(),
            accent500 = 0xFF46526A.toInt(),
            accent400 = 0xFF5B6980.toInt(),
            accent300 = 0xFFA9B4C8.toInt(),
            accent200 = 0xFFD5DCE8.toInt(),
            gold700 = 0xFF7A5E14.toInt(),
            gold600 = 0xFFA8821F.toInt(),
            gold500 = 0xFFC9A227.toInt(),
            gold400 = 0xFFD9C07A.toInt(),
            gold300 = 0xFFE8D395.toInt(),
            gold200 = 0xFFF2E4B5.toInt(),
            gold100 = 0xFFFAF1D6.toInt(),
            textPrimary = 0xFFF1F3F7.toInt(),
            textSecondary = 0xFFC5CCD9.toInt(),
            textMuted = 0xFF98A2B5.toInt(),
            textOnAccent = 0xFFFFFFFF.toInt(),
            textOnGold = 0xFF17110A.toInt(),
            error = 0xFFF0705F.toInt(),
            focus = 0xFFD9C07A.toInt(),
        ),
        gradients = ThemeGradients(
            hero = g("hero", 90, Stop(0xFF1A1F27.toInt(), 0f), Stop(0xFF242B36.toInt(), 0.55f), Stop(0xFF0E1116.toInt(), 1f)),
            card = g("card", 45, Stop(0xFF252E3A.toInt(), 0f), Stop(0xFF151A21.toInt(), 1f)),
            cardFocused = g("cardFocused", 45, Stop(0xFF46526A.toInt(), 0f), Stop(0xFF242B36.toInt(), 1f)),
            cardStrong = g("cardStrong", 45, Stop(0xFF2F3846.toInt(), 0f), Stop(0xFF1A1F27.toInt(), 1f)),
            goldSheen = g("goldSheen", 45, Stop(0xFFF2E4B5.toInt(), 0f), Stop(0xFFD9C07A.toInt(), 0.5f), Stop(0xFFC9A227.toInt(), 1f)),
            goldFocus = g("goldFocus", 90, Stop(0xFFFAF1D6.toInt(), 0f), Stop(0xFFD9C07A.toInt(), 1f)),
            island = g("island", 90, Stop(0xEE151A21.toInt(), 0f), Stop(0x9E151A21.toInt(), 1f)),
            ticker = g("ticker", 0, Stop(0xFF151A21.toInt(), 0f), Stop(0xFF242B36.toInt(), 1f)),
            veil = g("veil", 90, Stop(0xFF0E1116.toInt(), 0f), Stop(0xFF151A21.toInt(), 1f)),
        ),
        layout = LayoutVariant.SILVER_BANDS,
        art = ThemeArt(CornerStyle.SQUARE, PatternStyle.DIAGONAL_HAIRLINE),
    )

    val ALL: List<ArdaTheme> = listOf(ROYAL, TEAL_MINT, EMERALD_GOLD, NAVY_GOLD_PATTERN, DAY, SILVER_GREY)

    /** The theme the app is drawing right now. ROYAL is the default main theme. */
    var current: ArdaTheme = ROYAL

    fun byId(id: String): ArdaTheme? = ALL.firstOrNull { it.id == id }
}
