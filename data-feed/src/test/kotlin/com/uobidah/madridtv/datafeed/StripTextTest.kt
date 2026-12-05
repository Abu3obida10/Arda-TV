package com.uobidah.madridtv.datafeed

import com.uobidah.madridtv.contracts.DataResult
import com.uobidah.madridtv.contracts.TickerItem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val MIN = 60_000L

class StripTextTest {
    private class Tm(var t: Long) : Clock { override fun nowMs() = t }
    private fun res(n: String) = StripTextTest::class.java.getResourceAsStream("/real/$n")!!.readBytes().toString(Charsets.UTF_8)

    /** Nominal advances of Noto Sans Arabic UI (no shaping: a few percent off the real thing; the host's Paint is the real measurer). */
    private class Measure(private val fontPx: Float) : TextMeasure {
        companion object {
            val adv: Map<Int, Int> = res0().lines().drop(1).filter { it.isNotBlank() }.associate { l -> l.split(' ').let { it[0].toInt() to it[1].toInt() } }
            private fun res0() = StripTextTest::class.java.getResourceAsStream("/real/noto_sans_arabic_ui_advances.txt")!!.readBytes().toString(Charsets.UTF_8)
        }
        override fun widthPx(text: String): Float = text.codePoints().toArray().sumOf { (adv[it] ?: 500).toDouble() }.toFloat() / 1000f * fontPx
    }

    private val kooora = KoooraParser.parse(res("kooora_rss.xml")).value!!.headlines
    private val telegram = NewsParser.parse(res("worker_live_news.json")).value!!.linked
    private val realLines: List<String> = kooora.map { it.title } + telegram.mapNotNull { StripText.headline(it.item.text)?.text }

    @Test fun realTelegramRowsCleanToOneLineWithNoEmojiLinkOrBreak() {
        assertEquals(55, telegram.size) // 60 rows, 5 of kind other dropped by the parser
        for (t in telegram) {
            val h = StripText.headline(t.item.text) ?: continue
            assertTrue(h.text.any { Character.isLetterOrDigit(it) }, h.text)
            assertFalse(h.text.contains('\n') || h.text.contains("  ") || h.text.contains("http") || h.text.contains('#'), h.text)
            assertTrue(h.text.none { it.code in 0x1F000..0x1FAFF || it.code in 0x2600..0x27BF || it.code == 0xFE0F || it.code in 0x200E..0x200F }, h.text)
        }
    }

    @Test fun degenerateTextsHaveNoHeadline() {
        listOf("", "   ", "\uD83D\uDEA8\uD83D\uDEA8 \u26BD\uFE0F", "https://t.me/x/12", "\uD83D\uDEA8 https://t.me/x/12\n\u26BD", "!!! ... --", "\u200F \u200F").forEach { assertNull(StripText.headline(it), it) }
    }

    @Test fun onlyAHashtagWordIsKeptBecauseItHasAWord() {
        assertEquals("\u0628\u062B \u0645\u0628\u0627\u0631\u064A\u0627\u062A \u0627\u0644\u064A\u0648\u0645", StripText.headline("#\u0628\u062B #\u0645\u0628\u0627\u0631\u064A\u0627\u062A_\u0627\u0644\u064A\u0648\u0645 \uD83D\uDC47")!!.text.let { it })
    }

    @Test fun leadingHashtagAndEmojiLinesAreSkippedAndTheFirstRealLineIsTaken() {
        val raw = "#\u0631\u0648\u0627\u0628\u0637 #\u0628\u062B #\u0645\u0628\u0627\u0631\u064A\u0627\u062A_\u0627\u0644\u064A\u0648\u0645 \uD83D\uDC47\n\uD83D\uDEA8\n\u0627\u0644\u0623\u0647\u0644\u064A \u064A\u0641\u0648\u0632 \u0639\u0644\u0649 \u0627\u0644\u0641\u064A\u0635\u0644\u064A \u0628\u0647\u062F\u0641\u064A\u0646 https://x.test/a\n\u062A\u0641\u0627\u0635\u064A\u0644 \u0623\u062E\u0631\u0649"
        assertEquals("\u0627\u0644\u0623\u0647\u0644\u064A \u064A\u0641\u0648\u0632 \u0639\u0644\u0649 \u0627\u0644\u0641\u064A\u0635\u0644\u064A \u0628\u0647\u062F\u0641\u064A\u0646", StripText.headline(raw)!!.text)
    }

