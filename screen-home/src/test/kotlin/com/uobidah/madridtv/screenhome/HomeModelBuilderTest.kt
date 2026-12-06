package com.uobidah.madridtv.screenhome

import com.uobidah.madridtv.contracts.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class HomeModelBuilderTest {
    private val tz = 120
    private fun ms(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int = 0) =
        LocalDateTime.of(y, mo, d, h, mi, s).toInstant(ZoneOffset.ofHours(2)).toEpochMilli()

    /** Wednesday 2 December 2026, 15:50 Cairo. */
    private val now = ms(2026, 12, 2, 15, 50)

    private fun live(key: String, status: LiveStatus, h: Int?, a: Int?, minute: String? = null, stale: Boolean = false, channel: String? = null, kick: Long = now - HOUR) =
        LiveScore(key, null, "2026-12-02", kick, "x", "y", null, status, minute, h, a, null, null, channel, null, "two_source_agree", null, now, stale)

    private val HOUR = 3_600_000L

    private fun card(
        key: String, home: String, away: String, kick: Long, lv: LiveScore? = null, goals: List<Goal> = emptyList(),
        pairs: List<ChannelPair> = emptyList(), source: String = "confirmed"
    ) = MatchCard(
        key, kick, "الدوري", "الجولة 1", home, away, home.lowercase(), away.lowercase(), "1", "2", lv, goals, pairs,
        CommentatorState.ANNOUNCED, null, source
    )

    private fun pair(channel: String, commentator: String?) = ChannelPair(channel, commentator, null, Origin.YS, setOf(Origin.YS), null, 1)

    private fun goal(name: String, side: Side, minute: Int, added: Int? = null, state: GoalState = GoalState.CONFIRMED) =
        Goal(name, side, minute, added, "goal", null, null, state)

    private fun input(cards: List<MatchCard>, favs: List<Favourite>, prayer: DataResult<PrayerTimes> = DataResult.Failure(FailureReason.OFFLINE, "x"), nextDay: PrayerTimes? = null, at: Long = now,
                      weather: DataResult<WeatherForecast> = DataResult.Failure(FailureReason.OFFLINE, "x")) =
        HomeInput(at, tz, favs, DataResult.Ok(listOf(MatchDay("2026-12-02", cards))), prayer, nextDay, weather)

    private val prayerTimes = PrayerTimes("05:03", "06:33", "11:47", "14:41", "17:00", "18:21", "Africa/Cairo", "02 Dec 2026", "22-06-1448")

    @Test fun scoresStaySeparateAndFollowTheClub() {
        // Madrid is the HOME side: club score is the home score. Sociedad is home on the second card.
        val a = card("a", "ريال مدريد", "ريال سوسيداد", now - HOUR, live("a", LiveStatus.LIVE, 1, 0, "51"))
        val m1 = HomeModelBuilder.build(input(listOf(a), listOf(Favourite("ريال مدريد".lowercase(), "ريال مدريد"))))
        assertEquals(1, m1.cards.single().clubScore)
        assertEquals(0, m1.cards.single().oppScore)
        // the same fixture seen from the away club: club score is the away score
        val m2 = HomeModelBuilder.build(input(listOf(a), listOf(Favourite("ريال سوسيداد".lowercase(), "ريال سوسيداد"))))
        assertEquals(0, m2.cards.single().clubScore)
        assertEquals(1, m2.cards.single().oppScore)
    }

    @Test fun timesAreWrittenWithAColonNeverTheLocalesSeparator() {
        val fav = listOf(Favourite("ريال مدريد".lowercase(), "ريال مدريد"))
        val m = HomeModelBuilder.build(input(listOf(card("a", "ريال مدريد", "الأهلي", now + 6 * HOUR)), fav))
        assertEquals("3:50:00 م", m.status.clockText)
        assertEquals("9:50 م", m.cards.single().kickoffText)
        // A minute under ten keeps its zero, and the separator is a colon on the card and on the bar alike.
        val five = HomeModelBuilder.build(input(listOf(card("b", "ريال مدريد", "الأهلي", now + 6 * HOUR - 45 * 60_000L)), fav))
        assertEquals("9:05 م", five.cards.single().kickoffText)
        assertTrue("the bar's clock carries a full stop: " + m.status.clockText, m.status.clockText.none { it == '.' })
        assertTrue("the card's kickoff carries a full stop: " + five.cards.single().kickoffText, five.cards.single().kickoffText!!.none { it == '.' })
    }

    @Test fun theCardTakesTheTeamIdOfTheEndItsClubIsOn() {
        // The crest is joined on the ysscores team id, so the id has to travel with the side the club is on: the same
        // fixture seen from either club must hand each card its own id and never the opponent's.
        val c = MatchCard(
            "a", now - HOUR, "الدوري", "الجولة 1", "الأهلي", "الفيصلي", "al-ahly-egypt", "al-faisaly", null, "205687",
            live("a", LiveStatus.FINISHED, 2, 1), emptyList(), emptyList(), CommentatorState.ANNOUNCED, null, "confirmed",
            homeYsId = "101745", awayYsId = "205687"
        )
        val home = HomeModelBuilder.build(input(listOf(c), listOf(Favourite("al-ahly-egypt", "الأهلي")))).cards.single()
        assertEquals("101745", home.clubYsId)
        assertEquals("205687", home.oppYsId)
        val away = HomeModelBuilder.build(input(listOf(c), listOf(Favourite("al-faisaly", "الفيصلي")))).cards.single()
        assertEquals("205687", away.clubYsId)
        assertEquals("101745", away.oppYsId)
    }

    @Test fun anAbsentScoreIsNullNotZero() {
        val c = card("a", "ريال مدريد", "الأهلي", now + 6 * HOUR)
        val m = HomeModelBuilder.build(input(listOf(c), listOf(Favourite("ريال مدريد".lowercase(), "x"))))
        val k = m.cards.single()
        assertNull(k.clubScore); assertNull(k.oppScore)
        assertEquals(CardState.UPCOMING, k.state)
        assertEquals("9:50 م", k.kickoffText)
        // The pill carries the state and the number that state owns, and the date block carries its year.
        assertEquals("اليوم · 9:50 م", k.pill)
        assertEquals("الأربعاء 2 ديسمبر", k.dateText)
        // The bar's own block carries the year and the Gregorian م; the card's date line does not.
        assertEquals("الأربعاء 2 ديسمبر 2026 م", HomeModelBuilder.dateBlock(now, 120))
    }

    @Test fun aDelayedCardShowsTheWordAndNoTime() {
        // A row a source calls postponed is not a match waiting for its kickoff. The enum folds postponed and delayed
        // into UNKNOWN, which used to fall through to UPCOMING, and the card printed a kickoff time that was never
        // going to arrive. It gets its own state, its own word, and no clock.
        assertEquals(CardState.DELAYED, HomeModelBuilder.cardStateOf(false, false, "postponed"))
        assertEquals(CardState.DELAYED, HomeModelBuilder.cardStateOf(false, false, "delayed"))
        assertEquals(CardState.UPCOMING, HomeModelBuilder.cardStateOf(false, false, "not_started"))
        assertEquals(CardState.UPCOMING, HomeModelBuilder.cardStateOf(false, false, null))
        assertEquals(CardState.LIVE, HomeModelBuilder.cardStateOf(true, false, null))
        assertEquals(CardState.FINISHED, HomeModelBuilder.cardStateOf(false, true, null))
        // The word sits where the time would sit, and the time is gone with it: no digits anywhere in the pill.
        val pill = HomeModelBuilder.pillFor(CardState.DELAYED, null, false, "5:00 م", HomeText.TODAY)
        assertEquals(HomeText.DELAYED, pill)
        assertTrue("a delayed pill printed a number: " + pill, pill!!.none { it in '0'..'9' })
        // The upcoming card is untouched and still carries its time.
        assertEquals("اليوم · 5:00 م", HomeModelBuilder.pillFor(CardState.UPCOMING, null, false, "5:00 م", HomeText.TODAY))
    }

    @Test fun liveWordIsTheMinuteHalfTimeOrLiveNeverAPeriodName() {
        // The word travels with the minute: a bare "51" reads as a count or a shirt number from across a room.
        assertEquals(HomeText.LIVE + " 51'", HomeModelBuilder.liveWord("51", false))
        // The pill says the state and then the number, with the dot the picture prints between them.
        assertEquals("مباشر 51'", HomeModelBuilder.pillFor(CardState.LIVE, "51", false, null, null))
        assertEquals("مباشر 45+2'", HomeModelBuilder.pillFor(CardState.LIVE, "٤٥+٢", false, null, null))
        assertEquals(HomeText.HALF_TIME, HomeModelBuilder.pillFor(CardState.LIVE, "استراحة", false, null, null))
        assertEquals(HomeText.LIVE, HomeModelBuilder.pillFor(CardState.LIVE, null, false, null, null))
        assertEquals(HomeText.LIVE_BEHIND, HomeModelBuilder.pillFor(CardState.LIVE, "51", true, null, null))
        // Finished owns no number, so it draws no dot and no number.
        assertEquals(HomeText.ENDED, HomeModelBuilder.pillFor(CardState.FINISHED, "90", false, "9:50 م", "اليوم"))
        assertEquals("اليوم · 5:00 م", HomeModelBuilder.pillFor(CardState.UPCOMING, null, false, "5:00 م", HomeText.TODAY))
        assertNull(HomeModelBuilder.pillFor(CardState.UPCOMING, null, false, "5:00 م", null))
        assertEquals(HomeText.LIVE + " 45+2'", HomeModelBuilder.liveWord("٤٥+٢", false))
        assertEquals(HomeText.HALF_TIME, HomeModelBuilder.liveWord("استراحة", false))
        assertEquals(HomeText.LIVE, HomeModelBuilder.liveWord("الشوط التاني", false))
        // Stale means the clock is not current: the word says so instead of dropping the minute and saying nothing.
        assertEquals(HomeText.LIVE_BEHIND, HomeModelBuilder.liveWord("51", true))
        // The fresh case above still reads مباشر 51, so the suffix is the staleness and not the minute.
        assertEquals(HomeText.LIVE, HomeModelBuilder.liveWord(null, false))
    }

    @Test fun tickerPutsTheClubFirstWhenTheClubIsAway() {
        // Sevilla at home, Real Madrid away: the card draws Real on the right, so the ticker must put Real first too.
        val away = card("a", "إشبيلية", "ريال مدريد", now + 3 * HOUR)
        val m = HomeModelBuilder.build(input(listOf(away), listOf(Favourite("ريال مدريد".lowercase(), "x"))))
        val t = m.ticker.filterIsInstance<TickerEntry.Match>().single()
        assertEquals("ريال مدريد", t.home)
        assertEquals("إشبيلية", t.away)
        assertEquals("ريال مدريد", m.cards.single().clubName)
    }

    @Test fun theTickerScoreTravelsWithItsTeamInBothDirections() {
        // Club away: Sevilla at home 0, Real Madrid away 1. The card puts the club first and so must the ticker, and the
        // digit has to travel with the name - a reorder of the names alone is the defect this test exists for.
        val awayCard = card("a", "\u0625\u0634\u0628\u064a\u0644\u064a\u0629", "\u0631\u064a\u0627\u0644 \u0645\u062f\u0631\u064a\u062f", now - HOUR, live("a", LiveStatus.LIVE, 0, 1, "51"))
        val awayModel = HomeModelBuilder.build(input(listOf(awayCard), listOf(Favourite("\u0631\u064a\u0627\u0644 \u0645\u062f\u0631\u064a\u062f".lowercase(), "x"))))
        val awayTicker = awayModel.ticker.filterIsInstance<TickerEntry.Match>().single()
        assertEquals("\u0631\u064a\u0627\u0644 \u0645\u062f\u0631\u064a\u062f", awayTicker.home)
        assertEquals(1, awayTicker.homeScore)
        assertEquals(0, awayTicker.awayScore)
        assertEquals(awayModel.cards.single().clubScore, awayTicker.homeScore)
        assertEquals(awayModel.cards.single().oppScore, awayTicker.awayScore)

        // Club home: Real Madrid at home 2, Sevilla away 0. Same property from the other side.
        val homeCard = card("b", "\u0631\u064a\u0627\u0644 \u0645\u062f\u0631\u064a\u062f", "\u0625\u0634\u0628\u064a\u0644\u064a\u0629", now - HOUR, live("b", LiveStatus.LIVE, 2, 0, "62"))
        val homeModel = HomeModelBuilder.build(input(listOf(homeCard), listOf(Favourite("\u0631\u064a\u0627\u0644 \u0645\u062f\u0631\u064a\u062f".lowercase(), "x"))))
        val homeTicker = homeModel.ticker.filterIsInstance<TickerEntry.Match>().single()
        assertEquals("\u0631\u064a\u0627\u0644 \u0645\u062f\u0631\u064a\u062f", homeTicker.home)
        assertEquals(2, homeTicker.homeScore)
        assertEquals(0, homeTicker.awayScore)
        assertEquals(homeModel.cards.single().clubScore, homeTicker.homeScore)
        assertEquals(homeModel.cards.single().oppScore, homeTicker.awayScore)
    }

    @Test fun finishedIsFullTimeAndHoldsTwelveHours() {
        val fin = card("a", "ريال مدريد", "الأهلي", now - 3 * HOUR, live("a", LiveStatus.FINISHED, 2, 1))
        val next = card("b", "ريال مدريد", "برشلونة", now + 2 * DAY)
        val m = HomeModelBuilder.build(input(listOf(fin, next), listOf(Favourite("ريال مدريد".lowercase(), "x"))))
        assertEquals("a", m.cards.single().matchKey)
        assertEquals(HomeText.ENDED, m.cards.single().pill)
        // fourteen hours after full time the card flips to the next match
        val later = HomeModelBuilder.build(input(listOf(fin, next), listOf(Favourite("ريال مدريد".lowercase(), "x")), at = now + 12 * HOUR))
        assertEquals("b", later.cards.single().matchKey)
    }

    private val DAY = 24 * HOUR

    @Test fun aFavouriteWithNoMatchIsStillACardAndNothingIsInvented() {
        val m = HomeModelBuilder.build(input(emptyList(), listOf(Favourite("al-ahly", "الأهلي"))))
        val k = m.cards.single()
        assertEquals(CardState.NONE, k.state)
        assertEquals("الأهلي", k.clubName)
        assertNull(k.oppName); assertNull(k.pill); assertNull(k.channel); assertNull(k.commentator)
        assertNull(k.clubScore)
    }

    @Test fun cardsFollowTheHostsOrder() {
        val m = HomeModelBuilder.build(input(emptyList(), listOf(Favourite("b", "ب"), Favourite("a", "أ"), Favourite("c", "ج"))))
        assertEquals(listOf("ب", "أ", "ج"), m.cards.map { it.clubName })
    }

    @Test fun channelAndCommentatorAreAsPublishedOrNull() {
        val withPair = card("a", "ريال مدريد", "برشلونة", now + HOUR, pairs = listOf(pair("بي إن سبورت 1", "خليل البلوشي")))
        val without = card("b", "الأهلي", "الزمالك", now + HOUR)
        val m = HomeModelBuilder.build(input(listOf(withPair, without), listOf(Favourite("ريال مدريد".lowercase(), "x"), Favourite("الأهلي".lowercase(), "y"))))
        assertEquals("بي إن سبورت 1", m.cards[0].channel)
        assertEquals("خليل البلوشي", m.cards[0].commentator)
        // the second card's match (b) has no pair and no live row, so both are absent
        assertNull(m.cards[1].channel); assertNull(m.cards[1].commentator)
    }

    @Test fun singleSourceAndConflictBecomeMarks() {
        fun mark(s: String) = HomeModelBuilder.build(input(listOf(card("a", "ريال مدريد", "الأهلي", now + HOUR, source = s)), listOf(Favourite("ريال مدريد".lowercase(), "x")))).cards.single().sourceMark
        assertEquals(SourceMark.SINGLE, mark("single-source"))
        assertEquals(SourceMark.CONFLICT, mark("conflict"))
        assertNull(mark("confirmed"))
        assertNull(mark("no-source"))
    }

    @Test fun fourScorersAreAllKeptSortedEachOnItsOwnSideAndUnknownSideIsDropped() {
        val goals = listOf(
            goal("ج", Side.HOME, 60), goal("أ", Side.HOME, 12), goal("ب", Side.HOME, 45, 2), goal("د", Side.HOME, 80),
            goal("ه", Side.AWAY, 30), goal("و", Side.UNKNOWN, 31), goal("أ", Side.HOME, 12),
            goal("ز", Side.AWAY, 70, state = GoalState.CANCELLED)
        )
        val c = card("a", "ريال مدريد", "الأهلي", now - HOUR, live("a", LiveStatus.LIVE, 4, 1, "81"), goals)
        val k = HomeModelBuilder.build(input(listOf(c), listOf(Favourite("ريال مدريد".lowercase(), "x")))).cards.single()
        assertEquals(listOf("أ" to "12", "ب" to "45+2", "ج" to "60", "د" to "80"), k.clubScorers.map { it.name to it.minute })
        assertEquals(listOf("ه", "ز"), k.oppScorers.map { it.name })
        assertTrue(k.oppScorers[1].cancelled)
        assertFalse(k.oppScorers.any { it.name == "و" })
    }

    @Test fun theVerseIsTheHostsAyahAsPrintedOrAbsent() {
        val ayah = Ayah(112, 1, "الإخلاص", "قُلْ هُوَ ٱللَّهُ أَحَدٌ", null)
        val withVerse = HomeModelBuilder.build(input(emptyList(), emptyList()).copy(ayah = ayah)).verse
        assertEquals("قُلْ هُوَ ٱللَّهُ أَحَدٌ", withVerse?.text)
        assertEquals("سورة الإخلاص - الآية 1", withVerse?.reference)
        assertNull(HomeModelBuilder.build(input(emptyList(), emptyList())).verse)
    }

    @Test fun theDateBlockCarriesItsYearAndTheHijriItsSuffix() {
        assertEquals("1448 45+2", HomeModelBuilder.toLatinDigits("١٤٤٨ ٤٥+٢"))
        val m = HomeModelBuilder.build(input(emptyList(), emptyList(), prayer = DataResult.Ok(prayerTimes)))
        assertEquals("22 جمادى الآخرة 1448 هـ", m.status.hijriText)
        val cells = (m.prayer as PrayerModel.Ready).cells
        assertTrue(cells.all { c -> c.timeText.none { it in '\u0660'..'\u0669' } })
    }

    @Test fun nextPrayerAndCountdownAtThreeFifty() {
        val m = HomeModelBuilder.build(input(emptyList(), emptyList(), prayer = DataResult.Ok(prayerTimes))).prayer as PrayerModel.Ready
        assertEquals("المغرب", m.nextName)
        assertEquals("01:10:00", m.countdown)
        assertEquals(listOf("asr" to false, "maghrib" to true), m.cells.filter { it.id == "asr" || it.id == "maghrib" }.map { it.id to it.next })
        assertEquals(1, m.cells.count { it.next })
        // A prayer time carries a leading zero on the hour, as the approved card prints it.
        assertEquals("02:41 م", m.cells.first { it.id == "asr" }.timeText)
        assertEquals("11:47 ص", m.cells.first { it.id == "dhuhr" }.timeText)
        assertEquals("05:03 ص", m.cells.first { it.id == "fajr" }.timeText)
    }

    /**
     * The next prayer at six fixed clock readings, against the same day of times. The chip that is lit and the prayer
     * named above it must be the first one still to come, and the countdown must be the wait to that one - the two
     * numbers are read together, so a rail that points at the wrong prayer is caught here rather than by eye.
     */
    @Test fun theNextPrayerAtFixedClockTimes() {
        val tomorrow = prayerTimes.copy(fajr = "05:04")
        // 03:00 Fajr (05:03), 06:00 Dhuhr, 13:00 Asr, 15:50 Maghrib (17:00), 17:30 Isha (18:21), 19:00 tomorrow's Fajr.
        val cases = listOf(
            Triple(3, 0, "الفجر" to "02:03:00"),
            Triple(6, 0, "الظهر" to "05:47:00"),
            Triple(13, 0, "العصر" to "01:41:00"),
            Triple(15, 50, "المغرب" to "01:10:00"),
            Triple(17, 30, "العشاء" to "00:51:00"),
            Triple(19, 0, "الفجر" to "10:04:00")
        )
        for ((h, min, want) in cases) {
            val at = ms(2026, 12, 2, h, min)
            val m = HomeModelBuilder.build(input(emptyList(), emptyList(), prayer = DataResult.Ok(prayerTimes), nextDay = tomorrow, at = at)).prayer as PrayerModel.Ready
            assertEquals("next at " + h + ":" + two(min), want.first, m.nextName)
            assertEquals("countdown at " + h + ":" + two(min), want.second, m.countdown)
            // Before Isha exactly one chip is lit, and it is the one named above the rail. After Isha no chip of today
            // is still to come, so none is lit and the name points at tomorrow's Fajr - the countdown above says so.
            if (h < 18) {
                assertEquals("one lit chip at " + h + ":" + two(min), 1, m.cells.count { it.next })
                assertEquals("the lit chip is the next prayer at " + h + ":" + two(min), want.first, m.cells.first { it.next }.name)
            } else {
                assertEquals("one lit chip after Isha at " + h + ":" + two(min), 1, m.cells.count { it.next })
                assertEquals("the lit chip after Isha is tomorrow's Fajr at " + h + ":" + two(min), "الفجر", m.cells.single { it.next }.name)
            }
        }
    }

    private fun two(v: Int) = if (v < 10) "0" + v else v.toString()

    @Test fun afterIshaTomorrowsFajrOrNoCountdownAtAll() {
        val late = ms(2026, 12, 2, 22, 0)
        val none = HomeModelBuilder.build(input(emptyList(), emptyList(), prayer = DataResult.Ok(prayerTimes), at = late)).prayer as PrayerModel.Ready
        assertEquals("الفجر", none.nextName)
        assertNull(none.countdown); assertNull(none.remaining)
        val tomorrow = prayerTimes.copy(fajr = "05:04")
        val rolled = HomeModelBuilder.build(input(emptyList(), emptyList(), prayer = DataResult.Ok(prayerTimes), nextDay = tomorrow, at = late)).prayer as PrayerModel.Ready
        assertEquals("07:04:00", rolled.countdown)
        // The rail always has exactly one lit chip: after Isha it is tomorrow's Fajr, named above it with tomorrow's
        // countdown, so the name and the lit chip never disagree. A dark rail was the old reading and it looked lost.
        assertEquals("الفجر", rolled.cells.single { it.next }.name)
    }

    @Test fun failedPrayerIsAbsentAndACachedCopyIsLabelledOld() {
        assertEquals(PrayerModel.Absent, HomeModelBuilder.build(input(emptyList(), emptyList())).prayer)
        val cached = DataResult.Failure(FailureReason.STALE_CACHE, "old", fallback = DataResult.Ok(prayerTimes, true, null, 9 * HOUR))
        val m = HomeModelBuilder.build(input(emptyList(), emptyList(), prayer = cached)).prayer as PrayerModel.Ready
        assertTrue(m.stale)
    }

    @Test fun weatherAndForecast() {
        val w = WeatherForecast("Africa/Cairo", WeatherNow(15.6, 3, 10.0, 50, null), listOf(
            WeatherDay("2026-12-01", 0, 20.0, 10.0, 0),
            WeatherDay("2026-12-02", 61, 19.2, 14.6, 93),
            WeatherDay("2026-12-03", 61, 19.0, 15.0, 0),
            WeatherDay("2026-12-04", 999, 17.0, 15.0, 78),
            WeatherDay("2026-12-05", 0, 17.0, 15.0, null)
        ), emptyList())
        val m = HomeModelBuilder.build(input(emptyList(), emptyList(), weather = DataResult.Ok(w)))
        val now = m.weather as WeatherModel.Ready
        assertEquals("16°", now.tempText); assertEquals("غائم", now.word); assertEquals(WeatherIcon.CLOUD, now.icon)
        assertEquals(listOf("اليوم", "غدًا", "الجمعة"), m.forecast.map { it.label })
        assertEquals("19° / 15°".split(" / "), listOf(m.forecast[0].maxText, m.forecast[0].minText))
        assertEquals("مطر 93%", m.forecast[0].rainText)
        assertNull(m.forecast[1].rainText)
        assertNull(m.forecast[2].icon)
        assertEquals(PrayerModel.Absent, m.prayer)
        assertEquals(WeatherModel.Absent, HomeModelBuilder.build(input(emptyList(), emptyList())).weather)
    }

    @Test fun tickerLeadsWithMatchesAndAlwaysCarriesTheNews() {
        val liveCard = card("a", "ريال مدريد", "الأهلي", now - HOUR, live("a", LiveStatus.LIVE, 1, 0, "51"))
        val doneCard = card("b", "برشلونة", "إشبيلية", now - 4 * HOUR, live("b", LiveStatus.FINISHED, 2, 2))
        val upCard = card("c", "فالنسيا", "ليفانتي", now + 3 * HOUR)
        val heads = listOf(TickerItem("خبر", "مصدر", null))
        fun t(cards: List<MatchCard>) = HomeModelBuilder.build(input(cards, emptyList()).copy(headlines = heads)).ticker
        val withLive = t(listOf(liveCard, doneCard, upCard))
        // The news leads and a live match is a minority in the band: a strip of nothing but results is not a news strip.
        assertTrue("the band does not open with a headline: " + withLive, withLive.first() is TickerEntry.Headline)
        assertTrue("the news was dropped because a match was live: " + withLive, withLive.any { it is TickerEntry.Headline })
        assertEquals(listOf(HomeText.LIVE + " 51'", HomeText.FULL_TIME, "6:50 م"), withLive.filterIsInstance<TickerEntry.Match>().map { it.status })
        val calm = t(listOf(doneCard, upCard))
        assertTrue(calm.first() is TickerEntry.Headline)
        assertTrue(calm.any { it is TickerEntry.Match })
        // an upcoming match carries no score
        val up = calm.filterIsInstance<TickerEntry.Match>().first { !it.finished }
        assertNull(up.homeScore); assertNull(up.awayScore)
    }
}
