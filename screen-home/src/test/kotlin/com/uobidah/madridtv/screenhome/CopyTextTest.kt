package com.uobidah.madridtv.screenhome

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The words the home prints: one word per state, and a field the feed left generic prints nothing. */
class CopyTextTest {

    @Test
    fun aDelayedMatchIsFeminine() {
        assertEquals("مؤجلة", HomeText.DELAYED)
    }
}