    @Test fun realLineupBlockGivesItsFirstLineNotTheWholeRun() {
        val lineup = telegram.first { it.item.text.contains("\u062A\u0634\u0643\u064A\u0644\u0629 \u0627\u0644\u0641\u0631\u064A\u0642\u064A\u0646") }
        val h = StripText.headline(lineup.item.text)!!
        assertEquals("\u062A\u0634\u0643\u064A\u0644\u0629 \u0627\u0644\u0641\u0631\u064A\u0642\u064A\u0646", h.text)
        assertTrue(lineup.item.text.length > 100)
    }

    @Test fun sentenceEndNeedsFourWordsAndIsNotADoubleDot() {
        assertEquals("a b c d.", "a b c d. e f g".let { StripText.headlineSentence(it) + "." }) // cut after the 4th word
        assertEquals("a b c d", StripText.headlineSentence("a b c d. e f g"))
        assertEquals("a b c. d e f g", StripText.headlineSentence("a b c. d e f g")) // only three words before the dot
        val dd = "\u0644\u0644\u0645\u0631\u0629 \u0627\u0644\u062B\u0627\u0646\u064A\u0629.. \u0625\u064A\u0641\u0627\u0646 \u062A\u0648\u0646\u064A \u064A\u0646\u0635\u0631 \u0628\u0648\u0633\u064A\u062A\u0634"
        assertEquals(dd, StripText.headlineSentence(dd))
    }

    @Test fun fitCutsOnlyAtWordBoundariesWithOneEllipsisAndIsMaximal() {
        for (w in listOf(1280, 1920)) {
            val m = Measure(26f * w / 1280f); val max = 640f * w / 1280f
            for (t in realLines) {
                val f = StripText.fit(t, max, m)
                if (!f.truncated) { assertEquals(t, f.text); assertTrue(m.widthPx(t) <= max || f.overflow); continue }
                assertTrue(f.text.endsWith("\u2026")); assertEquals(1, f.text.count { it == '\u2026' })
                val kept = f.text.removeSuffix("\u2026").split(' ')
                val all = t.split(' ').filter { it.isNotEmpty() }
                assertEquals(all.take(kept.size).joinToString(" ").trimEnd { it in ".,;:!?-\u060C\u061B\u061F\"'[](){}|/ \u2026" }, f.text.removeSuffix("\u2026")) // whole words only
                if (!f.overflow) {
                    assertTrue(m.widthPx(f.text) <= max, "too wide at $w: ${f.text}")
                    for (k in kept.size + 1 until all.size) {
                        val c = all.take(k).joinToString(" ").trimEnd { it in ".,;:!?-\u060C\u061B\u061F\"'[](){}|/ \u2026" } + "\u2026"
                        assertTrue(c == f.text || m.widthPx(c) > max, "not maximal: ${f.text} -> $c")
                    }
                }
            }
        }
    }

    @Test fun layoutScaledWithTheScreenGivesTheSameBudgetAt1280And1920() {
        for (t in realLines) {
            val a = StripText.fit(t, 640f, Measure(26f)); val b = StripText.fit(t, 960f, Measure(39f))
            assertEquals(a.text, b.text, t)
        }
    }

    @Test fun aFixedFontSizeGivesALargerBudgetAt1920() {
        val m = Measure(26f)
        val pairs = realLines.map { StripText.fit(it, 640f, m).text.length to StripText.fit(it, 960f, m).text.length }
        assertTrue(pairs.all { (a, b) -> b >= a - 1 }); assertTrue(pairs.any { (a, b) -> b > a })
    }

    @Test fun aWordTooWideForTheSlotIsReturnedWholeAndFlaggedNeverClipped() {
        val f = StripText.fit("\u0627\u0644\u0645\u0633\u062A\u0642\u0628\u0644\u064A\u0627\u062A \u0627\u0644\u0643\u0628\u064A\u0631\u0629", 20f, Measure(26f))
        assertTrue(f.overflow); assertTrue(f.text.startsWith("\u0627\u0644\u0645\u0633\u062A\u0642\u0628\u0644\u064A\u0627\u062A"))
        val one = StripText.fit("\u0627\u0644\u0645\u0633\u062A\u0642\u0628\u0644\u064A\u0627\u062A", 20f, Measure(26f))
        assertTrue(one.overflow); assertFalse(one.truncated); assertEquals("\u0627\u0644\u0645\u0633\u062A\u0642\u0628\u0644\u064A\u0627\u062A", one.text)
    }

