package com.uobidah.madridtv.iptvsubscription

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The account line a checked panel produces: no English machine word ever reaches the screen. */
class AccountReadyTextTest {

    private fun account(status: String?) = XtreamAccount(
        status = status, expDateMs = null, isTrial = null,
        maxConnections = null, activeConnections = null, formats = emptyList()
    )

    @Test
    fun aPanelStatusIsSaidInArabic() {
        assertTrue(Text.accountReady(account("Active"), 0L).contains("الحساب يعمل"))
    }

    @Test
    fun aStatusWordWeDoNotKnowNeverPrintsRaw() {
        val line = Text.accountReady(account("Weird"), 0L)
        assertFalse(line.contains("Weird"))
        assertTrue(line.contains("غير معروف"))
    }
}
