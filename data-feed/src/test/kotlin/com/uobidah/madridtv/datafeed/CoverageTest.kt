package com.uobidah.madridtv.datafeed

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class CoverageTest {
    private val rows by lazy {
        BroadcastParser.parse((CoverageTest::class.java.getResourceAsStream("/real/match_channels.json")?.readBytes()?.toString(Charsets.UTF_8) ?: fail("missing")).also { }).value!!.first
    }

    @Test fun perDayCountsAddUp() {
        val d = Coverage.perDay(rows)
        assertEquals(rows.size, d.sumOf { it.matches })
        assertTrue(d.all { it.withChannel <= it.matches && it.channelConfirmed <= it.withChannel })
        assertTrue(d.map { it.date } == d.map { it.date }.sorted())
    }

    @Test fun quietCompetitionNeedsBaselineAndSilence() {
        val now = rows.maxOf { it.kickoffUtcMs }
        // far in the future nothing has a baseline, so nothing is called quiet
        assertEquals(emptyList(), Coverage.quietCompetitions(rows, now + 30L * 86_400_000))
    }

    @Test fun mbcTwoOutletsAreSettledOthersStayConflict() {
        fun row(vararg ch: String) = rows.first { it.pairs.isNotEmpty() }.let { r ->
            r.copy(status = "conflict", pairs = ch.map { c -> r.pairs[0].copy(channel = c) })
        }
        assertEquals(ChannelStatusView.SAME_BROADCASTER, ChannelStatusView.label(row("MBC Action", "MBC شاهد رياضة")))
        assertEquals("conflict", ChannelStatusView.label(row("beIN SPORTS 1", "beIN SPORTS 2")))
        assertEquals("conflict", ChannelStatusView.label(row("أبو ظبي الرياضية 1", "دبي الرياضية")))
        assertEquals("confirmed", ChannelStatusView.label(row("MBC Action").copy(status = "confirmed")))
    }

    @Test fun today1204Readout() {
        val r = BroadcastParser.parse(CoverageTest::class.java.getResourceAsStream("/real/match_channels_1204.json")!!.readBytes().toString(Charsets.UTF_8)).value!!.first
        val now = IsoTime.parse("2026-12-04T19:05:00Z")!!
        assertEquals(emptyList(), Coverage.quietCompetitions(r, now)) // nothing quiet at 19:05Z on Dec 4
        assertEquals(emptyList(), Coverage.quietSources(r, now))
        assertEquals(29, Coverage.perDay(r).first { it.date == "2026-12-05" }.withChannel)
    }
}
