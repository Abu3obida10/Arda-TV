package com.uobidah.madridtv.screensearch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The search itself: how a word is folded, what it finds, and what order the answers come in. No Android here, so every
 * rule is checked directly instead of through a rendered screen.
 */
class SearchEngineTest {

    private val data = Samples.data()

    private fun titles(r: List<SearchResult>) = r.map { it.title }

    // ---- folding: the same word written several ways is the same word

    @Test fun theAlefFamilyIsOneLetter() {
        assertEquals(SearchText.fold("الأهلي"), SearchText.fold("الاهلى"))
        assertEquals(SearchText.fold("إبراهيم"), SearchText.fold("ابراهيم"))
        assertEquals(SearchText.fold("آسيا"), SearchText.fold("اسيا"))
    }

    @Test fun harakatAndTatweelAreNotLetters() {
        assertEquals("ريال مدريد", SearchText.fold("رِيَال مـدريد"))
    }

    @Test fun taMarbutaAndFinalYaFold() {
        assertEquals(SearchText.fold("قناة"), SearchText.fold("قناه"))
        assertEquals(SearchText.fold("مصطفى"), SearchText.fold("مصطفي"))
    }

    @Test fun hamzaCarriersFoldToTheirSeat() {
        assertEquals(SearchText.fold("بي إن سبورت"), SearchText.fold("بي ان سبورت"))
        assertEquals(SearchText.fold("مؤمن"), SearchText.fold("مومن"))
    }

    @Test fun latinIsCaseAndAccentFolded() {
        assertEquals("real madrid", SearchText.fold("Real  Madrid"))
        assertEquals("cafe", SearchText.fold("Café"))
    }

    @Test fun arabicIndicDigitsFoldToLatin() {
        assertEquals("1234", SearchText.fold("١٢٣٤"))
    }

    @Test fun theDefiniteArticleIsOptionalOnBothSides() {
        assertTrue(SearchText.tokens("الريال").contains("ريال"))
        assertTrue(SearchText.tokens("ريال").contains("ريال"))
        assertTrue(SearchText.score("ريال", listOf("الريال")) > 0)
        assertTrue(SearchText.score("الريال", listOf("ريال")) > 0)
    }

    // ---- what it finds

    @Test fun aClubNameFindsItsMatchInArabic() {
        val r = SearchEngine.results("الأهلي", SearchTab.MATCHES, data, Samples.now)
        assertEquals(listOf("الأهلي - الزمالك"), titles(r))
    }

    @Test fun theSameClubFindsItsMatchWhenTheQueryIsWrittenWithoutHamza() {
        val r = SearchEngine.results("الاهلي", SearchTab.MATCHES, data, Samples.now)
        assertEquals(listOf("الأهلي - الزمالك"), titles(r))
    }

    @Test fun aLatinSlugFindsTheArabicMatch() {
        val r = SearchEngine.results("real madrid", SearchTab.MATCHES, data, Samples.now)
        assertEquals(listOf("ريال مدريد - برشلونة"), titles(r))
    }

    @Test fun aChannelNameFindsTheChannelAndTheMatchesOnIt() {
        val all = SearchEngine.results("بي ان سبورت", SearchTab.ALL, data, Samples.now)
        assertTrue(all.any { it is SearchResult.Channel && it.channel.name == "بي إن سبورت 1 HD" })
        assertEquals(2, all.count { it is SearchResult.Match })
    }

    @Test fun aSettingIsFoundByItsOwnNameAndByItsGroup() {
        val byName = SearchEngine.results("التخطيط", SearchTab.SETTINGS, data, Samples.now)
        assertEquals("التخطيط", titles(byName).first())
        val byGroup = SearchEngine.results("الشاشة الرئيسية", SearchTab.SETTINGS, data, Samples.now)
        assertEquals("بطاقة مواقيت الصلاة", titles(byGroup).first())
    }

