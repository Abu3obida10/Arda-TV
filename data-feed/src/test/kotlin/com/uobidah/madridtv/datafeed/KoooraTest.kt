package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.FailureReason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class KoooraTest {
    private class Tm(var t: Long) : Clock { override fun nowMs() = t }
    private val xml = KoooraTest::class.java.getResourceAsStream("/real/kooora_rss.xml")!!.readBytes().toString(Charsets.UTF_8)

    @Test fun realFeedGivesTitleAndLinkAndDate() {
        val r = KoooraParser.parse(xml).value!!
        assertEquals(20, r.headlines.size); assertEquals(0, r.rejected)
        assertTrue(r.headlines.all { it.title.isNotBlank() && it.link.startsWith("https://www.kooora.com/") && it.publishedAtMs != null })
        assertTrue(r.headlines.zipWithNext().all { (a, b) -> a.publishedAtMs!! >= b.publishedAtMs!! })
        val top = r.headlines.first()
        assertEquals(IsoTime.parse("2026-12-04T17:12:31Z"), top.publishedAtMs)
        assertEquals("\u0623\u062d\u0645\u062f \u0645\u0646\u0633\u064a", top.author)
        assertTrue(top.category.contains("\u0643\u0631\u0629 \u0642\u062f\u0645"))
    }

    @Test fun articleBodyNeverReachesAnyField() {
        val r = KoooraParser.parse(xml).value!!
        // the first item's description starts with this phrase; it must not be in any field
        val body = "\u0648\u0627\u0635\u0644 \u0627\u0644\u0625\u0646\u062c\u0644\u064a\u0632\u064a"
        assertTrue(xml.contains(body))
        assertTrue(r.headlines.none { h -> listOf(h.title, h.link, h.author ?: "").any { it.contains(body) || it.contains("<p>") } })
    }

    @Test fun badItemsAreDroppedAndCounted() {
        val x = """<rss><channel>
          <item><title>a</title><link>https://x.test/1</link><pubDate>Fri, 04 Dec 2026 10:00:00 GMT</pubDate></item>
          <item><title>no link</title></item>
          <item><title></title><link>https://x.test/3</link></item>
          <item><title>http only</title><link>http://x.test/4</link></item>
          <item><title>dup</title><link>https://x.test/1</link></item>
          <item><title>a &amp; b</title><link>https://x.test/6?a=1&amp;b=2</link><pubDate>garbage</pubDate></item>
        </channel></rss>"""
        val p = KoooraParser.parse(x); val r = p.value!!
        assertEquals(4, r.rejected)
        assertEquals(listOf("a", "a & b"), r.headlines.map { it.title })
        assertEquals("https://x.test/6?a=1&b=2", r.headlines[1].link)
        assertNull(r.headlines[1].publishedAtMs) // a bad date stays absent
        assertEquals(4, p.issues.size)
    }

    @Test fun offsetsAreApplied() {
        assertEquals(IsoTime.parse("2026-12-04T08:00:00Z"), KoooraParser.pubDate("Fri, 04 Dec 2026 10:00:00 +0200"))
        assertEquals(IsoTime.parse("2026-12-04T10:00:00Z"), KoooraParser.pubDate("04 Dec 2026 10:00 GMT"))
        assertNull(KoooraParser.pubDate("Fri, 04 Foo 2026 10:00:00 GMT"))
    }

    @Test fun notAFeedIsAParseError() {
        assertNull(KoooraParser.parse("<html>blocked</html>").value)
        assertNull(KoooraParser.parse("<rss><channel></channel></rss>").value)
    }

    @Test fun repositoryReadsTheOneUrlAndFallsBackOnFailure() {
        val tm = Tm(1_000)
        var calls = ArrayList<String>(); var mode = 0
        val fetch = RawFetcher { u -> calls.add(u); when (mode) { 0 -> Fetched.Body(xml); 1 -> Fetched.HttpStatus(403); else -> Fetched.Body("<html/>") } }
        val repo = FeedRepository(fetch, tm)
        val ok = repo.koooraHeadlines() as DataResult.Ok
        assertEquals(20, ok.value.size); assertEquals(listOf(KoooraFeed.URL), calls)
        assertEquals(IsoTime.parse("2026-12-04T17:12:31Z"), ok.sourceUpdatedMs)
        mode = 1
        val f = repo.koooraHeadlines() as? DataResult.Failure ?: fail()
        assertEquals(FailureReason.HTTP_ERROR, f.reason); assertEquals(20, f.fallback!!.value.size)
        mode = 2
        assertEquals(FailureReason.PARSE_ERROR, (repo.koooraHeadlines() as DataResult.Failure).reason)
    }

    @Test fun stripKeepsLinksAndSurvivesTheStore() {
        val tm = Tm(IsoTime.parse("2026-12-04T17:15:00Z")!!)
        val store = MemoryNewsStore()
        val s = NewsStrip(tm, store, KoooraFeed.POLL_MS * 2, declaredNever = NewsCoverage.DECLARED_NEVER)
        val h = KoooraParser.parse(xml).value!!.headlines
        s.ingestHeadlineRead("kooora", DataResult.Ok(h, false, null, 0), 0)
        val v = s.view() as StripView.Show
        assertEquals(20, v.rows.size); assertEquals(h.map { it.link }, v.links)
        assertTrue(v.rows.all { it.source == KoooraFeed.DISPLAY_NAME_AR })
        assertEquals(SourceState.LIVE, s.report().first { it.sourceId == "kooora" }.state)
        // the file store keeps the links
        val back = NewsSnapshotCodec.decode(NewsSnapshotCodec.encode(store.load()))
        assertEquals(h.map { it.link }.toSet(), back.rows.map { it.link }.toSet())
        // a file written before links existed still reads, with absent links
        val old = """{"schema":1,"rows":[{"source_id":"telegram","text":"t","source":null,"published_at_ms":null,"first_seen_ms":1,"last_seen_ms":2}],"sources":[]}"""
        assertNull(NewsSnapshotCodec.decode(old).rows.single().link)
        // a failed read keeps rows and turns stale
        tm.t += KoooraFeed.POLL_MS * 2 + 60_000; s.ingestHeadlineRead("kooora", DataResult.Failure(FailureReason.HTTP_ERROR, "x"))
        val v2 = s.view() as StripView.Show
        assertEquals(20, v2.rows.size); assertTrue(v2.stale)
        assertEquals(SourceState.FAILED, s.report().first { it.sourceId == "kooora" }.state)
    }
}
