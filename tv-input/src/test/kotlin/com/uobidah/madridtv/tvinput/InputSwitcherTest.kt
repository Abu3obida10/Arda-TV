package com.uobidah.madridtv.tvinput

import org.junit.Assert.*
import org.junit.Test

class InputSwitcherTest {
    private val inv = Inventory.Present(listOf(hdmi("a", 1), hdmi("b", 2)))

    @Test fun portsReachTheApproachWithTheirOwnInput() {
        val (s, aps, _) = chain(inv)
        s.switchTo(1); s.switchTo(2)
        assertEquals(listOf("a", "b"), aps[0].requests.map { it.input!!.id })
        assertEquals(listOf(1, 2), aps[0].requests.map { it.port })
    }
    @Test fun chainStopsAtFirstApproachThatStops() {
        val (s, aps, _) = chain(inv)
        var r: SwitchReport? = null; s.switchTo(2) { r = it }
        assertEquals(1, aps[0].requests.size); assertEquals(0, aps[1].requests.size); assertEquals(0, aps[2].requests.size)
        assertTrue(r!!.ok); assertEquals(Outcome.LAUNCHED, r!!.last!!.outcome)
    }
    @Test fun failureFallsThroughInWrittenOrderAndEveryAttemptIsReported() {
        val (s, aps, _) = chain(inv, v = Outcome.FAILED, t = Outcome.SKIPPED, a = Outcome.OPENED_PICKER)
        var r: SwitchReport? = null; s.switchTo(1) { r = it }
        assertEquals(listOf(ApproachId.VIEW_PASSTHROUGH, ApproachId.TV_VIEW_TUNE, ApproachId.INPUTS_APP), r!!.attempts.map { it.approach })
        assertEquals(3, aps.sumOf { it.requests.size }); assertTrue(r!!.ok)
    }
    @Test fun allFailingReportsNotOk() {
        val (s, _, _) = chain(inv, Outcome.FAILED.let { MemoryPrefs() }, Outcome.FAILED, Outcome.FAILED, Outcome.FAILED)
        var r: SwitchReport? = null; s.switchTo(1) { r = it }
        assertFalse(r!!.ok); assertEquals(3, r!!.attempts.size)
    }
    @Test fun preferredApproachGoesFirstRestKeepOrder() {
        val (s, _, p) = chain(inv); p.preferred = ApproachId.INPUTS_APP
        assertEquals(listOf(ApproachId.INPUTS_APP, ApproachId.VIEW_PASSTHROUGH, ApproachId.TV_VIEW_TUNE), s.order().map { it.id })
    }
    @Test fun unresolvedPortStillRunsChainWithNullInputSoApproachesCanSkip() {
        val (s, aps, _) = chain(Inventory.Present(listOf(hdmi("a", 1))))
        s.switchTo(2)
        assertNull(aps[0].requests.single().input); assertEquals(2, aps[0].requests.single().port)
    }
    @Test fun tryOneRunsOnlyThatApproach() {
        val (s, aps, _) = chain(inv)
        s.tryOne(2, ApproachId.TV_VIEW_TUNE)
        assertEquals(0, aps[0].requests.size); assertEquals(1, aps[1].requests.size)
    }
    @Test fun logRecordsEveryRunAndIsCapped() {
        val (s, _, _) = chain(inv)
        repeat(60) { s.switchTo(1) }
        assertEquals(40, s.log.entries.size)
    }
    @Test fun canSwitchNeedsAResolvedInputOrASavedInputsApp() {
        val one = Inventory.Present(listOf(hdmi("a", 1)))
        val (s, _, p) = chain(one)
        assertTrue(s.canSwitch(1)); assertFalse(s.canSwitch(2))
        p.inputsApp = "com.tv.inputs"; assertTrue(s.canSwitch(2))
    }
}