    private fun strip(tm: Tm) = NewsStrip(tm, MemoryNewsStore(), 10 * MIN, knownSources = TEST_SOURCES)
    private fun feed(s: NewsStrip, @Suppress("UNUSED_PARAMETER") tm: Tm, vararg rows: Pair<String, Long?>) =
        s.ingest("wire", NewsKind.TEXT, rows.map { TickerItem(it.first, "ch", it.second) })
    private val urgentWord = "\u0639\u0627\u062C\u0644"

    @Test fun urgentBadgeNeedsThePublishersWordAndFadesAfterThirtyMinutes() {
        val tm = Tm(10_000_000_000L); val s = strip(tm)
        feed(s, tm,
            "\uD83D\uDEA8 $urgentWord: \u0631\u0633\u0645\u064A\u0627 \u0631\u064A\u0627\u0644 \u0645\u062F\u0631\u064A\u062F \u064A\u0639\u0644\u0646 \u062A\u0639\u0627\u0642\u062F\u0647" to tm.t - 10 * MIN,
            "$urgentWord \u062B\u0627\u0646\u064A \u0642\u062F\u064A\u0645 \u0645\u0646 \u0627\u0644\u0623\u0645\u0633 \u0627\u0644\u0645\u0627\u0636\u064A" to tm.t - 31 * MIN,
            "\uD83D\uDEA8\uD83D\uDEA8 \u0631\u0633\u0645\u064A\u0627 \u0628\u062F\u0648\u0646 \u0643\u0644\u0645\u0629 \u0627\u0644\u0639\u0627\u062C\u0644 \u0647\u0646\u0627" to tm.t - 5 * MIN,
            "\u0639\u0627\u062C\u0644\u0629 \u062A\u0641\u0627\u0635\u064A\u0644 \u0643\u0644\u0645\u0629 \u0623\u0637\u0648\u0644" to tm.t - 6 * MIN)
        val v = s.marquee(10_000f, Measure(26f)) as MarqueeView.Lines
        val byText = v.lines.associateBy { it.text }
        assertTrue(byText["\u0631\u0633\u0645\u064A\u0627 \u0631\u064A\u0627\u0644 \u0645\u062F\u0631\u064A\u062F \u064A\u0639\u0644\u0646 \u062A\u0639\u0627\u0642\u062F\u0647"]!!.urgent) // badge word removed from the text
        assertFalse(byText["\u062B\u0627\u0646\u064A \u0642\u062F\u064A\u0645 \u0645\u0646 \u0627\u0644\u0623\u0645\u0633 \u0627\u0644\u0645\u0627\u0636\u064A"]!!.urgent) // 31 minutes: expired, row stays
        assertFalse(byText["\u0631\u0633\u0645\u064A\u0627 \u0628\u062F\u0648\u0646 \u0643\u0644\u0645\u0629 \u0627\u0644\u0639\u0627\u062C\u0644 \u0647\u0646\u0627"]!!.urgent) // siren emoji only
        assertFalse(byText["\u0639\u0627\u062C\u0644\u0629 \u062A\u0641\u0627\u0635\u064A\u0644 \u0643\u0644\u0645\u0629 \u0623\u0637\u0648\u0644"]!!.urgent) // a longer word, not the badge
    }

    @Test fun twoAdjacentUrgentRowsBothKeepTheBadge() {
        val tm = Tm(10_000_000_000L); val s = strip(tm)
        feed(s, tm, "$urgentWord \u062E\u0628\u0631 \u0623\u0648\u0644 \u0645\u0647\u0645 \u062C\u062F\u0627" to tm.t - 2 * MIN, "$urgentWord \u062E\u0628\u0631 \u062B\u0627\u0646\u064A \u0645\u0647\u0645 \u062C\u062F\u0627" to tm.t - 3 * MIN)
        val v = s.marquee(10_000f, Measure(26f)) as MarqueeView.Lines
        assertEquals(listOf(true, true), v.lines.map { it.urgent })
    }

    @Test fun koooraCategoryUrgentEarnsTheBadgeWhenFresh() {
        val tm = Tm(IsoTime.parse("2026-12-04T17:15:00Z")!!); val s = strip(tm)
        val h = kooora.first().copy(category = listOf(urgentWord, "\u0643\u0631\u0629 \u0642\u062F\u0645"))
        s.ingestHeadlines("kooora", listOf(h))
        assertTrue((s.marquee(10_000f, Measure(26f)) as MarqueeView.Lines).lines.single().urgent)
        tm.t += 40 * MIN
        assertFalse((s.marquee(10_000f, Measure(26f)) as MarqueeView.Lines).lines.single().urgent)
    }

