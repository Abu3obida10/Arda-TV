package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.DataResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MIN = 60_000L

class TitlesTest {
    private class Tm(var t: Long) : Clock { override fun nowMs() = t }
    private fun res(name: String) = TitlesTest::class.java.getResourceAsStream("/real/$name")!!.readBytes().toString(Charsets.UTF_8)
    private val VIDEO = "\u0628\u0627\u0644\u0641\u064A\u062F\u064A\u0648"
    private val ROMANO_CREDIT = "\u0641\u0627\u0628\u0631\u064A\u0632\u064A\u0648 \u0631\u0648\u0645\u0627\u0646\u0648 (\u0635\u062D\u0641\u064A)"

    @Test fun realCreditPostGetsItsNewsSentenceAsTitleNeverTheCredit() {
        val read = NewsParser.parse(res("live_news.json")).value!!
        val romano = read.items.single { it.text.contains("\u0645\u0644\u064A\u0627\u0631 \u064A\u0648\u0631\u0648") }
        assertEquals("\u0631\u064A\u0627\u0644 \u0645\u062F\u0631\u064A\u062F \u064A\u0636\u0639 \u0634\u0631\u0637\u064B\u0627 \u062C\u0632\u0627\u0626\u064A\u064B\u0627 \u0628\u0642\u064A\u0645\u0629 \u0645\u0644\u064A\u0627\u0631 \u064A\u0648\u0631\u0648 \u0641\u064A \u0639\u0642\u062F \u0641\u0627\u0644\u0641\u064A\u0631\u062F\u064A.", romano.title)
        assertTrue(romano.text.contains("#"), "text stays the raw line")
        assertTrue(read.items.none { it.title != null && it.title!!.contains("\u0635\u062D\u0641\u064A") && it.title!!.trim().split(" ").size < 5 })
    }

    @Test fun everyTitleIsAWholeSentenceOfAtLeastFiveWordsAndNeverTheSourceName() {
        for (f in listOf("live_news.json", "worker_live_news.json")) {
            val read = NewsParser.parse(res(f)).value!!
            for (i in read.items) {
                val t = i.title ?: continue
                assertTrue(t.trim().split(Regex("\\s+")).size >= StripFilter.MIN_WORDS, t)
                assertTrue(t != i.source, t)
            }
        }
    }

    @Test fun creditAndRoleLinesAreNotTitles() {
        fun r(raw: String, src: String? = null) = Titles.of("wire", raw, src)
        assertEquals(TitleResult.Dropped(TitleDropReason.CREDIT_LINE), r("\u0631\u064A\u0627\u0644 \u0645\u062F\u0631\u064A\u062F \u0628\u0627\u0644\u0639\u0631\u0628\u064A\u0629", "\u0631\u064A\u0627\u0644 \u0645\u062F\u0631\u064A\u062F \u0628\u0627\u0644\u0639\u0631\u0628\u064A\u0629"))
        assertEquals(TitleResult.Dropped(TitleDropReason.CREDIT_LINE), r(ROMANO_CREDIT))
        assertEquals(TitleResult.Dropped(TitleDropReason.CREDIT_LINE), r("\u0641\u0627\u0628\u0631\u064A\u0632\u064A\u0648 \u0631\u0648\u0645\u0627\u0646\u0648 \u0635\u062D\u0641\u064A"))
        assertEquals(TitleResult.Dropped(TitleDropReason.NO_HEADLINE), r("\uD83D\uDEA8 \u26BD"))
        assertTrue(r("\u0627\u0644\u0623\u0647\u0644\u064A \u064A\u0639\u0644\u0646 \u062A\u0639\u0627\u0642\u062F\u0647 \u0645\u0639 \u0644\u0627\u0639\u0628 \u062C\u062F\u064A\u062F") is TitleResult.Title)
    }

