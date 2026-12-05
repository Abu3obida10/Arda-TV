package com.uobidah.madridtv.datafeed

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class MasrawyTest {
    private val xml by lazy { MasrawyTest::class.java.getResourceAsStream("/real/masrawy_sports.xml")?.readBytes()?.toString(Charsets.UTF_8) ?: fail("missing") }

    @Test fun realFeedParsesWithTimes() {
        val r = MasrawyParser.parse(xml).value!!
        assertEquals(10, r.headlines.size); assertEquals(0, r.rejected)
        assertTrue(r.headlines.all { it.publishedAtMs != null && it.link.startsWith("https://www.masrawy.com/") })
        assertEquals(IsoTime.parse("2026-12-04T19:03:58Z"), r.headlines[0].publishedAtMs) // 9:03:58 PM Cairo, winter +2
        assertEquals(r.headlines.sortedByDescending { it.publishedAtMs }, r.headlines)
    }

    @Test fun dateShapes() {
        assertEquals(IsoTime.parse("2026-12-04T18:15:00Z"), MasrawyParser.pubDate("12/4/2026 8:15:00 PM"))
        assertEquals(IsoTime.parse("2026-12-04T22:00:00Z"), MasrawyParser.pubDate("12/5/2026 12:00 AM"))
        assertEquals(IsoTime.parse("2026-12-05T10:00:00Z"), MasrawyParser.pubDate("12/5/2026 12:00 PM"))
        assertNull(MasrawyParser.pubDate("Fri, 04 Dec 2026 19:16:00 +0000")); assertNull(MasrawyParser.pubDate("13/4/2026 8:15:00 PM")); assertNull(MasrawyParser.pubDate(""))
    }
}
