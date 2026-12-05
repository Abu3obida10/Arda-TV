package com.uobidah.madridtv.datafeed

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Fuzzy rule on the real feeds fetched 2026-12-04 19:28Z to 19:29Z (Telegram snapshot 19:02Z). Calibration is one snapshot. */
class FuzzyDedupTest {
    private fun res(n: String) = FuzzyDedupTest::class.java.getResourceAsStream("/real/$n")!!.readBytes().toString(Charsets.UTF_8)
    private fun rows(id: String, hs: List<Headline>) = hs.map { StoredNewsRow(id, it.title, id, it.publishedAtMs, 0, 0, it.link) }
    private val k = rows("kooora", KoooraParser.parse(res("kooora_1204_1928.xml")).value!!.headlines)
    private val y = rows("youm7", Youm7Parser.parse(res("youm7_1204_1928.xml")).value!!.headlines)
    private val m = rows("masrawy", MasrawyParser.parse(res("masrawy_1204_1929.xml")).value!!.headlines)
    private val t = NewsParser.parse(res("worker_live_news_1204_1902.json")).value!!.linked.map { StoredNewsRow("telegram", it.item.text, "telegram", it.item.publishedAtMs, 0, 0, it.link) }

    @Test fun exactlyTheTwoRealDuplicatesMergeOnTheLiveSnapshot() {
        val all = k + y + m + t
        val merged = Dedup.merge(all)
        val notes = merged.flatMap { it.notes }
        assertEquals(2, notes.size, notes.toString())
        assertTrue(notes.all { it.kind == Dedup.Kind.FUZZY && it.score!! >= 0.5 })
        assertEquals(all.size - 2, merged.size)
        val pairs = notes.map { setOf(it.keptSource, it.foldedSource) }.toSet()
        assertEquals(setOf(setOf("youm7", "masrawy")), pairs)
        assertTrue(notes.any { "فرز" in it.keptText || "فرز" in it.foldedText })
        assertTrue(notes.any { "حافلة" in it.keptText || "حافلة" in it.foldedText })
    }

    @Test fun telegramNeverTakesPartInFuzzy() {
        val noTg = Dedup.merge(y + t).flatMap { it.notes }
        assertEquals(0, noTg.size) // the 0.50 Youm7 vs Telegram line-up post is not merged
    }

    @Test fun sameSourceIsNeverFolded() {
        assertEquals(y.size, Dedup.merge(y).size)
    }

    @Test fun timeGapOverThreeHoursKeepsBoth() {
        val a = StoredNewsRow("youm7", "الزمالك يتحرك إلى ملعب علي عمار استعدادا لمواجهة مولودية الجزائر", "youm7", 0, 0, 0, "https://y/1")
        val b = StoredNewsRow("masrawy", "وصول حافلة الزمالك لاستاد علي عمار استعدادا لمواجهة مولودية الجزائر", "masrawy", 3 * 3_600_000L + 1, 0, 0, "https://m/1")
        assertEquals(2, Dedup.merge(listOf(a, b)).size)
        assertEquals(1, Dedup.merge(listOf(a, b.copy(publishedAtMs = 3 * 3_600_000L))).size)
    }

    @Test fun stripLogsEveryMerge() {
        val s = NewsStrip(object : Clock { override fun nowMs() = IsoTime.parse("2026-12-04T19:30:00Z")!! }, MemoryNewsStore(), 10 * 60_000L)
        s.ingestHeadlines("youm7", Youm7Parser.parse(res("youm7_1204_1928.xml")).value!!.headlines)
        s.ingestHeadlines("masrawy", MasrawyParser.parse(res("masrawy_1204_1929.xml")).value!!.headlines)
        s.view()
        assertEquals(2, s.lastMerges().count { it.kind == Dedup.Kind.FUZZY })
    }
}
