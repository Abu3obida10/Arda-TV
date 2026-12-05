package com.uobidah.madridtv.tvinput

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class StringsTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val inv = Inventory.Present(listOf(hdmi("a", 1), hdmi("b", 2)))
    private fun press(o: Outcome, roomy: Boolean, port: Int = 2): String {
        val (s, _, _) = chain(inv, v = o, t = o, a = o)
        val v = HdmiChips(ctx, s, roomy); v.chips[port]!!.performClick(); return v.statusText
    }
    @Test fun eachOutcomeGivesItsOwnLine() {
        assertEquals(Strings.switched(2), press(Outcome.SWITCHED, true))
        assertEquals(Strings.launchedLong(2), press(Outcome.LAUNCHED, true))
        assertEquals(Strings.launchedShort(2), press(Outcome.LAUNCHED, false))
        assertEquals(Strings.picker(2), press(Outcome.OPENED_PICKER, true))
        assertEquals(Strings.failedNoApp(2), press(Outcome.FAILED, true))
        assertEquals(Strings.failedNoApp(2), press(Outcome.SKIPPED, true))
    }
    @Test fun onlyAConfirmedSwitchClaimsSuccessAndLaunchedAlwaysSaysUnconfirmed() {
        assertTrue(Strings.launchedLong(1).contains("مقدرش أتأكد")); assertTrue(Strings.launchedShort(1).contains("من غير تأكيد"))
        assertFalse(Strings.launchedLong(1).contains("اتحوّل")); assertFalse(Strings.launchedShort(1).contains("اتحوّل"))
    }
    @Test fun noPressEndsInSilenceAndLinesHaveNoEnglishButHdmi() {
        for (o in Outcome.values()) for (r in listOf(true, false)) assertTrue(press(o, r).isNotBlank())
        val all = listOf(Strings.failedNoApp(1), Strings.NO_SERVICE, Strings.switched(1), Strings.launchedLong(1), Strings.launchedShort(1), Strings.picker(1), Strings.failed(1))
        for (s in all) assertFalse("latin besides HDMI in: $s", Regex("[A-Za-z]+").findAll(s.replace("HDMI", "")).any())
    }
    @Test fun portNumberIsTheOnePressed() { assertTrue(press(Outcome.FAILED, true, 1).contains("HDMI 1")); assertTrue(press(Outcome.FAILED, true, 2).contains("HDMI 2")) }
}
