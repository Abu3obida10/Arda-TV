package com.uobidah.madridtv.tvinput

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Dec 2 bug: both buttons opened HDMI 1. These tests fail if the two chips ever reach the same port or input. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class TwoChipsTest {
    private val ctx: Application get() = ApplicationProvider.getApplicationContext()
    private val inv = Inventory.Present(listOf(hdmi("in-a", 1, "HDMI 1"), hdmi("in-b", 2, "HDMI 2")))

    @Test fun theTwoChipsCarryDifferentPortsAndReachDifferentInputs() {
        val (s, aps, _) = chain(inv)
        val v = HdmiChips(ctx, s)
        assertEquals(2, v.chips.size)
        assertNotEquals(v.chips[1]!!.tag, v.chips[2]!!.tag)
        assertEquals(1, v.chips[1]!!.tag); assertEquals(2, v.chips[2]!!.tag)
        assertEquals("HDMI 1", v.chips[1]!!.text.toString()); assertEquals("HDMI 2", v.chips[2]!!.text.toString())
        v.chips[1]!!.performClick(); v.chips[2]!!.performClick()
        val reqs = aps[0].requests
        assertEquals(listOf(1, 2), reqs.map { it.port })
        assertEquals(listOf("in-a", "in-b"), reqs.map { it.input!!.id })
        assertNotEquals(reqs[0].input!!.id, reqs[1].input!!.id)
    }
    @Test fun pressingInEitherOrderKeepsEachChipOnItsOwnPort() {
        val (s, aps, _) = chain(inv); val v = HdmiChips(ctx, s)
        v.chips[2]!!.performClick(); v.chips[1]!!.performClick(); v.chips[2]!!.performClick()
        assertEquals(listOf("in-b", "in-a", "in-b"), aps[0].requests.map { it.input!!.id })
    }
    @Test fun whenOnlyOnePortResolvesTheOtherIsNotDrawnNeverAliased() {
        val (s, _, _) = chain(Inventory.Present(listOf(hdmi("in-a", 1))))
        val v = HdmiChips(ctx, s)
        assertEquals(listOf(1), v.chips.keys.toList())
    }
    @Test fun twoInputsSharingOnePortDrawNeitherChipForThatPort() {
        val (s, _, _) = chain(Inventory.Present(listOf(hdmi("x", 2), hdmi("y", 2), hdmi("in-a", 1))))
        assertEquals(listOf(1), HdmiChips(ctx, s).chips.keys.toList())
    }
}
