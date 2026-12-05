package com.uobidah.madridtv.designkit

/**
 * Card proportions. A screen picks a shape, never a raw width or height, so cards keep their
 * aspect on every panel and nothing is ever squeezed until its text clips.
 */
enum class CardShape(val wRatio: Float, val hRatio: Float, val radiusDp: Float) {
    /** Club match card: four goals a side still fit. */
    MATCH(4f, 3f, Radius.CARD),
    /** Square tile for apps, radio stations, reciters. */
    TILE(1f, 1f, Radius.CARD),
    /** Wide row: prayer strip, weather strip, ticker. */
    ROW(3f, 1f, Radius.CARD_S),
    /** Cinema strip for the details header. */
    WIDE(21f, 9f, Radius.CARD),
    /** Full-height panel and popup. */
    PANEL(1f, 1f, Radius.PANEL),
    /** Chip and pill: the radius is the half height, so it stays a capsule at any height. */
    PILL(3f, 1f, Radius.PILL)
}

/** Icon sizes in dp. Nothing draws below SM; an icon-only control never goes under MIN_CONTROL. */
object IconSize {
    const val SM = 24f
    const val MD = 32f
    const val LG = 40f
    const val XL = 48f
    const val MIN_CONTROL = 32f
}
