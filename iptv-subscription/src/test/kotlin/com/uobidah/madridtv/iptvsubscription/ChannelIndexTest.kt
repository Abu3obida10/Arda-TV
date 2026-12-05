package com.uobidah.madridtv.iptvsubscription

import com.uobidah.madridtv.contracts.IptvChannel
import com.uobidah.madridtv.contracts.IptvKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The index behind the channel browser: groups, Arabic matching, and paging. No Android in here. */
class ChannelIndexTest {

    private fun ch(name: String, group: String? = null, url: String = "http://cdn/$name") =
        IptvChannel(name, url, null, null, group, IptvKind.LIVE)

    private val list = listOf(
        ch("beIN SPORTS 1 HD", "رياضة"),
        ch("بي ان سبورت 2", "رياضة"),
        ch("MBC Masr", "عام"),
        ch("إذاعة القرآن الكريم من القاهرة", "دين"),
        ch("CBC Drama", "عام"),
        ch("قناة بلا تصنيف")
    )
    private val index = ChannelIndex(list)

    @Test fun groupsKeepListOrderAndCount() {
        assertEquals(listOf("رياضة", "عام", "دين", ChannelIndex.UNGROUPED), index.groups.map { it.name })
        assertEquals(listOf(2, 2, 1, 1), index.groups.map { it.count })
    }

    @Test fun totalIsEveryChannel() {
        assertEquals(6, index.total)
    }

    @Test fun noUngroupedGroupWhenEveryChannelHasOne() {
        val clean = ChannelIndex(list.filter { it.group != null })
        assertTrue(clean.groups.none { it.name == ChannelIndex.UNGROUPED })
    }

    @Test fun filterByGroup() {
        assertEquals(listOf("MBC Masr", "CBC Drama"), index.filter(group = "عام").map { it.name })
    }

    @Test fun filterByAllOrNullIsEverything() {
        assertEquals(6, index.filter(group = ChannelIndex.ALL).size)
        assertEquals(6, index.filter(group = null).size)
    }

    @Test fun ungroupedFilterFindsOnlyLooseChannels() {
        assertEquals(listOf("قناة بلا تصنيف"), index.filter(group = ChannelIndex.UNGROUPED).map { it.name })
    }

    @Test fun searchIsCaseInsensitiveForLatin() {
        assertEquals(listOf("beIN SPORTS 1 HD"), index.filter(query = "bein").map { it.name })
    }

    @Test fun searchFoldsHamzaSoEitherSpellingFindsTheChannel() {
        assertEquals(listOf("إذاعة القرآن الكريم من القاهرة"), index.filter(query = "اذاعة").map { it.name })
        assertEquals(listOf("إذاعة القرآن الكريم من القاهرة"), index.filter(query = "إذاعة").map { it.name })
    }

    @Test fun searchFoldsAlefMaqsuraAndTaMarbuta() {
        val i = ChannelIndex(listOf(ch("قناة الحياة"), ch("مصطفى") ))
        assertEquals(1, i.filter(query = "الحياة").size)
        assertEquals(1, i.filter(query = "مصطفي").size)
    }

    @Test fun searchFoldsArabicIndicDigits() {
        val i = ChannelIndex(listOf(ch("beIN 1 HD"), ch("قناة ٢")))
        assertEquals(listOf("beIN 1 HD"), i.filter(query = "١").map { it.name })
        assertEquals(listOf("قناة ٢"), i.filter(query = "2").map { it.name })
    }

    @Test fun searchAlsoMatchesTheGroupName() {
        assertEquals(2, index.filter(query = "رياضة").size)
    }

    @Test fun searchAndGroupCombine() {
        assertEquals(listOf("CBC Drama"), index.filter(group = "عام", query = "drama").map { it.name })
    }

    @Test fun searchWithSpacesAroundTheQueryStillMatches() {
        assertEquals(1, index.filter(query = "  mbc  ").size)
    }

    @Test fun searchThatMatchesNothingIsEmpty() {
        assertTrue(index.filter(query = "لا يوجد").isEmpty())
    }

    @Test fun pageCutsAScreenfulAndReportsBounds() {
        val p = index.page(index.filter(), pageIndex = 0, pageSize = 4)
        assertEquals(4, p.items.size)
        assertEquals(0, p.start)
        assertEquals(6, p.of)
        assertEquals(1, p.firstShown)
        assertEquals(4, p.lastShown)
        assertFalse(p.hasPrev)
        assertTrue(p.hasNext)
        assertEquals(2, p.pageCount)
    }

    @Test fun lastPageIsShortAndHasNoNext() {
        val p = index.page(index.filter(), pageIndex = 1, pageSize = 4)
        assertEquals(2, p.items.size)
        assertEquals(5, p.firstShown)
        assertEquals(6, p.lastShown)
        assertTrue(p.hasPrev)
        assertFalse(p.hasNext)
    }

    @Test fun outOfRangePageClamps() {
        assertEquals("a page past the end clamps to the last real page", 4, index.page(index.filter(), pageIndex = 9, pageSize = 4).start)
        assertEquals("a negative page clamps to the first", 0, index.page(index.filter(), pageIndex = -3, pageSize = 4).start)
    }

    @Test fun emptyListHasOneEmptyPage() {
        val p = ChannelIndex(emptyList()).page(emptyList(), pageIndex = 0)
        assertTrue(p.items.isEmpty())
        assertEquals(0, p.firstShown)
        assertEquals(0, p.lastShown)
        assertFalse(p.hasNext)
        assertFalse(p.hasPrev)
        assertEquals(1, p.pageCount)
    }

    @Test fun pageOfFindsThePageHoldingAChannel() {
        assertEquals(1, index.pageOf(index.filter(), list[4].streamUrl, pageSize = 4))
        assertEquals(0, index.pageOf(index.filter(), "http://cdn/unknown", pageSize = 4))
    }

    @Test fun duplicateStreamUrlsBothStayInTheList() {
        val dup = ChannelIndex(listOf(ch("A", "عام", "http://cdn/x"), ch("B", "عام", "http://cdn/x")))
        assertEquals(2, dup.total)
        assertEquals(0, dup.pageOf(dup.filter(), "http://cdn/x", pageSize = 4))
    }

    @Test fun largeListPagesWithoutCopyingEverythingIntoOnePage() {
        val many = (1..2500).map { ch("قناة $it", if (it % 2 == 0) "زوجي" else "فردي") }
        val i = ChannelIndex(many)
        assertEquals(2500, i.total)
        assertEquals(1250, i.groups.first().count)
        val p = i.page(i.filter(group = "زوجي"), pageIndex = 3, pageSize = 9)
        assertEquals(9, p.items.size)
        assertEquals(27, p.start)
        assertEquals(1250, p.of)
    }
}