    // Real data: one worker row (posted 16:29:14Z) writes the badge word stretched with tatweel after a lone hash sign. It earns the badge for 30 minutes and no other real row does.
    @Test fun theRealStretchedUrgentRowEarnsTheBadgeOnlyInsideThirtyMinutes() {
        val tm = Tm(IsoTime.parse("2026-12-04T16:35:00Z")!!); val s = strip(tm)
        s.ingestTickerLinked("telegram", DataResult.Ok(telegram, false, null, 0))
        val v = s.marquee(10_000f, Measure(26f), maxRows = 200) as MarqueeView.Lines
        val urgent = v.lines.filter { it.urgent }
        assertEquals(1, urgent.size)
        // Telegram rows are shown by their news sentence, not by the tag line that opens the post ("#عاجل & #رسميا |").
        assertTrue(urgent.single().text.startsWith("\u064A\u0627\u0646 \u062F\u064A\u0648\u0645\u0627\u0646\u062F\u064A"), urgent.single().text)
        assertTrue(urgent.single().text.none { it == '\u0640' || it == '#' })
        tm.t = IsoTime.parse("2026-12-04T17:15:00Z")!!
        assertTrue((s.marquee(10_000f, Measure(26f), maxRows = 200) as MarqueeView.Lines).lines.none { it.urgent })
    }

    @Test fun noSourceIsPrintedOnALine() {
        val tm = Tm(IsoTime.parse("2026-12-04T17:15:00Z")!!); val s = strip(tm)
        s.ingestTickerLinked("telegram", DataResult.Ok(telegram, false, null, 0)); s.ingestHeadlineRead("kooora", DataResult.Ok(kooora, false, null, 0))
        val v = s.marquee(10_000f, Measure(26f), maxRows = 200) as MarqueeView.Lines
        assertTrue(v.lines.all { l -> l.source == null || !l.text.contains(l.source!!) })
        assertTrue(v.lines.any { it.source == "\u0643\u0648\u0648\u0648\u0631\u0629" }) // kept for the sources page
        assertTrue(v.lines.all { it.link != null })
    }

    @Test fun rowsWithNoLetterLeftAreDroppedAndCountedPerSource() {
        val tm = Tm(10_000_000_000L); val s = strip(tm)
        feed(s, tm, "\uD83D\uDEA8\uD83D\uDEA8 \u26BD" to tm.t - MIN, "https://t.me/x/12" to tm.t - 2 * MIN, "\u0645\u0628\u0627\u0631\u0627\u0629 \u0627\u0644\u064A\u0648\u0645 \u0627\u0644\u0633\u0627\u0639\u0629 \u0627\u0644\u062B\u0627\u0645\u0646\u0629" to tm.t - 3 * MIN)
        val v = s.marquee(10_000f, Measure(26f)) as MarqueeView.Lines
        assertEquals(1, v.lines.size); assertEquals(2, v.droppedForText)
        assertEquals(2, s.report().first { it.sourceId == "wire" }.droppedForText)
        assertEquals(1, (s.view() as StripView.Show).rows.size) // the two with no headline are stored but not returned by view()
    }

    @Test fun onlyDegenerateRowsMeansHidden() {
        val tm = Tm(10_000_000_000L); val s = strip(tm)
        feed(s, tm, "\uD83D\uDEA8" to tm.t - MIN)
        assertEquals(MarqueeView.Hidden, s.marquee(10_000f, Measure(26f)))
    }

    @Test fun rowCapBoundsOnePassAndCountsTheRest() {
        val tm = Tm(IsoTime.parse("2026-12-04T17:15:00Z")!!); val s = strip(tm)
        s.ingestTickerLinked("telegram", DataResult.Ok(telegram, false, null, 0)); s.ingestHeadlineRead("kooora", DataResult.Ok(kooora, false, null, 0))
        val m = Measure(26f)
        val all = s.marquee(640f, m, maxRows = 500, gapPx = 40f) as MarqueeView.Lines
        val v = s.marquee(640f, m, maxRows = 10, gapPx = 40f) as MarqueeView.Lines
        assertEquals(10, v.lines.size); assertEquals(all.lines.size - 10, v.capped)
        assertEquals(all.lines.take(10).map { it.text }, v.lines.map { it.text }) // newest first
        assertEquals(v.lines.sumOf { (m.widthPx(it.text) + 40f).toDouble() }.toFloat(), v.totalWidthPx, 0.5f)
        assertTrue(v.lines.all { it.overflow || m.widthPx(it.text) <= 640f })
    }

