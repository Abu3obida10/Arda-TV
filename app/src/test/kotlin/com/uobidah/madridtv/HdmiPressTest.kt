package com.uobidah.madridtv

import com.uobidah.madridtv.tvinput.Approach
import com.uobidah.madridtv.tvinput.ApproachId
import com.uobidah.madridtv.tvinput.Attempt
import com.uobidah.madridtv.tvinput.Inventory
import com.uobidah.madridtv.tvinput.InputSwitcher
import com.uobidah.madridtv.tvinput.MemoryPrefs
import com.uobidah.madridtv.tvinput.Outcome
import com.uobidah.madridtv.tvinput.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A TV with no tv_input service resolves no port, so InputSwitcher.canSwitch is false for both. The bar must not use that
 * as the reason to hide the chips: he asked for both, and a hidden chip cannot tell him why it does not work. The press
 * reports the failure in Arabic instead.
 */
class HdmiPressTest {
    private fun approach(outcome: Outcome) = object : Approach {
        override val id = ApproachId.TV_VIEW_TUNE
        override fun run(req: Request, done: (Attempt) -> Unit) { done(Attempt(id, outcome, "test", 0)) }
    }

    private fun press(inv: Inventory, outcome: Outcome, port: Int = 1): com.uobidah.madridtv.tvinput.SwitchReport {
        var got: com.uobidah.madridtv.tvinput.SwitchReport? = null
        InputSwitcher({ inv }, listOf(approach(outcome)), MemoryPrefs()).switchTo(port) { got = it }
        return got!!
    }

    @Test
    fun noTvInputServiceCannotSwitchSoTheChipMustNotDependOnIt() {
        val sw = InputSwitcher({ Inventory.NoService }, listOf(approach(Outcome.SKIPPED)), MemoryPrefs())
        assertFalse(sw.canSwitch(1))
        assertFalse(sw.canSwitch(2))
    }

    @Test
    fun aPressThatCannotSwitchSaysSoInArabicWithTheLatinPort() {
        val line = HdmiPress.failureLine(press(Inventory.NoService, Outcome.SKIPPED, 2))
        assertNotNull(line)
        assertTrue(line!!.endsWith("\u0627\u0644\u062a\u0644\u0641\u0632\u064a\u0648\u0646"))
        assertTrue(line.contains("HDMI 2"))
        assertTrue(line.none { it in '\u0660'..'\u0669' })
    }

    @Test
    fun aPressThatSwitchedSaysNothing() {
        assertNull(HdmiPress.failureLine(press(Inventory.NoService, Outcome.SWITCHED)))
        assertEquals(null, HdmiPress.failureLine(press(Inventory.NoService, Outcome.LAUNCHED)))
    }
}
