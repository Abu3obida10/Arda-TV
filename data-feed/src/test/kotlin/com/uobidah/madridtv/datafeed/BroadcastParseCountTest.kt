package com.uobidah.madridtv.datafeed

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The number he sees, taken from the parser itself rather than from a reading of the drop condition: the fixture is the
 * published file as it stood on 2026-12-06, 384 rows, 66 of them dated that day. A row published for the day that the
 * parser drops is a match missing from the screen, so this fails rather than reports.
 */
class BroadcastParseCountTest {
    private fun feed(): String =
        BroadcastParseCountTest::class.java.getResourceAsStream("/real/match_channels_1206.json")!!
            .readBytes().toString(Charsets.UTF_8)

    @Test fun everyRowPublishedForTheDayReachesTheScreen() {
        val parsed = BroadcastParser.parse(feed())
        val rows = parsed.value?.first ?: error("the file did not parse: ${parsed.issues.take(5)}")
        val day = rows.filter { it.date == "2026-12-06" }
        println("rows parsed=${rows.size} · dated 2026-12-06=${day.size} · issues=${parsed.issues.size}")
        assertEquals(66, day.size, "every row published for the day must reach the screen")
    }
}