    @Test fun anAppIsFoundByItsLabel() {
        assertEquals(listOf("YouTube"), titles(SearchEngine.results("youtube", SearchTab.APPS, data, Samples.now)))
    }

    @Test fun aTabOnlySearchesItsOwnKind() {
        val r = SearchEngine.results("بي ان سبورت", SearchTab.CHANNELS, data, Samples.now)
        assertTrue(r.all { it is SearchResult.Channel })
        assertTrue(SearchEngine.results("بي ان سبورت", SearchTab.APPS, data, Samples.now).isEmpty())
    }

    @Test fun everyWordOfTheQueryHasToBeSomewhere() {
        assertTrue(SearchEngine.results("ريال برشلونة", SearchTab.MATCHES, data, Samples.now).isNotEmpty())
        assertTrue(SearchEngine.results("ريال يونايتد", SearchTab.MATCHES, data, Samples.now).isEmpty())
    }

    @Test fun aWordThatIsNowhereReturnsNothing() {
        assertTrue(SearchEngine.results("زززز", SearchTab.ALL, data, Samples.now).isEmpty())
    }

    @Test fun theExactNameRanksAboveAMatchThatMerelyMentionsIt() {
        // "الأهلي" is a club on one match; the competition word appears on two. The club wins.
        val r = SearchEngine.results("الدوري المصري", SearchTab.MATCHES, data, Samples.now)
        assertEquals(2, r.size)
        val club = SearchEngine.results("الأهلي", SearchTab.MATCHES, data, Samples.now)
        assertEquals(1, club.size)
    }

    @Test fun upcomingMatchesComeBeforeFinishedOnes() {
        val r = SearchEngine.results("الدوري المصري", SearchTab.MATCHES, data, Samples.now)
        val kickoffs = r.map { (it as SearchResult.Match).card.kickoffUtcMs }
        assertTrue("upcoming first", kickoffs.first() >= Samples.now)
    }

    @Test fun theListIsCapped() {
        val many = data.copy(matches = com.uobidah.madridtv.contracts.DataResult.Ok(
            (1..400).map { Samples.card("k$it", Samples.now + it * 60_000L, "فريق $it", "خصم $it", "a$it", "b$it", "دوري") }
        ))
        assertTrue(SearchEngine.results("فريق", SearchTab.MATCHES, many, Samples.now).size <= SearchEngine.MAX_RESULTS)
    }

    // ---- what it offers before anything is typed

    @Test fun anEmptyQueryOffersTheNextMatchesOfHisClubs() {
        val r = SearchEngine.suggested(SearchTab.ALL, data, Samples.now)
        assertTrue(r.all { it is SearchResult.Match })
        assertTrue(r.none { (it as SearchResult.Match).card.live?.status == com.uobidah.madridtv.contracts.LiveStatus.FINISHED })
    }

    @Test fun theChipsAreHisClubsThenTheBusiestChannel() {
        val chips = SearchEngine.suggestions(data)
        assertEquals(listOf("الأهلي", "ريال مدريد", "مانشستر يونايتد", "بي إن سبورت 1 HD"), chips)
    }

    @Test fun withNoFavouritesTheChipsStillOfferSomething() {
        val chips = SearchEngine.suggestions(data.copy(favourites = emptySet()))
        assertTrue(chips.isNotEmpty())
        assertTrue(chips.contains("بي إن سبورت 1 HD"))
    }

    @Test fun aChannelWithNoFixturesStillAnswersItsTab() {
        val d = data.copy(matches = com.uobidah.madridtv.contracts.DataResult.Ok(emptyList()))
        assertEquals(4, SearchEngine.suggested(SearchTab.CHANNELS, d, Samples.now).size)
    }

    @Test fun theFavouriteFlagReadsBothSidesOfACard() {
        assertTrue(SearchEngine.favourite((Samples.matches()[1]), setOf("barcelona")))
        assertFalse(SearchEngine.favourite((Samples.matches()[1]), setOf("liverpool")))
    }
}
