package com.uobidah.madridtv.screenallmatches

import android.content.Context

/**
 * The counted noun for the number of matches. Arabic does not use one plural for every number: the dual has its own
 * word, three to ten take the broken plural, and from eleven up the noun is singular again. The numeral itself stays
 * in Latin digits, like every other number on this screen.
 */
object AmCount {
    /** Which of the four counted forms a number takes. */
    enum class Form { ONE, DUAL, FEW, MANY }

    fun form(n: Int): Form = when {
        n == 2 -> Form.DUAL
        n in 3..10 -> Form.FEW
        n == 1 -> Form.ONE
        else -> Form.MANY
    }

    /** The same four forms for goals, so a side's count reads as Arabic and not as a numeral with a noun glued on. */
    fun goals(ctx: Context, n: Int): String = when (form(n)) {
        Form.DUAL -> ctx.getString(R.string.am_goal_dual)
        Form.FEW -> ctx.getString(R.string.am_goal_few, n.toString())
        Form.ONE -> ctx.getString(R.string.am_goal_one)
        Form.MANY -> ctx.getString(R.string.am_goal_many, n.toString())
    }

    fun text(ctx: Context, n: Int): String = when (form(n)) {
        // The dual says two by itself, so it carries no numeral.
        Form.DUAL -> ctx.getString(R.string.am_count_dual)
        Form.FEW -> ctx.getString(R.string.am_count_few, n.toString())
        Form.ONE -> ctx.getString(R.string.am_count_one)
        Form.MANY -> ctx.getString(R.string.am_count_many, n.toString())
    }
}
