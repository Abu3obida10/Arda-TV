package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.TickerItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MIN = 60_000L
private const val H = 3_600_000L

class DedupTest {
    private class Tm(var t: Long) : Clock { override fun nowMs() = t }
    private fun res(n: String) = DedupTest::class.java.getResourceAsStream("/real/$n")!!.readBytes().toString(Charsets.UTF_8)
    private val kooora = KoooraParser.parse(res("kooora_rss.xml")).value!!.headlines
    private val tg = NewsParser.parse(res("worker_live_news_pairs.json")).value!!.linked
    private val now = IsoTime.parse("2026-12-04T17:15:00Z")!!
    private fun strip() = NewsStrip(Tm(now), MemoryNewsStore(), 10 * MIN, declaredNever = NewsCoverage.DECLARED_NEVER)
    private fun both(s: NewsStrip, t: List<LinkedItem>, k: List<Headline> = kooora) {
        s.ingestTickerLinked("telegram", DataResult.Ok(t, false, null, 0))
        s.ingestHeadlineRead("kooora", DataResult.Ok(k, false, null, 0))
    }
    private fun row(src: String, text: String, at: Long?, link: String?, name: String? = null) = StoredNewsRow(src, text, name ?: src, at, 0, 0, link)

    @Test fun telegramRowsCarryTheirTmeLink() {
        assertEquals(4, tg.size)
        assertTrue(tg.all { it.link!!.startsWith("https://t.me/") })
        val s = strip(); s.ingestTickerLinked("telegram", DataResult.Ok(tg, false, null, 0))
        val v = s.view() as StripView.Show
        assertEquals(tg.map { it.link }.toSet(), v.links.toSet())
    }

    // Real rows, real near-misses: same clubs, same match or topic, different story. All must survive.
    @Test fun realNearMissesBothSurvive() {
        val s = strip(); both(s, tg)
        val v = s.view() as StripView.Show
        assertEquals(20 + 4, v.rows.size)
        assertTrue(v.alsoFrom.all { it.isEmpty() })
        // Nassr: Kooora "Ronaldo leads the Nassr line-up" and telegram "Ronaldo arrives at the stadium"
        assertTrue(v.rows.any { it.text.contains("\u062A\u0634\u0643\u064A\u0644 \u0627\u0644\u0646\u0635\u0631") })
        assertTrue(v.rows.any { it.text.contains("\u0648\u0635\u0648\u0644 \u0627\u0644\u0627\u0633\u0637\u0648\u0631\u0629") || it.text.contains("\u0648\u0635\u0648\u0644 \u0627\u0644\u0623\u0633\u0637\u0648\u0631\u0629") })
        // Avila: Kooora "mayor threatens Real Madrid" and telegram "joy of the fourth-tier players"
        assertTrue(v.rows.any { it.text.contains("\u0641\u0631\u062D\u0629 \u0644\u0627\u0639\u0628\u064A") })
        assertTrue(v.rows.any { it.text.contains("\u0639\u0645\u062F\u0629 \u0622\u0641\u064A\u0644\u0627") })
    }

    // Known limit, on real rows: the Mbappe story is one story in both sources, but the wording differs, so exact matching keeps both. That is the stated trade-off.
    @Test fun realSameStoryWithDifferentWordingStaysTwice() {
        val s = strip(); both(s, tg)
        val v = s.view() as StripView.Show
        assertEquals(3, v.rows.count { it.text.contains("\u0645\u0628\u0627\u0628\u064A") })
    }

    // DERIVED, not captured: no exact repost existed in the real sample. A real Kooora headline is respelled the way a channel would post it
    // (direction mark, emoji, diacritics, tatweel, ya as alef maqsura, punctuation) to exercise the normalisation. This is not evidence that it happened.
    @Test fun derivedNormalisationDuplicateMergesAndKooraWins() {
        val top = kooora.first()
        val respelled = "\u200F\uD83D\uDEA8 " + top.title.replace("\u064A", "\u0649").replace("\u0627", "\u0627\u064E\u0640") + " !! \uD83D\uDD34"
        val s = strip()
        both(s, listOf(LinkedItem(TickerItem(respelled, "\u0645\u064A\u0631\u0643\u0627\u062A\u0648", top.publishedAtMs!! + 20 * MIN), null)))
        val v = s.view() as StripView.Show
        assertEquals(20, v.rows.size)
        val i = v.rows.indexOfFirst { it.text == top.title }
        assertEquals(top.link, v.links[i]); assertEquals(listOf("\u0645\u064A\u0631\u0643\u0627\u062A\u0648"), v.alsoFrom[i])
        assertEquals(top.publishedAtMs, v.rows[i].publishedAtMs)
    }

