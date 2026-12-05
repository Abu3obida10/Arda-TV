package com.uobidah.madridtv.browserplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One live pane unless the device says it can hold two. */
class DecoderBudgetTest {

    @Test fun aSilentDeviceIsOneDecoder() {
        assertEquals(1, DecoderBudget.fromReported(0).liveSlots)
        assertEquals(1, DecoderBudget.fromReported(1).liveSlots)
        assertFalse(DecoderBudget.fromReported(0).canSplitLive)
    }

    @Test fun twoOrMoreIsTwoLivePanesAndNeverMore() {
        assertEquals(2, DecoderBudget.fromReported(2).liveSlots)
        assertEquals(2, DecoderBudget.fromReported(9).liveSlots)
        assertTrue(DecoderBudget.fromReported(2).canSplitLive)
    }

    @Test fun theDefaultIsOneUntilSomeoneAsks() {
        assertEquals(1, DecoderBudget.single().liveSlots)
    }
}
