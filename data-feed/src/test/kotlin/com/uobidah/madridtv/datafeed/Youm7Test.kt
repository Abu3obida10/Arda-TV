package com.uobidah.madridtv.datafeed

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class Youm7Test {
    private val xml by lazy { Youm7Test::class.java.getResourceAsStream("/real/youm7_sports.xml")?.readBytes()?.toString(Charsets.UTF_8) ?: fail("missing") }

    @Test fun realFeedParsesTitlesAndLinksOnly() {
        val p = Youm7Parser.parse(xml); val r = p.value!!
        assertEquals(20, r.headlines.size); assertEquals(0, r.rejected)
        assertEquals("تعادل سلبى بين الزمالك ومولودية الجزائر بعد 15 دقيقة", r.headlines[0].title)
        assertTrue(r.headlines.all { it.link.startsWith("https://www.youm7.com/story/") && it.publishedAtMs != null })
        assertTrue(r.headlines.none { "المصدر" in it.title || "<" in it.title })
        assertEquals(IsoTime.parse("2026-12-04T19:16:00Z"), r.headlines[0].publishedAtMs) // 09:16 pm Cairo, winter +2
        assertEquals(r.headlines.sortedByDescending { it.publishedAtMs }, r.headlines)
    }

    @Test fun arabicDatesAndEdges() {
        fun p(s: String) = Youm7Parser.pubDate(s)
        assertEquals(IsoTime.parse("2026-12-04T22:00:00Z"), p("الجمعة، 05 ديسمبر 2026 12:00 ص")) // midnight is 00:00 Cairo = 22:00Z the day before
        assertEquals(IsoTime.parse("2026-12-05T10:00:00Z"), p("السبت، 05 ديسمبر 2026 12:00 م")) // noon is 12:00 Cairo
        assertEquals(IsoTime.parse("2026-12-04T19:16:00Z"), p("الجمعة، ٠٤ ديسمبر ٢٠٢٦ ٠٩:١٦ م")) // Arabic-Indic digits
        assertNull(p("Fri, 04 Dec 2026 19:16:00 +0000")); assertNull(p("الجمعة، 04 دسمبر 2026 09:16 م")); assertNull(p("")); assertNull(p("الجمعة، 04 ديسمبر 2026 13:16 م"))
    }

    @Test fun cairoSummerOffsetFollowsTheRememberedRule() {
        // summer 2026 is +3 from Fri 24 Apr 00:00 to Fri 30 Oct 00:00 (timeanddate.com/time/change/egypt)
        assertEquals(IsoTime.parse("2026-07-01T09:00:00Z"), Youm7Parser.pubDate("الأربعاء، 01 يوليو 2026 12:00 م"))
        assertEquals(IsoTime.parse("2026-04-23T10:00:00Z"), Youm7Parser.pubDate("الخميس، 23 أبريل 2026 12:00 م"))
        assertEquals(IsoTime.parse("2026-04-24T21:00:00Z"), Youm7Parser.pubDate("السبت، 25 أبريل 2026 12:00 ص"))
        assertEquals(IsoTime.parse("2026-10-31T10:00:00Z"), Youm7Parser.pubDate("السبت، 31 أكتوبر 2026 12:00 م"))
    }

    @Test fun badItemsAreDroppedAndCounted() {
        val bad = "<rss><channel><item><title>a</title><link>http://x/1</link></item><item><title></title><link>https://x/2</link></item></channel></rss>"
        val r = Youm7Parser.parse(bad).value!!
        assertEquals(0, r.headlines.size); assertEquals(2, r.rejected)
        assertNull(Youm7Parser.parse("<html>no</html>").value)
    }
}