    @Test fun urgentTagSurvivesTheFileStore() {
        val snap = NewsSnapshot(listOf(StoredNewsRow("kooora", "t", null, 1, 2, 3, "https://k/1", true)), emptyList())
        assertTrue(NewsSnapshotCodec.decode(NewsSnapshotCodec.encode(snap)).rows.single().urgentTag)
        val old = """{"schema":1,"rows":[{"source_id":"x","text":"t","source":null,"published_at_ms":null,"first_seen_ms":1,"last_seen_ms":2}],"sources":[]}"""
        assertFalse(NewsSnapshotCodec.decode(old).rows.single().urgentTag)
    }

    @Test fun agoAndCountAgreeInArabic() {
        val d = ArabicText
        assertEquals("\u0627\u0644\u0622\u0646", d.ago(0)); assertEquals("\u0627\u0644\u0622\u0646", d.ago(59_999)); assertEquals("\u0627\u0644\u0622\u0646", d.ago(-5))
        assertEquals("\u0642\u0628\u0644 \u062F\u0642\u064A\u0642\u0629", d.ago(MIN)); assertEquals("\u0642\u0628\u0644 \u062F\u0642\u064A\u0642\u062A\u064A\u0646", d.ago(2 * MIN))
        assertEquals("\u0642\u0628\u0644 5 \u062F\u0642\u0627\u0626\u0642", d.ago(5 * MIN)); assertEquals("\u0642\u0628\u0644 10 \u062F\u0642\u0627\u0626\u0642", d.ago(10 * MIN))
        assertEquals("\u0642\u0628\u0644 11 \u062F\u0642\u064A\u0642\u0629", d.ago(11 * MIN)); assertEquals("\u0642\u0628\u0644 59 \u062F\u0642\u064A\u0642\u0629", d.ago(59 * MIN))
        assertEquals("\u0642\u0628\u0644 \u0633\u0627\u0639\u0629", d.ago(60 * MIN)); assertEquals("\u0642\u0628\u0644 \u0633\u0627\u0639\u062A\u064A\u0646", d.ago(120 * MIN))
        assertEquals("\u0642\u0628\u0644 3 \u0633\u0627\u0639\u0627\u062A", d.ago(180 * MIN)); assertEquals("\u0642\u0628\u0644 23 \u0633\u0627\u0639\u0629", d.ago(23 * 60 * MIN))
        assertEquals("\u0642\u0628\u0644 \u064A\u0648\u0645", d.ago(24 * 60 * MIN)); assertEquals("\u0642\u0628\u0644 \u064A\u0648\u0645\u064A\u0646", d.ago(48 * 60 * MIN))
        assertEquals("\u0642\u0628\u0644 4 \u0623\u064A\u0627\u0645", d.ago(4 * 24 * 60 * MIN)); assertEquals("\u0642\u0628\u0644 12 \u064A\u0648\u0645\u0627", d.ago(12 * 24 * 60 * MIN))
        assertEquals("\u0622\u062E\u0631 \u062A\u062D\u062F\u064A\u062B \u0642\u0628\u0644 12 \u062F\u0642\u064A\u0642\u0629", d.staleNote(12 * MIN))
        val r = d.ROW
        assertEquals("128 \u0635\u0641\u0627", d.count(128, r)); assertEquals("5 \u0635\u0641\u0648\u0641", d.count(5, r)); assertEquals("\u0635\u0641", d.count(1, r))
        assertEquals("\u0635\u0641\u064A\u0646", d.count(2, r)); assertEquals("\u0635\u0641\u0627\u0646", d.count(2, r, dualNominative = true))
        assertEquals("0 \u0635\u0641\u0648\u0641", d.count(0, r)); assertEquals("100 \u0635\u0641", d.count(100, r)); assertEquals("103 \u0635\u0641\u0648\u0641", d.count(103, r))
        assertEquals("111 \u0635\u0641\u0627", d.count(111, r)); assertEquals("1000 \u0635\u0641", d.count(1000, r)); assertEquals("12 \u062E\u0628\u0631\u0627", d.count(12, d.ITEM))
        assertTrue((0..300).none { d.count(it, r).contains("\u0627\u0644\u0635\u0641") }) // never definite after a number
    }
}
