package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Source ids the mechanics tests may use besides the real ones. */
internal val TEST_SOURCES = setOf("wire", "telegram", "kooora", "youm7", "masrawy")

/** Real feeds fetched 2026-12-04 20:27Z (22:27 Cairo, a match night): Kooora 20, Youm7 20, Masrawy 10, Telegram live_news 47. */
class ArticlesFirstTest {
    private fun res(n: String) = ArticlesFirstTest::class.java.getResourceAsStream("/real/$n")!!.readBytes().toString(Charsets.UTF_8)
    private val now = IsoTime.parse("2026-12-04T20:27:10Z")!!
    private class Tm(var t: Long) : Clock { override fun nowMs() = t }
    private val m = TextMeasure { it.length * 14f }
    private val k = KoooraParser.parse(res("kooora_1204_2027.xml")).value!!.headlines
    private val y = Youm7Parser.parse(res("youm7_1204_2027.xml")).value!!.headlines
    private val mas = MasrawyParser.parse(res("masrawy_1204_2027.xml")).value!!.headlines
    private val tg = NewsParser.parse(res("live_news_1204_2027.json")).value!!.linked
    private fun strip(tm: Tm = Tm(now)) = NewsStrip(tm, MemoryNewsStore(), 10 * 60_000L)
    private fun ok(s: NewsStrip, t: Boolean = true, a: Boolean = true) {
        if (t) s.ingestTickerLinked("telegram", DataResult.Ok(tg, false, null, 0))
        if (a) { s.ingestHeadlineRead("kooora", DataResult.Ok(k, false, null, 0)); s.ingestHeadlineRead("youm7", DataResult.Ok(y, false, null, 0)); s.ingestHeadlineRead("masrawy", DataResult.Ok(mas, false, null, 0)) }
    }

    @Test fun withEnoughArticlesNoTelegramRowShows() {
        val s = strip(); ok(s)
        val v = s.marquee(1800f, m, 30) as MarqueeView.Lines
        assertEquals(30, v.lines.size)
        assertTrue(v.lines.none { it.link!!.contains("t.me") }, v.lines.map { it.link }.toString())
    }

    @Test fun telegramFillsOnlyWhenArticlesRunShortAndNeverWithMatchMarkers() {
        val s = strip(); ok(s, a = false)
        val v = s.marquee(1800f, m, 30) as MarqueeView.Lines
        assertTrue(v.lines.isNotEmpty())
        val bad = Regex("\u0627\u0644\u0634\u0648\u0637|\u062F\u0642\u064A\u0642[\u0647\u0629]\\s*\\d|\\[[^\\]]*\u062F\u0648\u0631\u064A")
        assertTrue(v.lines.none { bad.containsMatchIn(it.text) }, v.lines.map { it.text }.toString())
        val drops = s.lastDrops()
        assertTrue(drops.isNotEmpty())
        assertTrue(drops.any { it.reason == DropReason.MATCH_HEADER })
        assertTrue(drops.all { it.sourceId == "telegram" && it.text.isNotBlank() })
        assertEquals(tg.size, v.lines.size + drops.size + v.droppedForText) // every Telegram row is shown, dropped with a reason, or counted
    }

    @Test fun theKnownCommentaryFragmentsAreDropped() {
        val s = strip(); ok(s, a = false); s.view()
        val minute = s.lastDrops().filter { "\u062F\u0642\u064A\u0642\u0647" in it.text }
        assertTrue(minute.isNotEmpty() && minute.all { it.reason == DropReason.MATCH_MARKER }, s.lastDrops().toString())
        assertTrue(s.lastDrops().any { it.reason == DropReason.SCORE_LINE || it.reason == DropReason.MATCH_HEADER })
    }

    @Test fun aPostWithATagLineIsShownByItsSentence() {
        val s = strip(); s.ingestTickerLinked("telegram", DataResult.Ok(tg, false, null, 0))
        val lines = (s.marquee(1800f, m, 60) as MarqueeView.Lines).lines.map { it.text }
        assertTrue(lines.any { "\u0625\u0646\u062F\u0631\u064A\u0643" in it && it.trim().split(" ").size >= StripFilter.MIN_WORDS }, lines.toString())
    }

    @Test fun articlesAreNewestFirstAmongThemselves() {
        val s = strip(); ok(s)
        val v = s.view() as StripView.Show
        val t = v.rows.mapNotNull { it.publishedAtMs }
        assertEquals(t.sortedDescending(), t)
    }

    @Test fun everySourceFailingKeepsTheLastGoodRows() {
        val tm = Tm(now); val s = strip(tm); ok(s)
        tm.t += 30 * 60_000L
        listOf("telegram", "kooora", "youm7", "masrawy").forEach { s.ingestHeadlineRead(it, DataResult.Failure(FailureReason.OFFLINE, "x")) }
        val v = s.view() as StripView.Show
        assertTrue(v.rows.size >= 30); assertTrue(v.stale); assertEquals(30 * 60_000L, v.lastRefreshAgeMs)
        val mq = s.marquee(1800f, m, 30) as MarqueeView.Lines
        assertEquals(30, mq.lines.size); assertTrue(mq.stale)
    }

    @Test fun anUnknownSourceIdIsRefusedAndSaidSoInTheReport() {
        val s = strip()
        s.ingestTickerLinked("tg", DataResult.Ok(tg, false, null, 0)) // a host that names the Telegram source "tg"
        assertEquals(mapOf("tg" to tg.size), s.refusedUnknownSources())
        assertEquals(StripView.Hidden, s.view())
        val r = s.report().single { it.sourceId == "tg" }
        assertEquals(SourceState.FAILED, r.state); assertTrue(r.reason!!.contains("unknown source id"))
    }

    @Test fun theFourRealIdsAreAccepted() {
        val s = strip(); ok(s)
        assertEquals(emptyMap(), s.refusedUnknownSources())
    }
}
