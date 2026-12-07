package com.uobidah.madridlauncher.feature.deen.ui

import androidx.compose.ui.input.key.Key

/**
 * The two keys that move through the adhkar and the Quran pages.
 *
 * Reading is right-to-left, so «forward» is the left key. One place decides it: swap the two
 * assignments to invert both readers at once.
 */
object DeenPaging {
    val NEXT_KEY: Key = Key.DirectionLeft
    val PREVIOUS_KEY: Key = Key.DirectionRight
}
