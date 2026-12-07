package com.uobidah.madridlauncher.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The guard that keeps a screen from printing a feed's "we do not know". */
class UnknownsTest {
    @Test
    fun blanksAndDashesAreUnknown() {
        assertTrue(isUnknownValue(null))
        assertTrue(isUnknownValue(""))
        assertTrue(isUnknownValue("   "))
        assertTrue(isUnknownValue("-"))
        assertTrue(isUnknownValue("\u2014"))
        assertTrue(isUnknownValue(" - "))
    }

    @Test
    fun theFeedsOwnWordIsUnknown() {
        assertTrue(isUnknownValue("غير معروف"))
        assertTrue(isUnknownValue(" غير معروف "))
        assertTrue(isUnknownValue("Unknown"))
        assertTrue(isUnknownValue("n/a"))
    }

    @Test
    fun realValuesAreNotUnknown() {
        assertFalse(isUnknownValue("beIN 1"))
        assertFalse(isUnknownValue("ثمانية"))
        assertFalse(isUnknownValue("26E"))
        assertFalse(isUnknownValue("10810 H"))
    }
}
