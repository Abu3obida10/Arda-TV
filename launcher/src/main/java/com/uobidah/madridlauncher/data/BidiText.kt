package com.uobidah.madridlauncher.data

/**
 * An LTR token inside an Arabic line.
 *
 * The bidi algorithm reorders neutral and numeric runs inside a right-to-left
 * paragraph, so a formation written 4-2-3-1 draws as 1-3-2-4 and a scoreline
 * written 2-1 draws as 1-2. Wrapping the token in LRI…PDI makes it one isolated
 * left-to-right unit, so it renders exactly as typed. Anything Latin that sits
 * inside Arabic text goes through here: a formation, a score, a minute, a shirt
 * number, a frequency.
 */
fun ltr(token: String): String = "\u2066" + token + "\u2069"

/** The same for a number that carries a unit mark, e.g. 30′ or 46%. */
fun ltr(token: String, unit: String): String = ltr(token + unit)
