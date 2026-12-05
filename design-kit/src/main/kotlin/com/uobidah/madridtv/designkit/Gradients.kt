package com.uobidah.madridtv.designkit

/** One colour stop: an ARGB colour and where it sits, 0 at the start to 1 at the end. */
data class Stop(val color: Int, val at: Float)

/**
 * A linear gradient token. angleDeg is the direction the gradient flows, clockwise from
 * "to the right": 0 left to right, 90 top to bottom, 45 and 135 the diagonals.
 */
data class Gradient(val id: String, val angleDeg: Int, val stops: List<Stop>) {
    fun colors(): IntArray = stops.map { it.color }.toIntArray()
    fun positions(): FloatArray = stops.map { it.at }.toFloatArray()
}

/**
 * The nine gradients of the active theme. Every theme ships its own nine stops under the same ids,
 * so a screen draws Gradients.cardFocused and gets the right thing in whichever theme is on.
 */
object Gradients {
    private val t: ThemeGradients get() = Themes.current.gradients

    val hero: Gradient get() = t.hero
    val card: Gradient get() = t.card
    val cardFocused: Gradient get() = t.cardFocused
    val cardStrong: Gradient get() = t.cardStrong
    val goldSheen: Gradient get() = t.goldSheen
    val goldFocus: Gradient get() = t.goldFocus
    val island: Gradient get() = t.island
    val ticker: Gradient get() = t.ticker
    val veil: Gradient get() = t.veil

    val ALL: List<Gradient> get() = t.all

    fun byId(id: String): Gradient? = t.byId(id)
}
