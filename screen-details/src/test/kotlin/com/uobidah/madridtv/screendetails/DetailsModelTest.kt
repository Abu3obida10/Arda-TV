package com.uobidah.madridtv.screendetails

import com.uobidah.madridtv.contracts.*
import kotlin.test.*

class DetailsModelTest {
    private fun stats(vararg r: StatRow) = DetailsModel.stats(r.toList())

    @Test fun absentValueIsAbsentNeverZero() {
        val s = stats(StatRow("shots", "التسديدات", null, 5.0))
        val r = s.rows.single()
        assertNull(r.homeText); assertEquals("5", r.awayText)
        assertNull(r.homeFrac); assertNull(r.awayFrac)   // nothing to compare, no bar
    }

    @Test fun realZeroStaysZero() {
        val r = stats(StatRow("red_cards", "البطاقات الحمراء", 0.0, 0.0)).rows.single()
        assertEquals("0", r.homeText); assertEquals("0", r.awayText)
        assertEquals(0f, r.homeFrac); assertEquals(0f, r.awayFrac)
    }

    @Test fun formatsPercentAndDecimals() {
        val rows = stats(
            StatRow("possession", "الاستحواذ", 59.0, 41.0),
            StatRow("xg", "xG", 2.55, 1.3),
            StatRow("passes", "p", 244.0, 517.0)
        ).rows
        assertEquals("59%", rows[0].homeText); assertEquals("41%", rows[0].awayText)
        assertEquals("2.55", rows[1].homeText); assertEquals("1.3", rows[1].awayText)
        assertEquals("244", rows[2].homeText)
        assertEquals(1f, rows[0].homeFrac); assertTrue(rows[0].awayFrac!! < 1f)
    }

    @Test fun unknownKeyWithoutLabelIsSkippedNotInvented() {
        val s = stats(StatRow("mystery_stat", null, 1.0, 2.0))
        assertTrue(s.rows.isEmpty()); assertEquals(Ar.STATS_ABSENT, s.absentNote)
    }

    @Test fun emptyStatsSaysAbsent() = assertEquals(Ar.STATS_ABSENT, stats().absentNote)

    @Test fun realStatsRowKeepsFileOrderAndReadsNumbers() {
        val rows = DetailsModel.stats(Fixtures.stats(Fixtures.sample("finished"))).rows
        assertEquals(18, rows.size)
        val acc = rows.first { it.label == "التمريرات الدقيقة" }
        assertEquals("244", acc.homeText)         // accurate_passes is an integer in the published file now
        val pos = rows.first { it.label == "الاستحواذ" }
        assertTrue(pos.homeText!!.endsWith("%"))
        assertTrue(rows.all { r -> r.homeText?.none { it.code in 0x660..0x669 } ?: true })  // Latin digits only
    }

    @Test fun oldPairThatIsTextOnlyIsDrawnAsTextWithNoBar() {
        // The earlier file carried accurate_passes as "244 (81%)" on both sides: text only, so the text is drawn and there is no bar.
        val rows = DetailsModel.stats(Fixtures.stats(Fixtures.statMatch(Fixtures.KEY))).rows
        val r = rows.first { it.label == "التمريرات الدقيقة" }
        assertNotNull(r.homeText); assertNull(r.homeFrac); assertNull(r.awayFrac)
    }

    private val now = 1_796_000_000_000L

    @Test fun scoreAbsentWhenNobodyHasIt() {
        val ui = DetailsModel.build(Fixtures.card(), DataResult.Ok(Fixtures.bareDetails()))
        assertNull(ui.header.homeScore); assertNull(ui.header.awayScore)
    }

    @Test fun halfAScoreIsNoScore() {
        val d = Fixtures.bareDetails().copy(scoreHome = 2, scoreAway = null)
        val ui = DetailsModel.build(Fixtures.card(), DataResult.Ok(d))
        assertNull(ui.header.homeScore); assertNull(ui.header.awayScore)
    }

