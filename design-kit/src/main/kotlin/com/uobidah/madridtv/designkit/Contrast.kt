package com.uobidah.madridtv.designkit

import android.graphics.Color
import kotlin.math.pow

/** WCAG contrast ratio between two opaque colours. */
object Contrast {
    const val TEXT_MIN = 4.5
    const val NON_TEXT_MIN = 3.0

    fun ratio(a: Int, b: Int): Double {
        val la = lum(a)
        val lb = lum(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    fun luminance(c: Int): Double = lum(c)

    private fun lum(c: Int): Double {
        fun ch(v: Int): Double {
            val s = v / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * ch(Color.red(c)) + 0.7152 * ch(Color.green(c)) + 0.0722 * ch(Color.blue(c))
    }
}
