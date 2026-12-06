package com.uobidah.madridtv.booster

import kotlin.test.Test
import kotlin.test.assertEquals

/** The booster's copy: an absent number is said the same way the rest of the app says it. */
class BoosterCopyTest {

    @Test
    fun anAbsentNumberIsSaidInStandardArabic() {
        assertEquals("الرقم غير متاح", BoosterUiMapper.ABSENT)
    }
}