    @Test fun liveScoreWinsWhileLiveElseDetails() {
        val d = Fixtures.fullDetails()
        val live = DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.LIVE, 3, 2, "70'")), DataResult.Ok(d), nowMs = kickoff + 70 * 60_000L).header
        assertEquals("3", live.homeScore); assertTrue(live.status!!.contains("70"))
        val fin = DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 9, 9)), DataResult.Ok(d)).header
        assertEquals("1", fin.homeScore); assertEquals("2", fin.awayScore)
    }

    @Test fun staleMinuteIsWithheld() {
        val l = Fixtures.live(LiveStatus.LIVE, 1, 0, "75'").copy(minuteStale = true)
        val h = DetailsModel.build(Fixtures.card(l), DataResult.Ok(Fixtures.bareDetails()), nowMs = kickoff + 75 * 60_000L).header
        assertFalse(h.status!!.contains("75")); assertTrue(h.status!!.contains(Ar.MINUTE_STALE))
    }

    @Test fun notStartedKeepsTheGoalsBlockWithItsQuietLine() {
        val ui = DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.NOT_STARTED, null, null)), DataResult.Ok(Fixtures.bareDetails()))
        val g = ui.sections.filterIsInstance<SectionUi.Goals>().single()
        assertTrue(g.rows.isEmpty())
        assertEquals(Ar.GOALS_WAITING, g.absentNote)
        assertEquals(Ar.NOT_STARTED, ui.header.status)
    }

    @Test fun scoreWithoutScorersDrawsNoRowsAndSaysSo() {
        val d = Fixtures.bareDetails().copy(scoreHome = 1, scoreAway = 0)
        val g = DetailsModel.build(Fixtures.card(), DataResult.Ok(d)).sections.filterIsInstance<SectionUi.Goals>().single()
        assertTrue(g.rows.isEmpty())
        assertTrue(g.absentNote != null)
    }

    @Test fun cancelledGoalIsStruckAndLabelled() {
        val g = DetailsModel.build(Fixtures.card(), DataResult.Ok(Fixtures.fullDetails())).sections.filterIsInstance<SectionUi.Goals>().single()
        assertEquals(listOf("23", "45+2", "61", "78"), g.rows.map { it.minute })
        assertTrue(g.rows[2].struck); assertTrue(g.rows[2].note!!.contains("ملغى"))
        assertTrue(g.rows[1].note!!.contains(Ar.PENALTY))
        assertTrue(g.rows.none { it.note?.contains("ليفربول") == true })   // the column already says which side
        assertFalse(g.rows[0].struck)
    }

    @Test fun missingLineupSaysSo() {
        val l = DetailsModel.build(Fixtures.card(), DataResult.Ok(Fixtures.bareDetails())).sections.filterIsInstance<SectionUi.Lineups>().single()
        assertEquals(Ar.LINEUP_ABSENT, l.home.absentNote); assertEquals(Ar.LINEUP_ABSENT, l.away.absentNote)
    }

    @Test fun aFieldTheSourceLacksSaysSoInPlace() {
        // Once the details have loaded, every fact the match carries keeps its line, and one the source lacks says
        // غير متاح rather than disappearing: a gap he can see is a question he can ask. Nothing is claimed before the
        // details land, so the loading page carries no absence claims at all.
        val ui = DetailsModel.build(Fixtures.card(), DataResult.Ok(Fixtures.bareDetails()))
        val labels = ui.header.infoLines.map { it.substringBefore(":") }
        assertTrue(Ar.VENUE in labels, "the venue keeps its line")
        assertTrue(Ar.REFEREE in labels, "the referee keeps his line")
        assertTrue(Ar.CHANNEL in labels, "the channel keeps its line")
        assertTrue(Ar.COMMENTATOR in labels, "the commentator keeps his line")
        assertTrue(ui.sections.none { it is SectionUi.Teams })
        assertTrue(DetailsModel.loading(Fixtures.card()).header.infoLines.isEmpty(), "a loading header claims no absence")
    }

    @Test fun lineupsComeLastAndInfoIsInTheHeader() {
        val ui = DetailsModel.build(Fixtures.card(), DataResult.Ok(Fixtures.fullDetails()))
        // The page is one column in a fixed order and the head-to-head is last, whether or not every block has rows.
        assertTrue(ui.sections.last() is SectionUi.H2h, "the head-to-head closes the page")
        // Cards and substitutions sit after the lineups and before the stats, and a match with neither says so in one
        // line instead of drawing two empty blocks.
        val awaiting = ui.sections.filterIsInstance<SectionUi.Awaiting>().singleOrNull()
        assertTrue(awaiting == null || awaiting.title == Ar.UNPUBLISHED, "one line, not two empty blocks")
        assertTrue(ui.sections.any { it is SectionUi.Lineups })
        assertTrue(ui.sections.any { it is SectionUi.Lineups })
        assertEquals(listOf("${Ar.VENUE}: غوديسون بارك", "${Ar.REFEREE}: مايكل أوليفر"), ui.header.infoLines.take(2))
        // The studio is off this page: the header keeps the pitch facts, the referee, the channel and the commentator.
        assertTrue(ui.header.infoLines.none { it.startsWith(Ar.PRESENTER) || it.startsWith(Ar.ANALYSTS) }, "no studio line on the page")
    }

    @Test fun h2hWithoutGoalsHasNoScore() {
        val d = Fixtures.bareDetails().copy(h2h = listOf(H2hMeeting("2026-01-02T00:00:00Z", "كأس", "أ", "ب", null, 1)))
        val h = DetailsModel.build(Fixtures.card(), DataResult.Ok(d)).sections.filterIsInstance<SectionUi.H2h>().single()
        assertNull(h.rows.single().score); assertEquals("الجمعة 2 يناير", h.rows.single().date)
    }

    /**
     * The stats collector can be a day behind, so a match that has finished still carries the snapshot the file took
     * before kickoff. Those rows are not this match's numbers: the block keeps its place and says it has nothing, and
     * the "behind" line goes with the numbers it described rather than standing over an empty block.
     */
    @Test fun aFinishedMatchWithAPreKickoffStatsSnapshotDrawsNoNumbers() {
        val d = Fixtures.fullDetails().copy(stats = Fixtures.stats(Fixtures.sample("not_started")), statsState = StatsState.NOT_STARTED)
        val s = DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)), DataResult.Ok(d), statsAsOfMs = 1_795_953_600_000L)
            .sections.filterIsInstance<SectionUi.Stats>().single()
        assertTrue(s.rows.isEmpty())
        assertEquals(Ar.STATS_ABSENT, s.absentNote)
        assertNull(s.behindNote)
    }

    /** The other side of the same condition: the stats row itself says finished, so it is drawn whatever the live feed says. */
    @Test fun aFinishedMatchWhoseStatsRowSaysFinishedDrawsItsNumbers() {
        val d = Fixtures.fullDetails().copy(stats = Fixtures.stats(Fixtures.sample("finished")), statsState = StatsState.FINISHED)
        val s = DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)), DataResult.Ok(d), statsAsOfMs = 1_795_953_600_000L)
            .sections.filterIsInstance<SectionUi.Stats>().single()
        assertTrue(s.rows.isNotEmpty())
        assertNull(s.absentNote)
        assertNotNull(s.behindNote)   // old numbers are still said to be old
    }

    /** A file with no state proves nothing either way, so the page draws what it has instead of hiding it. */
    @Test fun aFinishedMatchWithNoStatsStateDrawsWhatTheFileHas() {
        val d = Fixtures.fullDetails().copy(stats = Fixtures.stats(Fixtures.sample("finished")), statsState = StatsState.UNKNOWN)
        val s = DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)), DataResult.Ok(d))
            .sections.filterIsInstance<SectionUi.Stats>().single()
        assertTrue(s.rows.isNotEmpty())
        assertNull(s.absentNote)
    }

    @Test fun failureWithoutCopyIsAnEmptyStateNotAFakePage() {
        val ui = DetailsModel.build(Fixtures.card(), DataResult.Failure(FailureReason.OFFLINE, "x"))
        assertTrue(ui.sections.isEmpty()); assertEquals(Ar.ERR_OFFLINE, ui.emptyState); assertNull(ui.banner)
    }

    @Test fun failureWithFallbackShowsOldCopyLabelled() {
        val fb = DataResult.Ok(Fixtures.fullDetails(), servedFromCache = true, ageMs = 99999)
        val ui = DetailsModel.build(Fixtures.card(), DataResult.Failure(FailureReason.STALE_CACHE, "old", fallback = fb))
        assertEquals(Ar.OLD_COPY, ui.banner); assertNull(ui.emptyState); assertTrue(ui.sections.isNotEmpty())
    }

    @Test fun teamTableKeepsPresentAndMarksAbsentSide() {
        val t = DetailsModel.build(Fixtures.card(), DataResult.Ok(Fixtures.fullDetails())).sections.filterIsInstance<SectionUi.Teams>().single()
        val scorer = t.rows.first { it.label == Ar.TOP_SCORER }
        assertNotNull(scorer.home); assertNull(scorer.away)   // the view prints the absent word, the model invents nothing
        assertTrue(t.rows.all { it.home != null || it.away != null })
    }

    @Test fun cancelledGoalWithoutScorerSaysOnlyCancelledGoal() {
        val g = DetailsModel.build(Fixtures.card(), DataResult.Ok(Fixtures.fullDetails())).sections.filterIsInstance<SectionUi.Goals>().single()
        val c = g.rows.single { it.struck }
        assertEquals(Ar.CANCELLED_GOAL, c.player)
        assertFalse(c.player.contains("للاعب"))
    }

    @Test fun photoOnlyWhenFeedGaveOneAndOwnGoalKeepsFeedSideAndName() {
        val own = Goal("لاعب من الفريق الآخر", Side.HOME, 80, null, "own_goal", null, null)
        val d = Fixtures.fullDetails().copy(goals = Fixtures.fullDetails().goals + own)
        val g = DetailsModel.build(Fixtures.card(), DataResult.Ok(d)).sections.filterIsInstance<SectionUi.Goals>().single()
        assertNotNull(g.rows.first { it.player == "محمد صلاح" }.photoUrl)
        assertNull(g.rows.first { it.struck }.photoUrl)                      // no image in the feed: no circle, no placeholder
        val o = g.rows.last()
        assertEquals(Side.HOME, o.side); assertEquals("لاعب من الفريق الآخر", o.player); assertEquals(Ar.OWN_GOAL, o.note)
        assertTrue(g.rows.first { it.player == "كالفرت لوين" }.note!!.contains(Ar.ASSIST))
        assertFalse((g.rows.first { it.player == "محمد صلاح" }.note ?: "").contains(Ar.ASSIST))   // no assist in the feed: nothing shown
    }

    @Test fun goalListThatDoesNotAddUpSaysSo() {
        val full = Fixtures.fullDetails()
        val ok = DetailsModel.build(Fixtures.card(), DataResult.Ok(full)).sections.filterIsInstance<SectionUi.Goals>().single()
        assertNull(ok.absentNote)                                            // 1 + 2 scored, 3 counted goals
        val missing = full.copy(goals = full.goals.filterNot { it.playerNameAr == "ريان غرافنبيرش" })
        val g = DetailsModel.build(Fixtures.card(), DataResult.Ok(missing)).sections.filterIsInstance<SectionUi.Goals>().single()
        assertEquals(Ar.GOALS_PARTIAL, g.absentNote)
    }

    @Test fun absentReasonSitsUnderTheName() {
        val l = DetailsModel.build(Fixtures.card(), DataResult.Ok(Fixtures.fullDetails())).sections.filterIsInstance<SectionUi.Lineups>().single()
        assertTrue((l.home.out + l.away.out).any { it.contains('\n') })
    }

    @Test fun loadingStateHasHeaderAndNoAbsentClaims() {
        val ui = DetailsModel.loading(Fixtures.card(Fixtures.live(LiveStatus.LIVE, 1, 2, "70'")))
        assertTrue(ui.loading); assertTrue(ui.sections.isEmpty()); assertNull(ui.emptyState); assertNull(ui.banner)
        assertEquals("إيفرتون", ui.header.homeName)
        assertFalse(DetailsModel.build(Fixtures.card(), DataResult.Ok(Fixtures.fullDetails())).loading)   // resolves into the real state
    }

    private val kickoff = 1_795_953_600_000L

    @Test fun theKickoffReadsLikeADateNotATimestamp() {
        val k = DetailsModel.loading(Fixtures.card()).header.kickoff
        assertNotNull(k)
        assertEquals("الأحد 29 نوفمبر 2:00 م", k)
        assertFalse(k!!.contains("-"), "a machine timestamp is not a date a person reads: " + k)
    }

    @Test fun nothingBeforeKickoffNotZerosNotDashes() {
        val details = Fixtures.fullDetails().copy(stats = Fixtures.stats(Fixtures.sample("not_started")))
        val ui = DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.NOT_STARTED, null, null)), DataResult.Ok(details), nowMs = kickoff - 3600_000)
        val st = ui.sections.filterIsInstance<SectionUi.Stats>().single()
        assertTrue(st.rows.isEmpty())
        assertEquals(Ar.STATS_WAITING, st.absentNote)
    }

    @Test fun realLiveRowGivesNumbersAndBarsAndDropsNothingKnown() {
        val rows = Fixtures.stats(Fixtures.sample("live"))
        val s = DetailsModel.stats(rows)
        assertEquals(rows.size, s.rows.size)
        val xg = s.rows.first { it.label.contains("xG") }
        assertEquals("0.29", xg.homeText); assertEquals("0.31", xg.awayText); assertNotNull(xg.homeFrac)
        val acc = s.rows.first { it.label == "دقة التمرير" }
        assertEquals("84%", acc.homeText)
    }

    @Test fun rowWithBothSidesUnknownIsDroppedAndOneSideUnknownHasNoBar() {
        val s = DetailsModel.stats(listOf(StatRow("a", "أ", null, null), StatRow("b", "ب", 3.0, null), StatRow("c", "ج", 2.0, 2.0)))
        assertEquals(listOf("ب", "ج"), s.rows.map { it.label })
        val b = s.rows[0]
        assertEquals("3", b.homeText); assertNull(b.awayText); assertNull(b.homeFrac); assertNull(b.awayFrac)
    }

    @Test fun textOnlySideDrawsTheTextWithNoBar() {
        val r = DetailsModel.stats(listOf(StatRow("pass_accuracy", "دقة التمرير", null, null, "81 (244/300)", "n/a"))).rows.single()
        assertEquals("81 (244/300)", r.homeText); assertEquals("n/a", r.awayText); assertNull(r.homeFrac); assertNull(r.awayFrac)
    }

    @Test fun zeroZeroIsDataBothTextsAndNumbersNullIsAbsent() {
        val s = DetailsModel.stats(listOf(StatRow("red_cards", "ب", 0.0, 0.0), StatRow("x", "س", null, null, null, null), StatRow("y", "ص", null, null, " ", null)))
        assertEquals(listOf("ب"), s.rows.map { it.label })
        assertEquals("0", s.rows[0].homeText); assertEquals(0f, s.rows[0].homeFrac); assertEquals(0f, s.rows[0].awayFrac)
    }

    @Test fun readerTreatsAbsentAndNullCompanionAlikeAndNeverParsesPercentText() {
        fun rd(json: String) = StatsReader.readStats(org.json.JSONArray(json))
        val absent = rd("""[{"key":"pass_accuracy","label_ar":"د","home":"81%","away":"89%"}]""").single()
        val nulled = rd("""[{"key":"pass_accuracy","label_ar":"د","home":"81%","away":"89%","pass_accuracy_int":null}]""").single()
        val half = rd("""[{"key":"pass_accuracy","label_ar":"د","home":"81%","away":"89%","pass_accuracy_int":{"home":81,"away":null}}]""").single()
        assertEquals(absent, nulled)
        assertNull(absent.home); assertEquals("81%", absent.homeText)
        assertEquals(81.0, half.home); assertNull(half.away)
        assertNull(DetailsModel.stats(listOf(absent)).rows.single().homeFrac)
        val plain = rd("""[{"key":"xg","label_ar":"x","home":"0.5","away":"1"}]""").single()
        assertEquals(0.5, plain.home)
    }

    @Test fun oldShapesGiveNoStatsNotAHalfFilledBlock() {
        for (bad in listOf(
            """{"possession":[61,39]}""",                                  // object instead of a list
            """[["possession",61,39]]""",                                  // list of lists
            """[{"key":"a","label_ar":"أ","home":1,"away":2},{"key":"b","home":[1],"away":2}]""",   // one bad row spoils the lot
            """[{"key":"xg","label_ar":"x","home":"1","away":"2","xg_num":[1,2]}]""",
            """[{"label_ar":"x","home":1,"away":2}]"""
        )) {
            val parsed = org.json.JSONTokener(bad).nextValue()
            assertTrue(StatsReader.readStats(parsed).isEmpty(), bad)
        }
        val ui = DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.LIVE, 1, 0, "40'")),
            DataResult.Ok(Fixtures.fullDetails().copy(stats = StatsReader.readStats(org.json.JSONObject("""{"stats":{"a":1}}""").get("stats")))), nowMs = kickoff + 40 * 60_000L)
        val st = ui.sections.filterIsInstance<SectionUi.Stats>().single()
        assertTrue(st.rows.isEmpty())
        assertEquals(Ar.STATS_ABSENT, st.absentNote)
    }

    @Test fun liveWithOldKickoffIsNotDrawnAsLive() {
        val card = Fixtures.card(Fixtures.live(LiveStatus.LIVE, 0, 0, "35'"))
        val fresh = DetailsModel.build(card, DataResult.Ok(Fixtures.fullDetails()), nowMs = kickoff + 40 * 60_000L)
        assertNotNull(fresh.header.status); assertTrue(fresh.header.status!!.contains("35'"))
        val old = DetailsModel.build(card, DataResult.Ok(Fixtures.fullDetails()), nowMs = kickoff + 5 * 86_400_000L)
        assertNull(old.header.status)
        assertTrue(old.sections.filterIsInstance<SectionUi.Stats>().none { it.behindNote != null })
    }

    @Test fun assistStaysOnTheScorersOwnSideNeverTheOpposite() {
        val goals = listOf(
            Goal("لاعب أ", Side.HOME, 10, null, "normal", null, null, assistAr = "مساعد المضيف"),
            Goal("لاعب ب", Side.AWAY, 20, null, "normal", null, null, assistAr = "مساعد الضيف"),
            Goal("لاعب ج", Side.AWAY, 30, null, "normal", null, null)
        )
        val g = DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)), DataResult.Ok(Fixtures.fullDetails().copy(goals = goals)))
            .sections.filterIsInstance<SectionUi.Goals>().single().rows
        val a = g.single { it.player == "لاعب أ" }; val b = g.single { it.player == "لاعب ب" }; val c = g.single { it.player == "لاعب ج" }
        assertEquals(Side.HOME, a.side); assertTrue(a.note!!.contains("مساعد المضيف")); assertFalse(a.note!!.contains("مساعد الضيف"))
        assertEquals(Side.AWAY, b.side); assertTrue(b.note!!.contains("مساعد الضيف")); assertFalse(b.note!!.contains("مساعد المضيف"))
        assertNull(c.note)
    }

    @Test fun teamsSideWithNothingSaysSoOnceAndLeagueIsNotPerTeam() {
        val t = DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)), DataResult.Ok(Fixtures.fullDetails()))
            .sections.filterIsInstance<SectionUi.Teams>().single()
        assertNull(t.homeNote); assertEquals(Ar.ABSENT, t.awayNote)
        assertTrue(t.rows.none { it.label == Ar.TABLE_COMP })
        assertTrue(t.rows.all { it.home != null || it.away != null })
        val ui = DetailsModel.build(Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2)).copy(competitionAr = null, roundAr = null), DataResult.Ok(Fixtures.fullDetails()))
        assertEquals("الدوري الإنجليزي", ui.header.competition)   // one league known for the match goes in the header once
    }

    @Test fun everyStatLabelAgreesWithTheOneLabelTable() {
        // Labels come from the feed's label_ar, with Ar.STAT_LABELS as the fallback. They must be the same word for the same key,
        // so a typo in either place (or in a fixture) fails here instead of reaching a screen.
        val seen = HashMap<String, MutableSet<String>>()
        fun collect(m: org.json.JSONObject) {
            val a = m.optJSONArray("stats") ?: return
            for (i in 0 until a.length()) { val o = a.getJSONObject(i); o.optString("label_ar").takeIf { it.isNotEmpty() }?.let { seen.getOrPut(o.getString("key")) { HashSet() } += it } }
        }
        val all = java.io.File("../fixtures/match_stats.json").readText().let { org.json.JSONObject(it).getJSONArray("matches") }
        for (i in 0 until all.length()) collect(all.getJSONObject(i))
        for (st in listOf("live", "finished", "not_started")) collect(Fixtures.sample(st))
        assertTrue(seen.isNotEmpty())
        for ((key, labels) in seen) {
            assertEquals(1, labels.size, "$key has several spellings: $labels")
            Ar.STAT_LABELS[key]?.let { assertEquals(it, labels.single(), "table label for $key differs from the feed") }
        }
        assertTrue(Ar.STAT_LABELS["offsides"] == "التسللات" && Ar.ASSISTS == "صانع الألعاب الأول", "the two labels must be the feed's own words")
    }

    @Test fun statsBehindWhenReadLongBeforeTheMatchClock() {
        val d = Fixtures.fullDetails()
        val live = Fixtures.card(Fixtures.live(LiveStatus.LIVE, 1, 0, "40'"))
        val now = kickoff + 40 * 60_000L
        fun note(asOf: Long?, card: MatchCard = live, at: Long = now) =
            DetailsModel.build(card, DataResult.Ok(d), statsAsOfMs = asOf, nowMs = at).sections.filterIsInstance<SectionUi.Stats>().single().behindNote
        assertNull(note(now - 2 * 60_000L))                              // a couple of minutes: current
        assertTrue(note(now - 20 * 60_000L)!!.contains(Ar.STATS_BEHIND)) // 20 minutes behind a live clock
        assertEquals(Ar.STATS_BEHIND, note(null))                        // live with no read time: not presented as current
        val fin = Fixtures.card(Fixtures.live(LiveStatus.FINISHED, 1, 2))
        val later = kickoff + 5 * 3600_000L
        assertNull(note(kickoff + 112 * 60_000L, fin, later))            // read at about full time
        assertTrue(note(kickoff + 50 * 60_000L, fin, later)!!.contains(Ar.STATS_BEHIND))   // read mid-match, shown as full time
    }
}
