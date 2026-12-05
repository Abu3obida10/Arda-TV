package com.uobidah.madridtv.dataprayerweather

/**
 * How a number of minutes is said in Arabic. One shared function, because "10 دقيقة" is wrong: three to ten take the
 * plural (دقائق), eleven and above take the singular (دقيقة), one is دقيقة واحدة and two is دقيقتان. Every place that
 * prints minutes asks this, so the two stepper rows cannot disagree with each other.
 */
object ArabicMinutes {
    const val ONE = "دقيقة واحدة"
    const val TWO = "دقيقتان"
    const val FEW = "دقائق"
    const val MANY = "دقيقة"

    fun format(n: Int): String = when {
        n == 1 -> ONE
        n == 2 -> TWO
        n in 3..10 -> "$n $FEW"
        else -> "$n $MANY"
    }
}
