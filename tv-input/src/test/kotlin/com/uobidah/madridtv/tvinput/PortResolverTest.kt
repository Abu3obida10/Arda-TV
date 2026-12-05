package com.uobidah.madridtv.tvinput

import org.junit.Assert.*
import org.junit.Test

class PortResolverTest {
    private fun found(m: Map<Int, Resolution>, p: Int) = (m[p] as Resolution.Found).input.id

    @Test fun portsResolveByReportedNumberRegardlessOfListOrder() {
        val m = PortResolver.resolve(Inventory.Present(listOf(TUNER, hdmi("b", 2), hdmi("a", 1))))
        assertEquals("a", found(m, 1)); assertEquals("b", found(m, 2))
    }
    @Test fun labelIsUsedOnlyWhenNoPortIsReported() {
        val m = PortResolver.resolve(Inventory.Present(listOf(hdmi("x", null, "HDMI 2"), hdmi("y", null, "HDMI1"))))
        assertEquals("y", found(m, 1)); assertEquals("x", found(m, 2))
    }
    @Test fun noGuessFromListOrder() {
        val m = PortResolver.resolve(Inventory.Present(listOf(hdmi("x", null, "Game"), hdmi("y", null, "Box"))))
        assertTrue(m[1] is Resolution.Unresolved); assertTrue(m[2] is Resolution.Unresolved)
    }
    @Test fun twoPortsNeverShareOneInput() {
        // one input labelled for both would be a clash only if both matched it; force it with a reported port and a label
        val m = PortResolver.resolve(Inventory.Present(listOf(hdmi("only", 1, "HDMI 2"))))
        assertEquals("only", found(m, 1)); assertTrue(m[2] is Resolution.Unresolved)
    }
    @Test fun resolvedInputsAreAlwaysDistinct() {
        val cases = listOf(
            listOf(hdmi("a", 1), hdmi("b", 2)), listOf(hdmi("a", 1)), listOf(hdmi("a", null, "HDMI 1"), hdmi("b", null, "HDMI 2")),
            listOf(hdmi("a", 2), hdmi("b", 2)), listOf(hdmi("a", 1), hdmi("b", 1), hdmi("c", 2)), emptyList()
        )
        for (c in cases) {
            val ids = PortResolver.resolve(Inventory.Present(c)).values.filterIsInstance<Resolution.Found>().map { it.input.id }
            assertEquals("distinct in $c", ids.size, ids.toSet().size)
        }
    }
    @Test fun ambiguousPortIsUnresolvedNotFirstMatch() {
        val m = PortResolver.resolve(Inventory.Present(listOf(hdmi("a", 1), hdmi("b", 1))))
        assertTrue((m[1] as Resolution.Unresolved).reason.contains("2 inputs"))
    }
    @Test fun cecChildDoesNotShadowItsPortInput() {
        val m = PortResolver.resolve(Inventory.Present(listOf(hdmi("port2", 2), hdmi("cec-box", 2, parent = "port2"))))
        assertEquals("port2", found(m, 2))
    }
    @Test fun noServiceResolvesNothing() {
        val m = PortResolver.resolve(Inventory.NoService)
        assertTrue(m.values.all { it is Resolution.Unresolved })
    }
    @Test fun nonHdmiInputsAreIgnored() {
        val m = PortResolver.resolve(Inventory.Present(listOf(TUNER.copy(portId = 1, label = "HDMI 1"))))
        assertTrue(m[1] is Resolution.Unresolved)
    }
    @Test fun labelParsing() {
        assertEquals(1, PortResolver.labelPort("HDMI 1")); assertEquals(2, PortResolver.labelPort("hdmi-2")); assertEquals(2, PortResolver.labelPort("HDMI2"))
        assertNull(PortResolver.labelPort("HDMI")); assertNull(PortResolver.labelPort("HDMI 12"))
    }
}
