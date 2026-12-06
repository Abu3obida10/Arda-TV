package com.uobidah.madridtv.booster

import org.junit.Assert.assertEquals
import org.junit.Test

/** The booster's copy: an absent number is said the same way the rest of the app says it. */
class BoosterCopyTest {

    @Test
    fun anAbsentNumberIsSaidInStandardArabic() {
        assertEquals("الرقم غير متاح", BoosterUiMapper.ABSENT)
    }
}