    // DERIVED: same story with a link on both sides. The Kooora copy wins, text and link are Kooora's, the channel is listed as also posting it.
    @Test fun linkOnBothSidesKooraWins() {
        val top = kooora.first()
        val s = strip()
        both(s, listOf(LinkedItem(TickerItem(top.title, "channel", top.publishedAtMs!! - 5 * MIN), "https://t.me/ch/1")))
        val v = s.view() as StripView.Show
        val i = v.rows.indexOfFirst { it.text == top.title }
        assertEquals(20, v.rows.size)
        assertEquals(top.link, v.links[i]); assertEquals("\u0643\u0648\u0648\u0648\u0631\u0629", v.rows[i].source)
        assertEquals(listOf("channel"), v.alsoFrom[i])
        assertEquals(top.publishedAtMs!! - 5 * MIN, v.rows[i].publishedAtMs) // the earlier time stays
    }

    @Test fun aRowWithALinkBeatsOneWithoutWhateverTheSource() {
        val a = row("telegram", "one two three four", 1000, "https://t.me/c/9")
        val b = row("kooora", "one two three four", 1000, null)
        val m = Dedup.merge(listOf(b, a)).single()
        assertEquals("telegram", m.row.sourceId); assertEquals("https://t.me/c/9", m.row.link); assertEquals(listOf("kooora"), m.alsoFrom)
    }

    @Test fun containedHeadlineNeedsSixWords() {
        val big = row("kooora", "a1 b2 c3 d4 e5 f6 g7 h8", 1000, "https://k/1")
        assertEquals(1, Dedup.merge(listOf(big, row("telegram", "\uD83D\uDEA8 b2 c3 d4 e5 f6 g7:", 1500, null))).size) // 6 words inside
        assertEquals(2, Dedup.merge(listOf(big, row("telegram", "b2 c3 d4 e5 f6", 1500, null))).size) // 5 words: stays
        assertEquals(2, Dedup.merge(listOf(big, row("telegram", "b2 d4 c3 e5 f6 g7", 1500, null))).size) // same words, other order: stays
    }

    @Test fun guardsKeepBothRows() {
        val t = "one two three four five"
        assertEquals(2, Dedup.merge(listOf(row("kooora", t, 0, "https://k/1"), row("telegram", t, 7 * H, null))).size) // 7 h apart
        assertEquals(1, Dedup.merge(listOf(row("kooora", t, 0, "https://k/1"), row("telegram", t, 6 * H, null))).size) // exactly 6 h is inside
        assertEquals(2, Dedup.merge(listOf(row("kooora", t, null, "https://k/1"), row("telegram", t, 0, null))).size) // no time: cannot tell
        assertEquals(2, Dedup.merge(listOf(row("telegram", t, 0, "https://t.me/a/1"), row("telegram", t, 0, "https://t.me/a/2"))).size) // same source, other links
        assertEquals(2, Dedup.merge(listOf(row("kooora", "\u0639\u0627\u062C\u0644 \u0631\u0633\u0645\u064A\u0627", 0, "https://k/1"), row("telegram", "\u0639\u0627\u062C\u0644 \u0631\u0633\u0645\u064A\u0627", 0, null))).size) // two words: too generic
    }

    @Test fun sameLinkIsTheSameStoryEvenInOneSource() {
        val m = Dedup.merge(listOf(row("telegram", "first text", 0, "https://T.me/c/5/?utm_source=x#top"), row("telegram", "edited text", 99 * H, "https://t.me/c/5")))
        assertEquals(1, m.size)
        assertNull(Dedup.canonLink("no scheme")); assertEquals("https://t.me/c/5?k=1", Dedup.canonLink("HTTPS://T.me/c/5/?utm_x=1&k=1#f"))
    }

    @Test fun aRowDoesNotJoinAGroupItOnlyPartlyMatches() {
        val a = row("kooora", "a1 b2 c3 d4 e5 f6 g7 h8 i9", 0, "https://k/1")
        val b = row("telegram", "a1 b2 c3 d4 e5 f6", 0, null)      // inside a
        val c = row("telegram", "d4 e5 f6 g7 h8 i9", 0, null)      // inside a, not inside b, and same source as b
        assertEquals(2, Dedup.merge(listOf(a, b, c)).size)
    }
}