    @Test fun aVideoTaggedLineIsNeverPublishedByAnyProducer() {
        val tagged = "$VIDEO \u0647\u062F\u0641 \u0631\u0627\u0626\u0639 \u0644\u0645\u064A\u0633\u064A \u0641\u064A \u0645\u0628\u0627\u0631\u0627\u0629 \u0627\u0644\u0623\u0645\u0633"
        val plain = "\u0647\u062F\u0641 \u0631\u0627\u0626\u0639 \u0644\u0645\u064A\u0633\u064A \u0641\u064A \u0645\u0628\u0627\u0631\u0627\u0629 \u0627\u0644\u0623\u0645\u0633"
        val h = listOf(Headline(tagged, "https://x/1", null, emptyList(), null), Headline(plain, "https://x/2", null, emptyList(), null))
        for (b in listOf(KoooraFeed.build(h), Youm7Feed.build(h), MasrawyFeed.build(h))) {
            assertEquals(listOf(plain), b.items.map { it.title }); assertEquals(1, b.counts().video); assertEquals(0, b.counts().noHeadline)
        }
        assertEquals(1, KoooraFeed.toTicker(h).size)
        // Telegram: video tag on a later line still counts as carried
        val json = """{"schema":1,"items":[{"id":"a","channel_title":"c","text":"$plain\n$VIDEO"},{"id":"b","channel_title":"c","text":"$plain"}]}"""
        val p = NewsParser.parse(json).value!!
        assertEquals(1, p.items.size); assertEquals(1, p.titleDrops.size); assertEquals(TitleDropReason.VIDEO, p.titleDrops.single().reason)
        // the strip refuses it too when another path ingests it
        val tm = object : Clock { override fun nowMs() = 10_000_000_000L }
        val s = NewsStrip(tm, MemoryNewsStore(), 10 * MIN, knownSources = setOf("wire"))
        s.ingest("wire", NewsKind.TEXT, listOf(com.uobidah.madridtv.contracts.TickerItem(tagged, null, tm.nowMs() - MIN), com.uobidah.madridtv.contracts.TickerItem(plain, null, tm.nowMs() - 2 * MIN)))
        assertEquals(1, (s.view() as StripView.Show).rows.size)
        assertEquals(1, s.titleDropCounts().getValue("wire").video)
    }

    @Test fun producersSetTitleAndRawTextStaysTheSourceLine() {
        val h = Headline("\u0627\u0644\u0623\u0647\u0644\u064A \u064A\u0639\u0644\u0646 \u062A\u0639\u0627\u0642\u062F\u0647 \u0645\u0639 \u0644\u0627\u0639\u0628 \u062C\u062F\u064A\u062F", "https://x/1", 5L, emptyList(), null)
        for (i in listOf(KoooraFeed.toTicker(listOf(h)).single(), Youm7Feed.toTicker(listOf(h)).single(), MasrawyFeed.toTicker(listOf(h)).single())) {
            assertEquals(h.title, i.title); assertEquals(h.title, i.text); assertNotNull(i.source)
        }
    }

    @Test fun viewRowsCarryTheSameTitleTheMarqueeDraws() {
        val s = NewsStrip(object : Clock { override fun nowMs() = 10_000_000_000L }, MemoryNewsStore(), 10 * MIN, knownSources = setOf(TELEGRAM_ID))
        val read = NewsParser.parse(res("live_news.json")).value!!
        val now = 10_000_000_000L
        s.ingest(TELEGRAM_ID, NewsKind.TEXT, read.items.map { it.copy(publishedAtMs = now - MIN) })
        val v = s.view() as StripView.Show
        assertTrue(v.rows.isNotEmpty() && v.rows.all { it.title != null })
        val lines = (s.marquee(100_000f, { it.length * 10f }, 100) as MarqueeView.Lines).lines.map { it.text }
        assertEquals(v.rows.map { it.title }.toSet(), lines.toSet())
        // the counts a user would ask for: per source, per reason
        assertTrue(s.titleDropCounts().isNotEmpty() || s.lastDrops().isNotEmpty())
    }

    @Test fun unnamedHeadlineKeepsNullTitleInTheProducerAndIsNotDrawn() {
        val json = """{"schema":1,"items":[{"id":"a","channel_title":"ch","text":"\uD83D\uDEA8 \u26BD"}]}"""
        val p = NewsParser.parse(json).value!!
        assertNull(p.items.single().title); assertEquals(1, p.untitled.size)
        val s = NewsStrip(object : Clock { override fun nowMs() = 1000L }, MemoryNewsStore(), 10 * MIN, knownSources = setOf(TELEGRAM_ID))
        s.ingestTickerLinked(TELEGRAM_ID, DataResult.Ok(p.linked, false, null, 0))
        assertEquals(StripView.Hidden, s.view())
    }
}
